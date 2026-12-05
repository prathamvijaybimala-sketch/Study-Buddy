package com.studybuddy.app.data

import android.content.Context
import com.studybuddy.app.domain.AppSettings
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.RevisionItem
import com.studybuddy.app.domain.Subject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LoadedAppData(
    val curriculum: List<Subject>,
    val planConfig: PlanConfig,
    val progress: Map<String, LectureProgress>,
    val revision: Map<String, RevisionItem>,
    val settings: AppSettings
)

interface StudyBuddyRepository {
    suspend fun loadAll(): LoadedAppData
    suspend fun saveCurriculum(subjects: List<Subject>)
    suspend fun savePlanConfig(planConfig: PlanConfig)
    suspend fun upsertProgress(items: Collection<LectureProgress>)
    suspend fun replaceAllProgress(progress: Map<String, LectureProgress>)
    suspend fun upsertRevision(item: RevisionItem)
    suspend fun deleteRevision(lectureId: String)
    suspend fun replaceAllRevisions(revision: Map<String, RevisionItem>)
    suspend fun saveSettings(settings: AppSettings)
    suspend fun clearAll()
    suspend fun readDemoCurriculumAsset(): String
}

class SqliteStudyBuddyRepository(context: Context) : StudyBuddyRepository {
    private val appContext = context.applicationContext
    private val db = StudyBuddyDatabase(appContext)

    override suspend fun loadAll(): LoadedAppData = withContext(Dispatchers.IO) {
        val curriculum = db.loadCurriculum()
        val planConfig = db.loadPlanConfig()
            ?: PlanConfig(
                subjectOrder = curriculum.map { it.id },
                startDate = DateUtils.todayIso()
            )
        val progress = db.loadProgress()
        val revision = db.loadRevisions()
        val settings = db.loadSettings()
        LoadedAppData(
            curriculum = curriculum,
            planConfig = planConfig,
            progress = progress,
            revision = revision,
            settings = settings
        )
    }

    override suspend fun saveCurriculum(subjects: List<Subject>) = withContext(Dispatchers.IO) {
        db.replaceCurriculum(subjects)
    }

    override suspend fun savePlanConfig(planConfig: PlanConfig) = withContext(Dispatchers.IO) {
        db.savePlanConfig(planConfig)
    }

    override suspend fun upsertProgress(items: Collection<LectureProgress>) = withContext(Dispatchers.IO) {
        db.upsertProgress(items)
    }

    override suspend fun replaceAllProgress(progress: Map<String, LectureProgress>) = withContext(Dispatchers.IO) {
        db.replaceAllProgress(progress)
    }

    override suspend fun upsertRevision(item: RevisionItem) = withContext(Dispatchers.IO) {
        db.upsertRevision(item)
    }

    override suspend fun deleteRevision(lectureId: String) = withContext(Dispatchers.IO) {
        db.deleteRevision(lectureId)
    }

    override suspend fun replaceAllRevisions(revision: Map<String, RevisionItem>) = withContext(Dispatchers.IO) {
        db.replaceAllRevisions(revision)
    }

    override suspend fun saveSettings(settings: AppSettings) = withContext(Dispatchers.IO) {
        db.saveSettings(settings)
    }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        db.clearAll()
    }

    override suspend fun readDemoCurriculumAsset(): String = withContext(Dispatchers.IO) {
        appContext.assets.open("demo-curriculum.json").bufferedReader().use { it.readText() }
    }
}
