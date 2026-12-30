package com.assetboard.ui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.NoteTopic
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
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

    val tags = remember(topTags) { topTags.take(5) }
    val hasContent = value.text.isNotBlank()

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        DelayedFocusEffect(focus)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 14.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "随手记",
                subtitle = "第一行作为标题，支持 #标签",
                icon = Icons.Outlined.Bolt,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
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
            }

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
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val expandSource = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = {
                        if (submitting) return@OutlinedButton
                        submitting = true
                        val draftText = value.text
                        val topic = selectedTopic
                        runAfterHide { onExpand(draftText, topic) }
                    },
                    enabled = !submitting,
                    interactionSource = expandSource,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp).pressScale(expandSource, 0.96f),
                ) {
                    Icon(Icons.Outlined.OpenInFull, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("展开全屏", style = MaterialTheme.typography.labelLarge)
                }
                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        if (submitting || !hasContent) return@Button
                        submitting = true
                        val draftText = value.text
                        val topic = selectedTopic
                        runAfterHide { onSave(draftText, topic) }
                    },
                    enabled = hasContent && !submitting,
                    interactionSource = saveSource,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(saveSource, 0.96f),
                ) {
                    Text("保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
    val dark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(50)
    val source = remember { MutableInteractionSource() }
    val onColor = contrastingInkOn(accent)
    val unselectedFill = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.72f) else cs.surfaceContainerLowest
    val unselectedBorder = cs.outlineVariant.copy(alpha = if (dark) 0.45f else 0.60f)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 34.dp)
                .pressScale(source, 0.95f)
                .clip(shape)
                .background(if (selected) accent else unselectedFill)
                .then(if (!selected) Modifier.border(0.75.dp, unselectedBorder, shape) else Modifier)
                .padding(horizontal = 12.dp, vertical = 7.dp),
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
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) onColor else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 104.dp),
            )
        }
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
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 32.dp)
                .pressScale(source, 0.95f)
                .clip(shape)
                .background(cs.primary.copy(alpha = 0.10f))
                .border(0.6.dp, cs.primary.copy(alpha = 0.22f), shape)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "#$tag",
                style = MaterialTheme.typography.labelMedium,
                color = cs.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 112.dp),
            )
        }
    }
}
