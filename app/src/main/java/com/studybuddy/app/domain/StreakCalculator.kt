package com.studybuddy.app.domain

/**
 * Study streak calculator — fixes v1's morning-reset bug.
 *
 * Rules:
 *  - A planned study day counts when at least 1 lecture was watched IN-APP on that date
 *    (`completedDate == date`; `preDone` marks never have a completedDate and never count).
 *  - Off days, buffer/rest days, and leave days neither add to nor break the streak.
 *  - FIX: If today is a planned study day and 0 lectures have been watched SO FAR today,
 *    the active streak up through yesterday is preserved (`watchedToday = false`) instead
 *    of prematurely wiping to 0 every morning!
 */
object StreakCalculator {

    fun compute(
        progress: Map<String, LectureProgress>,
        schedule: List<ScheduleDay>,
        today: String
    ): StreakInfo {
        if (schedule.isEmpty()) return StreakInfo(days = 0, watchedToday = false)
        val start = schedule.first().date
        if (today < start) return StreakInfo(days = 0, watchedToday = false)

        val planned = HashSet<String>()
        for (d in schedule) {
            if (d.type == DayType.STUDY && d.lectureIds.isNotEmpty()) {
                planned.add(d.date)
            }
        }

        val watchedByDate = HashMap<String, Int>()
        for (p in progress.values) {
            val dt = p.completedDate
            if (p.lectureWatched && dt != null) {
                watchedByDate[dt] = (watchedByDate[dt] ?: 0) + 1
            }
        }

        val watchedToday = (watchedByDate[today] ?: 0) > 0
        var days = 0
        var cursor = today

        // If today is a planned study day and hasn't had a watch yet, keep the streak alive
        // from yesterday until midnight passes.
        if (cursor in planned && !watchedToday) {
            cursor = DateUtils.addDays(cursor, -1)
        }

        var guard = 0
        while (cursor >= start && guard++ < 3660) {
            if (cursor in planned) {
                if ((watchedByDate[cursor] ?: 0) > 0) {
                    days++
                } else {
                    break
                }
            }
            cursor = DateUtils.addDays(cursor, -1)
        }

        return StreakInfo(days = days, watchedToday = watchedToday)
    }
}
