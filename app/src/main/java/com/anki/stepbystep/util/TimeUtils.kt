package com.anki.stepbystep.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Day and active-window arithmetic, all in the device's local time zone. */
object TimeUtils {

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun today(): Long = LocalDate.now(zone()).toEpochDay()

    fun dayOf(millis: Long): Long =
        Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate().toEpochDay()

    fun startOfDayMillis(dayEpoch: Long): Long =
        LocalDate.ofEpochDay(dayEpoch).atStartOfDay(zone()).toInstant().toEpochMilli()

    /** Monday of the week containing [dayEpoch]. */
    fun startOfWeek(dayEpoch: Long): Long {
        val date = LocalDate.ofEpochDay(dayEpoch)
        return date.minusDays((date.dayOfWeek.value - 1).toLong()).toEpochDay()
    }

    fun minuteOfDay(millis: Long = System.currentTimeMillis()): Int {
        val time = Instant.ofEpochMilli(millis).atZone(zone()).toLocalTime()
        return time.hour * 60 + time.minute
    }

    /**
     * True when "now" falls inside the user's study window.
     *
     * The window may wrap past midnight (22:00 → 02:00), in which case a minute counts if it
     * is after the start *or* before the end. A start equal to the end means "all day".
     */
    fun isWithinWindow(startMinute: Int, endMinute: Int, nowMinute: Int = minuteOfDay()): Boolean =
        when {
            startMinute == endMinute -> true
            startMinute < endMinute -> nowMinute in startMinute until endMinute
            else -> nowMinute >= startMinute || nowMinute < endMinute
        }

    /** Length of the study window in minutes (a start equal to the end means all day). */
    fun windowLengthMinutes(startMinute: Int, endMinute: Int): Int =
        if (startMinute == endMinute) 24 * 60 else ((endMinute - startMinute) + 24 * 60) % (24 * 60)

    /** Number of whole-or-partial hours in the study window, at least 1. */
    fun windowHours(startMinute: Int, endMinute: Int): Int =
        ((windowLengthMinutes(startMinute, endMinute) + 59) / 60).coerceAtLeast(1)

    /**
     * Even pacing: how many cards should have been reviewed by the end of the current hour of
     * the window. 10 cards over 14:00-20:00 (6 hours) gives 2, 4, 5, 7, 9, 10 — about two an
     * hour. Cards missed in an hour carry over to the next. Outside the window returns 0.
     */
    fun pacedQuota(goal: Int, startMinute: Int, endMinute: Int, nowMinute: Int = minuteOfDay()): Int {
        if (goal <= 0 || !isWithinWindow(startMinute, endMinute, nowMinute)) return 0
        val hours = windowHours(startMinute, endMinute)
        val elapsed = ((nowMinute - startMinute) + 24 * 60) % (24 * 60)
        val hourIndex = (elapsed / 60 + 1).coerceAtMost(hours)
        return ((goal.toLong() * hourIndex + hours - 1) / hours).toInt().coerceIn(0, goal)
    }

    /** Milliseconds until the window opens again, or 0 if it is already open. */
    fun millisUntilWindowOpens(startMinute: Int, endMinute: Int): Long {
        if (isWithinWindow(startMinute, endMinute)) return 0
        val now = minuteOfDay()
        val minutesAway = if (startMinute > now) startMinute - now else (24 * 60 - now) + startMinute
        return minutesAway * 60_000L
    }

    fun formatMinuteOfDay(minute: Int): String =
        LocalTime.of((minute / 60) % 24, minute % 60)
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.US))

    fun formatDayShort(dayEpoch: Long, locale: Locale = Locale.getDefault()): String =
        LocalDate.ofEpochDay(dayEpoch)
            .format(java.time.format.DateTimeFormatter.ofPattern("EEE", locale))

    fun formatDate(dayEpoch: Long, locale: Locale = Locale.getDefault()): String =
        LocalDate.ofEpochDay(dayEpoch)
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM", locale))

    fun formatDuration(millis: Long): String {
        val totalMinutes = millis / 60_000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours > 0) "${hours}س ${minutes}د" else "${minutes}د"
    }
}
