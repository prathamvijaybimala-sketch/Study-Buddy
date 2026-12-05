package com.studybuddy.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.ScheduleEngine
import com.studybuddy.app.domain.StatsCalculator
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.EmptyStateCard
import com.studybuddy.app.ui.components.PillBadge
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.components.StudyProgressBar
import com.studybuddy.app.ui.components.SubjectDot
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import com.studybuddy.app.ui.theme.subjectComposeColors

private data class BulkConfirm(
    val subjectName: String,
    val markPreDone: Boolean,
    val ids: List<String>
)

/**
 * Syllabus & Pre-Done Manager (modernized evolution of v1's "Mark done" tab).
 *
 * Fixes v1's progress/checkbox confusion:
 *  - Shows explicit counts for "watched in-app" vs "pre-done".
 *  - Lets you mark whole chapters or single lectures as completed BEFORE the app
 *    (recalculating the finish date without them).
 *  - Reorder chapters reliably with native Up/Down controls (zero WebView drag lag).
 */
@Composable
fun SyllabusScreen(
    state: StudyBuddyUiState,
    onMarkPreDone: (List<String>, Boolean) -> Unit,
    onMoveTopic: (String, Int, Int) -> Unit
) {
    val palette = LocalStudyPalette.current
    var openSubjectId by remember { mutableStateOf<String?>(null) }
    var openTopicIds by remember { mutableStateOf(setOf<String>()) }
    var bulkConfirm by remember { mutableStateOf<BulkConfirm?>(null) }

    val subjects = remember(state.curriculum, state.planConfig.subjectOrder) {
        val byId = state.curriculum.associateBy { it.id }
        state.planConfig.subjectOrder.mapNotNull { byId[it] }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            StudyCard(quiet = true) {
                Text(
                    text = "Syllabus & pre-done chapters",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tick chapters or lectures you finished BEFORE using Study Buddy - your schedule recalculates without them. Use ↑ / ↓ to change chapter study order.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textFaint
                )
            }
        }

        if (subjects.isEmpty()) {
            item(key = "empty") {
                StudyCard {
                    EmptyStateCard(
                        emoji = "📚",
                        title = "No subjects in your plan",
                        body = "Open Plan from the top menu to include subjects."
                    )
                }
            }
        }

        items(
            items = subjects,
            key = { it.id }
        ) { subject ->
            val stats = StatsCalculator.subjectProgress(subject, state.progress, state.planConfig.playbackSpeed)
            val isOpen = openSubjectId == subject.id
            val color = subjectComposeColors(subject.id, palette.isDark)
            val orderedTopics = ScheduleEngine.orderedTopics(subject, state.planConfig.topicOrder)

            val allIds = subject.topics.flatMap { t -> t.lectures.map { it.id } }
            val preDoneIds = allIds.filter { state.progress[it]?.preDone == true }
            val notPreDoneIds = allIds.filter { state.progress[it]?.preDone != true }

            StudyCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openSubjectId = if (isOpen) null else subject.id }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SubjectDot(color = color.base)
                        Text(
                            text = subject.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${stats.watched}/${stats.totalLectures}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                            color = palette.textSecondary
                        )
                        Icon(
                            imageVector = if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Expand subject",
                            tint = palette.textFaint
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    StudyProgressBar(
                        value = stats.watched,
                        max = stats.totalLectures.coerceAtLeast(1),
                        isSuccess = stats.totalLectures > 0 && stats.watched == stats.totalLectures
                    )
                    if (stats.inAppWatchedCount > 0 || stats.preDoneCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${stats.inAppWatchedCount} watched in-app · ${stats.preDoneCount} pre-done",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = palette.textFaint
                        )
                    }
                }

                AnimatedVisibility(visible = isOpen) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        HorizontalDivider(color = palette.border)
                        orderedTopics.forEachIndexed { topicIndex, topic ->
                            val lecIds = topic.lectures.map { it.id }
                            val watchedCount = lecIds.count { state.progress[it]?.lectureWatched == true }
                            val allPreDone = lecIds.isNotEmpty() && lecIds.all { state.progress[it]?.preDone == true }
                            val topicOpen = topic.id in openTopicIds

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        openTopicIds = if (topicOpen) openTopicIds - topic.id else openTopicIds + topic.id
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = allPreDone,
                                    onCheckedChange = { checked -> onMarkPreDone(lecIds, checked) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = palette.ok,
                                        uncheckedColor = palette.borderStrong,
                                        checkmarkColor = if (palette.isDark) Color(0xFF08120D) else Color.White
                                    )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = topic.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (allPreDone) palette.textPrimary else palette.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$watchedCount/${lecIds.size} done",
                                        style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                        color = palette.textFaint
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveTopic(subject.id, topicIndex, topicIndex - 1) },
                                    enabled = topicIndex > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Move chapter up",
                                        tint = if (topicIndex > 0) palette.textSecondary else palette.borderStrong
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveTopic(subject.id, topicIndex, topicIndex + 1) },
                                    enabled = topicIndex < orderedTopics.lastIndex,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Move chapter down",
                                        tint = if (topicIndex < orderedTopics.lastIndex) palette.textSecondary else palette.borderStrong
                                    )
                                }
                            }

                            AnimatedVisibility(visible = topicOpen) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 28.dp, bottom = 6.dp)
                                ) {
                                    for (lec in topic.lectures) {
                                        val p = state.progress[lec.id]
                                        val isPreDone = p?.preDone == true
                                        val isInApp = p?.lectureWatched == true && !isPreDone
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onMarkPreDone(listOf(lec.id), !isPreDone) }
                                                .padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = isPreDone,
                                                onCheckedChange = { checked -> onMarkPreDone(listOf(lec.id), checked) },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = palette.ok,
                                                    uncheckedColor = palette.borderStrong,
                                                    checkmarkColor = if (palette.isDark) Color(0xFF08120D) else Color.White
                                                )
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = lec.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.textPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = DurationUtils.formatDuration(lec.durationSec),
                                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                                    color = palette.textFaint
                                                )
                                            }
                                            if (isInApp) {
                                                Spacer(Modifier.width(6.dp))
                                                PillBadge(
                                                    text = "in-app",
                                                    containerColor = palette.accentSoft,
                                                    contentColor = palette.accentText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (notPreDoneIds.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        bulkConfirm = BulkConfirm(
                                            subjectName = subject.name,
                                            markPreDone = true,
                                            ids = notPreDoneIds
                                        )
                                    }
                                ) {
                                    Text("Mark whole subject pre-done")
                                }
                            }
                            if (preDoneIds.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        bulkConfirm = BulkConfirm(
                                            subjectName = subject.name,
                                            markPreDone = false,
                                            ids = preDoneIds
                                        )
                                    }
                                ) {
                                    Text("Put ${preDoneIds.size} back")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val confirm = bulkConfirm
    if (confirm != null) {
        AlertDialog(
            onDismissRequest = { bulkConfirm = null },
            title = {
                Text(if (confirm.markPreDone) "Mark ${confirm.subjectName} pre-done?" else "Put ${confirm.subjectName} back?")
            },
            text = {
                Text(
                    if (confirm.markPreDone) {
                        "${confirm.ids.size} lecture(s) will be marked as completed before using Study Buddy. Your schedule recalculates without them, moving your finish date earlier."
                    } else {
                        "${confirm.ids.size} lecture(s) will return to your active study schedule."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkPreDone(confirm.ids, confirm.markPreDone)
                        bulkConfirm = null
                    }
                ) {
                    Text(if (confirm.markPreDone) "Mark ${confirm.ids.size} pre-done" else "Put back")
                }
            },
            dismissButton = {
                TextButton(onClick = { bulkConfirm = null }) { Text("Cancel") }
            }
        )
    }
}
