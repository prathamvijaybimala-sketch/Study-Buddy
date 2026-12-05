package com.studybuddy.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.studybuddy.app.domain.AppSettings
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.Lecture
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.RevisionHistoryEntry
import com.studybuddy.app.domain.RevisionItem
import com.studybuddy.app.domain.RevisionResult
import com.studybuddy.app.domain.Subject
import com.studybuddy.app.domain.ThemeMode
import com.studybuddy.app.domain.Topic
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native SQLite database for Study Buddy.
 *
 * Replaces v1's whole-blob IndexedDB rewrites with indexed row-level tables:
 * ticking a lecture updates a single row in `lecture_progress` in <1ms.
 */
class StudyBuddyDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE subjects (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                instructor TEXT NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE topics (
                id TEXT PRIMARY KEY,
                subject_id TEXT NOT NULL,
                name TEXT NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_topics_subject ON topics(subject_id, sort_order)")

        db.execSQL(
            """
            CREATE TABLE lectures (
                id TEXT PRIMARY KEY,
                topic_id TEXT NOT NULL,
                name TEXT NOT NULL,
                duration_sec INTEGER NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_lectures_topic ON lectures(topic_id, sort_order)")

        db.execSQL(
            """
            CREATE TABLE lecture_progress (
                lecture_id TEXT PRIMARY KEY,
                lecture_watched INTEGER NOT NULL,
                notes_done INTEGER NOT NULL,
                questions_done INTEGER NOT NULL,
                completed_date TEXT,
                pre_done INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE revision_items (
                lecture_id TEXT PRIMARY KEY,
                interval_stage INTEGER NOT NULL,
                next_due_date TEXT NOT NULL,
                history_json TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE kv_store (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 initial schema
    }

    fun loadCurriculum(): List<Subject> {
        val db = readableDatabase
        val lecturesByTopic = HashMap<String, MutableList<Lecture>>()
        db.rawQuery(
            "SELECT id, topic_id, name, duration_sec FROM lectures ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val topicId = c.getString(1)
                val name = c.getString(2)
                val dur = c.getInt(3)
                lecturesByTopic.getOrPut(topicId) { mutableListOf() }
                    .add(Lecture(id = id, name = name, durationSec = dur))
            }
        }

        val topicsBySubject = HashMap<String, MutableList<Topic>>()
        db.rawQuery(
            "SELECT id, subject_id, name FROM topics ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val subjectId = c.getString(1)
                val name = c.getString(2)
                topicsBySubject.getOrPut(subjectId) { mutableListOf() }
                    .add(Topic(id = id, name = name, lectures = lecturesByTopic[id].orEmpty()))
            }
        }

        val subjects = mutableListOf<Subject>()
        db.rawQuery(
            "SELECT id, name, instructor FROM subjects ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val instructor = c.getString(2)
                subjects.add(
                    Subject(
                        id = id,
                        name = name,
                        instructor = instructor,
                        topics = topicsBySubject[id].orEmpty()
                    )
                )
            }
        }
        return subjects
    }

    fun replaceCurriculum(subjects: List<Subject>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("lectures", null, null)
            db.delete("topics", null, null)
            db.delete("subjects", null, null)

            subjects.forEachIndexed { sIdx, subject ->
                db.insert(
                    "subjects",
                    null,
                    ContentValues().apply {
                        put("id", subject.id)
                        put("name", subject.name)
                        put("instructor", subject.instructor)
                        put("sort_order", sIdx)
                    }
                )
                subject.topics.forEachIndexed { tIdx, topic ->
                    db.insert(
                        "topics",
                        null,
                        ContentValues().apply {
                            put("id", topic.id)
                            put("subject_id", subject.id)
                            put("name", topic.name)
                            put("sort_order", tIdx)
                        }
                    )
                    topic.lectures.forEachIndexed { lIdx, lecture ->
                        db.insert(
                            "lectures",
                            null,
                            ContentValues().apply {
                                put("id", lecture.id)
                                put("topic_id", topic.id)
                                put("name", lecture.name)
                                put("duration_sec", lecture.durationSec)
                                put("sort_order", lIdx)
                            }
                        )
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadProgress(): Map<String, LectureProgress> {
        val db = readableDatabase
        val map = LinkedHashMap<String, LectureProgress>()
        db.rawQuery(
            "SELECT lecture_id, lecture_watched, notes_done, questions_done, completed_date, pre_done FROM lecture_progress",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                map[id] = LectureProgress(
                    lectureId = id,
                    lectureWatched = c.getInt(1) != 0,
                    notesDone = c.getInt(2) != 0,
                    questionsDone = c.getInt(3) != 0,
                    completedDate = if (c.isNull(4)) null else c.getString(4),
                    preDone = c.getInt(5) != 0
                )
            }
        }
        return map
    }

    fun upsertProgress(items: Collection<LectureProgress>) {
        if (items.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (p in items) {
                db.insertWithOnConflict(
                    "lecture_progress",
                    null,
                    ContentValues().apply {
                        put("lecture_id", p.lectureId)
                        put("lecture_watched", if (p.lectureWatched) 1 else 0)
                        put("notes_done", if (p.notesDone) 1 else 0)
                        put("questions_done", if (p.questionsDone) 1 else 0)
                        if (p.completedDate != null) put("completed_date", p.completedDate) else putNull("completed_date")
                        put("pre_done", if (p.preDone) 1 else 0)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceAllProgress(progress: Map<String, LectureProgress>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("lecture_progress", null, null)
            for (p in progress.values) {
                db.insert(
                    "lecture_progress",
                    null,
                    ContentValues().apply {
                        put("lecture_id", p.lectureId)
                        put("lecture_watched", if (p.lectureWatched) 1 else 0)
                        put("notes_done", if (p.notesDone) 1 else 0)
                        put("questions_done", if (p.questionsDone) 1 else 0)
                        if (p.completedDate != null) put("completed_date", p.completedDate) else putNull("completed_date")
                        put("pre_done", if (p.preDone) 1 else 0)
                    }
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadRevisions(): Map<String, RevisionItem> {
        val db = readableDatabase
        val map = LinkedHashMap<String, RevisionItem>()
        db.rawQuery(
            "SELECT lecture_id, interval_stage, next_due_date, history_json FROM revision_items",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val stage = c.getInt(1)
                val due = c.getString(2)
                val historyRaw = c.getString(3)
                val history = decodeHistory(historyRaw)
                map[id] = RevisionItem(
                    lectureId = id,
                    intervalStage = stage,
                    nextDueDate = due,
                    history = history
                )
            }
        }
        return map
    }

    fun upsertRevision(item: RevisionItem) {
        writableDatabase.insertWithOnConflict(
            "revision_items",
            null,
            ContentValues().apply {
                put("lecture_id", item.lectureId)
                put("interval_stage", item.intervalStage)
                put("next_due_date", item.nextDueDate)
                put("history_json", encodeHistory(item.history))
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteRevision(lectureId: String) {
        writableDatabase.delete("revision_items", "lecture_id = ?", arrayOf(lectureId))
    }

    fun replaceAllRevisions(revision: Map<String, RevisionItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("revision_items", null, null)
            for (item in revision.values) {
                db.insert(
                    "revision_items",
                    null,
                    ContentValues().apply {
                        put("lecture_id", item.lectureId)
                        put("interval_stage", item.intervalStage)
                        put("next_due_date", item.nextDueDate)
                        put("history_json", encodeHistory(item.history))
                    }
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadPlanConfig(): PlanConfig? {
        val raw = getKv(KEY_PLAN_CONFIG) ?: return null
        return try {
            BackupCodec.normalizePlanConfig(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    fun savePlanConfig(planConfig: PlanConfig) {
        putKv(KEY_PLAN_CONFIG, BackupCodec.encodePlanConfig(planConfig).toString())
    }

    fun loadSettings(): AppSettings {
        val raw = getKv(KEY_SETTINGS) ?: return AppSettings()
        return try {
            val obj = JSONObject(raw)
            val theme = if (obj.optString("theme", "dark") == "light") ThemeMode.LIGHT else ThemeMode.DARK
            val lock = if (obj.isNull("planLockHash")) null else obj.optString("planLockHash", "").ifEmpty { null }
            val seen = mutableListOf<Int>()
            val arr = obj.optJSONArray("streakMilestonesSeen")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optInt(i, -1)
                    if (v >= 5) seen.add(v)
                }
            }
            AppSettings(theme = theme, planLockHash = lock, streakMilestonesSeen = seen.distinct().sorted())
        } catch (_: Exception) {
            AppSettings()
        }
    }

    fun saveSettings(settings: AppSettings) {
        val obj = JSONObject().apply {
            put("theme", if (settings.theme == ThemeMode.LIGHT) "light" else "dark")
            put("planLockHash", settings.planLockHash ?: JSONObject.NULL)
            put("streakMilestonesSeen", JSONArray(settings.streakMilestonesSeen))
        }
        putKv(KEY_SETTINGS, obj.toString())
    }

    fun clearAll() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("lectures", null, null)
            db.delete("topics", null, null)
            db.delete("subjects", null, null)
            db.delete("lecture_progress", null, null)
            db.delete("revision_items", null, null)
            db.delete("kv_store", null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun getKv(key: String): String? {
        readableDatabase.rawQuery("SELECT v FROM kv_store WHERE k = ?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    private fun putKv(key: String, value: String) {
        writableDatabase.insertWithOnConflict(
            "kv_store",
            null,
            ContentValues().apply {
                put("k", key)
                put("v", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun encodeHistory(history: List<RevisionHistoryEntry>): String = JSONArray().apply {
        for (h in history) {
            put(
                JSONObject().apply {
                    put("date", h.date)
                    put("result", if (h.result == RevisionResult.SKIPPED) "skipped" else "done")
                }
            )
        }
    }.toString()

    private fun decodeHistory(raw: String): List<RevisionHistoryEntry> = try {
        val arr = JSONArray(raw)
        val out = mutableListOf<RevisionHistoryEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("date", "")
            if (!DateUtils.isIsoDate(d)) continue
            val r = if (o.optString("result") == "skipped") RevisionResult.SKIPPED else RevisionResult.DONE
            out.add(RevisionHistoryEntry(date = d, result = r))
        }
        out
    } catch (_: Exception) {
        emptyList()
    }

    companion object {
        private const val DB_NAME = "study_buddy.db"
        private const val DB_VERSION = 1
        private const val KEY_PLAN_CONFIG = "plan_config"
        private const val KEY_SETTINGS = "settings"
    }
}
