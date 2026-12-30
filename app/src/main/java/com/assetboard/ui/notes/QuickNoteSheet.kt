package com.assetboard.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.NoteTopic
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.theme.AppTheme

/**
 * Lightweight quick-capture bottom sheet for jotting down a thought without leaving the notes tab.
 * Supports picking a topic, one-tap `#tag` insertion, saving in place, or expanding to the full editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickNoteSheet(
    topics: List<NoteTopic>,
    initialTopicId: String?,
    topTags: List<String>,
    onSave: (body: String, topicId: String?) -> Unit,
    onExpand: (body: String, topicId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var selectedTopic by rememberSaveable(initialTopicId) { mutableStateOf(initialTopicId) }
    var submitting by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val tags = remember(topTags) { topTags.take(5) }
    val hasContent = value.text.isNotBlank()

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Bolt, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("随手记", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("第一行作为标题，支持 #标签", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }

            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text("记下此刻的想法，支持 #标签…") },
                minLines = 3,
                maxLines = 7,
                shape = FieldShape,
                colors = glassFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )

            if (topics.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickTopicChip(
                        label = "未归类",
                        selected = selectedTopic == null,
                        accent = cs.onSurfaceVariant,
                        dot = cs.outline,
                        onClick = { selectedTopic = null },
                    )
                    topics.forEachIndexed { index, topic ->
                        val accent = AppTheme.extra.group(index)
                        QuickTopicChip(
                            label = topic.name,
                            selected = selectedTopic == topic.id,
                            accent = accent,
                            dot = accent,
                            onClick = { selectedTopic = topic.id },
                        )
                    }
                }
            }

            if (tags.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Tag,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    tags.forEach { tag ->
                        QuickTagChip(tag = tag) {
                            val res = NoteMarkdownEdit.insertTag(
                                value.text,
                                value.selection.start,
                                value.selection.end,
                                tag,
                            )
                            value = TextFieldValue(res.text, TextRange(res.start, res.end))
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        if (submitting) return@TextButton
                        submitting = true
                        onExpand(value.text, selectedTopic)
                    },
                    enabled = !submitting,
                ) {
                    Icon(Icons.Outlined.OpenInFull, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("展开全屏")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        if (submitting || !hasContent) return@Button
                        submitting = true
                        onSave(value.text, selectedTopic)
                    },
                    enabled = hasContent && !submitting,
                    shape = RoundedCornerShape(50),
                ) {
                    Text("保存", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun QuickTopicChip(
    label: String,
    selected: Boolean,
    accent: Color,
    dot: Color,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val shape = RoundedCornerShape(50)
    val source = remember { MutableInteractionSource() }
    val onColor = if (accent.luminance() > 0.5f) Color(0xFF12201C) else Color.White
    Row(
        Modifier
            .heightIn(min = 32.dp)
            .pressScale(source, 0.96f)
            .clip(shape)
            .background(if (selected) accent else style.fill)
            .then(if (!selected) Modifier.border(0.75.dp, style.cardOutline, shape) else Modifier)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (selected) onColor.copy(alpha = 0.85f) else dot),
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) onColor else cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 96.dp),
        )
    }
}

@Composable
private fun QuickTagChip(
    tag: String,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .height(30.dp)
            .pressScale(source, 0.96f)
            .clip(shape)
            .background(cs.primary.copy(alpha = 0.10f))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "#$tag",
            style = MaterialTheme.typography.labelMedium,
            color = cs.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 104.dp),
        )
    }
}
