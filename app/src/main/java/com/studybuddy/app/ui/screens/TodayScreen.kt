package com.studybuddy.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DayFlavor
import com.studybuddy.app.domain.DayType
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.ScheduleEngine
import com.studybuddy.app.domain.StatsCalculator
import com.studybuddy.app.domain.StudyQuotes
import com.studybuddy.app.ui.AppRoute
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.EmptyStateCard
import com.studybuddy.app.ui.components.PillBadge
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.components.StudyProgressBar
import com.studybuddy.app.ui.components.TopicLectureGroup
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import com.studybuddy.app.ui.theme.WarmSerifStyle
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TodayScreen(
    state: StudyBuddyUiState,
    onToggleLecture: (String, Boolean) -> Unit,
    onSetStudentName: (String) -> Unit,
    onSetDayHours: (String, Double?) -> Unit,
    onSkipToday: () -> Unit,
    onCatchUp: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onDismissMilestone: () -> Unit
) {
    val palette = LocalStudyPalette.current
    val today = state.today
    val day = state.scheduleByDate[today]
    val hourNow = remember(today) { LocalTime.now().hour }

    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    var hoursExpanded by remember { mutableStateOf(false) }
    var hoursDraft by remember(today, state.planConfig.dayHours[today], state.planConfig.dailyHours) {
        mutableStateOf(state.planConfig.dayHours[today] ?: state.planConfig.dailyHours)
    }
    var doneTodayExpanded by remember { mutableStateOf(false) }

    val displayName = remember(state.planConfig.studentName, today) {
        DayFlavor.nameForDay(state.planConfig.studentName, today)
    }
    val greetingWord = remember(today) { DayFlavor.openingWord(today) }
    val greetingEmoji = remember(today) { DayFlavor.openingEmoji(today) }
    val timeGreeting = remember(hourNow) { DayFlavor.greetingForHour(hourNow) }
    val studyLine = remember(today, hourNow) { DayFlavor.studyLineFor(today, hourNow) }
    val quote = remember(today) { StudyQuotes.forDay(today) }

    val completion = remember(day, state.progress, state.lectureIndex) {
        StatsCalculator.dayCompletion(day, state.progress, state.lectureIndex)
    }
    val unwatchedIds = remember(day, state.progress) {
        day?.lectureIds?.filter { state.progress[it]?.lectureWatched != true } ?: emptyList()
    }
    val dayDone = day != null && day.type == DayType.STUDY && day.lectureIds.isNotEmpty() && unwatchedIds.isEmpty()

    val doneTodayIds = remember(state.progress, today) {
        StatsCalculator.completedOnDate(state.progress, today)
    }
    val speed = if (state.planConfig.playbackSpeed > 0.0) state.planConfig.playbackSpeed else 1.0
    val doneTodayEffSec = remember(doneTodayIds, state.lectureIndex, speed) {
        (doneTodayIds.sumOf { state.lectureIndex[it]?.lecture?.durationSec ?: 0 } / speed).roundToInt()
    }
    val missedEffSec = remember(state.missedLectures, state.lectureIndex, speed) {
        (state.missedLectures.sumOf { state.lectureIndex[it.lectureId]?.lecture?.durationSec ?: 0 } / speed).roundToInt()
    }

    val delta = state.todayStats.deltaDays
    val (paceLabel, paceBg, paceFg) = when {
        delta <= -0.5 -> {
            val fmt = if (delta > -2.0) String.format(Locale.US, "%.1f", abs(delta)) else abs(delta).roundToInt().toString()
            Triple("$fmt days behind", palette.warnSoft, palette.warn)
        }
        delta >= 0.5 -> {
            val fmt = if (delta < 2.0) String.format(Locale.US, "%.1f", delta) else delta.roundToInt().toString()
            Triple("$fmt days ahead", palette.okSoft, palette.ok)
        }
        else -> Triple("On track", palette.surfaceElevated, palette.textSecondary)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Always-visible personal greeting, streak chip, and quote
        item(key = "greeting") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$greetingWord${if (displayName.isNotEmpty()) " $displayName" else ""} $greetingEmoji",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary
                        )
                        IconButton(
                            onClick = {
                                nameDraft = state.planConfig.studentName
                                editingName = true
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit your name",
                                tint = palette.textFaint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    PillBadge(text = paceLabel, containerColor = paceBg, contentColor = paceFg)
                }

                Text(
                    text = "${timeGreeting.text} ${timeGreeting.emoji}",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accent
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = studyLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )

                if (state.streak.days > 0) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.accentSoft
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = palette.warn,
                                modifier = Modifier.size(15.dp)
                            )
                            val suffix = if (state.streak.watchedToday) "" else " · watch 1 today"
                            Text(
                                text = "${state.streak.days}-day streak$suffix",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "“${quote.text}”${if (quote.author != "Unknown") " — ${quote.author}" else ""}",
                    style = WarmSerifStyle,
                    color = palette.textSecondary
                )
            }
        }

        // 2. Soft "Today: Xh" hours adjustment + Skip Day (only on active study days)
        if (day != null && day.type == DayType.STUDY && day.lectureIds.isNotEmpty()) {
            item(key = "hours_control") {
                val planHours = state.planConfig.dailyHours
                val overrideHours = state.planConfig.dayHours[today]
                val currentHours = overrideHours ?: planHours
                val stops = remember(planHours) {
                    listOf(planHours - 2.0, planHours - 1.0, planHours, planHours + 1.0, planHours + 2.0)
                        .filter { it >= 1.0 }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { hoursExpanded = !hoursExpanded }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Today: ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Text(
                            text = DurationUtils.formatCompactHours(currentHours),
                            style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        if (overrideHours != null) {
                            Text(
                                text = "  · plan ${DurationUtils.formatCompactHours(planHours)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textFaint
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(
                            imageVector = if (hoursExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle today hours",
                            tint = palette.textFaint
                        )
                    }

                    AnimatedVisibility(
                        visible = hoursExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(modifier = Modifier.padding(top = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (stop in stops) {
                                    val selected = hoursDraft == stop
                                    val isPlan = stop == planHours
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { hoursDraft = stop },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) palette.accentSoft else palette.surfaceElevated,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) palette.accent else palette.border
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = DurationUtils.formatCompactHours(stop),
                                                style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                                color = if (selected) palette.accentText else palette.textPrimary
                                            )
                                            if (isPlan) {
                                                Text(
                                                    text = "plan",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.textFaint
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        if (hoursDraft == planHours) {
                                            onSetDayHours(today, null)
                                        } else {
                                            onSetDayHours(today, hoursDraft)
                                        }
                                        hoursExpanded = false
                                    }
                                ) {
                                    Text(if (hoursDraft == currentHours) "Done" else "Save")
                                }
                                TextButton(
                                    onClick = {
                                        hoursDraft = currentHours
                                        hoursExpanded = false
                                    }
                                ) {
                                    Text("Cancel")
                                }
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = {
                                        onSkipToday()
                                        hoursExpanded = false
                                    }
                                ) {
                                    Text("Skip Day")
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            val hasOffDay = ScheduleEngine.nextOffDayOnOrAfter(today, state.planConfig) != null
                            Text(
                                text = if (hasOffDay) {
                                    "Hours slider only rebalances this week (shortfall rides onto your off day; next week untouched). Skip Day adds today as leave and shifts the whole plan."
                                } else {
                                    "Hours slider rebalances this week (dropped lectures go to Backlog). Skip Day adds today as leave and shifts the whole plan."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textFaint
                            )
                        }
                    }
                }
            }
        }

        // 3. Primary Hero Study Card
        item(key = "study_card") {
            StudyCard(emphasized = true) {
                when {
                    day != null && day.type == DayType.STUDY && day.lectureIds.isNotEmpty() -> {
                        Text(
                            text = "Today we're studying: ${day.subjectName.orEmpty()}",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(10.dp))
                        StudyProgressBar(
                            value = completion.doneSec,
                            max = completion.plannedSec,
                            isSuccess = dayDone
                        )
                        Spacer(Modifier.height(12.dp))
                        if (unwatchedIds.isNotEmpty()) {
                            TopicLectureGroup(
                                lectureIds = unwatchedIds,
                                lectureIndex = state.lectureIndex,
                                progress = state.progress,
                                playbackSpeed = state.planConfig.playbackSpeed,
                                showContext = false,
                                onToggleLecture = onToggleLecture
                            )
                        }
                        AnimatedVisibility(
                            visible = dayDone,
                            enter = fadeIn() + scaleIn(initialScale = 0.94f)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = palette.okSoft,
                                border = BorderStroke(1.dp, palette.ok.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = DayFlavor.doneMessageFor(today, displayName.ifEmpty { "Topper" }),
                                    style = WarmSerifStyle,
                                    color = palette.okText,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                    day != null && day.type == DayType.BUFFER -> {
                        val prefix = day.subjectName?.let { "$it is done - " } ?: ""
                        EmptyStateCard(
                            emoji = "🌿",
                            title = "Rest day (buffer)",
                            body = "${prefix}today is catch-up and rest time built into your plan before the next subject starts.",
                            warmCopy = true
                        )
                    }
                    day != null && day.isLeaveDay -> {
                        EmptyStateCard(
                            emoji = "🏖️",
                            title = "Leave day",
                            body = "Marked as time off. Your schedule resumes on the next study day.",
                            warmCopy = true
                        )
                    }
                    day != null && day.type == DayType.OFF -> {
                        EmptyStateCard(
                            emoji = "☕",
                            title = "Not a study day",
                            body = "${DateUtils.formatDate(today)} is one of your weekly off days. Recharge!",
                            warmCopy = true
                        )
                    }
                    else -> {
                        EmptyStateCard(
                            emoji = "✅",
                            title = "Nothing scheduled for today",
                            body = "Everything in the current plan is watched, or your schedule has finished."
                        )
                    }
                }
            }
        }

        // 4. Collapsible "Watched today" summary
        if (doneTodayIds.isNotEmpty()) {
            item(key = "done_today") {
                StudyCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { doneTodayExpanded = !doneTodayExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${DurationUtils.formatDuration(doneTodayEffSec)} watched today (${doneTodayIds.size}) ✓",
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                            color = palette.textSecondary
                        )
                        Icon(
                            imageVector = if (doneTodayExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Expand watched today",
                            tint = palette.textFaint
                        )
                    }
                    AnimatedVisibility(visible = doneTodayExpanded) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            TopicLectureGroup(
                                lectureIds = doneTodayIds,
                                lectureIndex = state.lectureIndex,
                                progress = state.progress,
                                playbackSpeed = state.planConfig.playbackSpeed,
                                showContext = false,
                                onToggleLecture = onToggleLecture
                            )
                        }
                    }
                }
            }
        }

        // 5. Missed lectures banner (quiet card)
        if (state.missedLectures.isNotEmpty()) {
            item(key = "missed_banner") {
                StudyCard(quiet = true) {
                    Text(
                        text = "${state.missedLectures.size} lecture(s) from earlier days are still unwatched (${DurationUtils.formatDuration(missedEffSec)}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onCatchUp) {
                            Text("Catch me up")
                        }
                        TextButton(onClick = { onNavigate(AppRoute.BACKLOG) }) {
                            Text("Open Backlog →")
                        }
                    }
                }
            }
        }

        // 6. Revision due quick link
        if (state.dueRevisions.isNotEmpty()) {
            item(key = "revision_banner") {
                StudyCard(
                    modifier = Modifier.clickable { onNavigate(AppRoute.REVISION) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.dueRevisions.size} lecture(s) due for revision",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        PillBadge(
                            text = "Revise →",
                            containerColor = palette.accentSoft,
                            contentColor = palette.accentText
                        )
                    }
                }
            }
        }
    }

    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(30) },
                    label = { Text("Shown in daily greeting") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetStudentName(nameDraft)
                        editingName = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingName = false }) { Text("Cancel") }
            }
        )
    }

    val milestone = state.activeMilestonePopup
    if (milestone != null) {
        AlertDialog(
            onDismissRequest = onDismissMilestone,
            title = { Text("Streak milestone 🏆") },
            text = {
                Text(
                    text = DayFlavor.milestoneMessageFor(milestone),
                    style = WarmSerifStyle,
                    color = palette.textPrimary
                )
            },
            confirmButton = {
                Button(onClick = onDismissMilestone) {
                    Text("Let's go! 🚀")
                }
            }
        )
    }
}
