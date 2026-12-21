package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.GentleChimePlayer
import com.example.data.ChimeSettingsRepository
import com.example.domain.ChimeScheduleCalculator
import com.example.model.ChimeEventKind
import com.example.model.ChimeFrequency
import com.example.model.ChimeLogEntry
import com.example.model.ChimeSettings
import com.example.model.ChimeTone
import com.example.model.NextChimeSchedule
import com.example.service.ChimeForegroundService
import com.example.service.ChimeRuntimeStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

data class ChimeUiState(
    val settings: ChimeSettings = ChimeSettings(),
    val isServiceRunning: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
    val nextSchedule: NextChimeSchedule = ChimeScheduleCalculator.computeNextChime(
        System.currentTimeMillis(),
        ChimeSettings(),
    ),
    val isCurrentlyQuietHours: Boolean = false,
    val rippleEventCounter: Long = 0L,
    val recentLogs: List<ChimeLogEntry> = emptyList(),
)

class ChimeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ChimeSettingsRepository(application.applicationContext)
    private val previewPlayer = GentleChimePlayer(application.applicationContext)
    private val nowMillisFlow = MutableStateFlow(System.currentTimeMillis())

    init {
        viewModelScope.launch {
            while (isActive) {
                nowMillisFlow.value = System.currentTimeMillis()
                delay(500L)
            }
        }
    }

    val uiState: StateFlow<ChimeUiState> = combine(
        repository.settingsFlow,
        ChimeRuntimeStore.isServiceRunning,
        ChimeRuntimeStore.nextSchedule,
        nowMillisFlow,
        ChimeRuntimeStore.rippleEventCounter,
        ChimeRuntimeStore.recentLogs,
    ) { values ->
        val settings = values[0] as ChimeSettings
        val running = values[1] as Boolean
        val serviceNext = values[2] as NextChimeSchedule?
        val now = values[3] as Long
        val rippleCounter = values[4] as Long
        @Suppress("UNCHECKED_CAST")
        val logs = values[5] as List<ChimeLogEntry>

        val computedNext = if (running && serviceNext != null && serviceNext.triggerAtMillis > now) {
            serviceNext
        } else {
            ChimeScheduleCalculator.computeNextChime(now, settings)
        }

        val currentHour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        val quietNow = ChimeScheduleCalculator.isInQuietHours(currentHour, settings)

        ChimeUiState(
            settings = settings,
            isServiceRunning = running,
            nowMillis = now,
            nextSchedule = computedNext,
            isCurrentlyQuietHours = quietNow,
            rippleEventCounter = rippleCounter,
            recentLogs = logs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ChimeUiState(),
    )

    fun startService() {
        ChimeForegroundService.start(getApplication())
    }

    fun stopService() {
        ChimeForegroundService.stop(getApplication())
    }

    fun toggleService() {
        if (uiState.value.isServiceRunning) {
            stopService()
        } else {
            startService()
        }
    }

    fun previewChime(
        toneOverride: ChimeTone? = null,
        hourlyAccentOverride: Boolean? = null,
    ) {
        val current = uiState.value.settings
        val tone = toneOverride ?: current.tone
        val accent = hourlyAccentOverride ?: current.hourlyAccent
        previewPlayer.playChime(
            tone = tone,
            volume = current.volume,
            isHourlyAccent = accent,
            vibrate = current.gentleVibration,
        )
        ChimeRuntimeStore.recordChimeEvent(
            tone = tone,
            kind = ChimeEventKind.PREVIEW,
        )
    }

    fun selectFrequency(frequency: ChimeFrequency) {
        viewModelScope.launch {
            repository.setFrequency(frequency)
        }
    }

    fun selectTone(tone: ChimeTone, playPreview: Boolean = true) {
        viewModelScope.launch {
            repository.setTone(tone)
        }
        if (playPreview) {
            previewChime(toneOverride = tone)
        }
    }

    fun updateVolume(volume: Float) {
        viewModelScope.launch {
            repository.setVolume(volume)
        }
    }

    fun setHourlyAccent(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHourlyAccent(enabled)
        }
    }

    fun setGentleVibration(enabled: Boolean) {
        viewModelScope.launch {
            repository.setGentleVibration(enabled)
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setQuietHoursEnabled(enabled)
        }
    }

    fun adjustQuietStartHour(delta: Int) {
        val next = ((uiState.value.settings.quietStartHour + delta) % 24 + 24) % 24
        viewModelScope.launch {
            repository.setQuietStartHour(next)
        }
    }

    fun adjustQuietEndHour(delta: Int) {
        val next = ((uiState.value.settings.quietEndHour + delta) % 24 + 24) % 24
        viewModelScope.launch {
            repository.setQuietEndHour(next)
        }
    }

    override fun onCleared() {
        previewPlayer.release()
        super.onCleared()
    }
}
