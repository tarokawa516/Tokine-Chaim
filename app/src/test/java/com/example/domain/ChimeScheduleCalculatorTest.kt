package com.example.domain

import com.example.model.ChimeFrequency
import com.example.model.ChimeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ChimeScheduleCalculatorTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun epochAt(hour: Int, minute: Int, second: Int = 0, millis: Int = 0): Long {
        return Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 20, hour, minute, second)
            set(Calendar.MILLISECOND, millis)
        }.timeInMillis
    }

    @Test
    fun minuteMarksMatchExpectedIntervals() {
        assertEquals(listOf(0), ChimeFrequency.ONCE.minuteMarks)
        assertEquals(listOf(0, 30), ChimeFrequency.TWICE.minuteMarks)
        assertEquals(listOf(0, 20, 40), ChimeFrequency.THREE.minuteMarks)
        assertEquals(listOf(0, 15, 30, 45), ChimeFrequency.FOUR.minuteMarks)
        assertEquals(listOf(0, 10, 20, 30, 40, 50), ChimeFrequency.SIX.minuteMarks)
        assertEquals(listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55), ChimeFrequency.TWELVE.minuteMarks)
    }

    @Test
    fun twicePerHourSchedulesTopOfHourAndHalfHour() {
        val settings = ChimeSettings(frequency = ChimeFrequency.TWICE)

        val nextFrom1012 = ChimeScheduleCalculator.computeNextChime(epochAt(10, 12, 34), settings, utc)
        assertEquals(10, nextFrom1012.triggerHour)
        assertEquals(30, nextFrom1012.triggerMinute)
        assertFalse(nextFrom1012.isHourlyMark)

        val nextFrom1030Exact = ChimeScheduleCalculator.computeNextChime(epochAt(10, 30, 0), settings, utc)
        assertEquals(11, nextFrom1030Exact.triggerHour)
        assertEquals(0, nextFrom1030Exact.triggerMinute)
        assertTrue(nextFrom1030Exact.isHourlyMark)
    }

    @Test
    fun fourPerHourSchedulesQuarterHours() {
        val settings = ChimeSettings(frequency = ChimeFrequency.FOUR)

        val s1 = ChimeScheduleCalculator.computeNextChime(epochAt(14, 0, 0), settings, utc)
        assertEquals(14, s1.triggerHour)
        assertEquals(15, s1.triggerMinute)

        val s2 = ChimeScheduleCalculator.computeNextChime(epochAt(14, 44, 59, 900), settings, utc)
        assertEquals(14, s2.triggerHour)
        assertEquals(45, s2.triggerMinute)

        val s3 = ChimeScheduleCalculator.computeNextChime(epochAt(14, 50, 10), settings, utc)
        assertEquals(15, s3.triggerHour)
        assertEquals(0, s3.triggerMinute)
        assertTrue(s3.isHourlyMark)
    }

    @Test
    fun sixPerHourSchedulesEveryTenMinutes() {
        val settings = ChimeSettings(frequency = ChimeFrequency.SIX)

        val s = ChimeScheduleCalculator.computeNextChime(epochAt(9, 21, 5), settings, utc)
        assertEquals(9, s.triggerHour)
        assertEquals(30, s.triggerMinute)

        val rollover = ChimeScheduleCalculator.computeNextChime(epochAt(23, 55, 0), settings, utc)
        assertEquals(0, rollover.triggerHour)
        assertEquals(0, rollover.triggerMinute)
        assertTrue(rollover.isHourlyMark)
    }

    @Test
    fun overnightQuietHoursSkipsUntilEndHour() {
        val settings = ChimeSettings(
            frequency = ChimeFrequency.FOUR,
            quietHoursEnabled = true,
            quietStartHour = 22,
            quietEndHour = 7,
        )

        val next = ChimeScheduleCalculator.computeNextChime(epochAt(22, 10, 0), settings, utc)
        assertEquals(7, next.triggerHour)
        assertEquals(0, next.triggerMinute)
        assertTrue(next.skippedByQuietHours)
        assertTrue(next.isHourlyMark)
    }
}
