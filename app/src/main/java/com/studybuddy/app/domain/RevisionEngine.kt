package com.studybuddy.app.domain

import kotlin.math.max

/**
 * Decoupled spaced-repetition revision queue.
 * Reads Progress to determine eligibility; never modifies or consumes schedule hours.
 */
object RevisionEngine {
    val DEFAULT_INTERVALS = listOf(3, 14, 30)

    data class SyncResult(
        val revision: Map<String, RevisionItem>,
        val added: Int,
        val removed: Int
    )

    fun isEligible(p: LectureProgress?): Boolean =
        p != null && p.lectureWatched && p.notesDone && p.questionsDone

    /**
     * Two-way sync:
     *  - Enters queue when watched + notes + questions are all true.
     *  - Prunes immediately if any box is unticked or lecture is removed.
     */
    fun syncQueue(
        progress: Map<String, LectureProgress>,
        revision: Map<String, RevisionItem>,
        intervals: List<Int>,
        today: String = DateUtils.todayIso()
    ): SyncResult {
        val list = intervals.ifEmpty { DEFAULT_INTERVALS }
        val firstInterval = max(1, list.first())
        var next: MutableMap<String, RevisionItem>? = null
        var added = 0
        var removed = 0

        for ((lectureId, p) in progress) {
            if (!isEligible(p)) continue
            if (revision.containsKey(lectureId)) continue
            if (next == null) next = LinkedHashMap(revision)
            next[lectureId] = RevisionItem(
                lectureId = lectureId,
                intervalStage = 0,
                nextDueDate = DateUtils.addDays(today, firstInterval.toLong()),
                history = emptyList()
            )
            added++
        }

        for (lectureId in revision.keys) {
            if (isEligible(progress[lectureId])) continue
            if (next == null) next = LinkedHashMap(revision)
            next.remove(lectureId)
            removed++
        }

        return SyncResult(
            revision = next ?: revision,
            added = added,
            removed = removed
        )
    }

    /** Advances stage; loops indefinitely on the last interval so nothing disappears. */
    fun markReviewed(
        item: RevisionItem,
        intervals: List<Int>,
        today: String = DateUtils.todayIso()
    ): RevisionItem {
        val list = intervals.ifEmpty { DEFAULT_INTERVALS }
        val lastStage = list.lastIndex
        val nextStage = minOf(item.intervalStage + 1, lastStage)
        val days = max(1, list[nextStage])
        return item.copy(
            intervalStage = nextStage,
            nextDueDate = DateUtils.addDays(today, days.toLong()),
            history = item.history + RevisionHistoryEntry(date = today, result = RevisionResult.DONE)
        )
    }

    /** Pushes a due item to tomorrow (or leaves later dates intact). */
    fun skip(item: RevisionItem, today: String = DateUtils.todayIso()): RevisionItem {
        val tomorrow = DateUtils.addDays(today, 1)
        val nextDate = if (tomorrow > item.nextDueDate) tomorrow else item.nextDueDate
        return item.copy(
            nextDueDate = nextDate,
            history = item.history + RevisionHistoryEntry(date = today, result = RevisionResult.SKIPPED)
        )
    }

    fun dueRevisions(revision: Map<String, RevisionItem>, today: String = DateUtils.todayIso()): List<RevisionItem> =
        revision.values
            .filter { it.nextDueDate <= today }
            .sortedBy { it.nextDueDate }

    fun upcomingRevisions(
        revision: Map<String, RevisionItem>,
        today: String = DateUtils.todayIso(),
        limit: Int = 50
    ): List<RevisionItem> =
        revision.values
            .filter { it.nextDueDate > today }
            .sortedBy { it.nextDueDate }
            .take(limit)

    fun stageLabel(stage: Int, intervals: List<Int>): String {
        val n = stage + 1
        val suffix = when (n) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        val repeating = intervals.isNotEmpty() && stage >= intervals.lastIndex
        return "$n$suffix revision${if (repeating) " (repeat)" else ""}"
    }

    /** Lectures of a topic actively tracked for MCQ Questions (scheduled or already watched). */
    fun topicActiveLectureIds(
        topic: Topic,
        scheduleByLecture: Map<String, String>,
        progress: Map<String, LectureProgress>
    ): List<String> =
        topic.lectures
            .map { it.id }
            .filter { id -> scheduleByLecture.containsKey(id) || progress[id]?.lectureWatched == true }
}
