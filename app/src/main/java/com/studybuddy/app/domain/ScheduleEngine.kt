package com.studybuddy.app.domain

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure, deterministic scheduling engine.
 *
 * Key design upgrade over v1:
 *  - The calendar is ALWAYS fixed for lectures watched on/after `startDate`.
 *    Watching a lecture today never causes tomorrow's lectures to slide into today.
 *  - Pre-done lectures (`preDone == true`) are excluded from packing.
 *  - Lectures watched strictly BEFORE `startDate` (e.g. before a user triggers
 *    "Catch me up" or "Shift schedule") are excluded from the new schedule window,
 *    fixing v1's permanent `backlogAnchor` compacting-queue bug cleanly.
 */
object ScheduleEngine {

    private data class AssignedDay(
        var type: DayType,
        val subjectId: String,
        val subjectName: String,
        val lectureIds: MutableList<String>,
        var plannedSec: Int
    )

    fun orderedTopics(subject: Subject, topicOrder: Map<String, List<String>>): List<Topic> {
        val order = topicOrder[subject.id] ?: return subject.topics
        val byId = subject.topics.associateBy { it.id }
        val placed = mutableListOf<Topic>()
        val used = mutableSetOf<String>()
        for (id in order) {
            if (used.add(id)) {
                byId[id]?.let { placed.add(it) }
            }
        }
        for (topic in subject.topics) {
            if (used.add(topic.id)) placed.add(topic)
        }
        return placed
    }

    fun generateSchedule(
        curriculum: List<Subject>,
        planConfig: PlanConfig,
        progress: Map<String, LectureProgress>
    ): List<ScheduleDay> {
        val speed = if (planConfig.playbackSpeed > 0.0) planConfig.playbackSpeed else 1.0
        val capacitySec = (planConfig.dailyHours * 3600.0).roundToInt()

        if (capacitySec <= 0 || planConfig.studyDays.isEmpty() || curriculum.isEmpty() || !DateUtils.isIsoDate(planConfig.startDate)) {
            return emptyList()
        }

        val start = planConfig.startDate
        val leaveSet = planConfig.leaveDates.toSet()
        val studyDaySet = planConfig.studyDays.toSet()

        fun isNonStudyWeekday(date: String): Boolean = DateUtils.weekdayOf(date) !in studyDaySet

        // First genuine non-leave off day after backlogAnchor opens as one overflow study day.
        var overflowDate = ""
        val anchor = planConfig.backlogAnchor
        if (anchor != null && DateUtils.isIsoDate(anchor) && anchor >= start) {
            var cursor = anchor
            for (i in 0 until 4000) {
                cursor = DateUtils.addDays(cursor, 1)
                if (isNonStudyWeekday(cursor) && cursor !in leaveSet) {
                    overflowDate = cursor
                    break
                }
            }
        }

        fun isStudyDate(date: String): Boolean =
            (DateUtils.weekdayOf(date) in studyDaySet || date == overflowDate) && date !in leaveSet

        fun nextStudyDate(date: String): String {
            var cursor = date
            var guard = 0
            while (guard++ < 4000 && !isStudyDate(cursor)) {
                cursor = DateUtils.addDays(cursor, 1)
            }
            return cursor
        }

        val subjectById = curriculum.associateBy { it.id }
        val lectureLookup = HashMap<String, Pair<Subject, Lecture>>()
        for (subject in curriculum) {
            for (topic in subject.topics) {
                for (lecture in topic.lectures) {
                    lectureLookup[lecture.id] = subject to lecture
                }
            }
        }

        fun isRemaining(id: String): Boolean = progress[id]?.lectureWatched != true

        // Backlog parked lectures: only unwatched, existing lectures on/after startDate.
        val offDayByDate = LinkedHashMap<String, MutableList<String>>()
        for ((id, date) in planConfig.offDayLectures) {
            if (!lectureLookup.containsKey(id) || !isRemaining(id) || !DateUtils.isIsoDate(date) || date < start) {
                continue
            }
            offDayByDate.getOrPut(date) { mutableListOf() }.add(id)
        }
        val offDayLectureSet = offDayByDate.values.flatten().toSet()

        val assigned = HashMap<String, AssignedDay>()
        var cursor = start
        var lastDate = ""

        fun mark(date: String, day: AssignedDay) {
            assigned[date] = day
            if (lastDate.isEmpty() || date > lastDate) lastDate = date
        }

        for (subjectId in planConfig.subjectOrder) {
            val subject = subjectById[subjectId] ?: continue

            val packPool = mutableListOf<Pair<Lecture, Int>>()
            for (topic in orderedTopics(subject, planConfig.topicOrder)) {
                for (lecture in topic.lectures) {
                    val p = progress[lecture.id]
                    // Exclude lectures marked "already done before using the app".
                    if (p?.preDone == true) continue
                    // Exclude lectures already watched strictly BEFORE the current plan startDate
                    // (e.g. completed prior to a "Catch me up" / "Shift schedule"), while keeping
                    // lectures watched ON/AFTER startDate pinned to their fixed days.
                    if (p?.lectureWatched == true && p.completedDate != null && p.completedDate < start) continue
                    if (lecture.id in offDayLectureSet) continue
                    val eff = ceil(lecture.durationSec / speed).toInt()
                    packPool.add(lecture to eff)
                }
            }
            if (packPool.isEmpty()) continue

            var i = 0
            while (i < packPool.size) {
                cursor = nextStudyDate(cursor)
                val ids = mutableListOf<String>()
                var used = 0
                while (i < packPool.size) {
                    val (lec, eff) = packPool[i]
                    if (ids.isNotEmpty() && used + eff > capacitySec) break
                    ids.add(lec.id)
                    used += eff
                    i++
                    if (used >= capacitySec) break
                }
                mark(
                    cursor,
                    AssignedDay(
                        type = DayType.STUDY,
                        subjectId = subjectId,
                        subjectName = subject.name,
                        lectureIds = ids,
                        plannedSec = used
                    )
                )
                cursor = DateUtils.addDays(cursor, 1)
            }

            // Per-subject rest/buffer days after the subject finishes.
            val bufferDays = max(0, planConfig.bufferDaysBySubject[subjectId] ?: 0)
            for (b in 0 until bufferDays) {
                if (!planConfig.bufferCountsOffDays) {
                    cursor = nextStudyDate(cursor)
                }
                mark(
                    cursor,
                    AssignedDay(
                        type = DayType.BUFFER,
                        subjectId = subjectId,
                        subjectName = subject.name,
                        lectureIds = mutableListOf(),
                        plannedSec = 0
                    )
                )
                cursor = DateUtils.addDays(cursor, 1)
            }
        }

        // Place backlog parked lectures onto their chosen off days (promoting buffer -> study).
        for ((date, ids) in offDayByDate) {
            val first = lectureLookup[ids.first()] ?: continue
            val plannedSec = ids.sumOf { id ->
                val dur = lectureLookup[id]?.second?.durationSec ?: 0
                ceil(dur / speed).toInt()
            }
            val existing = assigned[date]
            if (existing != null) {
                if (existing.type != DayType.STUDY) existing.type = DayType.STUDY
                existing.lectureIds.addAll(ids)
                existing.plannedSec += plannedSec
            } else {
                mark(
                    date,
                    AssignedDay(
                        type = DayType.STUDY,
                        subjectId = first.first.id,
                        subjectName = first.first.name,
                        lectureIds = ids.toMutableList(),
                        plannedSec = plannedSec
                    )
                )
            }
        }

        // Layer soft, week-scoped per-day hour overrides ("Today: Xh" slider).
        if (planConfig.dayHours.isNotEmpty()) {
            val lectureEff = HashMap<String, Int>(lectureLookup.size)
            for ((id, pair) in lectureLookup) {
                lectureEff[id] = ceil(pair.second.durationSec / speed).toInt()
            }
            applyDayHourOverrides(
                assigned = assigned,
                planConfig = planConfig,
                lectureEff = lectureEff,
                subjectOf = { id -> lectureLookup[id]?.first?.let { it.id to it.name } },
                onMark = ::mark,
                progress = progress
            )
        }

        if (assigned.isEmpty() || lastDate.isEmpty()) return emptyList()

        val totalDays = DateUtils.diffDays(start, lastDate) + 1
        val out = ArrayList<ScheduleDay>(max(0, totalDays))
        var date = start
        for (d in 0 until totalDays) {
            val hit = assigned[date]
            val isLeave = date in leaveSet
            val isNonStudy = DateUtils.weekdayOf(date) !in studyDaySet
            if (hit != null) {
                out.add(
                    ScheduleDay(
                        date = date,
                        type = hit.type,
                        subjectId = hit.subjectId,
                        subjectName = hit.subjectName,
                        lectureIds = hit.lectureIds.toList(),
                        plannedSec = hit.plannedSec,
                        isLeaveDay = isLeave,
                        isNonStudyWeekday = isNonStudy
                    )
                )
            } else {
                out.add(
                    ScheduleDay(
                        date = date,
                        type = DayType.OFF,
                        isLeaveDay = isLeave,
                        isNonStudyWeekday = isNonStudy
                    )
                )
            }
            date = DateUtils.addDays(date, 1)
        }
        return out
    }

    private fun applyDayHourOverrides(
        assigned: MutableMap<String, AssignedDay>,
        planConfig: PlanConfig,
        lectureEff: Map<String, Int>,
        subjectOf: (String) -> Pair<String, String>?,
        onMark: (String, AssignedDay) -> Unit,
        progress: Map<String, LectureProgress>
    ) {
        fun effOf(id: String): Int = lectureEff[id] ?: 0
        fun loadOf(ids: List<String>): Int = ids.sumOf(::effOf)

        val base = assigned.mapValues { (_, day) ->
            day.copy(lectureIds = day.lectureIds.toMutableList())
        }

        val weeks = mutableSetOf<String>()
        for (date in planConfig.dayHours.keys) {
            val day = base[date]
            if (day != null && day.type == DayType.STUDY) {
                weeks.add(DateUtils.startOfWeekMonday(date))
            }
        }

        val parked = planConfig.offDayLectures.keys
        val done = progress.filterValues { it.lectureWatched }.keys

        for (weekStart in weeks.sorted()) {
            val weekDays = mutableListOf<String>()
            for (i in 0 until 7) {
                val d = DateUtils.addDays(weekStart, i.toLong())
                val hit = base[d]
                if (hit != null && hit.type == DayType.STUDY && hit.lectureIds.any { it !in parked && it !in done }) {
                    weekDays.add(d)
                }
            }
            if (weekDays.isEmpty()) continue

            data class SubjectRun(val subjectId: String, val days: MutableList<String>)
            val runs = mutableListOf<SubjectRun>()
            for (d in weekDays) {
                val sid = base[d]!!.subjectId
                if (runs.isNotEmpty() && runs.last().subjectId == sid) {
                    runs.last().days.add(d)
                } else {
                    runs.add(SubjectRun(sid, mutableListOf(d)))
                }
            }

            val blocks = runs.map { run ->
                run.days.flatMap { d -> base[d]!!.lectureIds }.filter { it !in parked && it !in done }
            }

            val absorber = nextOffDayOnOrAfter(weekDays.last(), planConfig)
            fun flush(ids: List<String>) {
                if (absorber == null || ids.isEmpty()) return
                val existing = assigned[absorber]
                if (existing != null) {
                    if (existing.type != DayType.STUDY) existing.type = DayType.STUDY
                    existing.lectureIds.addAll(ids)
                    existing.plannedSec += loadOf(ids)
                } else {
                    val first = ids.firstNotNullOfOrNull(subjectOf) ?: return
                    onMark(
                        absorber,
                        AssignedDay(
                            type = DayType.STUDY,
                            subjectId = first.first,
                            subjectName = first.second,
                            lectureIds = ids.toMutableList(),
                            plannedSec = loadOf(ids)
                        )
                    )
                }
            }

            runs.forEachIndexed { j, run ->
                val block = blocks[j]
                var cursor = 0
                for (d in run.days) {
                    val hours = planConfig.dayHours[d] ?: planConfig.dailyHours
                    val capSec = (hours * 3600.0).roundToInt()
                    val ids = mutableListOf<String>()
                    var used = 0
                    while (cursor < block.size) {
                        val id = block[cursor]
                        val cost = effOf(id)
                        if (ids.isNotEmpty() && used + cost > capSec) break
                        ids.add(id)
                        used += cost
                        cursor++
                        if (used >= capSec) break
                    }

                    val kept = base[d]!!.lectureIds.filter { it in done }
                    val finalIds = (kept + ids).toMutableList()
                    if (finalIds.isEmpty()) {
                        assigned.remove(d)
                    } else {
                        val existing = assigned[d]
                        if (existing != null) {
                            existing.lectureIds.clear()
                            existing.lectureIds.addAll(finalIds)
                            existing.plannedSec = loadOf(finalIds)
                        } else {
                            val first = subjectOf(finalIds.first())
                            if (first != null) {
                                onMark(
                                    d,
                                    AssignedDay(
                                        type = DayType.STUDY,
                                        subjectId = first.first,
                                        subjectName = first.second,
                                        lectureIds = finalIds,
                                        plannedSec = loadOf(finalIds)
                                    )
                                )
                            }
                        }
                    }
                }
                if (cursor < block.size) {
                    flush(block.subList(cursor, block.size))
                }
            }
        }
    }

    fun indexByDate(schedule: List<ScheduleDay>): Map<String, ScheduleDay> =
        schedule.associateBy { it.date }

    fun indexByLecture(schedule: List<ScheduleDay>): Map<String, String> {
        val map = HashMap<String, String>()
        for (day in schedule) {
            for (id in day.lectureIds) map[id] = day.date
        }
        return map
    }

    fun catchUpPlan(planConfig: PlanConfig, today: String): PlanConfig {
        if (DateUtils.diffDays(planConfig.startDate, today) <= 0) return planConfig
        return planConfig.copy(
            startDate = today,
            leaveDates = planConfig.leaveDates.filter { it >= today },
            dayHours = planConfig.dayHours.filterKeys { it >= today },
            backlogAnchor = today
        )
    }

    fun nextStudyDateOnOrAfter(date: String, planConfig: PlanConfig): String {
        val studyDaySet = planConfig.studyDays.toSet()
        val leaveSet = planConfig.leaveDates.toSet()
        var cursor = date
        var guard = 0
        while (guard++ < 4000 && !(DateUtils.weekdayOf(cursor) in studyDaySet && cursor !in leaveSet)) {
            cursor = DateUtils.addDays(cursor, 1)
        }
        return cursor
    }

    fun nextOffDayOnOrAfter(date: String, planConfig: PlanConfig, maxDays: Int = 60): String? {
        val studyDaySet = planConfig.studyDays.toSet()
        val leaveSet = planConfig.leaveDates.toSet()
        var cursor = date
        for (i in 0..maxDays) {
            if (DateUtils.weekdayOf(cursor) !in studyDaySet || cursor in leaveSet) return cursor
            cursor = DateUtils.addDays(cursor, 1)
        }
        return null
    }

    fun lastStudyDate(schedule: List<ScheduleDay>): String? =
        schedule.lastOrNull { it.type == DayType.STUDY }?.date
}
