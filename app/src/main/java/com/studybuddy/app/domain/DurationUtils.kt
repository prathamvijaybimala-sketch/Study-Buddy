package com.studybuddy.app.domain

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Defensive duration parsing & human formatting.
 * Unreadable / missing / zero durations fall back to 40 minutes (2400s).
 */
object DurationUtils {
    const val DEFAULT_LECTURE_DURATION_SEC = 40 * 60

    private val HH_MM_SS = Regex("^\\s*(\\d+)\\s*:\\s*(\\d{1,2})\\s*:\\s*(\\d{1,2})\\s*$")
    private val MM_SS = Regex("^\\s*(\\d+)\\s*:\\s*(\\d{1,2})\\s*$")
    private val PLAIN_NUM = Regex("^\\d+(\\.\\d+)?$")
    private val HMS_LABELLED = Regex("(?:(\\d+)\\s*h)?\\s*(?:(\\d+)\\s*m)?\\s*(?:(\\d+)\\s*s)?", RegexOption.IGNORE_CASE)

    fun parseDuration(raw: Any?): Int {
        when (raw) {
            is Number -> {
                val v = raw.toDouble()
                return if (v.isFinite() && v > 0) v.roundToInt() else 0
            }
            is String -> {
                val value = raw.trim()
                if (value.isEmpty()) return 0

                HH_MM_SS.matchEntire(value)?.let { m ->
                    return m.groupValues[1].toInt() * 3600 +
                        m.groupValues[2].toInt() * 60 +
                        m.groupValues[3].toInt()
                }
                MM_SS.matchEntire(value)?.let { m ->
                    return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
                }
                if (PLAIN_NUM.matches(value)) {
                    val v = value.toDoubleOrNull() ?: 0.0
                    return if (v.isFinite() && v > 0) v.roundToInt() else 0
                }
                if (value.contains('h', ignoreCase = true) ||
                    value.contains('m', ignoreCase = true) ||
                    value.contains('s', ignoreCase = true)
                ) {
                    val m = HMS_LABELLED.find(value)
                    if (m != null && (m.groupValues[1].isNotEmpty() || m.groupValues[2].isNotEmpty() || m.groupValues[3].isNotEmpty())) {
                        val h = m.groupValues[1].toIntOrNull() ?: 0
                        val min = m.groupValues[2].toIntOrNull() ?: 0
                        val s = m.groupValues[3].toIntOrNull() ?: 0
                        return h * 3600 + min * 60 + s
                    }
                }
                return 0
            }
            else -> return 0
        }
    }

    /** 5491 -> "1:31:51", 750 -> "12:30". */
    fun formatClock(totalSec: Int): String {
        val sec = max(0, totalSec)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    /** 5491 -> "1h 32m", 3570 -> "1h" (carries rounded 60m up cleanly). */
    fun formatDuration(totalSec: Int): String {
        val sec = max(0, totalSec)
        var h = sec / 3600
        var m = ((sec % 3600) / 60.0).roundToInt()
        if (m == 60) {
            h += 1
            m = 0
        }
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    /** 5491 -> "1.5". */
    fun formatHours(totalSec: Int): String =
        String.format(Locale.US, "%.1f", max(0, totalSec) / 3600.0)

    fun formatCompactHours(hours: Double): String {
        val rounded = (hours * 10).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) "${rounded.toInt()}h" else String.format(Locale.US, "%.1fh", rounded)
    }
}
