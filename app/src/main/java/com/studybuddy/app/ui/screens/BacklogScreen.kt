package com.studybuddy.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.ScheduleEngine
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.EmptyStateCard
import com.studybuddy.app.ui.components.PillBadge
import com.studybuddy.app.ui.components.StatTile
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle

@Composable
fun BacklogScreen(
    state: StudyBuddyUiState,
    onParkOnOffDay: (String) -> Unit,
    onReturnFromOffDay: (String) -> Unit,
    onShiftSchedule: () -> Unit
) {
    val palette = LocalStudyPalette.current
    var confirmShift by remember { mutableStateOf(false) }

    val offDay = remember(state.today, state.planConfig) {
        ScheduleEngine.nextOffDayOnOrAfter(state.today, state.planConfig)
    }

    val parked = remember(state.planConfig.offDayLectures, state.lectureIndex, state.progress) {
        state.planConfig.offDayLectures.entries
            .filter { (id, _) -> state.lectureIndex.containsKey(id) && state.progress[id]?.lectureWatched != true }
            .sortedBy { it.value }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    value = state.missedLectures.size.toString(),
                    label = "Missed",
                    valueColor = if (state.missedLectures.isNotEmpty()) palette.warn else null,
                    flat = true,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = parked.size.toString(),
                    label = "Parked on off day",
                    flat = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "missed_header") {
            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Missed lectures",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    if (state.missedLectures.isNotEmpty()) {
                        TextButton(onClick = { confirmShift = true }) {
                            Text("Shift all")
                        }
                    }
                }

                if (state.missedLectures.isEmpty()) {
                    EmptyStateCard(
                        emoji = "🎯",
                        title = "Nothing missed",
                        body = "You are all caught up. If a scheduled lecture passes unwatched, you can park it on an off day or shift the schedule here."
                    )
                } else {
                    Text(
                        text = if (offDay != null) {
                            "Park individual lectures onto ${DateUtils.formatDate(offDay)} without moving the rest of the plan, or shift the whole remaining schedule from today."
                        } else {
                            "Your plan studies every weekday. Use Shift Schedule to re-spread missed lectures from today."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textFaint
                    )
                }
            }
        }

        items(
            items = state.missedLectures,
            key = { "missed_${it.lectureId}" }
        ) { item ->
            val ref = state.lectureIndex[item.lectureId] ?: return@items
            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ref.lecture.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${ref.subject.name} · ${ref.topic.name} · ${DurationUtils.formatDuration(ref.lecture.durationSec)}",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = palette.textFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PillBadge(
                        text = if (item.originalDate.isNotEmpty()) "was ${DateUtils.formatDate(item.originalDate, false)}" else "dropped",
                        containerColor = palette.warnSoft,
                        contentColor = palette.warn
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (offDay != null) {
                        Button(onClick = { onParkOnOffDay(item.lectureId) }) {
                            Text("To ${DateUtils.formatDate(offDay, false)}")
                        }
                    }
                    OutlinedButton(onClick = { confirmShift = true }) {
                        Text("Shift schedule")
                    }
                }
            }
        }

        if (parked.isNotEmpty()) {
            item(key = "parked_card") {
                StudyCard {
                    Text(
                        text = "Waiting on off days",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "These lectures will appear automatically on the Today screen on their parked date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textFaint
                    )
                    Spacer(Modifier.height(10.dp))
                    parked.forEachIndexed { idx, (id, date) ->
                        val ref = state.lectureIndex[id] ?: return@forEachIndexed
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ref.lecture.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = ref.subject.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textFaint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PillBadge(
                                text = DateUtils.formatDate(date, false),
                                containerColor = palette.accentSoft,
                                contentColor = palette.accentText
                            )
                            TextButton(onClick = { onReturnFromOffDay(id) }) {
                                Text("Return")
                            }
                        }
                        if (idx < parked.lastIndex) HorizontalDivider(color = palette.border)
                    }
                }
            }
        }
    }

    if (confirmShift) {
        AlertDialog(
            onDismissRequest = { confirmShift = false },
            title = { Text("Shift the schedule?") },
            text = {
                Text(
                    buildString {
                        append("Your remaining unwatched lectures will re-spread starting from the next study day, while everything you already watched stays saved.")
                        if (offDay != null) {
                            append(" The next off day (${DateUtils.formatDate(offDay)}) opens as one extra overflow study day.")
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onShiftSchedule()
                        confirmShift = false
                    }
                ) { Text("Shift schedule") }
            },
            dismissButton = {
                TextButton(onClick = { confirmShift = false }) { Text("Cancel") }
            }
        )
    }
}
