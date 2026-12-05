package com.studybuddy.app.domain

/**
 * Auto-suggested post-subject rest/catch-up buffer days based on effective hours.
 *   < 20 eff. hours -> 3 days
 *   20-50 eff. hours -> 4 days
 *   >= 50 eff. hours -> 5 days
 */
object BufferAdvisor {
    fun suggestBufferDays(effectiveHours: Double): Int {
        if (!effectiveHours.isFinite() || effectiveHours <= 0.0) return 0
        return when {
            effectiveHours < 20.0 -> 3
            effectiveHours < 50.0 -> 4
            else -> 5
        }
    }

    fun suggestBufferForSubject(rawSeconds: Int, playbackSpeed: Double): Int {
        val speed = if (playbackSpeed > 0.0) playbackSpeed else 1.0
        return suggestBufferDays(rawSeconds / 3600.0 / speed)
    }
}
