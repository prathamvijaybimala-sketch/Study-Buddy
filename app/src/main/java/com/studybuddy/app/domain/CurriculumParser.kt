package com.studybuddy.app.domain

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class ParseWarningKind {
    BAD_DURATION,
    EMPTY_SUBJECT,
    EMPTY_TOPIC,
    MISSING_NAME,
    DUPLICATE_LECTURE_NAME
}

data class ParseWarning(
    val kind: ParseWarningKind,
    val message: String,
    val subject: String? = null,
    val topic: String? = null,
    val lecture: String? = null
)

data class CurriculumParseResult(
    val subjects: List<Subject>,
    val warnings: List<ParseWarning>,
    val lectureCount: Int,
    val totalSec: Int
)

data class SubjectStats(
    val lectureCount: Int,
    val totalSec: Int
)

class CurriculumParseException(message: String) : IllegalArgumentException(message)

/**
 * Pure JSON parser for lecture curricula.
 * Repairs missing/malformed fields with warnings instead of dropping lectures.
 */
object CurriculumParser {

    fun parse(raw: String): List<Subject> = parseDetailed(raw).subjects

    fun parseDetailed(raw: String): CurriculumParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            throw CurriculumParseException("The file is empty.")
        }
        val root: JSONObject = try {
            if (!trimmed.startsWith("{")) {
                throw CurriculumParseException(
                    "Expected a JSON object whose keys are subject names, e.g. { \"Anatomy\": { \"topics\": [...] } }."
                )
            }
            JSONObject(trimmed)
        } catch (e: CurriculumParseException) {
            throw e
        } catch (e: JSONException) {
            throw CurriculumParseException("That is not valid JSON: ${e.message}")
        }

        val warnings = mutableListOf<ParseWarning>()
        val subjectIds = IdGenerator.createFactory()
        val subjects = mutableListOf<Subject>()
        var lectureCount = 0
        var totalSec = 0

        val keys = root.keys()
        while (keys.hasNext()) {
            val rawSubjectName = keys.next()
            val subjectName = rawSubjectName.trim()
            if (subjectName.isEmpty()) {
                warnings.add(ParseWarning(ParseWarningKind.MISSING_NAME, "Skipped an entry with a blank subject name."))
                continue
            }

            val subjectId = subjectIds(IdGenerator.slugify(subjectName))
            val rawSubjectObj = root.opt(rawSubjectName)
            val subjectBody = rawSubjectObj as? JSONObject
            if (subjectBody == null) {
                warnings.add(
                    ParseWarning(
                        ParseWarningKind.MISSING_NAME,
                        "\"$subjectName\" is not an object; imported as an empty subject.",
                        subject = subjectName
                    )
                )
            }

            val rawTopics = subjectBody?.opt("topics") as? JSONArray
            if (subjectBody != null && rawTopics == null && subjectBody.length() > 0) {
                warnings.add(
                    ParseWarning(
                        ParseWarningKind.EMPTY_SUBJECT,
                        "\"$subjectName\" has no \"topics\" array; imported with 0 lectures.",
                        subject = subjectName
                    )
                )
            }

            val topicIds = IdGenerator.createFactory()
            val topics = mutableListOf<Topic>()

            if (rawTopics != null) {
                for (topicIndex in 0 until rawTopics.length()) {
                    val rawTopic = rawTopics.opt(topicIndex) as? JSONObject
                    if (rawTopic == null) {
                        warnings.add(
                            ParseWarning(
                                ParseWarningKind.MISSING_NAME,
                                "Skipped topic #${topicIndex + 1} of \"$subjectName\" - not an object.",
                                subject = subjectName
                            )
                        )
                        continue
                    }

                    val topicName = nonBlankString(rawTopic.opt("topic"), rawTopic.opt("name"))
                        ?: "Topic ${topicIndex + 1}"
                    val topicId = topicIds("${subjectId}__${IdGenerator.slugify(topicName)}")
                    val rawSubtopics = rawTopic.opt("subtopics") as? JSONArray
                    if (rawSubtopics == null || rawSubtopics.length() == 0) {
                        warnings.add(
                            ParseWarning(
                                ParseWarningKind.EMPTY_TOPIC,
                                "\"$topicName\" has no lectures.",
                                subject = subjectName,
                                topic = topicName
                            )
                        )
                    }

                    val lectureIds = IdGenerator.createFactory()
                    val lectures = mutableListOf<Lecture>()

                    if (rawSubtopics != null) {
                        for (lectureIndex in 0 until rawSubtopics.length()) {
                            val rawLecture = rawSubtopics.opt(lectureIndex) as? JSONObject
                            if (rawLecture == null) {
                                warnings.add(
                                    ParseWarning(
                                        ParseWarningKind.MISSING_NAME,
                                        "Skipped lecture #${lectureIndex + 1} of \"$topicName\" - not an object.",
                                        subject = subjectName,
                                        topic = topicName
                                    )
                                )
                                continue
                            }

                            val lectureName = nonBlankString(rawLecture.opt("name"), rawLecture.opt("title"))
                                ?: "Lecture ${lectureIndex + 1}"
                            val key = "${topicId}__${IdGenerator.slugify(lectureName)}"
                            val id = lectureIds(key)
                            if (id != key) {
                                warnings.add(
                                    ParseWarning(
                                        ParseWarningKind.DUPLICATE_LECTURE_NAME,
                                        "Duplicate lecture name \"$lectureName\" in \"$topicName\" - kept both with distinct IDs.",
                                        subject = subjectName,
                                        topic = topicName,
                                        lecture = lectureName
                                    )
                                )
                            }

                            val rawDur = if (rawLecture.isNull("duration")) null else rawLecture.opt("duration")
                            val parsed = DurationUtils.parseDuration(rawDur)
                            val durationSec = if (parsed > 0) parsed else DurationUtils.DEFAULT_LECTURE_DURATION_SEC
                            if (parsed <= 0) {
                                warnings.add(
                                    ParseWarning(
                                        ParseWarningKind.BAD_DURATION,
                                        "\"$lectureName\" has a missing or unreadable duration ($rawDur); using the 40-minute default.",
                                        subject = subjectName,
                                        topic = topicName,
                                        lecture = lectureName
                                    )
                                )
                            }

                            lectures.add(Lecture(id = id, name = lectureName, durationSec = durationSec))
                            lectureCount += 1
                            totalSec += durationSec
                        }
                    }

                    topics.add(Topic(id = topicId, name = topicName, lectures = lectures))
                }
            }

            if (topics.isEmpty()) {
                warnings.add(
                    ParseWarning(
                        ParseWarningKind.EMPTY_SUBJECT,
                        "\"$subjectName\" has no topics.",
                        subject = subjectName
                    )
                )
            }

            val instructor = nonBlankString(subjectBody?.opt("instructor")) ?: ""
            subjects.add(Subject(id = subjectId, name = subjectName, instructor = instructor, topics = topics))
        }

        if (subjects.isEmpty()) {
            throw CurriculumParseException("No subjects found in that JSON.")
        }

        return CurriculumParseResult(
            subjects = subjects,
            warnings = warnings,
            lectureCount = lectureCount,
            totalSec = totalSec
        )
    }

    fun subjectStats(subject: Subject): SubjectStats {
        var count = 0
        var total = 0
        for (topic in subject.topics) {
            count += topic.lectures.size
            for (lecture in topic.lectures) total += lecture.durationSec
        }
        return SubjectStats(count, total)
    }

    fun buildLectureIndex(subjects: List<Subject>): Map<String, LectureRef> {
        val index = LinkedHashMap<String, LectureRef>()
        for (subject in subjects) {
            var flat = 0
            val total = subject.topics.sumOf { it.lectures.size }
            for (topic in subject.topics) {
                for (lecture in topic.lectures) {
                    index[lecture.id] = LectureRef(
                        lecture = lecture,
                        topic = topic,
                        subject = subject,
                        indexInSubject = flat++,
                        subjectLectureCount = total
                    )
                }
            }
        }
        return index
    }

    private fun nonBlankString(vararg values: Any?): String? {
        for (v in values) {
            if (v is String && v.isNotBlank()) return v.trim()
        }
        return null
    }
}
