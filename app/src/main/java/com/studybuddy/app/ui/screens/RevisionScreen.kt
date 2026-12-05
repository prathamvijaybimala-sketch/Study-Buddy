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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.RevisionEngine
import com.studybuddy.app.domain.RevisionResult
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.EmptyStateCard
import com.studybuddy.app.ui.components.PillBadge
import com.studybuddy.app.ui.components.StatTile
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import kotlin.math.max

@Composable
fun RevisionScreen(
    state: StudyBuddyUiState,
    onReviewLecture: (String) -> Unit,
    onSkipLecture: (String) -> Unit,
    onDropLecture: (String) -> Unit,
    onSetIntervals: (List<Int>) -> Unit,
    onToggleTopicQuestions: (String, Boolean) -> Unit
) {
    val palette = LocalStudyPalette.current
    var showIntervals by remember { mutableStateOf(false) }

    val intervals = state.planConfig.revisionIntervals
    val due = state.dueRevisions
    val upcoming = remember(state.revision, state.today) {
        RevisionEngine.upcomingRevisions(state.revision, state.today, limit = 30)
    }
    val onFinal = remember(state.revision, intervals) {
        state.revision.values.count { it.intervalStage >= intervals.lastIndex }
    }

    data class QuestionTopicItem(
        val topicId: String,
        val topicName: String,
        val watchedCount: Int,
        val totalCount: Int,
        val allDone: Boolean
    )

    data class QuestionSubjectGroup(
        val subjectId: String,
        val subjectName: String,
        val topics: List<QuestionTopicItem>
    )

    val questionGroups = remember(state.curriculum, state.progress, state.scheduleByLecture, state.planConfig.subjectOrder) {
        val included = state.planConfig.subjectOrder.toSet()
        val out = mutableListOf<QuestionSubjectGroup>()
        for (subject in state.curriculum) {
            if (subject.id !in included) continue
            val rows = mutableListOf<QuestionTopicItem>()
            for (topic in subject.topics) {
                val ids = topic.lectures.map { it.id }
                val watchedCount = ids.count { state.progress[it]?.lectureWatched == true }
                val activeIds = RevisionEngine.topicActiveLectureIds(topic, state.scheduleByLecture, state.progress)
                val anyQ = activeIds.any { state.progress[it]?.questionsDone == true }
                if (watchedCount == 0 && !anyQ) continue
                val allQ = activeIds.isNotEmpty() && activeIds.all { state.progress[it]?.questionsDone == true }
                rows.add(
                    QuestionTopicItem(
                        topicId = topic.id,
                        topicName = topic.name,
                        watchedCount = watchedCount,
                        totalCount = ids.size,
                        allDone = allQ
                    )
                )
            }
            if (rows.isNotEmpty()) {
                out.add(QuestionSubjectGroup(subject.id, subject.name, rows))
            }
        }
        out
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = due.size.toString(),
                    label = "Due today",
                    valueColor = if (due.isNotEmpty()) palette.warn else null,
                    flat = true,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = upcoming.size.toString(),
                    label = "Scheduled",
                    flat = true,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = onFinal.toString(),
                    label = "Repeat loop",
                    flat = true,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = state.revision.size.toString(),
                    label = "In queue",
                    flat = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "due_header") {
            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Due for revision",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    TextButton(onClick = { showIntervals = !showIntervals }) {
                        Text(if (showIntervals) "Hide intervals" else "Intervals")
                    }
                }

                AnimatedVisibility(visible = showIntervals) {
                    Column(modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)) {
                        Text(
                            text = "Spaced-repetition intervals (days)",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            intervals.forEachIndexed { idx, days ->
                                OutlinedTextField(
                                    value = days.toString(),
                                    onValueChange = { raw ->
                                        val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                                        if (parsed != null && parsed >= 1) {
                                            val next = intervals.toMutableList()
                                            next[idx] = parsed.coerceAtMost(365)
                                            onSetIntervals(next)
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            IconButton(
                                onClick = { if (intervals.size > 1) onSetIntervals(intervals.dropLast(1)) },
                                enabled = intervals.size > 1
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Remove interval")
                            }
                            IconButton(
                                onClick = {
                                    val nextVal = (intervals.lastOrNull() ?: 30) * 2
                                    onSetIntervals(intervals + nextVal.coerceAtMost(365))
                                },
                                enabled = intervals.size < 6
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add interval")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "A lecture enters the queue ${intervals.firstOrNull() ?: 3} days after watched + notes + MCQs are all done. Past the last interval it loops forever.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textFaint
                        )
                    }
                }

                if (due.isEmpty()) {
                    EmptyStateCard(
                        emoji = "🎉",
                        title = "Nothing due right now",
                        body = "Watch lectures on Today, then tick off their topic's MCQs below to schedule automatic spaced-repetition reviews."
                    )
                }
            }
        }

        items(
            items = due,
            key = { "due_${it.lectureId}" }
        ) { item ->
            val ref = state.lectureIndex[item.lectureId]
            val overdue = max(0, DateUtils.diffDays(item.nextDueDate, state.today))
            val reviewedCount = item.history.count { it.result == RevisionResult.DONE }

            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ref?.lecture?.name ?: item.lectureId,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                append(ref?.subject?.name ?: "Unknown subject")
                                if (ref != null) {
                                    append(" · ")
                                    append(ref.topic.name)
                                    append(" · ")
                                    append(DurationUtils.formatDuration(ref.lecture.durationSec))
                                }
                            },
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = palette.textFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PillBadge(
                        text = RevisionEngine.stageLabel(item.intervalStage, intervals),
                        containerColor = palette.accentSoft,
                        contentColor = palette.accentText
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PillBadge(
                        text = if (overdue > 0) "${overdue}d overdue" else "due today",
                        containerColor = if (overdue > 0) palette.warnSoft else palette.surfaceElevated,
                        contentColor = if (overdue > 0) palette.warn else palette.textSecondary
                    )
                    Text(
                        text = "reviewed ${reviewedCount}×",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textFaint
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onReviewLecture(item.lectureId) }) {
                        Text("Reviewed")
                    }
                    OutlinedButton(onClick = { onSkipLecture(item.lectureId) }) {
                        Text("Skip +1d")
                    }
                    TextButton(onClick = { onDropLecture(item.lectureId) }) {
                        Text("Drop", color = palette.textFaint)
                    }
                }
            }
        }

        // Questions by topic (MCQs)
        item(key = "questions_card") {
            StudyCard {
                Text(
                    text = "Questions by topic (MCQs)",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Complete a topic's MCQs, then tick it here. Its watched lectures automatically enter the revision queue.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textFaint
                )
                Spacer(Modifier.height(10.dp))

                if (questionGroups.isEmpty()) {
                    Text(
                        text = "Topics appear here once you start watching lectures.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                } else {
                    questionGroups.forEachIndexed { sIdx, group ->
                        Text(
                            text = group.subjectName,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentText,
                            modifier = Modifier.padding(top = if (sIdx == 0) 0.dp else 10.dp, bottom = 4.dp)
                        )
                        for (topic in group.topics) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onToggleTopicQuestions(topic.topicId, !topic.allDone) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = topic.allDone,
                                    onCheckedChange = { onToggleTopicQuestions(topic.topicId, it) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = palette.ok,
                                        uncheckedColor = palette.borderStrong,
                                        checkmarkColor = if (palette.isDark) Color(0xFF08120D) else Color.White
                                    )
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = topic.topicName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (topic.allDone) palette.textPrimary else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${topic.watchedCount}/${topic.totalCount}",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                    color = palette.textFaint
                                )
                            }
                        }
                    }
                }
            }
        }

        if (upcoming.isNotEmpty()) {
            item(key = "upcoming_card") {
                StudyCard {
                    Text(
                        text = "Coming up",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    upcoming.forEachIndexed { idx, item ->
                        val ref = state.lectureIndex[item.lectureId]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ref?.lecture?.name ?: item.lectureId,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ref?.subject?.name ?: "Unknown"} · ${RevisionEngine.stageLabel(item.intervalStage, intervals)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textFaint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PillBadge(
                                text = DateUtils.formatDate(item.nextDueDate, false),
                                containerColor = palette.surfaceElevated,
                                contentColor = palette.textSecondary
                            )
                        }
                        if (idx < upcoming.lastIndex) HorizontalDivider(color = palette.border)
                    }
                }
            }
        }
    }
}
