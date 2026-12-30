package com.assetboard.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.CalendarChoice

/** Which of the phone's calendars receives the events; only calendars this app may write to. */
@Composable
fun CalendarPickerDialog(
    calendars: List<CalendarChoice>,
    selected: Long?,
    onPick: (CalendarChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("写入哪个日历", style = MaterialTheme.typography.titleLarge) },
        text = {
            if (calendars.isEmpty()) {
                Text("手机里没有可以写入的日历。先在一个日历应用里建一个，或者检查系统日历权限。", color = cs.onSurfaceVariant)
            } else {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScrollWithIndicator(rememberScrollState()).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    calendars.forEach { c ->
                        val picked = c.id == selected
                        val calColor = Color(c.color)
                        val rowShape = RoundedCornerShape(14.dp)
                        val source = remember { MutableInteractionSource() }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressScale(source, 0.98f)
                                .clip(rowShape)
                                .background(
                                    if (picked) cs.primary.copy(alpha = if (dark) 0.16f else 0.09f) else cs.surfaceContainerLow,
                                )
                                .border(
                                    width = if (picked) 1.2.dp else 0.75.dp,
                                    color = if (picked) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.65f),
                                    shape = rowShape,
                                )
                                .selectable(
                                    selected = picked,
                                    interactionSource = source,
                                    indication = LocalIndication.current,
                                    role = Role.RadioButton,
                                    onClick = { onPick(c) },
                                )
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(24.dp).clip(CircleShape).background(calColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(11.dp).clip(CircleShape).background(calColor))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    c.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (c.account.isNotBlank()) {
                                    Text(
                                        c.account,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (picked) cs.primary else Color.Transparent)
                                    .border(if (picked) 0.dp else 1.5.dp, cs.outline.copy(alpha = 0.65f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (picked) {
                                    Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
