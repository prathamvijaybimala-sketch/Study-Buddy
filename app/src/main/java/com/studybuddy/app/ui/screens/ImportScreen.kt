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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studybuddy.app.domain.CurriculumParseException
import com.studybuddy.app.domain.CurriculumParseResult
import com.studybuddy.app.domain.CurriculumParser
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import kotlinx.coroutines.launch

@Composable
fun ImportScreen(
    state: StudyBuddyUiState,
    externalFileJson: String?,
    onExternalFileConsumed: () -> Unit,
    onPickJsonFile: () -> Unit,
    onLoadDemoRaw: suspend () -> String,
    onCommitImport: (String) -> Unit
) {
    val palette = LocalStudyPalette.current
    val scope = rememberCoroutineScope()

    var rawText by remember { mutableStateOf("") }
    var parsedRaw by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<CurriculumParseResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showWarnings by remember { mutableStateOf(false) }
    var confirmReimport by remember { mutableStateOf(false) }
    var loadingDemo by remember { mutableStateOf(false) }

    fun parseAndPreview(raw: String) {
        error = null
        try {
            val result = CurriculumParser.parseDetailed(raw)
            preview = result
            parsedRaw = raw
            rawText = raw
            showWarnings = false
        } catch (e: CurriculumParseException) {
            preview = null
            parsedRaw = null
            error = e.message ?: "Could not parse JSON."
        } catch (e: Exception) {
            preview = null
            parsedRaw = null
            error = "Could not read file: ${e.message}"
        }
    }

    LaunchedEffect(externalFileJson) {
        if (externalFileJson != null) {
            parseAndPreview(externalFileJson)
            onExternalFileConsumed()
        }
    }

    fun doCommit() {
        val toCommit = parsedRaw ?: return
        onCommitImport(toCommit)
        preview = null
        parsedRaw = null
        rawText = ""
        confirmReimport = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudyCard {
                Text(
                    text = "Import your curriculum",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Load your lecture curriculum JSON from your device or paste it below. Everything stays 100% offline in native SQLite storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickJsonFile,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Choose JSON")
                    }
                    FilledTonalButton(
                        onClick = {
                            if (loadingDemo) return@FilledTonalButton
                            loadingDemo = true
                            scope.launch {
                                try {
                                    parseAndPreview(onLoadDemoRaw())
                                } catch (e: Exception) {
                                    error = "Could not load demo: ${e.message}"
                                } finally {
                                    loadingDemo = false
                                }
                            }
                        },
                        enabled = !loadingDemo,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (loadingDemo) "Loading…" else "Load demo")
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = rawText,
                    onValueChange = {
                        rawText = it
                        if (parsedRaw != null) {
                            parsedRaw = null
                            preview = null
                            error = null
                        }
                    },
                    label = { Text("Or paste curriculum JSON here") },
                    placeholder = { Text("{ \"Community Health Nursing\": { \"topics\": [...] } }") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    maxLines = 8
                )
                if (rawText.isNotBlank() && preview == null) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { parseAndPreview(rawText) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Parse pasted JSON")
                    }
                }

                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.dangerSoft,
                        border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = error!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.dangerText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        val currentPreview = preview
        if (currentPreview != null) {
            item {
                StudyCard(emphasized = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Preview",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${currentPreview.subjects.size} subjects · ${currentPreview.lectureCount} lectures · ${DurationUtils.formatHours(currentPreview.totalSec)}h",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = palette.textSecondary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    for (subject in currentPreview.subjects) {
                        val stats = CurriculumParser.subjectStats(subject)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = subject.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (subject.instructor.isNotBlank()) {
                                    Text(
                                        text = subject.instructor,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textFaint
                                    )
                                }
                            }
                            Text(
                                text = "${DurationUtils.formatHours(stats.totalSec)}h · ${stats.lectureCount} lec",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                color = palette.textSecondary
                            )
                        }
                        HorizontalDivider(color = palette.border)
                    }

                    if (currentPreview.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { showWarnings = !showWarnings }) {
                            Text(
                                text = "${currentPreview.warnings.size} warning(s) - lectures kept, nothing dropped",
                                color = palette.warn
                            )
                        }
                        if (showWarnings) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                currentPreview.warnings.take(25).forEach { w ->
                                    Text(
                                        text = "• ${w.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                if (currentPreview.warnings.size > 25) {
                                    Text(
                                        text = "…and ${currentPreview.warnings.size - 25} more.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textFaint
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (state.hasCurriculum) confirmReimport = true else doCommit()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (state.hasCurriculum) "Re-import & merge" else "Import curriculum")
                        }
                        TextButton(
                            onClick = {
                                preview = null
                                parsedRaw = null
                                rawText = ""
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        } else if (state.hasCurriculum) {
            item {
                StudyCard(quiet = true) {
                    Text(
                        text = "A curriculum with ${state.curriculum.size} subjects is already loaded. Re-importing updates names and durations while preserving every progress record via name-derived lecture IDs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }

    if (confirmReimport) {
        AlertDialog(
            onDismissRequest = { confirmReimport = false },
            title = { Text("Re-import curriculum?") },
            text = {
                Text(
                    "Re-importing updates lecture names and durations while preserving your existing progress by matching stable lecture IDs. Lectures removed from the new file will be pruned from active progress."
                )
            },
            confirmButton = {
                Button(onClick = { doCommit() }) {
                    Text("Re-import & keep progress")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReimport = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
