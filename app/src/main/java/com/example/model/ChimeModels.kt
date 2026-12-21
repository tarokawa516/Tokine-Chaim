package com.example.model

enum class ChimeFrequency(
    val chimesPerHour: Int,
    val intervalMinutes: Int,
) {
    ONCE(chimesPerHour = 1, intervalMinutes = 60),
    TWICE(chimesPerHour = 2, intervalMinutes = 30),
    THREE(chimesPerHour = 3, intervalMinutes = 20),
    FOUR(chimesPerHour = 4, intervalMinutes = 15),
    SIX(chimesPerHour = 6, intervalMinutes = 10),
    TWELVE(chimesPerHour = 12, intervalMinutes = 5);

    val minuteMarks: List<Int>
        get() = (0 until 60 step intervalMinutes).toList()

    companion object {
        fun fromCount(count: Int): ChimeFrequency =
            entries.firstOrNull { it.chimesPerHour == count } ?: FOUR
    }
}

enum class ChimeTone(val id: String) {
    FURIN("furin"),
    MOKKIN("mokkin"),
    ORIN("orin"),
    SHIZUKU("shizuku");

    companion object {
        fun fromId(id: String?): ChimeTone =
            entries.firstOrNull { it.id == id } ?: FURIN
    }
}

data class ChimeSettings(
    val frequency: ChimeFrequency = ChimeFrequency.FOUR,
    val tone: ChimeTone = ChimeTone.FURIN,
    val volume: Float = 0.72f,
    val hourlyAccent: Boolean = true,
    val gentleVibration: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
)

enum class ChimeEventKind {
    SCHEDULED,
    HOURLY,
    PREVIEW,
}

data class ChimeLogEntry(
    val timestampMillis: Long,
    val tone: ChimeTone,
    val kind: ChimeEventKind,
)

data class NextChimeSchedule(
    val triggerAtMillis: Long,
    val triggerHour: Int,
    val triggerMinute: Int,
    val isHourlyMark: Boolean,
    val skippedByQuietHours: Boolean,
)
