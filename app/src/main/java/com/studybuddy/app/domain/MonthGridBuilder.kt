package com.studybuddy.app.domain

data class MonthGrid(
    val key: String,
    val label: String,
    val cells: List<ScheduleDay?>,
    val studyDayCount: Int
)

/**
 * Splits a continuous date-ordered schedule into per-month 7-column grids
 * (Sun..Sat) with proper leading blanks so day 1 always sits under its true weekday.
 */
object MonthGridBuilder {
    fun build(schedule: List<ScheduleDay>): List<MonthGrid> {
        if (schedule.isEmpty()) return emptyList()

        data class Bucket(
            val key: String,
            val label: String,
            val pad: Int,
            val cells: MutableList<ScheduleDay?>,
            var studyCount: Int = 0
        )

        val buckets = mutableListOf<Bucket>()
        for (day in schedule) {
            val key = DateUtils.monthKey(day.date)
            var bucket = buckets.lastOrNull()
            if (bucket == null || bucket.key != key) {
                val firstDow = DateUtils.weekdayOf(day.date) // 0=Sun..6=Sat
                val firstDom = DateUtils.parseIso(day.date).dayOfMonth
                val pad = (firstDow - (firstDom - 1) + 28) % 7
                val leading = MutableList<ScheduleDay?>(pad + firstDom - 1) { null }
                bucket = Bucket(
                    key = key,
                    label = DateUtils.monthLabel(key),
                    pad = pad,
                    cells = leading
                )
                buckets.add(bucket)
            }
            val dom = DateUtils.parseIso(day.date).dayOfMonth
            while (bucket.cells.size < bucket.pad + dom - 1) {
                bucket.cells.add(null)
            }
            bucket.cells.add(day)
            if (day.type == DayType.STUDY) bucket.studyCount++
        }

        return buckets.map { b ->
            // Pad trailing nulls so every grid row has complete 7-column alignment.
            while (b.cells.size % 7 != 0) b.cells.add(null)
            MonthGrid(
                key = b.key,
                label = b.label,
                cells = b.cells.toList(),
                studyDayCount = b.studyCount
            )
        }
    }
}
