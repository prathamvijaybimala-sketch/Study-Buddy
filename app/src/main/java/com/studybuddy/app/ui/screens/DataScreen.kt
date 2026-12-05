package com.studybuddy.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.studybuddy.app.data.BackupCodec
import com.studybuddy.app.data.BackupValidationResult
import com.studybuddy.app.domain.CurriculumParser
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.ExportPayload
import com.studybuddy.app.ui.AppRoute
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.StatTile
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.theme.LocalStudyPalette

@Composable
fun DataScreen(
    state: StudyBuddyUiState,
    importedBackupRaw: String?,
    onImportedBackupConsumed: () -> Unit,
    onExportSaveFile: () -> Unit,
    onExportShareSheet: () -> Unit,
    onPickRestoreFile: () -> Unit,
    onValidateBackup: (String) -> BackupValidationResult,
    onRestoreBackup: (ExportPayload) -> Unit,
    onRemovePlanLock: () -> Unit,
    onEraseAll: () -> Unit,
    onNavigate: (AppRoute) -> Unit
) {
    val palette = LocalStudyPalette.current
    var pendingRestore by remember { mutableStateOf<ExportPayload?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var confirmErase by remember { mutableStateOf(false) }

    LaunchedEffect(importedBackupRaw) {
        if (importedBackupRaw != null) {
            when (val res = onValidateBackup(importedBackupRaw)) {
                is BackupValidationResult.Valid -> {
                    restoreError = null
                    pendingRestore = res.payload
                }
                is BackupValidationResult.Invalid -> {
                    pendingRestore = null
                    restoreError = res.error
                }
            }
            onImportedBackupConsumed()
        }
    }

    val totalLectures = remember(state.curriculum) {
        state.curriculum.sumOf { CurriculumParser.subjectStats(it).lectureCount }
    }
    val totalSec = remember(state.curriculum) {
        state.curriculum.sumOf { CurriculumParser.subjectStats(it).totalSec }
    }
    val watchedCount = remember(state.progress, state.lectureIndex) {
        state.progress.entries.count { (id, p) -> p.lectureWatched && state.lectureIndex.containsKey(id) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "stats") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatTile(state.curriculum.size.toString(), "Subjects", modifier = Modifier.weight(1f))
                    StatTile(totalLectures.toString(), "Lectures", modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatTile("${DurationUtils.formatHours(totalSec)}h", "Total hrs", modifier = Modifier.weight(1f))
                    StatTile(watchedCount.toString(), "Watched", modifier = Modifier.weight(1f))
                }
            }
        }

        item(key = "backup") {
            StudyCard {
                Text(
                    text = "Backup & restore",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Every tick saves instantly to local SQLite. Export one JSON file to move devices or back up to Drive / WhatsApp. Also imports legacy NORCET Tracker backup files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportShareSheet,
                        enabled = state.hasCurriculum,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Share JSON")
                    }
                    FilledTonalButton(
                        onClick = onExportSaveFile,
                        enabled = state.hasCurriculum,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save file")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onPickRestoreFile,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Import backup JSON")
                }

                if (restoreError != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.dangerSoft,
                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = restoreError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.dangerText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        item(key = "current_plan") {
            StudyCard(quiet = true) {
                Text(
                    text = "Current plan",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                val finishStr = state.planStats.finishDate?.let { " → ${DateUtils.formatDateLong(it)}" } ?: ""
                Text(
                    text = "Start ${DateUtils.formatDateLong(state.planConfig.startDate)}$finishStr",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Text(
                    text = "${state.planConfig.dailyHours}h/day · ${state.planConfig.studyDays.size} days/wk · ${state.planConfig.playbackSpeed}× · ${state.planConfig.leaveDates.size} leave · ${state.revision.size} in revision",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textFaint
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate(AppRoute.PLAN) }) {
                        Text("Edit order & pace")
                    }
                    OutlinedButton(onClick = { onNavigate(AppRoute.IMPORT) }) {
                        Text("Re-import curriculum")
                    }
                }
            }
        }

        item(key = "danger") {
            StudyCard(quiet = true) {
                Text(
                    text = "Danger zone",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.danger
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Clears curriculum, plan, progress, and revision queue from this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { confirmErase = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.dangerSoft,
                            contentColor = palette.danger
                        )
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Erase all data")
                    }
                    if (state.settings.planLockHash != null) {
                        OutlinedButton(onClick = onRemovePlanLock) {
                            Text("Remove plan lock")
                        }
                    }
                }
            }
        }
    }

    val payload = pendingRestore
    if (payload != null) {
        val summary = BackupCodec.summarize(payload)
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "This will restore ${summary.watched} watched lecture(s) across ${summary.subjects} subject(s) (${summary.lectures} total lectures, ${summary.revisionItems} revision items), overwriting everything currently on this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackup(payload)
                        pendingRestore = null
                    }
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Erase all local data?") },
            text = {
                Text(
                    "This permanently deletes ${state.curriculum.size} subject(s), ${state.progress.size} progress records, and ${state.revision.size} revision items from this device unless you exported a backup first."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmErase = false
                        onEraseAll()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = androidx.compose.ui.graphics.Color.White
                    )
                ) { Text("Erase everything") }
            },
            dismissButton = {
                TextButton(onClick = { confirmErase = false }) { Text("Keep my data") }
            }
        )
    }
}
