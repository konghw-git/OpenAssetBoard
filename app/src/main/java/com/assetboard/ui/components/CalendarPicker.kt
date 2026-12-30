package com.assetboard.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarPickerDialog(
    calendars: List<CalendarChoice>,
    selected: Long?,
    onPick: (CalendarChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "写入哪个日历",
                subtitle = if (calendars.isNotEmpty()) "仅显示本应用可写入的系统日历" else null,
                icon = Icons.Default.CalendarMonth,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )
            if (calendars.isEmpty()) {
                SheetGroupCard {
                    Text(
                        "手机里没有可以写入的日历。先在一个日历应用里建一个，或者检查系统日历权限。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            } else {
                SheetGroupCard(contentPadding = PaddingValues(10.dp)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScrollWithIndicator(rememberScrollState())
                            .selectableGroup(),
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
                                        if (picked) cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)
                                        else cs.surfaceContainerLow.copy(alpha = if (dark) 0.72f else 0.85f),
                                    )
                                    .border(
                                        width = if (picked) 1.1.dp else 0.65.dp,
                                        color = if (picked) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.60f),
                                        shape = rowShape,
                                    )
                                    .selectable(
                                        selected = picked,
                                        interactionSource = source,
                                        indication = LocalIndication.current,
                                        role = Role.RadioButton,
                                        onClick = { runAfterHide { onPick(c) } },
                                    )
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape).background(calColor.copy(alpha = 0.18f)),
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
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (picked) cs.primary else Color.Transparent)
                                        .border(if (picked) 0.dp else 1.5.dp, cs.outline.copy(alpha = 0.65f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (picked) {
                                        Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val cancelSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(cancelSource, 0.97f)
                    .clip(pillShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                    .clickable(
                        interactionSource = cancelSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = dismiss,
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "取消",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}
