package com.studybuddy.app.domain

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure derived analytics for Today, Plan Preview, Backlog, Timeline, and Syllabus.
 */
object StatsCalculator {

    fun missedLectures(
        schedule: List<ScheduleDay>,
        lectureIndex: Map<String, LectureRef>,
        subjectOrder: List<String>,
        progress: Map<String, LectureProgress>,
        today: String
    ): List<MissedLecture> {
        val out = mutableListOf<MissedLecture>()
        val scheduled = HashSet<String>()
        for (day in schedule) {
            if (day.type != DayType.STUDY) continue
            for (id in day.lectureIds) {
                scheduled.add(id)
                if (day.date < today && progress[id]?.lectureWatched != true) {
                    out.add(MissedLecture(lectureId = id, originalDate = day.date))
                }
            }
        }
        val included = subjectOrder.toSet()
        for ((id, ref) in lectureIndex) {
            if (progress[id]?.lectureWatched == true) continue
            if (ref.subject.id !in included) continue
            if (id in scheduled) continue
            out.add(MissedLecture(lectureId = id, originalDate = ""))
        }
        return out.sortedBy { it.originalDate }
    }

    /**
     * Fixes v1 bug: `remainingSec` now sums actual UNWATCHED effective seconds
     * when `progress` and `lectureIndex` are supplied.
     */
    fun computePlanStats(
        schedule: List<ScheduleDay>,
        progress: Map<String, LectureProgress>? = null,
        lectureIndex: Map<String, LectureRef>? = null,
        playbackSpeed: Double = 1.0
    ): PlanStats {
        val speed = if (playbackSpeed > 0.0) playbackSpeed else 1.0
        var studyDays = 0
        var bufferDays = 0
        var finishDate: String? = null
        var remainingLectures = 0
        var remainingSec = 0

        for (day in schedule) {
            when (day.type) {
                DayType.STUDY -> {
                    studyDays++
                    finishDate = day.date
                    if (progress == null) {
                        remainingLectures += day.lectureIds.size
                        remainingSec += day.plannedSec
                    } else {
                        for (id in day.lectureIds) {
                            if (progress[id]?.lectureWatched != true) {
                                remainingLectures++
                                val dur = lectureIndex?.get(id)?.lecture?.durationSec
                                if (dur != null) {
                                    remainingSec += ceil(dur / speed).toInt()
                                }
                            }
                        }
                        if (lectureIndex == null) {
                            remainingSec += day.plannedSec
                        }
                    }
                }
                DayType.BUFFER -> bufferDays++
                DayType.OFF -> Unit
            }
        }

        val planEndDate = schedule.lastOrNull()?.date
        val weeks = if (schedule.isEmpty()) 0.0 else ((schedule.size / 7.0) * 10.0).roundToInt() / 10.0
        return PlanStats(
            finishDate = finishDate,
            planEndDate = planEndDate,
            totalDays = schedule.size,
            studyDays = studyDays,
            bufferDays = bufferDays,
            weeks = weeks,
            remainingLectures = remainingLectures,
            remainingSec = remainingSec
        )
    }

    fun subjectProgress(
        subject: Subject,
        progress: Map<String, LectureProgress>,
        playbackSpeed: Double
    ): SubjectProgressStats {
        val speed = if (playbackSpeed > 0.0) playbackSpeed else 1.0
        var total = 0
        var watched = 0
        var preDone = 0
        var inApp = 0
        var notes = 0
        var questions = 0
        var fullyDone = 0
        var rawSec = 0
        var watchedSec = 0

        for (topic in subject.topics) {
            for (lecture in topic.lectures) {
                total++
                rawSec += lecture.durationSec
                val p = progress[lecture.id]
                if (p?.lectureWatched == true) {
                    watched++
                    watchedSec += lecture.durationSec
                    if (p.preDone) preDone++ else inApp++
                }
                if (p?.notesDone == true) notes++
                if (p?.questionsDone == true) questions++
                if (p?.lectureWatched == true && p.notesDone && p.questionsDone) fullyDone++
            }
        }

        val remaining = rawSec - watchedSec
        return SubjectProgressStats(
            subjectId = subject.id,
            totalLectures = total,
            watched = watched,
            preDoneCount = preDone,
            inAppWatchedCount = inApp,
            notesDone = notes,
            questionsDone = questions,
            fullyDone = fullyDone,
            rawSec = rawSec,
            watchedSec = watchedSec,
            remainingSec = remaining,
            effectiveRemainingSec = (remaining / speed).roundToInt()
        )
    }

    fun computeTodayStats(
        planConfig: PlanConfig,
        progress: Map<String, LectureProgress>,
        schedule: List<ScheduleDay>,
        today: String,
        lectureIndex: Map<String, LectureRef>
    ): TodayStats {
        val speed = if (planConfig.playbackSpeed > 0.0) planConfig.playbackSpeed else 1.0
        val capacitySec = max(1, (planConfig.dailyHours * 3600.0).roundToInt())

        var backlogLectures = 0
        var backlogSec = 0.0
        var elapsedStudyDays = 0
        var totalStudyDays = 0
        var totalEffSec = 0.0
        var actualSec = 0.0

        for (day in schedule) {
            if (day.type != DayType.STUDY) continue
            totalStudyDays++
            val isPast = day.date < today
            if (isPast) elapsedStudyDays++

            for (id in day.lectureIds) {
                val ref = lectureIndex[id] ?: continue
                val eff = ref.lecture.durationSec / speed
                totalEffSec += eff
                val isWatched = progress[id]?.lectureWatched == true
                if (isWatched) {
                    actualSec += eff
                } else if (isPast) {
                    backlogLectures++
                    backlogSec += eff
                }
            }
        }

        val fraction = if (totalStudyDays > 0) elapsedStudyDays.toDouble() / totalStudyDays else 0.0
        val expectedSec = totalEffSec * fraction

        return TodayStats(
            backlogLectures = backlogLectures,
            backlogSec = backlogSec.roundToInt(),
            deltaDays = (actualSec - expectedSec) / capacitySec,
            actualSec = actualSec,
            expectedSec = expectedSec
        )
    }

    fun dayCompletion(
        day: ScheduleDay?,
        progress: Map<String, LectureProgress>,
        lectureIndex: Map<String, LectureRef>
    ): DayCompletion {
        if (day == null) return DayCompletion(0, 0, 0, 0, 0, 0, false)
        var watched = 0
        var notes = 0
        var questions = 0
        var plannedSec = 0
        var doneSec = 0
        for (id in day.lectureIds) {
            val ref = lectureIndex[id] ?: continue
            plannedSec += ref.lecture.durationSec
            val p = progress[id]
            if (p?.lectureWatched == true) {
                watched++
                doneSec += ref.lecture.durationSec
            }
            if (p?.notesDone == true) notes++
            if (p?.questionsDone == true) questions++
        }
        return DayCompletion(
            total = day.lectureIds.size,
            watched = watched,
            notes = notes,
            questions = questions,
            plannedSec = plannedSec,
            doneSec = doneSec,
            allDone = day.lectureIds.isNotEmpty() && watched == day.lectureIds.size
        )
    }

    fun completedOnDate(progress: Map<String, LectureProgress>, date: String): List<String> =
        progress.values
            .filter { it.lectureWatched && it.completedDate == date }
            .map { it.lectureId }

    fun dayStatus(
        day: ScheduleDay,
        progress: Map<String, LectureProgress>,
        today: String
    ): DayVisualStatus {
        if (day.isLeaveDay) return DayVisualStatus.LEAVE
        if (day.type == DayType.BUFFER) return DayVisualStatus.BUFFER
        if (day.type == DayType.OFF) return DayVisualStatus.OFF
        val done = day.lectureIds.count { progress[it]?.lectureWatched == true }
        if (day.lectureIds.isNotEmpty() && done == day.lectureIds.size) return DayVisualStatus.DONE
        if (day.date < today) return DayVisualStatus.MISSED
        if (day.date == today) return DayVisualStatus.TODAY
        return if (done > 0) DayVisualStatus.PARTIAL else DayVisualStatus.UPCOMING
    }
}
