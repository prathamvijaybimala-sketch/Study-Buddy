package com.studybuddy.app

import com.studybuddy.app.data.BackupCodec
import com.studybuddy.app.data.BackupValidationResult
import com.studybuddy.app.domain.Lecture
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.RevisionHistoryEntry
import com.studybuddy.app.domain.RevisionItem
import com.studybuddy.app.domain.RevisionResult
import com.studybuddy.app.domain.Subject
import com.studybuddy.app.domain.Topic
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun fullBackupRoundTripsWithoutLoss() {
        val curriculum = listOf(
            Subject(
                id = "chn",
                name = "Community Health Nursing",
                instructor = "Dr Neha",
                topics = listOf(
                    Topic("chn__intro", "Intro", listOf(Lecture("chn__intro__p1", "Part 1", 2700)))
                )
            )
        )
        val plan = PlanConfig(
            subjectOrder = listOf("chn"),
            dailyHours = 4.0,
            playbackSpeed = 1.5,
            studyDays = listOf(1, 2, 3, 4, 5, 6),
            bufferDaysBySubject = mapOf("chn" to 4),
            leaveDates = listOf("2026-10-12"),
            startDate = "2026-09-15",
            studentName = "saloni"
        )
        val progress = mapOf(
            "chn__intro__p1" to LectureProgress(
                lectureId = "chn__intro__p1",
                lectureWatched = true,
                notesDone = true,
                questionsDone = true,
                completedDate = "2026-09-15"
            )
        )
        val revision = mapOf(
            "chn__intro__p1" to RevisionItem(
                lectureId = "chn__intro__p1",
                intervalStage = 1,
                nextDueDate = "2026-10-02",
                history = listOf(RevisionHistoryEntry("2026-09-18", RevisionResult.DONE))
            )
        )

        val encoded = BackupCodec.encode(BackupCodec.buildPayload(curriculum, plan, progress, revision))
        val decoded = BackupCodec.decodeAndValidate(encoded)
        assertTrue(decoded is BackupValidationResult.Valid)
        val payload = (decoded as BackupValidationResult.Valid).payload
        assertEquals(curriculum, payload.curriculum)
        assertEquals(plan, payload.planConfig)
        assertEquals(progress, payload.progress)
        assertEquals(revision, payload.revision)
    }

    @Test
    fun importsLegacyNorcetTrackerBackupAndNormalizesMissingFields() {
        val legacyJson = """
            {
              "appVersion": "1.0.0",
              "exportedAt": "2026-09-17T10:00:00Z",
              "curriculum": [
                {
                  "id": "micro",
                  "name": "Microbiology",
                  "instructor": "Dr Rao",
                  "topics": [
                    {
                      "id": "micro__bact",
                      "name": "Bacteriology",
                      "lectures": [
                        { "id": "micro__bact__l1", "name": "Cocci", "durationSec": 2400 }
                      ]
                    }
                  ]
                }
              ],
              "planConfig": {
                "subjectOrder": ["micro"],
                "dailyHours": 3,
                "studyDays": [1, 2, 3, 4, 5, 6],
                "playbackSpeed": 1.5,
                "startDate": "2026-09-15",
                "leaveDates": [],
                "bufferDaysBySubject": { "micro": 3 }
              },
              "progress": {
                "micro__bact__l1": {
                  "lectureId": "micro__bact__l1",
                  "lectureWatched": true,
                  "notesDone": true,
                  "questionsDone": false,
                  "completedDate": "2026-09-15"
                }
              }
            }
        """.trimIndent()

        val result = BackupCodec.decodeAndValidate(legacyJson)
        assertTrue(result is BackupValidationResult.Valid)
        val payload = (result as BackupValidationResult.Valid).payload
        assertEquals("saloni", payload.planConfig.studentName)
        assertEquals(listOf(3, 14, 30), payload.planConfig.revisionIntervals)
        assertTrue(payload.progress["micro__bact__l1"]?.lectureWatched == true)
    }

    @Test
    fun rejectsMalformedBackupsCleanly() {
        assertTrue(BackupCodec.decodeAndValidate("") is BackupValidationResult.Invalid)
        assertTrue(BackupCodec.decodeAndValidate("{}") is BackupValidationResult.Invalid)
        assertTrue(BackupCodec.decodeAndValidate("not json") is BackupValidationResult.Invalid)

        val badPlan = JSONObject("""{"dailyHours": -5, "studyDays": [], "startDate": "bad"}""")
        val repaired = BackupCodec.normalizePlanConfig(badPlan, fallbackStart = "2026-09-15")
        assertEquals(3.0, repaired.dailyHours, 0.001)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), repaired.studyDays)
        assertEquals("2026-09-15", repaired.startDate)
    }
}
