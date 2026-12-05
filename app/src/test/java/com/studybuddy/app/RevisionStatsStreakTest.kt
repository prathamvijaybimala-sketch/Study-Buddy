package com.studybuddy.app

import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DayFlavor
import com.studybuddy.app.domain.DayType
import com.studybuddy.app.domain.Lecture
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.MonthGridBuilder
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.PlanLock
import com.studybuddy.app.domain.RevisionEngine
import com.studybuddy.app.domain.ScheduleDay
import com.studybuddy.app.domain.ScheduleEngine
import com.studybuddy.app.domain.StatsCalculator
import com.studybuddy.app.domain.StreakCalculator
import com.studybuddy.app.domain.Subject
import com.studybuddy.app.domain.Topic
import com.studybuddy.app.domain.CurriculumParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RevisionStatsStreakTest {

    @Test
    fun revisionRequiresAllThreeFlagsAndPrunesOnUntick() {
        val partial = mapOf("a" to LectureProgress("a", lectureWatched = true, notesDone = true))
        assertEquals(0, RevisionEngine.syncQueue(partial, emptyMap(), listOf(3, 14, 30), "2026-09-15").added)

        val full = mapOf("a" to LectureProgress("a", lectureWatched = true, notesDone = true, questionsDone = true))
        val synced = RevisionEngine.syncQueue(full, emptyMap(), listOf(3, 14, 30), "2026-09-15")
        assertEquals(1, synced.added)
        assertEquals("2026-09-18", synced.revision["a"]!!.nextDueDate)

        // Advance through stages and loop on 30
        var item = synced.revision["a"]!!
        item = RevisionEngine.markReviewed(item, listOf(3, 14, 30), "2026-09-18")
        assertEquals(1, item.intervalStage)
        assertEquals("2026-10-02", item.nextDueDate)
        item = RevisionEngine.markReviewed(item, listOf(3, 14, 30), "2026-10-02")
        assertEquals(2, item.intervalStage)
        item = RevisionEngine.markReviewed(item, listOf(3, 14, 30), "2026-11-01")
        assertEquals(2, item.intervalStage) // loops on final stage

        // Unticking prunes it
        val pruned = RevisionEngine.syncQueue(partial, synced.revision, listOf(3, 14, 30), "2026-09-19")
        assertEquals(1, pruned.removed)
        assertTrue(pruned.revision.isEmpty())
    }

    @Test
    fun streakPreservesActiveCountBeforeFirstWatchOfToday() {
        val schedule = listOf(
            ScheduleDay("2026-09-14", DayType.STUDY, "s", "S", listOf("l1"), 3600),
            ScheduleDay("2026-09-15", DayType.STUDY, "s", "S", listOf("l2"), 3600),
            ScheduleDay("2026-09-16", DayType.BUFFER, "s", "S", emptyList(), 0),
            ScheduleDay("2026-09-17", DayType.STUDY, "s", "S", listOf("l3"), 3600)
        )
        val progress = mapOf(
            "l1" to LectureProgress("l1", lectureWatched = true, completedDate = "2026-09-14"),
            "l2" to LectureProgress("l2", lectureWatched = true, completedDate = "2026-09-15")
        )

        // Morning of Sep 17 (0 watches so far today): streak stays 2 with watchedToday=false!
        val morning = StreakCalculator.compute(progress, schedule, "2026-09-17")
        assertEquals(2, morning.days)
        assertFalse(morning.watchedToday)

        // After watching l3 today: streak increments to 3 with watchedToday=true!
        val afterWatch = progress + ("l3" to LectureProgress("l3", lectureWatched = true, completedDate = "2026-09-17"))
        val evening = StreakCalculator.compute(afterWatch, schedule, "2026-09-17")
        assertEquals(3, evening.days)
        assertTrue(evening.watchedToday)
    }

    @Test
    fun planStatsRemainingSecSubtractsWatchedLectures() {
        val subj = Subject(
            id = "s",
            name = "S",
            topics = listOf(
                Topic("t", "T", listOf(Lecture("l1", "L1", 3600), Lecture("l2", "L2", 3600)))
            )
        )
        val cfg = PlanConfig(subjectOrder = listOf("s"), dailyHours = 3.0, playbackSpeed = 1.0, startDate = "2026-09-15")
        val sched = ScheduleEngine.generateSchedule(listOf(subj), cfg, emptyMap())
        val idx = CurriculumParser.buildLectureIndex(listOf(subj))
        val progress = mapOf("l1" to LectureProgress("l1", lectureWatched = true, completedDate = "2026-09-15"))

        val stats = StatsCalculator.computePlanStats(sched, progress, idx, 1.0)
        assertEquals(1, stats.remainingLectures)
        assertEquals(3600, stats.remainingSec)
    }

    @Test
    fun monthGridAlignsDayOneUnderTrueWeekdayAcrossYearBoundary() {
        val days = DateUtils.dateRange("2026-10-01", "2027-01-31").map {
            ScheduleDay(it, DayType.STUDY, "s", "S")
        }
        val grids = MonthGridBuilder.build(days)
        // Oct 1, 2026 = Thursday (index 4)
        assertEquals("2026-10-01", grids.first { it.key == "2026-10" }.cells[4]?.date)
        // Jan 1, 2027 = Friday (index 5)
        assertEquals("2027-01-01", grids.first { it.key == "2027-01" }.cells[5]?.date)
    }

    @Test
    fun dayFlavorAndPlanLockBehaveDeterministically() {
        assertEquals("Priya", DayFlavor.nameForDay("Priya", "2026-09-17"))
        val nick = DayFlavor.nameForDay("saloni", "2026-09-17")
        assertTrue(nick in listOf("Saloni", "Shalu", "Meloni"))
        assertEquals(nick, DayFlavor.nameForDay("SALONI", "2026-09-17"))

        val hash = PlanLock.hashPassword("nurse123")
        assertTrue(hash.startsWith("s:"))
        assertTrue(PlanLock.verify("nurse123", hash))
        assertFalse(PlanLock.verify("wrong", hash))
        // Legacy untagged digest compatibility
        assertTrue(PlanLock.verify("nurse123", hash.removePrefix("s:")))
    }
}
