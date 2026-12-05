@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.studybuddy.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DayType
import com.studybuddy.app.domain.DayVisualStatus
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.MonthGrid
import com.studybuddy.app.domain.ScheduleDay
import com.studybuddy.app.domain.StatsCalculator
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.EmptyStateCard
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.components.StudyProgressBar
import com.studybuddy.app.ui.components.TopicLectureGroup
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import com.studybuddy.app.ui.theme.subjectComposeColors

@Composable
fun TimelineScreen(
    state: StudyBuddyUiState,
    onToggleLecture: (String, Boolean) -> Unit
) {
    val palette = LocalStudyPalette.current
    val months = state.monthGrids
    val listState = rememberLazyListState()
    var selectedDate by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(months.size) {
        val currentMonthKey = DateUtils.monthKey(state.today)
        val idx = months.indexOfFirst { it.key == currentMonthKey }
        if (idx >= 0) {
            // +1 accounts for the legend card at item 0
            listState.scrollToItem(idx + 1)
        }
    }

    if (months.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            StudyCard {
                EmptyStateCard(
                    emoji = "🗓️",
                    title = "No schedule yet",
                    body = "Import a curriculum and include at least one subject with unwatched lectures."
                )
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "legend") {
            StudyCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegendDot(color = palette.ok, label = "Completed")
                    LegendDot(color = palette.accent, label = "Today / partial")
                    LegendDot(color = palette.warn, label = "Missed")
                    LegendDot(color = palette.warnSoft, border = palette.warn, label = "Rest (buffer)")
                    LegendDot(color = palette.dangerSoft, border = palette.danger, label = "Leave")
                    LegendDot(color = Color.Transparent, border = palette.borderStrong, label = "Off day")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Off days are your excluded weekdays and leave days. Rest days are planned buffer days after each subject.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textFaint
                )
            }
        }

        items(
            items = months,
            key = { it.key }
        ) { month ->
            MonthCalendarCard(
                month = month,
                today = state.today,
                progress = state.progress,
                onSelectDay = { day ->
                    if (day.type == DayType.STUDY) selectedDate = day.date
                }
            )
        }
    }

    val activeDate = selectedDate
    val activeDay = activeDate?.let { state.scheduleByDate[it] }
    if (activeDay != null) {
        val watchedCount = activeDay.lectureIds.count { state.progress[it]?.lectureWatched == true }
        val totalCount = activeDay.lectureIds.size
        ModalBottomSheet(
            onDismissRequest = { selectedDate = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "${DateUtils.formatDate(activeDay.date)}${activeDay.subjectName?.let { " · $it" } ?: ""}",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$totalCount lectures · ${DurationUtils.formatDuration(activeDay.plannedSec)} planned",
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                        color = palette.textFaint
                    )
                    Text(
                        text = "watched $watchedCount/$totalCount",
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                        color = palette.textSecondary
                    )
                }
                Spacer(Modifier.height(10.dp))
                StudyProgressBar(
                    value = watchedCount,
                    max = totalCount.coerceAtLeast(1),
                    isSuccess = totalCount > 0 && watchedCount == totalCount
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Checkboxes work on any day, past or future - logging progress retroactively is normal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textFaint
                )
                Spacer(Modifier.height(12.dp))
                TopicLectureGroup(
                    lectureIds = activeDay.lectureIds,
                    lectureIndex = state.lectureIndex,
                    progress = state.progress,
                    playbackSpeed = state.planConfig.playbackSpeed,
                    showContext = true,
                    scheduleByLecture = state.scheduleByLecture,
                    onToggleLecture = onToggleLecture
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun MonthCalendarCard(
    month: MonthGrid,
    today: String,
    progress: Map<String, com.studybuddy.app.domain.LectureProgress>,
    onSelectDay: (ScheduleDay) -> Unit
) {
    val palette = LocalStudyPalette.current
    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = month.label,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary
            )
            Text(
                text = "${month.studyDayCount} study days",
                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                color = palette.textFaint
            )
        }
        Spacer(Modifier.height(10.dp))

        // Weekday headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (wd in DateUtils.WEEKDAY_SHORT) {
                Text(
                    text = wd,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textFaint,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        val rows = month.cells.chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (day in week) {
                        if (day == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        } else {
                            DayCell(
                                day = day,
                                isToday = day.date == today,
                                status = StatsCalculator.dayStatus(day, progress, today),
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectDay(day) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: ScheduleDay,
    isToday: Boolean,
    status: DayVisualStatus,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalStudyPalette.current
    val subjectColors = day.subjectId?.let { subjectComposeColors(it, palette.isDark) }

    val bgColor = when {
        day.type == DayType.STUDY && subjectColors != null -> subjectColors.soft
        status == DayVisualStatus.BUFFER -> palette.warnSoft
        status == DayVisualStatus.LEAVE -> palette.dangerSoft
        else -> Color.Transparent
    }
    val textColor = when {
        day.type == DayType.STUDY && subjectColors != null -> subjectColors.text
        status == DayVisualStatus.BUFFER -> palette.warn
        status == DayVisualStatus.LEAVE -> palette.dangerText
        else -> palette.textFaint
    }
    val borderStroke = when {
        isToday -> BorderStroke(2.dp, palette.accent)
        status == DayVisualStatus.BUFFER -> BorderStroke(1.dp, palette.warn.copy(alpha = 0.55f))
        status == DayVisualStatus.LEAVE -> BorderStroke(1.dp, palette.danger.copy(alpha = 0.4f))
        day.type == DayType.OFF -> BorderStroke(1.dp, palette.border)
        else -> null
    }
    val stripColor = when (status) {
        DayVisualStatus.DONE -> palette.ok
        DayVisualStatus.MISSED -> palette.warn
        DayVisualStatus.PARTIAL -> palette.accent
        else -> Color.Transparent
    }

    val dom = DateUtils.parseIso(day.date).dayOfMonth.toString()
    val subLabel = when {
        day.type == DayType.STUDY -> day.lectureIds.size.toString()
        day.type == DayType.BUFFER -> "rest"
        day.isLeaveDay -> "off"
        else -> ""
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(9.dp))
            .background(bgColor)
            .then(if (borderStroke != null) Modifier.border(borderStroke, RoundedCornerShape(9.dp)) else Modifier)
            .then(if (day.type == DayType.STUDY) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = dom,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                lineHeight = 13.sp
            )
            if (subLabel.isNotEmpty()) {
                Text(
                    text = subLabel,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor.copy(alpha = 0.9f),
                    lineHeight = 10.sp
                )
            }
        }
        if (stripColor != Color.Transparent) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(stripColor)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, border: Color? = null) {
    val palette = LocalStudyPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
                .then(
                    if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(4.dp))
                    else Modifier
                )
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = palette.textFaint)
    }
}
