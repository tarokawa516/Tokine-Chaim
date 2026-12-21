package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.GentleChimePlayer
import com.example.data.ChimeSettingsRepository
import com.example.domain.ChimeScheduleCalculator
import com.example.model.ChimeEventKind
import com.example.model.ChimeSettings
import com.example.model.ChimeTone
import com.example.model.NextChimeSchedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground Service (mediaPlayback) that tracks exact wall-clock chime boundaries
 * and plays gentle synthesized chimes accurately even when the app is in the background
 * or the screen is turned off.
 */
class ChimeForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: ChimeSettingsRepository
    private lateinit var chimePlayer: GentleChimePlayer
    private lateinit var notificationManager: NotificationManager

    private var wakeLock: PowerManager.WakeLock? = null
    private var schedulerJob: Job? = null
    private var isClockReceiverRegistered = false

    private val clockEpochTrigger = MutableStateFlow(0L)

    private val timeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
                clockEpochTrigger.value = System.currentTimeMillis()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = ChimeSettingsRepository(applicationContext)
        chimePlayer = GentleChimePlayer(applicationContext)
        notificationManager = getSystemService(NotificationManager::class.java)

        createNotificationChannel()
        acquireServiceWakeLock()
        registerClockReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopChimeService()
                return START_NOT_STICKY
            }

            ACTION_PREVIEW -> {
                serviceScope.launch {
                    val settings = repository.settingsFlow.first()
                    chimePlayer.playChime(
                        tone = settings.tone,
                        volume = settings.volume,
                        isHourlyAccent = settings.hourlyAccent,
                        vibrate = settings.gentleVibration,
                    )
                    ChimeRuntimeStore.recordChimeEvent(
                        tone = settings.tone,
                        kind = ChimeEventKind.PREVIEW,
                    )
                }
                if (!ChimeRuntimeStore.isServiceRunning.value) {
                    startAsForegroundAndSchedule()
                }
                return START_STICKY
            }

            else -> {
                startAsForegroundAndSchedule()
                return START_STICKY
            }
        }
    }

    private fun startAsForegroundAndSchedule() {
        val initialSettings = ChimeSettings()
        val initialSchedule = ChimeScheduleCalculator.computeNextChime(
            nowMillis = System.currentTimeMillis(),
            settings = initialSettings,
        )
        val notification = buildNotification(initialSettings, initialSchedule)

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        ChimeRuntimeStore.setServiceRunning(true)

        if (schedulerJob?.isActive == true) return

        schedulerJob = serviceScope.launch {
            combine(repository.settingsFlow, clockEpochTrigger) { settings, _ ->
                settings
            }.collectLatest { settings ->
                runScheduleLoop(settings)
            }
        }
    }

    private suspend fun runScheduleLoop(settings: ChimeSettings) {
        while (true) {
            val now = System.currentTimeMillis()
            val next = ChimeScheduleCalculator.computeNextChime(now, settings)
            ChimeRuntimeStore.updateNextSchedule(next)
            updateNotification(settings, next)

            // Wait accurately to the exact wall-clock target using bounded sleeps so clock drift stays < 100ms
            while (true) {
                val remaining = next.triggerAtMillis - System.currentTimeMillis()
                if (remaining <= 0L) break
                val sleepMs = when {
                    remaining > 15_000L -> 10_000L
                    remaining > 2_000L -> 1_000L
                    else -> remaining
                }
                delay(sleepMs)
            }

            // Re-verify quiet hours at exact trigger moment
            val triggerNow = System.currentTimeMillis()
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = triggerNow }
            val inQuiet = ChimeScheduleCalculator.isInQuietHours(
                cal.get(java.util.Calendar.HOUR_OF_DAY),
                settings,
            )

            if (!inQuiet) {
                val useHourlyAccent = settings.hourlyAccent && next.isHourlyMark
                chimePlayer.playChime(
                    tone = settings.tone,
                    volume = settings.volume,
                    isHourlyAccent = useHourlyAccent,
                    vibrate = settings.gentleVibration,
                )
                ChimeRuntimeStore.recordChimeEvent(
                    tone = settings.tone,
                    kind = if (next.isHourlyMark) ChimeEventKind.HOURLY else ChimeEventKind.SCHEDULED,
                    timestampMillis = triggerNow,
                )
            }

            // Step past the boundary millisecond cleanly before computing the subsequent slot
            delay(1_100L)
        }
    }

    private fun stopChimeService() {
        schedulerJob?.cancel()
        schedulerJob = null
        ChimeRuntimeStore.setServiceRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotification(settings: ChimeSettings, next: NextChimeSchedule) {
        val notification = buildNotification(settings, next)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        settings: ChimeSettings,
        next: NextChimeSchedule,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val previewIntent = Intent(this, ChimeForegroundService::class.java).apply {
            action = ACTION_PREVIEW
        }
        val previewPendingIntent = PendingIntent.getService(
            this,
            REQ_PREVIEW,
            previewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, ChimeForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val nextTimeText = ChimeScheduleCalculator.formatHourMinute(
            next.triggerHour,
            next.triggerMinute,
        )
        val toneLabel = getToneDisplayName(settings.tone)
        val bodyText = if (next.skippedByQuietHours) {
            getString(
                R.string.notification_text_quiet,
                nextTimeText,
                settings.frequency.chimesPerHour,
            )
        } else {
            getString(
                R.string.notification_text_next,
                nextTimeText,
                settings.frequency.chimesPerHour,
                toneLabel,
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_chime_notification)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText(bodyText)
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                0,
                getString(R.string.notification_action_preview),
                previewPendingIntent,
            )
            .addAction(
                0,
                getString(R.string.notification_action_stop),
                stopPendingIntent,
            )
            .build()
    }

    private fun getToneDisplayName(tone: ChimeTone): String = when (tone) {
        ChimeTone.FURIN -> getString(R.string.tone_furin_name)
        ChimeTone.MOKKIN -> getString(R.string.tone_mokkin_name)
        ChimeTone.ORIN -> getString(R.string.tone_orin_name)
        ChimeTone.SHIZUKU -> getString(R.string.tone_shizuku_name)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun acquireServiceWakeLock() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "TokineChime:ForegroundTimerLock",
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun registerClockReceiver() {
        if (isClockReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            timeChangeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        isClockReceiverRegistered = true
    }

    override fun onDestroy() {
        schedulerJob?.cancel()
        serviceScope.cancel()
        chimePlayer.release()
        if (isClockReceiverRegistered) {
            try {
                unregisterReceiver(timeChangeReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isClockReceiverRegistered = false
        }
        wakeLock?.let { lock ->
            if (lock.isHeld) {
                try {
                    lock.release()
                } catch (_: Throwable) {
                }
            }
        }
        wakeLock = null
        ChimeRuntimeStore.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "tokine_chime_service_channel"
        private const val NOTIFICATION_ID = 4201
        private const val REQ_OPEN = 100
        private const val REQ_PREVIEW = 101
        private const val REQ_STOP = 102

        const val ACTION_START = "com.example.action.START_CHIME_SERVICE"
        const val ACTION_STOP = "com.example.action.STOP_CHIME_SERVICE"
        const val ACTION_PREVIEW = "com.example.action.PREVIEW_CHIME"

        fun start(context: Context) {
            val intent = Intent(context, ChimeForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ChimeForegroundService::class.java)
            context.stopService(intent)
        }
    }
}
