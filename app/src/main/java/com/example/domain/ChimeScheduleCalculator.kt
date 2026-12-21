package com.example.domain

import com.example.model.ChimeFrequency
import com.example.model.ChimeSettings
import com.example.model.NextChimeSchedule
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object ChimeScheduleCalculator {

    fun isInQuietHours(hourOfDay: Int, settings: ChimeSettings): Boolean {
        if (!settings.quietHoursEnabled) return false
        val start = settings.quietStartHour.coerceIn(0, 23)
        val end = settings.quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            hourOfDay in start until end
        } else {
            hourOfDay >= start || hourOfDay < end
        }
    }

    /**
     * Computes the exact next wall-clock chime boundary strictly after [nowMillis].
     * Always aligns to exact minute marks (second = 0, millisecond = 0) so there is zero drift.
     */
    fun computeNextChime(
        nowMillis: Long,
        settings: ChimeSettings,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): NextChimeSchedule {
        val interval = settings.frequency.intervalMinutes
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val currentMinute = calendar.get(Calendar.MINUTE)
        val nextSlotMinute = ((currentMinute / interval) + 1) * interval
        if (nextSlotMinute >= 60) {
            calendar.add(Calendar.HOUR_OF_DAY, 1)
            calendar.set(Calendar.MINUTE, 0)
        } else {
            calendar.set(Calendar.MINUTE, nextSlotMinute)
        }

        // Guard against any edge case where rounding resulted in <= nowMillis
        while (calendar.timeInMillis <= nowMillis) {
            calendar.add(Calendar.MINUTE, interval)
        }

        var skipped = false
        val maxIterations = (24 * 60) / interval + 2
        var iterations = 0
        while (
            iterations < maxIterations &&
            isInQuietHours(calendar.get(Calendar.HOUR_OF_DAY), settings)
        ) {
            skipped = true
            calendar.add(Calendar.MINUTE, interval)
            iterations++
        }

        val triggerHour = calendar.get(Calendar.HOUR_OF_DAY)
        val triggerMinute = calendar.get(Calendar.MINUTE)
        return NextChimeSchedule(
            triggerAtMillis = calendar.timeInMillis,
            triggerHour = triggerHour,
            triggerMinute = triggerMinute,
            isHourlyMark = triggerMinute == 0,
            skippedByQuietHours = skipped,
        )
    }

    /**
     * Returns smooth [0f..1f] progress through the current chime interval for dial rendering.
     */
    fun computeCycleProgress(
        nowMillis: Long,
        frequency: ChimeFrequency,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Float {
        val intervalMillis = frequency.intervalMinutes * 60_000L
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val minuteInInterval = calendar.get(Calendar.MINUTE) % frequency.intervalMinutes
        val elapsedMillis = minuteInInterval * 60_000L +
            calendar.get(Calendar.SECOND) * 1_000L +
            calendar.get(Calendar.MILLISECOND)
        return (elapsedMillis.toFloat() / intervalMillis.toFloat()).coerceIn(0f, 1f)
    }

    fun getCurrentMinuteFraction(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Float {
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val secondsInHour = calendar.get(Calendar.MINUTE) * 60f +
            calendar.get(Calendar.SECOND) +
            calendar.get(Calendar.MILLISECOND) / 1000f
        return (secondsInHour / 3600f).coerceIn(0f, 1f)
    }

    fun formatClockHourMinute(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return String.format(
            Locale.US,
            "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
    }

    fun formatClockSeconds(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return String.format(Locale.US, "%02d", calendar.get(Calendar.SECOND))
    }

    fun formatHourMinute(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour, minute)

    fun formatMinuteMark(minute: Int): String =
        String.format(Locale.US, ":%02d", minute)

    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = ((remainingMillis + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
