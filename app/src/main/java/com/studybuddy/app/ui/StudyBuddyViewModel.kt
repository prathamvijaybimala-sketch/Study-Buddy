package com.studybuddy.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.data.BackupCodec
import com.studybuddy.app.data.BackupValidationResult
import com.studybuddy.app.data.SqliteStudyBuddyRepository
import com.studybuddy.app.data.StudyBuddyRepository
import com.studybuddy.app.domain.AppSettings
import com.studybuddy.app.domain.BufferAdvisor
import com.studybuddy.app.domain.CurriculumParseException
import com.studybuddy.app.domain.CurriculumParser
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.ExportPayload
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.LectureRef
import com.studybuddy.app.domain.MissedLecture
import com.studybuddy.app.domain.MonthGrid
import com.studybuddy.app.domain.MonthGridBuilder
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.PlanLock
import com.studybuddy.app.domain.PlanStats
import com.studybuddy.app.domain.RevisionEngine
import com.studybuddy.app.domain.RevisionItem
import com.studybuddy.app.domain.ScheduleDay
import com.studybuddy.app.domain.ScheduleEngine
import com.studybuddy.app.domain.StatsCalculator
import com.studybuddy.app.domain.StreakCalculator
import com.studybuddy.app.domain.StreakInfo
import com.studybuddy.app.domain.Subject
import com.studybuddy.app.domain.ThemeMode
import com.studybuddy.app.domain.TodayStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class AppRoute {
    IMPORT,
    TODAY,
    BACKLOG,
    REVISION,
    TIMELINE,
    SYLLABUS,
    PLAN,
    DATA
}

data class StudyBuddyUiState(
    val ready: Boolean = false,
    val today: String = DateUtils.todayIso(),
    val route: AppRoute = AppRoute.IMPORT,
    val curriculum: List<Subject> = emptyList(),
    val planConfig: PlanConfig = PlanConfig(),
    val progress: Map<String, LectureProgress> = emptyMap(),
    val revision: Map<String, RevisionItem> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    val planUnlocked: Boolean = false,
    // Derived state (computed cleanly, never persisted)
    val lectureIndex: Map<String, LectureRef> = emptyMap(),
    val schedule: List<ScheduleDay> = emptyList(),
    val scheduleByDate: Map<String, ScheduleDay> = emptyMap(),
    val scheduleByLecture: Map<String, String> = emptyMap(),
    val monthGrids: List<MonthGrid> = emptyList(),
    val planStats: PlanStats = PlanStats(null, null, 0, 0, 0, 0.0, 0, 0),
    val todayStats: TodayStats = TodayStats(0, 0, 0.0, 0.0, 0.0),
    val missedLectures: List<MissedLecture> = emptyList(),
    val dueRevisions: List<RevisionItem> = emptyList(),
    val streak: StreakInfo = StreakInfo(0, false),
    val activeMilestonePopup: Int? = null,
    val toastMessage: String? = null
) {
    val hasCurriculum: Boolean get() = curriculum.isNotEmpty()
    val effectiveRoute: AppRoute
        get() = if (!hasCurriculum) AppRoute.IMPORT else route
}

class StudyBuddyViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: StudyBuddyRepository = SqliteStudyBuddyRepository(application)

    private val _state = MutableStateFlow(StudyBuddyUiState())
    val state: StateFlow<StudyBuddyUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = repository.loadAll()
            val today = DateUtils.todayIso()
            val initialRoute = if (loaded.curriculum.isNotEmpty()) AppRoute.TODAY else AppRoute.IMPORT
            _state.value = rebuildDerived(
                StudyBuddyUiState(
                    ready = true,
                    today = today,
                    route = initialRoute,
                    curriculum = loaded.curriculum,
                    planConfig = loaded.planConfig,
                    progress = loaded.progress,
                    revision = loaded.revision,
                    settings = loaded.settings,
                    planUnlocked = false
                ),
                recomputeSchedule = true
            )
        }
    }

    /** Called from MainActivity onResume so midnight rollovers refresh Today immediately. */
    fun refreshToday() {
        val freshToday = DateUtils.todayIso()
        val current = _state.value
        if (!current.ready || current.today == freshToday) return
        _state.update { s ->
            rebuildDerived(s.copy(today = freshToday), recomputeSchedule = false)
        }
    }

    fun navigate(route: AppRoute) {
        _state.update { it.copy(route = route) }
    }

    fun showToast(message: String) {
        _state.update { it.copy(toastMessage = message) }
    }

    fun dismissToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun dismissMilestonePopup() {
        _state.update { it.copy(activeMilestonePopup = null) }
    }

    suspend fun loadDemoCurriculumRaw(): String = repository.readDemoCurriculumAsset()

    fun importCurriculum(rawJson: String): Result<String> {
        val parsed = try {
            CurriculumParser.parseDetailed(rawJson)
        } catch (e: CurriculumParseException) {
            return Result.failure(e)
        }

        val current = _state.value
        val freshIds = HashSet<String>()
        for (subject in parsed.subjects) {
            for (topic in subject.topics) {
                for (lecture in topic.lectures) freshIds.add(lecture.id)
            }
        }
        val subjectIds = parsed.subjects.map { it.id }.toSet()

        // Preserve progress/revision for matching lecture IDs; prune removed ones.
        val nextProgress = current.progress.filterKeys { it in freshIds }
        val nextRevision = current.revision.filterKeys { it in freshIds }
        val nextOffDay = current.planConfig.offDayLectures.filterKeys { it in freshIds }

        val prevOrder = current.planConfig.subjectOrder
        val known = prevOrder.toSet()
        val subjectOrder = prevOrder.filter { it in subjectIds } +
            parsed.subjects.filter { it.id !in known }.map { it.id }

        val buffers = LinkedHashMap<String, Int>()
        for ((k, v) in current.planConfig.bufferDaysBySubject) {
            if (k in subjectIds) buffers[k] = v
        }
        for (subject in parsed.subjects) {
            if (!buffers.containsKey(subject.id)) {
                val stats = CurriculumParser.subjectStats(subject)
                buffers[subject.id] = BufferAdvisor.suggestBufferForSubject(
                    stats.totalSec,
                    current.planConfig.playbackSpeed
                )
            }
        }

        val nextPlan = current.planConfig.copy(
            subjectOrder = subjectOrder,
            bufferDaysBySubject = buffers,
            offDayLectures = nextOffDay
        )

        val updated = rebuildDerived(
            current.copy(
                curriculum = parsed.subjects,
                planConfig = nextPlan,
                progress = nextProgress,
                revision = nextRevision,
                route = AppRoute.TODAY
            ),
            recomputeSchedule = true
        )
        _state.value = updated

        viewModelScope.launch {
            repository.saveCurriculum(parsed.subjects)
            repository.savePlanConfig(nextPlan)
            if (nextProgress.size != current.progress.size) {
                repository.replaceAllProgress(nextProgress)
            }
            if (nextRevision.size != current.revision.size) {
                repository.replaceAllRevisions(nextRevision)
            }
        }

        val warnNote = if (parsed.warnings.isNotEmpty()) " (${parsed.warnings.size} warnings)" else ""
        val summary = "Imported ${parsed.subjects.size} subjects · ${parsed.lectureCount} lectures$warnNote."
        showToast(summary)
        return Result.success(summary)
    }

    /**
     * Toggles a lecture's watched + notes state together (Today & Timeline screens).
     * Never repacks the schedule — today stays a fixed set.
     */
    fun toggleLectureWatched(lectureId: String, watched: Boolean) {
        val current = _state.value
        val today = current.today
        val existing = current.progress[lectureId] ?: LectureProgress(lectureId = lectureId)
        val updatedEntry = existing.copy(
            lectureWatched = watched,
            notesDone = watched,
            completedDate = if (watched) (existing.completedDate ?: today) else null,
            preDone = if (!watched) false else existing.preDone
        )

        val nextProgress = LinkedHashMap(current.progress).apply { put(lectureId, updatedEntry) }
        val sync = RevisionEngine.syncQueue(
            progress = nextProgress,
            revision = current.revision,
            intervals = current.planConfig.revisionIntervals,
            today = today
        )

        var nextState = rebuildDerived(
            current.copy(progress = nextProgress, revision = sync.revision),
            recomputeSchedule = false
        )

        // Check for 5-day streak milestone when today finishes.
        val todayDay = nextState.scheduleByDate[today]
        val dayDone = todayDay != null && todayDay.lectureIds.isNotEmpty() &&
            todayDay.lectureIds.all { nextProgress[it]?.lectureWatched == true }
        val streakDays = nextState.streak.days
        val shouldCelebrate = dayDone &&
            streakDays >= 5 &&
            streakDays % 5 == 0 &&
            streakDays !in nextState.settings.streakMilestonesSeen

        if (shouldCelebrate) {
            val newSettings = nextState.settings.copy(
                streakMilestonesSeen = (nextState.settings.streakMilestonesSeen + streakDays).distinct().sorted()
            )
            nextState = nextState.copy(settings = newSettings, activeMilestonePopup = streakDays)
            viewModelScope.launch { repository.saveSettings(newSettings) }
        }

        _state.value = nextState

        viewModelScope.launch {
            repository.upsertProgress(listOf(updatedEntry))
            if (sync.added > 0 || sync.removed > 0) {
                repository.replaceAllRevisions(sync.revision)
            }
        }
    }

    /** Marks/unmarks MCQ Questions done for all active lectures of a topic (Revision screen). */
    fun setTopicQuestionsDone(topicId: String, done: Boolean) {
        val current = _state.value
        val topic = current.curriculum.asSequence()
            .flatMap { it.topics.asSequence() }
            .firstOrNull { it.id == topicId } ?: return

        val activeIds = RevisionEngine.topicActiveLectureIds(topic, current.scheduleByLecture, current.progress)
        if (activeIds.isEmpty()) return

        val nextProgress = LinkedHashMap(current.progress)
        val changedRows = mutableListOf<LectureProgress>()
        for (id in activeIds) {
            val base = nextProgress[id] ?: LectureProgress(lectureId = id)
            val updated = base.copy(questionsDone = done)
            nextProgress[id] = updated
            changedRows.add(updated)
        }

        val sync = RevisionEngine.syncQueue(
            progress = nextProgress,
            revision = current.revision,
            intervals = current.planConfig.revisionIntervals,
            today = current.today
        )

        _state.value = rebuildDerived(
            current.copy(progress = nextProgress, revision = sync.revision),
            recomputeSchedule = false
        )

        viewModelScope.launch {
            repository.upsertProgress(changedRows)
            if (sync.added > 0 || sync.removed > 0) {
                repository.replaceAllRevisions(sync.revision)
            }
        }
    }

    /**
     * Syllabus "Pre-done" mark: lectures completed BEFORE using the app.
     * Excludes them from packing (recalculates schedule & finish date).
     */
    fun markPreDone(lectureIds: List<String>, preDone: Boolean) {
        if (lectureIds.isEmpty()) return
        val current = _state.value
        val nextProgress = LinkedHashMap(current.progress)
        val changedRows = mutableListOf<LectureProgress>()
        var preDoneChanged = false

        for (id in lectureIds) {
            val base = nextProgress[id] ?: LectureProgress(lectureId = id)
            val updated = if (preDone) {
                base.copy(
                    lectureWatched = true,
                    notesDone = false,
                    questionsDone = false,
                    completedDate = null,
                    preDone = true
                )
            } else {
                base.copy(
                    lectureWatched = false,
                    completedDate = null,
                    preDone = false
                )
            }
            if (base.preDone != updated.preDone) preDoneChanged = true
            nextProgress[id] = updated
            changedRows.add(updated)
        }

        val sync = RevisionEngine.syncQueue(
            progress = nextProgress,
            revision = current.revision,
            intervals = current.planConfig.revisionIntervals,
            today = current.today
        )

        _state.value = rebuildDerived(
            current.copy(progress = nextProgress, revision = sync.revision),
            recomputeSchedule = preDoneChanged
        )

        viewModelScope.launch {
            repository.upsertProgress(changedRows)
            if (sync.added > 0 || sync.removed > 0) {
                repository.replaceAllRevisions(sync.revision)
            }
        }

        if (preDoneChanged) {
            val count = lectureIds.size
            val noun = if (count == 1) "lecture" else "lectures"
            showToast(
                if (preDone) "$count $noun marked pre-done - schedule recalculated."
                else "$count $noun returned to your schedule."
            )
        }
    }

    /* ---------------------------- Plan mutations ---------------------------- */

    fun updatePlan(transform: (PlanConfig) -> PlanConfig) {
        val current = _state.value
        val raw = transform(current.planConfig)
        val sanitized = raw.copy(
            startDate = if (DateUtils.isIsoDate(raw.startDate)) raw.startDate else current.planConfig.startDate,
            dailyHours = raw.dailyHours.coerceIn(0.5, 16.0),
            playbackSpeed = raw.playbackSpeed.coerceIn(0.5, 4.0),
            studyDays = raw.studyDays.filter { it in 0..6 }.distinct().sorted()
                .ifEmpty { current.planConfig.studyDays },
            leaveDates = raw.leaveDates.filter { DateUtils.isIsoDate(it) }.distinct().sorted(),
            backlogAnchor = if (raw.startDate != current.planConfig.startDate && raw.backlogAnchor == current.planConfig.backlogAnchor) {
                null
            } else {
                raw.backlogAnchor
            }
        )

        _state.value = rebuildDerived(
            current.copy(planConfig = sanitized),
            recomputeSchedule = true
        )
        viewModelScope.launch { repository.savePlanConfig(sanitized) }
    }

    fun moveSubject(fromIndex: Int, toIndex: Int) {
        val order = _state.value.planConfig.subjectOrder.toMutableList()
        if (fromIndex !in order.indices || toIndex !in order.indices || fromIndex == toIndex) return
        val item = order.removeAt(fromIndex)
        order.add(toIndex, item)
        updatePlan { it.copy(subjectOrder = order) }
    }

    fun setSubjectIncluded(subjectId: String, included: Boolean) {
        val order = _state.value.planConfig.subjectOrder
        val has = subjectId in order
        if (included == has) return
        val next = if (included) order + subjectId else order.filter { it != subjectId }
        updatePlan { it.copy(subjectOrder = next) }
    }

    fun setSubjectBuffer(subjectId: String, days: Int) {
        val clamped = days.coerceIn(0, 60)
        updatePlan { cfg ->
            val next = LinkedHashMap(cfg.bufferDaysBySubject).apply { put(subjectId, clamped) }
            cfg.copy(bufferDaysBySubject = next)
        }
    }

    fun moveTopic(subjectId: String, fromIndex: Int, toIndex: Int) {
        val subject = _state.value.curriculum.firstOrNull { it.id == subjectId } ?: return
        val ordered = ScheduleEngine.orderedTopics(subject, _state.value.planConfig.topicOrder)
            .map { it.id }
            .toMutableList()
        if (fromIndex !in ordered.indices || toIndex !in ordered.indices || fromIndex == toIndex) return
        val moved = ordered.removeAt(fromIndex)
        ordered.add(toIndex, moved)
        updatePlan { cfg ->
            val next = LinkedHashMap(cfg.topicOrder).apply { put(subjectId, ordered) }
            cfg.copy(topicOrder = next)
        }
    }

    fun toggleLeaveDate(date: String) {
        if (!DateUtils.isIsoDate(date)) return
        updatePlan { cfg ->
            val next = if (date in cfg.leaveDates) cfg.leaveDates - date else (cfg.leaveDates + date).sorted()
            cfg.copy(leaveDates = next)
        }
    }

    fun addLeaveDates(dates: List<String>) {
        val valid = dates.filter { DateUtils.isIsoDate(it) }
        if (valid.isEmpty()) return
        updatePlan { cfg ->
            cfg.copy(leaveDates = (cfg.leaveDates + valid).distinct().sorted())
        }
    }

    fun clearAllLeaveDates() {
        updatePlan { it.copy(leaveDates = emptyList()) }
        showToast("Cleared all leave days.")
    }

    fun setStudentName(name: String) {
        val trimmed = name.trim().take(30)
        updatePlan { it.copy(studentName = trimmed.ifEmpty { "saloni" }) }
    }

    /** Soft week-scoped daily hours override ("Today: Xh" control). */
    fun setDayHours(date: String, hours: Double?) {
        val today = _state.value.today
        updatePlan { cfg ->
            val next = LinkedHashMap<String, Double>()
            for ((d, h) in cfg.dayHours) {
                if (d >= today) next[d] = h
            }
            if (hours == null) {
                next.remove(date)
            } else {
                val snapped = ((hours * 2.0).roundToInt() / 2.0).coerceIn(1.0, 16.0)
                next[date] = snapped
            }
            cfg.copy(dayHours = next)
        }
    }

    /** Skip Today = genuine leave day (shifts whole plan cleanly). */
    fun skipToday() {
        val today = _state.value.today
        addLeaveDates(listOf(today))
        showToast("Today marked as leave. Remaining schedule shifted cleanly.")
    }

    /* ---------------------------- Backlog actions --------------------------- */

    fun catchUpFromToday() {
        val current = _state.value
        val next = ScheduleEngine.catchUpPlan(current.planConfig, current.today)
        if (next == current.planConfig) {
            showToast("Nothing to catch up - plan already starts today or later.")
            return
        }
        _state.value = rebuildDerived(current.copy(planConfig = next), recomputeSchedule = true)
        viewModelScope.launch { repository.savePlanConfig(next) }
        showToast("Plan restarted from today. Future leave days kept.")
    }

    fun parkLectureOnOffDay(lectureId: String) {
        val current = _state.value
        val target = ScheduleEngine.nextOffDayOnOrAfter(current.today, current.planConfig, 60)
        if (target == null) {
            showToast("No off day found - your plan studies every weekday.")
            return
        }
        updatePlan { cfg ->
            val next = LinkedHashMap(cfg.offDayLectures).apply { put(lectureId, target) }
            cfg.copy(offDayLectures = next)
        }
        showToast("Parked on ${DateUtils.formatDate(target)}.")
    }

    fun returnLectureFromOffDay(lectureId: String) {
        val current = _state.value
        if (!current.planConfig.offDayLectures.containsKey(lectureId)) return
        updatePlan { cfg ->
            val next = LinkedHashMap(cfg.offDayLectures).apply { remove(lectureId) }
            cfg.copy(offDayLectures = next)
        }
        showToast("Returned lecture to normal plan.")
    }

    fun shiftScheduleFromBacklog() {
        val current = _state.value
        val anchor = ScheduleEngine.nextStudyDateOnOrAfter(current.today, current.planConfig)
        val next = current.planConfig.copy(
            startDate = anchor,
            backlogAnchor = anchor,
            leaveDates = current.planConfig.leaveDates.filter { it >= anchor },
            dayHours = current.planConfig.dayHours.filterKeys { it >= anchor }
        )
        _state.value = rebuildDerived(current.copy(planConfig = next), recomputeSchedule = true)
        viewModelScope.launch { repository.savePlanConfig(next) }
        showToast("Schedule shifted from ${DateUtils.formatDate(anchor)}.")
    }

    /* ---------------------------- Revision actions -------------------------- */

    fun reviewLecture(lectureId: String) {
        val current = _state.value
        val item = current.revision[lectureId] ?: return
        val updated = RevisionEngine.markReviewed(item, current.planConfig.revisionIntervals, current.today)
        val nextRev = LinkedHashMap(current.revision).apply { put(lectureId, updated) }
        _state.value = rebuildDerived(current.copy(revision = nextRev), recomputeSchedule = false)
        viewModelScope.launch { repository.upsertRevision(updated) }
    }

    fun skipLectureReview(lectureId: String) {
        val current = _state.value
        val item = current.revision[lectureId] ?: return
        val updated = RevisionEngine.skip(item, current.today)
        val nextRev = LinkedHashMap(current.revision).apply { put(lectureId, updated) }
        _state.value = rebuildDerived(current.copy(revision = nextRev), recomputeSchedule = false)
        viewModelScope.launch { repository.upsertRevision(updated) }
    }

    fun dropLectureRevision(lectureId: String) {
        val current = _state.value
        if (!current.revision.containsKey(lectureId)) return
        val nextRev = LinkedHashMap(current.revision).apply { remove(lectureId) }
        _state.value = rebuildDerived(current.copy(revision = nextRev), recomputeSchedule = false)
        viewModelScope.launch { repository.deleteRevision(lectureId) }
    }

    fun setRevisionIntervals(intervals: List<Int>) {
        val cleaned = intervals.map { it.coerceIn(1, 365) }.ifEmpty { RevisionEngine.DEFAULT_INTERVALS }
        updatePlan { it.copy(revisionIntervals = cleaned) }
    }

    /* ---------------------------- Settings & Lock --------------------------- */

    fun toggleTheme() {
        val nextTheme = if (_state.value.settings.theme == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
        val nextSettings = _state.value.settings.copy(theme = nextTheme)
        _state.update { it.copy(settings = nextSettings) }
        viewModelScope.launch { repository.saveSettings(nextSettings) }
    }

    fun setPlanPassword(password: String): Boolean {
        if (password.length < PlanLock.MIN_LENGTH) return false
        val hash = PlanLock.hashPassword(password)
        val nextSettings = _state.value.settings.copy(planLockHash = hash)
        _state.update { it.copy(settings = nextSettings, planUnlocked = true) }
        viewModelScope.launch { repository.saveSettings(nextSettings) }
        return true
    }

    fun unlockPlan(password: String): Boolean {
        val stored = _state.value.settings.planLockHash ?: return true
        val ok = PlanLock.verify(password, stored)
        if (ok) _state.update { it.copy(planUnlocked = true) }
        return ok
    }

    fun lockPlanNow() {
        _state.update { it.copy(planUnlocked = false) }
    }

    fun clearPlanPassword() {
        val nextSettings = _state.value.settings.copy(planLockHash = null)
        _state.update { it.copy(settings = nextSettings, planUnlocked = false) }
        viewModelScope.launch { repository.saveSettings(nextSettings) }
        showToast("Plan lock removed.")
    }

    /* ---------------------------- Backup & Reset ---------------------------- */

    fun buildBackupJson(): Pair<String, String> {
        val s = _state.value
        val payload = BackupCodec.buildPayload(s.curriculum, s.planConfig, s.progress, s.revision)
        return BackupCodec.exportFileName() to BackupCodec.encode(payload)
    }

    fun validateBackupJson(rawJson: String): BackupValidationResult = BackupCodec.decodeAndValidate(rawJson)

    fun restoreBackup(payload: ExportPayload) {
        val freshIds = HashSet<String>()
        for (subject in payload.curriculum) {
            for (topic in subject.topics) {
                for (lecture in topic.lectures) freshIds.add(lecture.id)
            }
        }
        val cleanProgress = payload.progress.filterKeys { it in freshIds }
        val cleanRevision = payload.revision.filterKeys { it in freshIds }
        val nextRoute = if (payload.curriculum.isNotEmpty()) AppRoute.TODAY else AppRoute.IMPORT

        _state.value = rebuildDerived(
            _state.value.copy(
                curriculum = payload.curriculum,
                planConfig = payload.planConfig,
                progress = cleanProgress,
                revision = cleanRevision,
                route = nextRoute
            ),
            recomputeSchedule = true
        )

        viewModelScope.launch {
            repository.saveCurriculum(payload.curriculum)
            repository.savePlanConfig(payload.planConfig)
            repository.replaceAllProgress(cleanProgress)
            repository.replaceAllRevisions(cleanRevision)
        }
        val summary = BackupCodec.summarize(payload)
        showToast("Restored ${summary.subjects} subjects & ${summary.watched} watched lectures.")
    }

    fun eraseAllData() {
        val today = DateUtils.todayIso()
        _state.value = StudyBuddyUiState(
            ready = true,
            today = today,
            route = AppRoute.IMPORT,
            planConfig = PlanConfig(startDate = today),
            settings = AppSettings()
        )
        viewModelScope.launch { repository.clearAll() }
        showToast("All local data erased.")
    }

    /* ---------------------------- Derivation helper ------------------------- */

    private fun rebuildDerived(state: StudyBuddyUiState, recomputeSchedule: Boolean): StudyBuddyUiState {
        val lectureIndex = if (recomputeSchedule || state.lectureIndex.isEmpty()) {
            CurriculumParser.buildLectureIndex(state.curriculum)
        } else {
            state.lectureIndex
        }
        val schedule = if (recomputeSchedule) {
            ScheduleEngine.generateSchedule(state.curriculum, state.planConfig, state.progress)
        } else {
            state.schedule
        }
        val byDate = if (recomputeSchedule) ScheduleEngine.indexByDate(schedule) else state.scheduleByDate
        val byLecture = if (recomputeSchedule) ScheduleEngine.indexByLecture(schedule) else state.scheduleByLecture
        val months = if (recomputeSchedule) MonthGridBuilder.build(schedule) else state.monthGrids

        val planStats = StatsCalculator.computePlanStats(
            schedule = schedule,
            progress = state.progress,
            lectureIndex = lectureIndex,
            playbackSpeed = state.planConfig.playbackSpeed
        )
        val todayStats = StatsCalculator.computeTodayStats(
            planConfig = state.planConfig,
            progress = state.progress,
            schedule = schedule,
            today = state.today,
            lectureIndex = lectureIndex
        )
        val missed = StatsCalculator.missedLectures(
            schedule = schedule,
            lectureIndex = lectureIndex,
            subjectOrder = state.planConfig.subjectOrder,
            progress = state.progress,
            today = state.today
        )
        val due = RevisionEngine.dueRevisions(state.revision, state.today)
        val streak = StreakCalculator.compute(state.progress, schedule, state.today)

        return state.copy(
            lectureIndex = lectureIndex,
            schedule = schedule,
            scheduleByDate = byDate,
            scheduleByLecture = byLecture,
            monthGrids = months,
            planStats = planStats,
            todayStats = todayStats,
            missedLectures = missed,
            dueRevisions = due,
            streak = streak
        )
    }
}
