package com.studybuddy.app

import com.studybuddy.app.domain.CurriculumParser
import com.studybuddy.app.domain.DayType
import com.studybuddy.app.domain.Lecture
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.ScheduleEngine
import com.studybuddy.app.domain.Subject
import com.studybuddy.app.domain.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleEngineTest {

    private val start = "2026-09-14" // Monday

    private fun makeSubject(name: String, durationsMin: List<Int>): Subject {
        val sId = name.lowercase().replace(" ", "-")
        val lectures = durationsMin.mapIndexed { i, mins ->
            Lecture(id = "${sId}__t1__l${i + 1}", name = "L${i + 1}", durationSec = mins * 60)
        }
        return Subject(
            id = sId,
            name = name,
            topics = listOf(Topic(id = "${sId}__t1", name = "T1", lectures = lectures))
        )
    }

    @Test
    fun neverSplitsLecturesAcrossDaysAndHonorsPlaybackSpeed() {
        val subj = makeSubject("A", listOf(120, 120)) // two 2h lectures
        val cfg = PlanConfig(
            subjectOrder = listOf(subj.id),
            dailyHours = 3.0,
            playbackSpeed = 1.0,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            startDate = start
        )
        val sched = ScheduleEngine.generateSchedule(listOf(subj), cfg, emptyMap())
        assertEquals(2, sched.size)
        assertEquals(1, sched[0].lectureIds.size)
        assertEquals(1, sched[1].lectureIds.size)

        // At 1.5x speed each 2h lecture takes 80m, so both (160m <= 180m) fit on day 1!
        val fastSched = ScheduleEngine.generateSchedule(listOf(subj), cfg.copy(playbackSpeed = 1.5), emptyMap())
        assertEquals(1, fastSched.size)
        assertEquals(2, fastSched[0].lectureIds.size)
    }

    @Test
    fun fixedCalendarKeepsWatchedLecturesPinnedWhilePreDoneExcludesThem() {
        val a = makeSubject("A", listOf(60, 60))
        val b = makeSubject("B", listOf(60))
        val cfg = PlanConfig(
            subjectOrder = listOf(a.id, b.id),
            dailyHours = 3.0,
            playbackSpeed = 1.0,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            bufferDaysBySubject = mapOf(a.id to 2),
            startDate = start
        )

        // In-app watched: keeps fixed calendar intact
        val inApp = a.topics[0].lectures.associate { l ->
            l.id to LectureProgress(l.id, lectureWatched = true, notesDone = true, completedDate = start)
        }
        val fixed = ScheduleEngine.generateSchedule(listOf(a, b), cfg, inApp)
        assertEquals(2, fixed.count { it.type == DayType.STUDY })
        assertEquals(2, fixed.count { it.type == DayType.BUFFER })

        // Pre-done: excluded completely (no study days, no buffer days)
        val preDone = a.topics[0].lectures.associate { l ->
            l.id to LectureProgress(l.id, lectureWatched = true, preDone = true, completedDate = null)
        }
        val shrunk = ScheduleEngine.generateSchedule(listOf(a, b), cfg, preDone)
        assertEquals(1, shrunk.count { it.type == DayType.STUDY })
        assertEquals(0, shrunk.count { it.type == DayType.BUFFER })
        assertEquals(b.id, shrunk[0].subjectId)
    }

    @Test
    fun catchUpExcludesPreviouslyWatchedLecturesWithoutTrappingInCompactingMode() {
        val subj = makeSubject("A", listOf(60, 60, 60, 60, 60, 60))
        val l = subj.topics[0].lectures
        val original = PlanConfig(
            subjectOrder = listOf(subj.id),
            dailyHours = 3.0,
            playbackSpeed = 1.0,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            startDate = "2026-09-14"
        )
        // L1 watched on Sep 14 (before catch-up on Sep 17)
        val progressBefore = mapOf(
            l[0].id to LectureProgress(l[0].id, lectureWatched = true, notesDone = true, completedDate = "2026-09-14")
        )
        val caughtUp = ScheduleEngine.catchUpPlan(original, "2026-09-17")
        val sched1 = ScheduleEngine.generateSchedule(listOf(subj), caughtUp, progressBefore)
        // L1 (watched before Sep 17) is excluded; L2, L3, L4 pack on Sep 17, L5, L6 on Sep 18
        assertEquals("2026-09-17", sched1[0].date)
        assertEquals(listOf(l[1].id, l[2].id, l[3].id), sched1[0].lectureIds)

        // Now watch L2 ON Sep 17 -> calendar MUST stay fixed (L5 must NOT slide onto Sep 17!)
        val progressAfter = progressBefore + (
            l[1].id to LectureProgress(l[1].id, lectureWatched = true, notesDone = true, completedDate = "2026-09-17")
        )
        val sched2 = ScheduleEngine.generateSchedule(listOf(subj), caughtUp, progressAfter)
        assertEquals(listOf(l[1].id, l[2].id, l[3].id), sched2[0].lectureIds)
        assertEquals(listOf(l[4].id, l[5].id), sched2[1].lectureIds)
    }

    @Test
    fun parkingOntoBufferDayPromotesItToStudyDay() {
        val a = makeSubject("A", listOf(60, 60, 60))
        val b = makeSubject("B", listOf(60))
        val bLec = b.topics[0].lectures[0].id
        val cfg = PlanConfig(
            subjectOrder = listOf(a.id, b.id),
            dailyHours = 3.0,
            playbackSpeed = 1.0,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            bufferDaysBySubject = mapOf(a.id to 6), // Tue 15 .. Sun 20 are buffer
            startDate = start,
            offDayLectures = mapOf(bLec to "2026-09-20")
        )
        val sched = ScheduleEngine.generateSchedule(listOf(a, b), cfg, emptyMap())
        val sunday = sched.first { it.date == "2026-09-20" }
        assertEquals(DayType.STUDY, sunday.type)
        assertEquals(listOf(bLec), sunday.lectureIds)
    }

    @Test
    fun softDayHoursOverrideReflowsOnlyCurrentWeek() {
        val subj = makeSubject("A", List(32) { 45 }) // 4 lectures per 3h day -> 24 in Mon-Sat week 1
        val cfg = PlanConfig(
            subjectOrder = listOf(subj.id),
            dailyHours = 3.0,
            playbackSpeed = 1.0,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            startDate = start
        )
        val base = ScheduleEngine.generateSchedule(listOf(subj), cfg, emptyMap()).associateBy { it.date }
        val reduced = ScheduleEngine.generateSchedule(
            listOf(subj),
            cfg.copy(dayHours = mapOf("2026-09-16" to 2.0)),
            emptyMap()
        ).associateBy { it.date }

        assertEquals(2, reduced["2026-09-16"]!!.lectureIds.size)
        assertEquals(DayType.STUDY, reduced["2026-09-20"]!!.type)
        assertEquals(2, reduced["2026-09-20"]!!.lectureIds.size)
        // Next Monday completely untouched
        assertEquals(base["2026-09-21"]!!.lectureIds, reduced["2026-09-21"]!!.lectureIds)
    }

    @Test
    fun topicOrderReordersChaptersCleanly() {
        val subj = Subject(
            id = "s",
            name = "S",
            topics = listOf(
                Topic("t1", "Alpha", listOf(Lecture("l1", "L1", 3600))),
                Topic("t2", "Beta", listOf(Lecture("l2", "L2", 3600))),
                Topic("t3", "Gamma", listOf(Lecture("l3", "L3", 3600)))
            )
        )
        val cfg = PlanConfig(
            subjectOrder = listOf("s"),
            topicOrder = mapOf("s" to listOf("t3", "t1", "t2")),
            dailyHours = 1.0,
            playbackSpeed = 1.0,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            startDate = start
        )
        val sched = ScheduleEngine.generateSchedule(listOf(subj), cfg, emptyMap())
        assertEquals(listOf("l3", "l1", "l2"), sched.map { it.lectureIds.first() })
    }

    @Test
    fun performanceUnder50msFor1000Lectures() {
        val subj = makeSubject("Mega", List(1000) { 40 })
        val cfg = PlanConfig(
            subjectOrder = listOf(subj.id),
            dailyHours = 3.0,
            playbackSpeed = 1.5,
            bufferDaysBySubject = mapOf(subj.id to 5),
            startDate = start
        )
        ScheduleEngine.generateSchedule(listOf(subj), cfg, emptyMap()) // warmup
        val t0 = System.nanoTime()
        repeat(20) { ScheduleEngine.generateSchedule(listOf(subj), cfg, emptyMap()) }
        val avgMs = (System.nanoTime() - t0) / 20_000_000.0
        assertTrue("Expected < 50ms per schedule generation, got ${avgMs}ms", avgMs < 50.0)
        assertFalse(CurriculumParser.buildLectureIndex(listOf(subj)).isEmpty())
    }
}
