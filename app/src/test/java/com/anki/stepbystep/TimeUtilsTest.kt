package com.anki.stepbystep

import com.anki.stepbystep.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeUtilsTest {

    private val threePm = 15 * 60
    private val tenPm = 22 * 60

    @Test
    fun `a plain window contains its own hours`() {
        assertTrue(TimeUtils.isWithinWindow(threePm, tenPm, nowMinute = 16 * 60))
        assertTrue(TimeUtils.isWithinWindow(threePm, tenPm, nowMinute = threePm))
    }

    @Test
    fun `a plain window excludes everything outside it`() {
        assertFalse(TimeUtils.isWithinWindow(threePm, tenPm, nowMinute = 9 * 60))
        assertFalse(TimeUtils.isWithinWindow(threePm, tenPm, nowMinute = 23 * 60))
        // The end minute itself is already outside.
        assertFalse(TimeUtils.isWithinWindow(threePm, tenPm, nowMinute = tenPm))
    }

    @Test
    fun `a window that wraps past midnight covers both sides of it`() {
        val start = 22 * 60
        val end = 2 * 60
        assertTrue(TimeUtils.isWithinWindow(start, end, nowMinute = 23 * 60))
        assertTrue(TimeUtils.isWithinWindow(start, end, nowMinute = 30))
        assertFalse(TimeUtils.isWithinWindow(start, end, nowMinute = 12 * 60))
    }

    @Test
    fun `equal start and end means always active`() {
        assertTrue(TimeUtils.isWithinWindow(0, 0, nowMinute = 13 * 60))
    }

    @Test
    fun `minutes format as a 24 hour clock`() {
        assertEquals("15:00", TimeUtils.formatMinuteOfDay(threePm))
        assertEquals("22:30", TimeUtils.formatMinuteOfDay(22 * 60 + 30))
    }

    @Test
    fun `week starts on monday`() {
        // 2024-01-04 is a Thursday; its week starts on Monday 2024-01-01 (epoch day 19723).
        val thursday = 19726L
        assertEquals(19723L, TimeUtils.startOfWeek(thursday))
        assertEquals(19723L, TimeUtils.startOfWeek(19723L))
    }

    @Test
    fun `even pacing spreads 10 cards over 14 to 20 about two an hour`() {
        val start = 14 * 60
        val end = 20 * 60
        assertEquals(6, TimeUtils.windowHours(start, end))
        val quotas = (0 until 6).map { TimeUtils.pacedQuota(10, start, end, nowMinute = start + it * 60 + 30) }
        assertEquals(listOf(2, 4, 5, 7, 9, 10), quotas)
        assertEquals(0, TimeUtils.pacedQuota(10, start, end, nowMinute = 21 * 60))
    }

    @Test
    fun `even pacing works across midnight`() {
        // 22:00 -> 02:00 is 4 hours; at 00:15 we are in the third hour.
        assertEquals(6, TimeUtils.pacedQuota(8, 22 * 60, 2 * 60, nowMinute = 15))
    }
}
