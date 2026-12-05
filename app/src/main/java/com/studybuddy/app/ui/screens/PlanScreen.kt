@file:OptIn(ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studybuddy.app.domain.BufferAdvisor
import com.studybuddy.app.domain.CurriculumParser
import com.studybuddy.app.domain.DateUtils
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.PlanConfig
import com.studybuddy.app.domain.PlanLock
import com.studybuddy.app.ui.StudyBuddyUiState
import com.studybuddy.app.ui.components.StatTile
import com.studybuddy.app.ui.components.StudyCard
import com.studybuddy.app.ui.components.SubjectDot
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import com.studybuddy.app.ui.theme.subjectComposeColors
import java.time.YearMonth
import kotlin.math.roundToInt

private enum class PlanTab { ORDER_AND_PACE, LEAVE_DAYS }

@Composable
fun PlanScreen(
    state: StudyBuddyUiState,
    onUnlockPlan: (String) -> Boolean,
    onSetPlanPassword: (String) -> Boolean,
    onLockNow: () -> Unit,
    onUpdatePlan: ((PlanConfig) -> PlanConfig) -> Unit,
    onMoveSubject: (Int, Int) -> Unit,
    onSetSubjectIncluded: (String, Boolean) -> Unit,
    onSetSubjectBuffer: (String, Int) -> Unit,
    onToggleLeaveDate: (String) -> Unit,
    onAddLeaveRange: (List<String>) -> Unit,
    onClearAllLeave: () -> Unit,
    onNotify: (String) -> Unit
) {
    val isLocked = state.settings.planLockHash != null && !state.planUnlocked
    if (isLocked) {
        PlanLockGate(onUnlock = onUnlockPlan)
        return
    }

    val palette = LocalStudyPalette.current
    var activeTab by remember { mutableStateOf(PlanTab.ORDER_AND_PACE) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented toggle
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(999.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                PlanTabButton(
                    label = "Order & pace",
                    selected = activeTab == PlanTab.ORDER_AND_PACE,
                    onClick = { activeTab = PlanTab.ORDER_AND_PACE },
                    modifier = Modifier.weight(1f)
                )
                PlanTabButton(
                    label = "Leave days (${state.planConfig.leaveDates.size})",
                    selected = activeTab == PlanTab.LEAVE_DAYS,
                    onClick = { activeTab = PlanTab.LEAVE_DAYS },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (activeTab == PlanTab.ORDER_AND_PACE) {
            OrderAndPaceContent(
                state = state,
                onUpdatePlan = onUpdatePlan,
                onMoveSubject = onMoveSubject,
                onSetSubjectIncluded = onSetSubjectIncluded,
                onSetSubjectBuffer = onSetSubjectBuffer,
                onSetPlanPassword = onSetPlanPassword,
                onLockNow = onLockNow,
                onNotify = onNotify
            )
        } else {
            LeaveManagerContent(
                state = state,
                onToggleLeaveDate = onToggleLeaveDate,
                onAddLeaveRange = onAddLeaveRange,
                onClearAllLeave = onClearAllLeave,
                onNotify = onNotify
            )
        }
    }
}

@Composable
private fun PlanTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudyPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) palette.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.accentText else palette.textSecondary
        )
    }
}

@Composable
private fun PlanLockGate(onUnlock: (String) -> Boolean) {
    val palette = LocalStudyPalette.current
    var pw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        StudyCard(emphasized = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "The plan is locked",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Enter your password to edit study order, pacing, or leave days. This only prevents accidental changes - your progress is always safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = pw,
                    onValueChange = {
                        pw = it
                        error = false
                    },
                    label = { Text("Plan password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = error,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Wrong password - try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (!onUnlock(pw)) {
                            pw = ""
                            error = true
                        }
                    },
                    enabled = pw.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Unlock")
                }
            }
        }
    }
}

@Composable
private fun OrderAndPaceContent(
    state: StudyBuddyUiState,
    onUpdatePlan: ((PlanConfig) -> PlanConfig) -> Unit,
    onMoveSubject: (Int, Int) -> Unit,
    onSetSubjectIncluded: (String, Boolean) -> Unit,
    onSetSubjectBuffer: (String, Int) -> Unit,
    onSetPlanPassword: (String) -> Boolean,
    onLockNow: () -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalStudyPalette.current
    val cfg = state.planConfig
    val stats = state.planStats

    var hoursText by remember(cfg.dailyHours) { mutableStateOf(cfg.dailyHours.toString()) }
    var speedText by remember(cfg.playbackSpeed) { mutableStateOf(cfg.playbackSpeed.toString()) }
    var startText by remember(cfg.startDate) { mutableStateOf(cfg.startDate) }

    val byId = remember(state.curriculum) { state.curriculum.associateBy { it.id } }
    val includedIds = remember(cfg.subjectOrder, byId) { cfg.subjectOrder.filter { byId.containsKey(it) } }
    val excludedSubjects = remember(state.curriculum, cfg.subjectOrder) {
        val inc = cfg.subjectOrder.toSet()
        state.curriculum.filter { it.id !in inc }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pacing card
        item(key = "pacing") {
            StudyCard {
                Text(
                    text = "Pacing",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { v ->
                            hoursText = v
                            v.toDoubleOrNull()?.let { d ->
                                if (d in 0.5..16.0) onUpdatePlan { it.copy(dailyHours = d) }
                            }
                        },
                        label = { Text("Daily hrs") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { v ->
                            speedText = v
                            v.toDoubleOrNull()?.let { d ->
                                if (d in 0.5..4.0) onUpdatePlan { it.copy(playbackSpeed = d) }
                            }
                        },
                        label = { Text("Speed (×)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = startText,
                    onValueChange = { v ->
                        startText = v
                        if (DateUtils.isIsoDate(v)) {
                            onUpdatePlan { it.copy(startDate = v) }
                        }
                    },
                    label = { Text("Start date (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = startText.isNotEmpty() && !DateUtils.isIsoDate(startText),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Study days",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DateUtils.WEEKDAY_LABELS.forEachIndexed { dayIndex, label ->
                        val active = dayIndex in cfg.studyDays
                        FilterChip(
                            selected = active,
                            onClick = {
                                val next = if (active) cfg.studyDays - dayIndex else (cfg.studyDays + dayIndex).sorted()
                                if (next.isNotEmpty()) onUpdatePlan { it.copy(studyDays = next) }
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // Live preview card
        item(key = "preview") {
            StudyCard(emphasized = true) {
                Text(
                    text = "Live finish preview",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(6.dp))
                if (stats.finishDate != null) {
                    Text(
                        text = "You'll finish ${DateUtils.formatDateLong(stats.finishDate)} (${(stats.totalDays / 7.0).roundToInt()} weeks · ${stats.totalDays} days).",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    if (stats.planEndDate != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Plan ends ${DateUtils.formatDate(stats.planEndDate)} including final subject buffer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textFaint
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(stats.studyDays.toString(), "Study days", modifier = Modifier.weight(1f))
                        StatTile(stats.bufferDays.toString(), "Buffer days", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(stats.remainingLectures.toString(), "Lectures left", modifier = Modifier.weight(1f))
                        StatTile(DurationUtils.formatDuration(stats.remainingSec), "Watch time left", modifier = Modifier.weight(1f))
                    }
                } else {
                    Text(
                        text = "Include at least one subject with unwatched lectures to generate a schedule.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }

        // Subject order header
        item(key = "order_head") {
            Text(
                text = "Study order (${includedIds.size} included)",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textFaint,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        itemsIndexed(
            items = includedIds,
            key = { _, id -> "inc_$id" }
        ) { idx, subjectId ->
            val subject = byId[subjectId] ?: return@itemsIndexed
            val subStats = CurriculumParser.subjectStats(subject)
            val color = subjectComposeColors(subjectId, palette.isDark)
            val buffer = cfg.bufferDaysBySubject[subjectId] ?: 0
            val suggested = BufferAdvisor.suggestBufferForSubject(subStats.totalSec, cfg.playbackSpeed)
            val effHours = DurationUtils.formatHours((subStats.totalSec / cfg.playbackSpeed).roundToInt())

            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubjectDot(color = color.base)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = subject.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${DurationUtils.formatHours(subStats.totalSec)}h raw · ${effHours}h eff · ${subStats.lectureCount} lec",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                            color = palette.textFaint
                        )
                    }
                    IconButton(
                        onClick = { onMoveSubject(idx, idx - 1) },
                        enabled = idx > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up")
                    }
                    IconButton(
                        onClick = { onMoveSubject(idx, idx + 1) },
                        enabled = idx < includedIds.lastIndex,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down")
                    }
                    IconButton(
                        onClick = { onSetSubjectIncluded(subjectId, false) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Exclude", tint = palette.textFaint)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Buffer:", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    OutlinedButton(
                        onClick = { onSetSubjectBuffer(subjectId, (buffer - 1).coerceAtLeast(0)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) { Text("-") }
                    Text(
                        text = "$buffer d",
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                        color = palette.textPrimary
                    )
                    OutlinedButton(
                        onClick = { onSetSubjectBuffer(subjectId, (buffer + 1).coerceAtMost(60)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) { Text("+") }
                    if (buffer != suggested) {
                        TextButton(onClick = { onSetSubjectBuffer(subjectId, suggested) }) {
                            Text("Use $suggested")
                        }
                    } else {
                        Text("(suggested)", style = MaterialTheme.typography.bodySmall, color = palette.textFaint)
                    }
                }
            }
        }

        if (excludedSubjects.isNotEmpty()) {
            item(key = "excluded_card") {
                StudyCard {
                    Text(
                        text = "Excluded (${excludedSubjects.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    excludedSubjects.forEachIndexed { i, subject ->
                        val subStats = CurriculumParser.subjectStats(subject)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = subject.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${DurationUtils.formatHours(subStats.totalSec)}h · ${subStats.lectureCount} lectures",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textFaint
                                )
                            }
                            OutlinedButton(onClick = { onSetSubjectIncluded(subject.id, true) }) {
                                Text("Include")
                            }
                        }
                        if (i < excludedSubjects.lastIndex) HorizontalDivider(color = palette.border)
                    }
                }
            }
        }

        // Buffer mode toggle
        item(key = "buffer_mode") {
            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Buffer days count through weekends & leave",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "On: a 3-day buffer = 3 calendar rest days. Off: skips non-study days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textFaint
                        )
                    }
                    Switch(
                        checked = cfg.bufferCountsOffDays,
                        onCheckedChange = { checked -> onUpdatePlan { it.copy(bufferCountsOffDays = checked) } }
                    )
                }
            }
        }

        // Plan lock setup card
        item(key = "plan_lock") {
            PlanLockSetupCard(
                hasLock = state.settings.planLockHash != null,
                onSetPassword = onSetPlanPassword,
                onLockNow = onLockNow,
                onNotify = onNotify
            )
        }
    }
}

@Composable
private fun PlanLockSetupCard(
    hasLock: Boolean,
    onSetPassword: (String) -> Boolean,
    onLockNow: () -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalStudyPalette.current
    var pw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = pw.length >= PlanLock.MIN_LENGTH && pw == confirm

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🔒 Plan lock",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            if (hasLock) {
                OutlinedButton(onClick = onLockNow) {
                    Text("Lock now")
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (hasLock) {
                "The Plan screen re-locks on every launch. Change the password below, or remove it from Data & Backup."
            } else {
                "Set a friction password (min ${PlanLock.MIN_LENGTH} chars) so the plan cannot be edited on a whim."
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = pw,
            onValueChange = { pw = it },
            label = { Text(if (hasLock) "New password" else "Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = confirm,
            onValueChange = { confirm = it },
            label = { Text("Repeat password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isError = pw.length >= PlanLock.MIN_LENGTH && confirm.isNotEmpty() && pw != confirm,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                if (onSetPassword(pw)) {
                    pw = ""
                    confirm = ""
                    onNotify(if (hasLock) "Plan password changed." else "Plan lock enabled.")
                }
            },
            enabled = valid
        ) {
            Text(if (hasLock) "Change password" else "Set lock")
        }
    }
}

@Composable
private fun LeaveManagerContent(
    state: StudyBuddyUiState,
    onToggleLeaveDate: (String) -> Unit,
    onAddLeaveRange: (List<String>) -> Unit,
    onClearAllLeave: () -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalStudyPalette.current
    val today = state.today
    var viewingMonth by remember { mutableStateOf(YearMonth.from(DateUtils.parseIso(today))) }
    var rangeStart by remember { mutableStateOf(today) }
    var rangeEnd by remember { mutableStateOf(DateUtils.addDays(today, 4)) }

    val leaveSet = remember(state.planConfig.leaveDates) { state.planConfig.leaveDates.toSet() }
    val studySet = remember(state.planConfig.studyDays) { state.planConfig.studyDays.toSet() }
    val upcomingLeave = remember(state.planConfig.leaveDates, today) {
        state.planConfig.leaveDates.filter { it >= today }.sorted()
    }

    val cells = remember(viewingMonth) {
        val firstDay = viewingMonth.atDay(1)
        val pad = DateUtils.dayOfWeekToInt(firstDay.dayOfWeek)
        val total = viewingMonth.lengthOfMonth()
        val list = MutableList<String?>(pad) { null }
        for (d in 1..total) list.add(DateUtils.toIso(viewingMonth.atDay(d)))
        while (list.size % 7 != 0) list.add(null)
        list.chunked(7)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "calendar") {
            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${DateUtils.MONTH_NAMES[viewingMonth.monthValue - 1]} ${viewingMonth.year}",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewingMonth = viewingMonth.minusMonths(1) }) { Text("‹") }
                    TextButton(onClick = { viewingMonth = YearMonth.from(DateUtils.parseIso(today)) }) { Text("Today") }
                    TextButton(onClick = { viewingMonth = viewingMonth.plusMonths(1) }) { Text("›") }
                }
                Spacer(Modifier.height(8.dp))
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (week in cells) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (dateIso in week) {
                                if (dateIso == null) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    )
                                } else {
                                    val isLeave = dateIso in leaveSet
                                    val isStudy = DateUtils.weekdayOf(dateIso) in studySet
                                    val isToday = dateIso == today
                                    val dom = DateUtils.parseIso(dateIso).dayOfMonth.toString()
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (isLeave) palette.dangerSoft else palette.surfaceElevated)
                                            .border(
                                                width = if (isToday) 2.dp else 1.dp,
                                                color = when {
                                                    isToday -> palette.accent
                                                    isLeave -> palette.danger.copy(alpha = 0.5f)
                                                    else -> palette.border
                                                },
                                                shape = RoundedCornerShape(9.dp)
                                            )
                                            .clickable { onToggleLeaveDate(dateIso) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = dom,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isLeave) palette.dangerText else palette.textPrimary
                                            )
                                            Text(
                                                text = if (isLeave) "off" else if (isStudy) "·" else "",
                                                fontSize = 9.sp,
                                                color = if (isLeave) palette.danger else palette.textFaint
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tap any date to toggle leave. Dotted dates are regular study days.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textFaint
                )
            }
        }

        item(key = "range") {
            StudyCard {
                Text(
                    text = "Add a block of leave",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rangeStart,
                        onValueChange = { rangeStart = it },
                        label = { Text("From (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rangeEnd,
                        onValueChange = { rangeEnd = it },
                        label = { Text("To (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (!DateUtils.isIsoDate(rangeStart) || !DateUtils.isIsoDate(rangeEnd)) {
                            onNotify("Enter valid YYYY-MM-DD From and To dates.")
                            return@Button
                        }
                        if (DateUtils.diffDays(rangeStart, rangeEnd) < 0) {
                            onNotify("End date is before start date.")
                            return@Button
                        }
                        val dates = DateUtils.dateRange(rangeStart, rangeEnd)
                        onAddLeaveRange(dates)
                        onNotify("Added ${dates.size} leave day(s).")
                    }
                ) {
                    Text("Add range as leave")
                }
            }
        }

        item(key = "upcoming_leave") {
            StudyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Upcoming leave (${upcomingLeave.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    if (state.planConfig.leaveDates.isNotEmpty()) {
                        TextButton(onClick = onClearAllLeave) {
                            Text("Clear all")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (upcomingLeave.isEmpty()) {
                    Text(
                        text = "No upcoming leave days scheduled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (date in upcomingLeave) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.surfaceElevated,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = DateUtils.formatDate(date),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textPrimary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove leave",
                                        tint = palette.textFaint,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onToggleLeaveDate(date) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
