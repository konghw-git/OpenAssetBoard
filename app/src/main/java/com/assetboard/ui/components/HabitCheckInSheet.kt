package com.assetboard.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.domain.Habit
import com.assetboard.domain.HabitDay
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitCheckInSheet(
    date: LocalDate,
    day: HabitDay,
    onToggle: (Habit) -> Unit,
    onDismiss: () -> Unit,
    isToday: Boolean = true,
    streaks: Map<String, Int> = emptyMap(),
    onToggleSkip: ((Habit) -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val spacing = AppTheme.spacing
    val reducedMotion = rememberReducedMotion()
    val targetProgress = if (day.due <= 0) 0f else (day.done.toFloat() / day.due).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetProgress,
        if (reducedMotion) snap() else Motion.soft(),
        label = "habitSheetProgress",
    )
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = spacing.lg)) {
            SheetHeader(
                title = if (isToday) "今日打卡" else "补打卡 · ${date.monthValue}月${date.dayOfMonth}日",
                icon = Icons.Outlined.TaskAlt,
                accent = cs.primary,
                closeDescription = "关闭打卡",
                onClose = dismiss,
                trailing = {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = if (dark) 0.20f else 0.12f))
                            .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.34f else 0.22f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${day.done} / ${day.due}",
                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                        )
                    }
                },
            )
            if (day.due > 0) {
                val trackShape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp)
                        .height(5.dp)
                        .clip(trackShape)
                        .background(cs.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    if (progress > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(trackShape)
                                .background(Brush.horizontalGradient(listOf(cs.primary, cs.primary.copy(alpha = 0.76f)))),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScrollWithIndicator(rememberScrollState())
                    .padding(bottom = spacing.lg),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                day.shown.forEach { habit ->
                    val checked = habit.key in day.checked
                    val active = habit.on(date)
                    val skipped = habit.key in day.skipped
                    val accent = habit.tint
                    val rowShape = RoundedCornerShape(16.dp)
                    val tileShape = RoundedCornerShape(11.dp)
                    val source = remember { MutableInteractionSource() }
                    val cardBg by animateColorAsState(
                        when {
                            checked -> accent.copy(alpha = if (dark) 0.16f else 0.09f)
                            !active -> cs.surfaceContainerLow.copy(alpha = 0.6f)
                            else -> cs.surfaceContainerLow
                        },
                        if (reducedMotion) snap() else tween(Motion.SHORT),
                        label = "habitCardBg",
                    )
                    val cardBorder by animateColorAsState(
                        if (checked) accent.copy(alpha = if (dark) 0.52f else 0.42f) else cs.outlineVariant.copy(alpha = 0.65f),
                        if (reducedMotion) snap() else tween(Motion.SHORT),
                        label = "habitCardBorder",
                    )
                    val checkScale by animateFloatAsState(
                        if (checked) 1f else 0.92f,
                        if (reducedMotion) snap() else Motion.snappy(),
                        label = "habitCheckScale",
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressScale(source, 0.98f)
                            .clip(rowShape)
                            .background(cardBg)
                            .border(if (checked) 1.2.dp else 0.75.dp, cardBorder, rowShape)
                            .toggleable(
                                value = checked,
                                enabled = active,
                                interactionSource = source,
                                indication = LocalIndication.current,
                                role = Role.Checkbox,
                            ) { onToggle(habit) }
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(tileShape)
                                .background(accent.copy(alpha = if (checked) (if (dark) 0.28f else 0.20f) else (if (dark) 0.18f else 0.11f)))
                                .border(0.7.dp, accent.copy(alpha = if (active) 0.26f else 0.12f), tileShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                habit.iconVector,
                                contentDescription = null,
                                tint = if (active) accent else accent.copy(alpha = 0.45f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    habit.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) cs.onSurface else cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                val streak = streaks[habit.key] ?: 0
                                if (streak > 0) {
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(accent.copy(alpha = if (dark) 0.20f else 0.12f))
                                            .padding(horizontal = 6.5.dp, vertical = 1.5.dp),
                                    ) {
                                        Text(
                                            "连续 $streak 天",
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = accent,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            if (habit.rubric.isNotBlank()) {
                                Text(
                                    habit.rubric,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!active) {
                            Pill("已移除", cs.onSurfaceVariant)
                        } else if (onToggleSkip != null) {
                            Box(
                                Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (skipped) cs.secondaryContainer
                                        else cs.surfaceContainerHighest.copy(alpha = 0.72f),
                                    )
                                    .border(
                                        0.6.dp,
                                        if (skipped) cs.secondary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.65f),
                                        RoundedCornerShape(50),
                                    )
                                    .clickable(role = Role.Button) { onToggleSkip(habit) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (skipped) "休息中" else "休息",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (skipped) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (skipped) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        } else if (skipped) {
                            Pill("休息", cs.onSurfaceVariant)
                        }
                        Box(
                            Modifier
                                .size(24.dp)
                                .scale(checkScale)
                                .clip(CircleShape)
                                .background(if (checked) accent else Color.Transparent)
                                .border(
                                    width = if (checked) 0.dp else 1.6.dp,
                                    color = if (active) cs.outline.copy(alpha = 0.72f) else cs.outline.copy(alpha = 0.30f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                checked,
                                enter = if (reducedMotion) {
                                    fadeIn(tween(80))
                                } else {
                                    scaleIn(Motion.snappy(), initialScale = 0.72f) + fadeIn(tween(Motion.SHORT))
                                },
                                exit = fadeOut(tween(110)),
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    null,
                                    tint = contrastingInkOn(accent),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
