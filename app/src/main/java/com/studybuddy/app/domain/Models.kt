package com.studybuddy.app.domain

/**
 * Core domain models for Study Buddy.
 *
 * State is strictly separated into four persisted concepts:
 *  1. Curriculum  - read-only lecture hierarchy derived from imported JSON.
 *  2. PlanConfig  - small, editable pacing, ordering, and leave rules.
 *  3. Progress    - source of truth for watched/notes/questions completion.
 *  4. Revision    - decoupled spaced-repetition queue reading Progress.
 *
 * The day-by-day ScheduleDay list is NEVER persisted; it is always derived
 * cleanly by ScheduleEngine.generateSchedule().
 */

data class Lecture(
    val id: String,
    val name: String,
    val durationSec: Int
)

data class Topic(
    val id: String,
    val name: String,
    val lectures: List<Lecture>
)

data class Subject(
    val id: String,
    val name: String,
    val instructor: String = "",
    val topics: List<Topic>
)

data class LectureRef(
    val lecture: Lecture,
    val topic: Topic,
    val subject: Subject,
    val indexInSubject: Int,
    val subjectLectureCount: Int
)

data class PlanConfig(
    /** Subject IDs in study order. Excluded subjects are simply absent. */
    val subjectOrder: List<String> = emptyList(),
    /** subjectId -> custom ordered topic IDs. Missing/unknown IDs fall back cleanly. */
    val topicOrder: Map<String, List<String>> = emptyMap(),
    /** Raw daily study budget in hours (0.5..16.0). */
    val dailyHours: Double = 3.0,
    /** Study weekdays: 0 = Sunday .. 6 = Saturday (compatible with legacy backups). */
    val studyDays: List<Int> = listOf(1, 2, 3, 4, 5, 6),
    /** Video playback speed multiplier (0.5..4.0). */
    val playbackSpeed: Double = 1.5,
    /** subjectId -> number of rest/buffer days inserted after that subject. */
    val bufferDaysBySubject: Map<String, Int> = emptyMap(),
    /** Ad-hoc leave dates as ISO YYYY-MM-DD strings. */
    val leaveDates: List<String> = emptyList(),
    /** Plan start date as ISO YYYY-MM-DD. */
    val startDate: String = DateUtils.todayIso(),
    /** Per-day soft hours overrides (ISO date -> hours). Week-scoped only. */
    val dayHours: Map<String, Double> = emptyMap(),
    /** True = buffer days count calendar days; false = study days only. */
    val bufferCountsOffDays: Boolean = true,
    /** Spaced-repetition intervals in days. */
    val revisionIntervals: List<Int> = listOf(3, 14, 30),
    /** Display name for greeting. Defaults to "saloni" (enables daily nickname roulette). */
    val studentName: String = "saloni",
    /** Backlog parked lectures: lectureId -> target off-day ISO date. */
    val offDayLectures: Map<String, String> = emptyMap(),
    /**
     * Anchor ISO date of the most recent "Shift schedule / Catch me up" action.
     * Opens the first non-leave off day after this date as one overflow study day.
     * Unlike v1, this does NOT put the scheduler into a permanent compacting queue:
     * lectures watched ON/AFTER startDate still remain pinned to their fixed days.
     */
    val backlogAnchor: String? = null
)

data class LectureProgress(
    val lectureId: String,
    val lectureWatched: Boolean = false,
    val notesDone: Boolean = false,
    val questionsDone: Boolean = false,
    /** ISO YYYY-MM-DD when watched in-app, or null if unwatched / preDone. */
    val completedDate: String? = null,
    /** True if marked "already done before using the app" (excluded from schedule). */
    val preDone: Boolean = false
)

enum class RevisionResult {
    DONE,
    SKIPPED
}

data class RevisionHistoryEntry(
    val date: String,
    val result: RevisionResult
)

data class RevisionItem(
    val lectureId: String,
    val intervalStage: Int,
    val nextDueDate: String,
    val history: List<RevisionHistoryEntry> = emptyList()
)

enum class DayType {
    STUDY,
    BUFFER,
    OFF
}

data class ScheduleDay(
    val date: String,
    val type: DayType,
    val subjectId: String? = null,
    val subjectName: String? = null,
    val lectureIds: List<String> = emptyList(),
    val plannedSec: Int = 0,
    val isLeaveDay: Boolean = false,
    val isNonStudyWeekday: Boolean = false
)

enum class ThemeMode {
    DARK,
    LIGHT
}

data class AppSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val planLockHash: String? = null,
    val streakMilestonesSeen: List<Int> = emptyList()
)

data class ExportPayload(
    val appVersion: String,
    val exportedAt: String,
    val curriculum: List<Subject>,
    val planConfig: PlanConfig,
    val progress: Map<String, LectureProgress>,
    val revision: Map<String, RevisionItem>
)

data class MissedLecture(
    val lectureId: String,
    /** Empty string when dropped off a 7-day plan by a dayHours reduction. */
    val originalDate: String
)

data class PlanStats(
    val finishDate: String?,
    val planEndDate: String?,
    val totalDays: Int,
    val studyDays: Int,
    val bufferDays: Int,
    val weeks: Double,
    val remainingLectures: Int,
    /** Effective (speed-adjusted) unwatched seconds still left in the plan. */
    val remainingSec: Int
)

data class SubjectProgressStats(
    val subjectId: String,
    val totalLectures: Int,
    val watched: Int,
    val preDoneCount: Int,
    val inAppWatchedCount: Int,
    val notesDone: Int,
    val questionsDone: Int,
    val fullyDone: Int,
    val rawSec: Int,
    val watchedSec: Int,
    val remainingSec: Int,
    val effectiveRemainingSec: Int
)

data class TodayStats(
    val backlogLectures: Int,
    val backlogSec: Int,
    val deltaDays: Double,
    val actualSec: Double,
    val expectedSec: Double
)

data class DayCompletion(
    val total: Int,
    val watched: Int,
    val notes: Int,
    val questions: Int,
    val plannedSec: Int,
    val doneSec: Int,
    val allDone: Boolean
)

enum class DayVisualStatus {
    DONE,
    PARTIAL,
    TODAY,
    UPCOMING,
    MISSED,
    BUFFER,
    OFF,
    LEAVE
}

data class StreakInfo(
    /** Current streak length in consecutive planned study days. */
    val days: Int,
    /** True if at least one lecture was watched in-app on today's date. */
    val watchedToday: Boolean
)
