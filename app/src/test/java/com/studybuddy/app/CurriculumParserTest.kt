package com.studybuddy.app

import com.studybuddy.app.domain.CurriculumParseException
import com.studybuddy.app.domain.CurriculumParser
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.ParseWarningKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurriculumParserTest {

    @Test
    fun parseDurationHandlesAllFormatsAndMalformedInputs() {
        assertEquals(5511, DurationUtils.parseDuration("01:31:51"))
        assertEquals(5511, DurationUtils.parseDuration("1:31:51"))
        assertEquals(750, DurationUtils.parseDuration("12:30"))
        assertEquals(4800, DurationUtils.parseDuration("1h 20m"))
        assertEquals(2700, DurationUtils.parseDuration("45m"))
        assertEquals(120, DurationUtils.parseDuration(120))
        assertEquals(0, DurationUtils.parseDuration("n/a"))
        assertEquals(0, DurationUtils.parseDuration(null))
        assertEquals(0, DurationUtils.parseDuration(-5))
    }

    @Test
    fun formatDurationCarriesRounded60mUpToHour() {
        assertEquals("0m", DurationUtils.formatDuration(0))
        assertEquals("59m", DurationUtils.formatDuration(3510))
        assertEquals("1h", DurationUtils.formatDuration(3570))
        assertEquals("1h", DurationUtils.formatDuration(3599))
        assertEquals("1h 32m", DurationUtils.formatDuration(5491))
    }

    @Test
    fun stableIdsSurviveUpstreamLectureInsertions() {
        val v1 = """
            {
              "Anatomy": {
                "instructor": "Dr Verma",
                "topics": [
                  {
                    "topic": "Cell",
                    "subtopics": [
                      { "name": "Intro", "duration": "00:45:00" },
                      { "name": "Organelles", "duration": "00:50:00" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val v2 = """
            {
              "Anatomy": {
                "instructor": "Dr Verma",
                "topics": [
                  {
                    "topic": "Cell",
                    "subtopics": [
                      { "name": "New Orientation", "duration": "00:15:00" },
                      { "name": "Intro", "duration": "00:45:00" },
                      { "name": "Organelles", "duration": "00:50:00" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val ids1 = CurriculumParser.parse(v1).flatMap { s -> s.topics.flatMap { t -> t.lectures.map { it.id } } }.toSet()
        val ids2 = CurriculumParser.parse(v2).flatMap { s -> s.topics.flatMap { t -> t.lectures.map { it.id } } }.toSet()

        assertTrue(ids2.containsAll(ids1))
        assertEquals(ids1.size + 1, ids2.size)
        assertTrue("anatomy__cell__intro" in ids1)
    }

    @Test
    fun badDurationsDefaultTo40MinutesAndDuplicatesGetDistinctIds() {
        val raw = """
            {
              "Microbiology": {
                "instructor": "Dr Rao",
                "topics": [
                  {
                    "topic": "Bacteriology",
                    "subtopics": [
                      { "name": "Cocci", "duration": "n/a" },
                      { "name": "Cocci" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val result = CurriculumParser.parseDetailed(raw)
        val lectures = result.subjects.first().topics.first().lectures
        assertEquals(2, lectures.size)
        assertNotEquals(lectures[0].id, lectures[1].id)
        assertEquals(DurationUtils.DEFAULT_LECTURE_DURATION_SEC, lectures[0].durationSec)
        assertEquals(DurationUtils.DEFAULT_LECTURE_DURATION_SEC, lectures[1].durationSec)
        assertTrue(result.warnings.any { it.kind == ParseWarningKind.BAD_DURATION })
        assertTrue(result.warnings.any { it.kind == ParseWarningKind.DUPLICATE_LECTURE_NAME })
    }

    @Test(expected = CurriculumParseException::class)
    fun rejectsNonObjectRoot() {
        CurriculumParser.parse("[]")
    }
}
