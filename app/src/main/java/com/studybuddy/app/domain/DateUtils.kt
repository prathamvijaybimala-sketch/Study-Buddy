package com.studybuddy.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * Local-date helpers using java.time.LocalDate (minSdk 26+).
 *
 * Weekday convention matches JavaScript / legacy backups:
 *   0 = Sunday, 1 = Monday, 2 = Tuesday, ..., 6 = Saturday.
 */
object DateUtils {
    private val ISO_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    val WEEKDAY_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val WEEKDAY_SHORT = listOf("S", "M", "T", "W", "T", "F", "S")
    val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    fun todayIso(now: LocalDate = LocalDate.now()): String = now.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun isIsoDate(value: String?): Boolean {
        if (value == null || !ISO_REGEX.matches(value)) return false
        return try {
            LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE)
            true
        } catch (_: DateTimeParseException) {
            false
        }
    }

    fun parseIso(iso: String): LocalDate = LocalDate.parse(iso, DateTimeFormatter.ISO_LOCAL_DATE)

    fun toIso(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun addDays(iso: String, days: Long): String = toIso(parseIso(iso).plusDays(days))

    /** Whole days from `from` to `to` (negative when `to` is earlier). */
    fun diffDays(from: String, to: String): Int =
        ChronoUnit.DAYS.between(parseIso(from), parseIso(to)).toInt()

    /** 0 = Sunday .. 6 = Saturday. */
    fun weekdayOf(iso: String): Int = dayOfWeekToInt(parseIso(iso).dayOfWeek)

    fun dayOfWeekToInt(dow: DayOfWeek): Int = when (dow) {
        DayOfWeek.SUNDAY -> 0
        DayOfWeek.MONDAY -> 1
        DayOfWeek.TUESDAY -> 2
        DayOfWeek.WEDNESDAY -> 3
        DayOfWeek.THURSDAY -> 4
        DayOfWeek.FRIDAY -> 5
        DayOfWeek.SATURDAY -> 6
    }

    fun dayOfYear(iso: String): Int = parseIso(iso).dayOfYear

    fun monthKey(iso: String): String = iso.take(7)

    fun monthLabel(monthKey: String): String {
        val parts = monthKey.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return monthKey
        if (m !in 1..12) return monthKey
        return "${MONTH_NAMES[m - 1]} $y"
    }

    fun daysInMonth(year: Int, month: Int): Int = YearMonth.of(year, month).lengthOfMonth()

    /** "2026-09-15" -> "Tue 15 Sep" (or "15 Sep" when withWeekday = false). */
    fun formatDate(iso: String, withWeekday: Boolean = true): String {
        if (!isIsoDate(iso)) return iso
        val d = parseIso(iso)
        val base = "${d.dayOfMonth} ${MONTH_NAMES[d.monthValue - 1].take(3)}"
        return if (withWeekday) "${WEEKDAY_LABELS[dayOfWeekToInt(d.dayOfWeek)]} $base" else base
    }

    /** "2026-09-15" -> "15 September 2026". */
    fun formatDateLong(iso: String): String {
        if (!isIsoDate(iso)) return iso
        val d = parseIso(iso)
        return "${d.dayOfMonth} ${MONTH_NAMES[d.monthValue - 1]} ${d.year}"
    }

    /** Inclusive range of ISO dates, safely capped at 20,000 days. */
    fun dateRange(start: String, end: String): List<String> {
        if (!isIsoDate(start) || !isIsoDate(end)) return emptyList()
        val span = diffDays(start, end)
        if (span < 0) return emptyList()
        val count = minOf(span, 20_000)
        val startDate = parseIso(start)
        return List(count + 1) { i -> toIso(startDate.plusDays(i.toLong())) }
    }

    /** Monday of the calendar week (Mon..Sun) containing `iso`. */
    fun startOfWeekMonday(iso: String): String {
        val dow = weekdayOf(iso)
        val delta = if (dow == 0) -6L else (1 - dow).toLong()
        return addDays(iso, delta)
    }
}
