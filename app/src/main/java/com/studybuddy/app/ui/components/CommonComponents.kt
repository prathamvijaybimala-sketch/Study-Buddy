package com.studybuddy.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studybuddy.app.domain.DurationUtils
import com.studybuddy.app.domain.LectureProgress
import com.studybuddy.app.domain.LectureRef
import com.studybuddy.app.ui.theme.LocalStudyPalette
import com.studybuddy.app.ui.theme.TabularNumberStyle
import com.studybuddy.app.ui.theme.WarmSerifStyle
import kotlin.math.roundToInt

@Composable
fun StudyCard(
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    quiet: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalStudyPalette.current
    val shape = RoundedCornerShape(if (emphasized) 18.dp else 14.dp)
    val bg = when {
        quiet -> Color.Transparent
        else -> palette.surface
    }
    val border = when {
        quiet -> null
        emphasized -> BorderStroke(1.dp, palette.borderStrong)
        else -> BorderStroke(1.dp, palette.border)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = bg,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(if (quiet) 4.dp else 16.dp),
            content = content
        )
    }
}

@Composable
fun StudyProgressBar(
    value: Int,
    max: Int,
    isSuccess: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudyPalette.current
    val target = if (max > 0) (value.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
    val animated by animateFloatAsState(targetValue = target, label = "progress")
    LinearProgressIndicator(
        progress = { animated },
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(99.dp)),
        color = if (isSuccess) palette.ok else palette.accent,
        trackColor = palette.surfaceElevated,
        strokeCap = StrokeCap.Round
    )
}

@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    flat: Boolean = false
) {
    val palette = LocalStudyPalette.current
    if (flat) {
        Column(
            modifier = modifier
                .background(Color.Transparent)
                .padding(vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.borderStrong)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                fontWeight = FontWeight.Bold,
                color = valueColor ?: palette.textPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textFaint
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = valueColor ?: palette.textPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyStateCard(
    emoji: String,
    title: String,
    body: String,
    warmCopy: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudyPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = emoji, fontSize = 32.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = if (warmCopy) WarmSerifStyle else MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SubjectDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Flat lecture row: lecture name on the left, square checkbox on the right.
 * Tapping anywhere on the row toggles watched + notes together.
 */
@Composable
fun FlatLectureRow(
    ref: LectureRef,
    progress: LectureProgress?,
    playbackSpeed: Double,
    showContext: Boolean,
    scheduledDate: String? = null,
    onToggle: (Boolean) -> Unit
) {
    val palette = LocalStudyPalette.current
    val done = progress?.lectureWatched == true
    val speed = if (playbackSpeed > 0.0) playbackSpeed else 1.0
    val effSec = (ref.lecture.durationSec / speed).roundToInt()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onToggle(!done) }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ref.lecture.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (done) palette.textSecondary else palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val subText = buildString {
                if (showContext) {
                    append(ref.subject.name)
                    append(" · ")
                    append(ref.topic.name)
                    append(" · ")
                }
                append(DurationUtils.formatClock(ref.lecture.durationSec))
                if (showContext && speed != 1.0) {
                    append(" (${DurationUtils.formatDuration(effSec)} at ${speed}×)")
                }
                if (scheduledDate != null) {
                    append(" · due ${scheduledDate.drop(5)}")
                }
            }
            Text(
                text = subText,
                style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                color = palette.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Checkbox(
            checked = done,
            onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(
                checkedColor = palette.ok,
                uncheckedColor = palette.borderStrong,
                checkmarkColor = if (palette.isDark) Color(0xFF08120D) else Color.White
            )
        )
    }
}

@Composable
fun TopicLectureGroup(
    lectureIds: List<String>,
    lectureIndex: Map<String, LectureRef>,
    progress: Map<String, LectureProgress>,
    playbackSpeed: Double,
    showContext: Boolean = false,
    scheduleByLecture: Map<String, String>? = null,
    onToggleLecture: (String, Boolean) -> Unit
) {
    val palette = LocalStudyPalette.current
    data class Group(val topicId: String, val topicName: String, val refs: MutableList<LectureRef>)
    val groups = mutableListOf<Group>()
    val byTopic = LinkedHashMap<String, Group>()
    for (id in lectureIds) {
        val ref = lectureIndex[id] ?: continue
        val g = byTopic.getOrPut(ref.topic.id) {
            Group(ref.topic.id, ref.topic.name, mutableListOf()).also { groups.add(it) }
        }
        g.refs.add(ref)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (group in groups) {
            Column {
                Text(
                    text = group.topicName,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
                for (ref in group.refs) {
                    FlatLectureRow(
                        ref = ref,
                        progress = progress[ref.lecture.id],
                        playbackSpeed = playbackSpeed,
                        showContext = showContext,
                        scheduledDate = scheduleByLecture?.get(ref.lecture.id),
                        onToggle = { checked -> onToggleLecture(ref.lecture.id, checked) }
                    )
                }
            }
        }
    }
}
