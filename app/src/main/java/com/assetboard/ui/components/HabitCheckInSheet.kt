package com.assetboard.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.assetboard.domain.Habit
import com.assetboard.domain.HabitDay
import com.assetboard.ui.theme.AppTheme
import java.time.LocalDate

@Composable
internal fun HabitCheckInSheet(date: LocalDate, day: HabitDay, onToggle: (Habit) -> Unit, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val spacing = AppTheme.spacing
    GlassSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = spacing.lg)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("今日打卡", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Text("${day.done} / ${day.due}", style = MaterialTheme.typography.labelLarge, color = cs.primary)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "关闭打卡") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScrollWithIndicator(rememberScrollState()).padding(bottom = spacing.lg)) {
                day.shown.forEach { habit ->
                    val checked = habit.key in day.checked
                    val active = habit.on(date)
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .toggleable(value = checked, enabled = active, role = Role.Checkbox) { onToggle(habit) }
                            .heightIn(min = 48.dp).padding(horizontal = spacing.sm, vertical = spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked, onCheckedChange = null, enabled = active)
                        Column(Modifier.weight(1f)) {
                            Text(habit.label, style = MaterialTheme.typography.bodyLarge)
                            if (habit.rubric.isNotBlank()) Text(habit.rubric, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        if (!active || habit.key in day.skipped) {
                            Text(if (active) "休息" else "已移除", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
