package com.studybuddy.app.data

import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.ExportPayload
import com.studybuddy.app.domain.Lecture
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.RevisionEngine
import com.studybuddy.app.domain.RevisionHistoryEntry
import com.studybuddy.app.domain.RevisionItem
import com.studybuddy.app.domain.RevisionResult
import com.studybuddy.app.domain.Subject
import com.studybuddy.app.domain.Topic
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

data class BackupSummary(
    val subjects: Int,
    val lectures: Int,
    val progressEntries: Int,
    val watched: Int,
    val revisionItems: Int,
    val exportedAt: String?
)

sealed class BackupValidationResult {
    data class Valid(val payload: ExportPayload) : BackupValidationResult()
    data class Invalid(val error: String) : BackupValidationResult()
}

/**
 * Full-state JSON backup serializer & validator.
 * Fully compatible with both Study Buddy v2 and legacy Norcet-Tracker v1 backup JSON files.
 */
object BackupCodec {
    const val APP_VERSION = "2.0.0"
    const val EXPORT_FILE_PREFIX = "study-buddy-backup"

    fun exportFileName(now: LocalDateTime = LocalDateTime.now()): String {
        val stamp = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss"))
        return "$EXPORT_FILE_PREFIX-$stamp.json"
    }

    fun buildPayload(
        curriculum: List<Subject>,
        planConfig: PlanConfig,
        progress: Map<String, LectureProgress>,
        revision: Map<String, RevisionItem>
    ): ExportPayload = ExportPayload(
        appVersion = APP_VERSION,
        exportedAt = Instant.now().toString(),
        curriculum = curriculum,
        planConfig = planConfig,
        progress = progress,
        revision = revision
    )

    fun encode(payload: ExportPayload): String {
        val root = JSONObject()
        root.put("appVersion", payload.appVersion)
        root.put("exportedAt", payload.exportedAt)
        root.put("curriculum", encodeCurriculum(payload.curriculum))
        root.put("planConfig", encodePlanConfig(payload.planConfig))
        root.put("progress", encodeProgress(payload.progress))
        root.put("revision", encodeRevision(payload.revision))
        return root.toString(2)
    }

    fun decodeAndValidate(rawJson: String): BackupValidationResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return BackupValidationResult.Invalid("Backup file is empty.")
        val root = try {
            JSONObject(trimmed)
        } catch (e: JSONException) {
            return BackupValidationResult.Invalid("Invalid JSON: ${e.message}")
        }

        val rawCurriculum = root.opt("curriculum") as? JSONArray
            ?: return BackupValidationResult.Invalid(
                "Missing \"curriculum\" array - this does not look like a Study Buddy / NORCET Tracker backup."
            )

        val subjects = mutableListOf<Subject>()
        for (i in 0 until rawCurriculum.length()) {
            val sObj = rawCurriculum.opt(i) as? JSONObject
                ?: return BackupValidationResult.Invalid("curriculum[$i] is not a valid subject object.")
            val sId = sObj.optString("id", "").takeIf { it.isNotEmpty() }
                ?: return BackupValidationResult.Invalid("curriculum[$i] is missing a valid \"id\".")
            val sName = sObj.optString("name", "").takeIf { it.isNotEmpty() }
                ?: return BackupValidationResult.Invalid("curriculum[$i] is missing a valid \"name\".")
            val instructor = if (sObj.isNull("instructor")) "" else sObj.optString("instructor", "")
            val rawTopics = sObj.opt("topics") as? JSONArray
                ?: return BackupValidationResult.Invalid("Subject \"$sName\" has no \"topics\" array.")

            val topics = mutableListOf<Topic>()
            for (j in 0 until rawTopics.length()) {
                val tObj = rawTopics.opt(j) as? JSONObject
                    ?: return BackupValidationResult.Invalid("Topic #${j + 1} of \"$sName\" is invalid.")
                val tId = tObj.optString("id", "").takeIf { it.isNotEmpty() }
                    ?: return BackupValidationResult.Invalid("Topic #${j + 1} of \"$sName\" is missing \"id\".")
                val tName = tObj.optString("name", "Topic ${j + 1}")
                val rawLectures = tObj.opt("lectures") as? JSONArray
                    ?: return BackupValidationResult.Invalid("Topic \"$tName\" of \"$sName\" has no \"lectures\" array.")

                val lectures = mutableListOf<Lecture>()
                for (k in 0 until rawLectures.length()) {
                    val lObj = rawLectures.opt(k) as? JSONObject
                        ?: return BackupValidationResult.Invalid("Lecture #${k + 1} of \"$tName\" is malformed.")
                    val lId = lObj.optString("id", "").takeIf { it.isNotEmpty() }
                        ?: return BackupValidationResult.Invalid("Lecture #${k + 1} of \"$tName\" is missing \"id\".")
                    val lName = lObj.optString("name", "").takeIf { it.isNotEmpty() }
                        ?: return BackupValidationResult.Invalid("Lecture #${k + 1} of \"$tName\" is missing \"name\".")
                    val durObj = lObj.opt("durationSec")
                    if (durObj !is Number) {
                        return BackupValidationResult.Invalid("Lecture \"$lName\" has a non-numeric durationSec.")
                    }
                    lectures.add(Lecture(id = lId, name = lName, durationSec = durObj.toInt().coerceAtLeast(0)))
                }
                topics.add(Topic(id = tId, name = tName, lectures = lectures))
            }
            subjects.add(Subject(id = sId, name = sName, instructor = instructor, topics = topics))
        }

        val rawPlan = root.opt("planConfig") as? JSONObject
            ?: return BackupValidationResult.Invalid("Missing \"planConfig\".")
        if (rawPlan.opt("subjectOrder") !is JSONArray) {
            return BackupValidationResult.Invalid("planConfig.subjectOrder must be an array.")
        }
        val dailyHoursNum = rawPlan.opt("dailyHours") as? Number
        if (dailyHoursNum == null || dailyHoursNum.toDouble() <= 0.0) {
            return BackupValidationResult.Invalid("planConfig.dailyHours must be a positive number.")
        }
        val studyDaysArr = rawPlan.opt("studyDays") as? JSONArray
        if (studyDaysArr == null || studyDaysArr.length() == 0) {
            return BackupValidationResult.Invalid("planConfig.studyDays must list at least one weekday.")
        }
        val speedNum = rawPlan.opt("playbackSpeed") as? Number
        if (speedNum == null || speedNum.toDouble() <= 0.0) {
            return BackupValidationResult.Invalid("planConfig.playbackSpeed must be a positive number.")
        }
        val startDate = rawPlan.optString("startDate", "")
        if (!DateUtils.isIsoDate(startDate)) {
            return BackupValidationResult.Invalid("planConfig.startDate must be a YYYY-MM-DD date.")
        }
        if (rawPlan.opt("leaveDates") !is JSONArray) {
            return BackupValidationResult.Invalid("planConfig.leaveDates must be an array.")
        }
        if (rawPlan.opt("bufferDaysBySubject") !is JSONObject) {
            return BackupValidationResult.Invalid("planConfig.bufferDaysBySubject must be an object.")
        }

        val rawProgress = root.opt("progress") as? JSONObject
            ?: return BackupValidationResult.Invalid("Missing \"progress\" object.")
        val progress = LinkedHashMap<String, LectureProgress>()
        val pKeys = rawProgress.keys()
        while (pKeys.hasNext()) {
            val id = pKeys.next()
            val entry = rawProgress.opt(id) as? JSONObject
                ?: return BackupValidationResult.Invalid("progress[\"$id\"] is malformed.")
            val watchedObj = entry.opt("lectureWatched")
            if (watchedObj !is Boolean) {
                return BackupValidationResult.Invalid("progress[\"$id\"].lectureWatched must be boolean.")
            }
            val completedRaw = if (entry.isNull("completedDate")) null else entry.optString("completedDate", "").takeIf { DateUtils.isIsoDate(it) }
            progress[id] = LectureProgress(
                lectureId = entry.optString("lectureId", id).ifBlank { id },
                lectureWatched = watchedObj,
                notesDone = entry.optBoolean("notesDone", false),
                questionsDone = entry.optBoolean("questionsDone", false),
                completedDate = completedRaw,
                preDone = entry.optBoolean("preDone", false)
            )
        }

        val revision = LinkedHashMap<String, RevisionItem>()
        if (root.has("revision") && !root.isNull("revision")) {
            val rawRev = root.opt("revision") as? JSONObject
                ?: return BackupValidationResult.Invalid("\"revision\" must be an object when present.")
            val rKeys = rawRev.keys()
            while (rKeys.hasNext()) {
                val id = rKeys.next()
                val itemObj = rawRev.opt(id) as? JSONObject ?: continue
                val due = itemObj.optString("nextDueDate", "")
                if (!DateUtils.isIsoDate(due)) continue
                val stage = itemObj.optInt("intervalStage", 0).coerceAtLeast(0)
                val history = mutableListOf<RevisionHistoryEntry>()
                val hArr = itemObj.opt("history") as? JSONArray
                if (hArr != null) {
                    for (h in 0 until hArr.length()) {
                        val hObj = hArr.opt(h) as? JSONObject ?: continue
                        val hDate = hObj.optString("date", "")
                        if (!DateUtils.isIsoDate(hDate)) continue
                        val res = when (hObj.optString("result", "done").lowercase()) {
                            "skipped" -> RevisionResult.SKIPPED
                            else -> RevisionResult.DONE
                        }
                        history.add(RevisionHistoryEntry(date = hDate, result = res))
                    }
                }
                revision[id] = RevisionItem(
                    lectureId = itemObj.optString("lectureId", id).ifBlank { id },
                    intervalStage = stage,
                    nextDueDate = due,
                    history = history
                )
            }
        }

        val normalizedPlan = normalizePlanConfig(rawPlan)
        return BackupValidationResult.Valid(
            ExportPayload(
                appVersion = root.optString("appVersion", APP_VERSION).ifBlank { APP_VERSION },
                exportedAt = root.optString("exportedAt", Instant.now().toString()),
                curriculum = subjects,
                planConfig = normalizedPlan,
                progress = progress,
                revision = revision
            )
        )
    }

    fun normalizePlanConfig(plan: JSONObject, fallbackStart: String = DateUtils.todayIso()): PlanConfig {
        val subjectOrder = mutableListOf<String>()
        (plan.opt("subjectOrder") as? JSONArray)?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.opt(i) as? String
                if (!s.isNullOrBlank()) subjectOrder.add(s)
            }
        }

        val topicOrder = LinkedHashMap<String, List<String>>()
        (plan.opt("topicOrder") as? JSONObject)?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.opt(k) as? JSONArray ?: continue
                val ids = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val v = arr.opt(i) as? String
                    if (!v.isNullOrBlank()) ids.add(v)
                }
                if (ids.isNotEmpty()) topicOrder[k] = ids
            }
        }

        val rawHours = (plan.opt("dailyHours") as? Number)?.toDouble()
        val dailyHours = if (rawHours != null && rawHours.isFinite() && rawHours > 0.0) {
            rawHours.coerceIn(0.5, 16.0)
        } else {
            3.0
        }

        val studyDaysList = mutableListOf<Int>()
        (plan.opt("studyDays") as? JSONArray)?.let { arr ->
            for (i in 0 until arr.length()) {
                val n = (arr.opt(i) as? Number)?.toInt()
                if (n != null && n in 0..6 && n !in studyDaysList) studyDaysList.add(n)
            }
        }
        val studyDays = if (studyDaysList.isEmpty()) listOf(1, 2, 3, 4, 5, 6) else studyDaysList.sorted()

        val rawSpeed = (plan.opt("playbackSpeed") as? Number)?.toDouble()
        val playbackSpeed = if (rawSpeed != null && rawSpeed.isFinite() && rawSpeed > 0.0) {
            rawSpeed.coerceIn(0.5, 4.0)
        } else {
            1.5
        }

        val buffers = LinkedHashMap<String, Int>()
        (plan.opt("bufferDaysBySubject") as? JSONObject)?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = (obj.opt(k) as? Number)?.toDouble()
                if (v != null && v.isFinite() && v >= 0.0) {
                    buffers[k] = v.roundToInt().coerceIn(0, 60)
                }
            }
        }

        val leaveDates = mutableListOf<String>()
        (plan.opt("leaveDates") as? JSONArray)?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.opt(i) as? String
                if (DateUtils.isIsoDate(s) && s !in leaveDates) leaveDates.add(s!!)
            }
        }
        leaveDates.sort()

        val rawStart = plan.optString("startDate", "")
        val startDate = if (DateUtils.isIsoDate(rawStart)) rawStart else fallbackStart

        val dayHours = LinkedHashMap<String, Double>()
        (plan.opt("dayHours") as? JSONObject)?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = (obj.opt(k) as? Number)?.toDouble()
                if (DateUtils.isIsoDate(k) && v != null && v.isFinite() && v in 1.0..16.0) {
                    dayHours[k] = v
                }
            }
        }

        val intervalsList = mutableListOf<Int>()
        (plan.opt("revisionIntervals") as? JSONArray)?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = (arr.opt(i) as? Number)?.toInt()
                if (v != null && v >= 1) intervalsList.add(v.coerceAtMost(365))
            }
        }
        val revisionIntervals = if (intervalsList.isEmpty()) RevisionEngine.DEFAULT_INTERVALS else intervalsList

        val rawName = if (plan.isNull("studentName")) "" else plan.optString("studentName", "")
        val studentName = rawName.trim().ifEmpty { "saloni" }

        val offDayLectures = LinkedHashMap<String, String>()
        (plan.opt("offDayLectures") as? JSONObject)?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.opt(k) as? String
                if (DateUtils.isIsoDate(v)) offDayLectures[k] = v!!
            }
        }

        val rawAnchor = if (plan.isNull("backlogAnchor")) null else plan.optString("backlogAnchor", "")
        val backlogAnchor = if (DateUtils.isIsoDate(rawAnchor)) rawAnchor else null

        val bufferCountsOffDays = if (plan.has("bufferCountsOffDays")) {
            plan.optBoolean("bufferCountsOffDays", true)
        } else {
            true
        }

        return PlanConfig(
            subjectOrder = subjectOrder,
            topicOrder = topicOrder,
            dailyHours = dailyHours,
            studyDays = studyDays,
            playbackSpeed = playbackSpeed,
            bufferDaysBySubject = buffers,
            leaveDates = leaveDates,
            startDate = startDate,
            dayHours = dayHours,
            bufferCountsOffDays = bufferCountsOffDays,
            revisionIntervals = revisionIntervals,
            studentName = studentName,
            offDayLectures = offDayLectures,
            backlogAnchor = backlogAnchor
        )
    }

    fun summarize(payload: ExportPayload): BackupSummary {
        var lectures = 0
        for (s in payload.curriculum) {
            for (t in s.topics) lectures += t.lectures.size
        }
        val watched = payload.progress.values.count { it.lectureWatched }
        return BackupSummary(
            subjects = payload.curriculum.size,
            lectures = lectures,
            progressEntries = payload.progress.size,
            watched = watched,
            revisionItems = payload.revision.size,
            exportedAt = payload.exportedAt.takeIf { it.isNotBlank() }
        )
    }

    fun encodeCurriculum(curriculum: List<Subject>): JSONArray = JSONArray().apply {
        for (subject in curriculum) {
            put(
                JSONObject().apply {
                    put("id", subject.id)
                    put("name", subject.name)
                    put("instructor", subject.instructor)
                    put("topics", JSONArray().apply {
                        for (topic in subject.topics) {
                            put(
                                JSONObject().apply {
                                    put("id", topic.id)
                                    put("name", topic.name)
                                    put("lectures", JSONArray().apply {
                                        for (lec in topic.lectures) {
                                            put(
                                                JSONObject().apply {
                                                    put("id", lec.id)
                                                    put("name", lec.name)
                                                    put("durationSec", lec.durationSec)
                                                }
                                            )
                                        }
                                    })
                                }
                            )
                        }
                    })
                }
            )
        }
    }

    fun encodePlanConfig(plan: PlanConfig): JSONObject = JSONObject().apply {
        put("subjectOrder", JSONArray(plan.subjectOrder))
        put("topicOrder", JSONObject().apply {
            for ((k, v) in plan.topicOrder) put(k, JSONArray(v))
        })
        put("dailyHours", plan.dailyHours)
        put("studyDays", JSONArray(plan.studyDays))
        put("playbackSpeed", plan.playbackSpeed)
        put("bufferDaysBySubject", JSONObject().apply {
            for ((k, v) in plan.bufferDaysBySubject) put(k, v)
        })
        put("leaveDates", JSONArray(plan.leaveDates))
        put("startDate", plan.startDate)
        put("dayHours", JSONObject().apply {
            for ((k, v) in plan.dayHours) put(k, v)
        })
        put("bufferCountsOffDays", plan.bufferCountsOffDays)
        put("revisionIntervals", JSONArray(plan.revisionIntervals))
        put("studentName", plan.studentName)
        put("offDayLectures", JSONObject().apply {
            for ((k, v) in plan.offDayLectures) put(k, v)
        })
        put("backlogAnchor", plan.backlogAnchor ?: JSONObject.NULL)
    }

    fun encodeProgress(progress: Map<String, LectureProgress>): JSONObject = JSONObject().apply {
        for ((id, entry) in progress) {
            put(
                id,
                JSONObject().apply {
                    put("lectureId", entry.lectureId)
                    put("lectureWatched", entry.lectureWatched)
                    put("notesDone", entry.notesDone)
                    put("questionsDone", entry.questionsDone)
                    put("completedDate", entry.completedDate ?: JSONObject.NULL)
                    put("preDone", entry.preDone)
                }
            )
        }
    }

    fun encodeRevision(revision: Map<String, RevisionItem>): JSONObject = JSONObject().apply {
        for ((id, item) in revision) {
            put(
                id,
                JSONObject().apply {
                    put("lectureId", item.lectureId)
                    put("intervalStage", item.intervalStage)
                    put("nextDueDate", item.nextDueDate)
                    put("history", JSONArray().apply {
                        for (h in item.history) {
                            put(
                                JSONObject().apply {
                                    put("date", h.date)
                                    put("result", if (h.result == RevisionResult.SKIPPED) "skipped" else "done")
                                }
                            )
                        }
                    })
                }
            )
        }
    }
}
