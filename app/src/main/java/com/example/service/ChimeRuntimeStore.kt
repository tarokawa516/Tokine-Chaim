package com.example.service

import com.example.model.ChimeEventKind
import com.example.model.ChimeLogEntry
import com.example.model.ChimeTone
import com.example.model.NextChimeSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-scoped state store synchronizing live Foreground Service status,
 * upcoming schedule, chime ripple events, and recent playback history with the UI.
 */
object ChimeRuntimeStore {

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _nextSchedule = MutableStateFlow<NextChimeSchedule?>(null)
    val nextSchedule: StateFlow<NextChimeSchedule?> = _nextSchedule.asStateFlow()

    private val _rippleEventCounter = MutableStateFlow(0L)
    val rippleEventCounter: StateFlow<Long> = _rippleEventCounter.asStateFlow()

    private val _recentLogs = MutableStateFlow<List<ChimeLogEntry>>(emptyList())
    val recentLogs: StateFlow<List<ChimeLogEntry>> = _recentLogs.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
        if (!running) {
            _nextSchedule.value = null
        }
    }

    fun updateNextSchedule(schedule: NextChimeSchedule?) {
        _nextSchedule.value = schedule
    }

    fun recordChimeEvent(
        tone: ChimeTone,
        kind: ChimeEventKind,
        timestampMillis: Long = System.currentTimeMillis(),
    ) {
        _rippleEventCounter.update { it + 1L }
        _recentLogs.update { current ->
            val updated = listOf(ChimeLogEntry(timestampMillis, tone, kind)) + current
            updated.take(MAX_LOG_ENTRIES)
        }
    }

    private const val MAX_LOG_ENTRIES = 20
}
