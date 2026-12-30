package com.assetboard.ui.diary

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.Note
import com.assetboard.data.NoteText
import com.assetboard.data.NoteTopic
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.notes.ExtractOrigin
import com.assetboard.ui.notes.NotePicker
import com.assetboard.ui.notes.extractBlock
import com.assetboard.ui.notes.extractBody
import com.assetboard.ui.theme.NumberStyle

/**
 * Copies parts of a day's diary into a note; the original stays as it is. Read-only apart
 * from the optional title, so opening it never brings up the keyboard. Appending picks the note
 * on a second page of the same sheet with smooth spring height adaptation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtractSheet(
    origin: ExtractOrigin,
    text: String,
    notes: List<Note>,
    topics: List<NoteTopic>,
    /** The text is what was selected in the diary: all of it starts ticked. */
    fromSelection: Boolean = false,
    onDismiss: () -> Unit,
    onSaveNew: (body: String) -> Unit,
    onAppend: (note: Note, block: String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val paragraphs = remember(text) { NoteText.paragraphs(text) }
    // A single paragraph is what there is to take; with more, the user picks.
    var picked by rememberSaveable(text) { mutableStateOf(if (paragraphs.size == 1 || fromSelection) paragraphs.indices.toList() else emptyList()) }
    var title by rememberSaveable { mutableStateOf(origin.defaultTitle) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val chosen = paragraphs.filterIndexed { i, _ -> i in picked }
    val all = picked.size == paragraphs.size

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        // Back from the picker returns to the paragraphs, not out of the sheet.
        BackHandler(choosing) { choosing = false }
        AnimatedContent(
            choosing,
            transitionSpec = {
                val transform = if (reducedMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                } else {
                    val forward = targetState
                    (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(Motion.SHORT))) togetherWith
                        (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(120)))
                }
                transform using SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> Motion.soft() })
            },
            label = "extract",
        ) { picking ->
            if (picking) {
                NotePicker(
                    notes = notes,
                    topics = topics,
                    onBack = { choosing = false },
                    onPick = { n ->
                        if (!saving) {
                            saving = true
                            val block = extractBlock(origin.blockHeader, chosen)
                            runAfterHide { onAppend(n, block) }
                        }
                    },
                    onClose = dismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 14.dp)
                        .imePadding()
                        .navigationBarsPadding(),
                )
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 14.dp)
                        .imePadding()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHeader(
                        title = "提炼到笔记",
                        subtitle = if (fromSelection) "${origin.label} · 选中的文字，原文不变" else "${origin.label} · 勾选要留下的段落，原文不变",
                        icon = Icons.Outlined.Lightbulb,
                        accent = cs.primary,
                        closeDescription = "关闭",
                        onClose = dismiss,
                        trailing = {
                            if (paragraphs.size > 1) {
                                val toggleSource = remember { MutableInteractionSource() }
                                val pillShape = RoundedCornerShape(50)
                                Box(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(pillShape)
                                        .clickable(
                                            interactionSource = toggleSource,
                                            indication = LocalIndication.current,
                                            role = Role.Button,
                                        ) {
                                            picked = if (all) emptyList() else paragraphs.indices.toList()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (all) "全不选" else "全选",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.primary,
                                        modifier = Modifier
                                            .pressScale(toggleSource, 0.94f)
                                            .clip(pillShape)
                                            .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.10f))
                                            .border(0.65.dp, cs.primary.copy(alpha = 0.28f), pillShape)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        },
                    )
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScrollWithIndicator(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it.replace('\n', ' ') },
                                label = { Text("新笔记的标题") },
                                placeholder = { Text(origin.defaultTitle) },
                                supportingText = { Text("不填就用「${origin.defaultTitle}」；追加到已有笔记时不用") },
                                trailingIcon = if (title.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { title = "" }) {
                                            Icon(Icons.Default.Close, "清空标题")
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = FieldShape,
                                colors = glassFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        paragraphs.forEachIndexed { i, p ->
                            Paragraph(p, i in picked) {
                                picked = if (i in picked) picked - i else (picked + i).sorted()
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val appendSource = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = { choosing = true },
                            enabled = chosen.isNotEmpty() && !saving,
                            interactionSource = appendSource,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                0.9.dp,
                                if (chosen.isNotEmpty()) cs.primary.copy(alpha = 0.42f) else cs.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(appendSource, 0.96f),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("追加到笔记…", style = MaterialTheme.typography.labelLarge)
                        }
                        val saveSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                if (!saving && chosen.isNotEmpty()) {
                                    saving = true
                                    val newBody = extractBody(title, origin.defaultTitle, chosen)
                                    runAfterHide { onSaveNew(newBody) }
                                }
                            },
                            enabled = chosen.isNotEmpty() && !saving,
                            interactionSource = saveSource,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(saveSource, 0.96f),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.NoteAdd, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (chosen.isEmpty()) "存为新笔记" else "存为新笔记 · ${chosen.size}",
                                style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Paragraph(text: String, checked: Boolean, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        if (checked) cs.primary.copy(alpha = if (dark) 0.16f else 0.09f) else if (dark) cs.surfaceContainerHigh.copy(alpha = 0.55f) else cs.surfaceContainerLowest,
        tween(Motion.SHORT),
        label = "para",
    )
    val edge by animateColorAsState(
        if (checked) cs.primary.copy(alpha = if (dark) 0.60f else 0.50f) else cs.outlineVariant.copy(alpha = 0.58f),
        tween(Motion.SHORT),
        label = "edge",
    )
    val checkScale by animateFloatAsState(
        if (checked) 1f else 0.92f,
        Motion.snappy(),
        label = "paraCheck",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .clip(shape)
            .background(bg)
            .border(if (checked) 1.15.dp else 0.7.dp, edge, shape)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Checkbox,
            ) { onToggle() }
            .padding(horizontal = 13.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .scale(checkScale)
                .clip(CircleShape)
                .background(if (checked) cs.primary else Color.Transparent)
                .border(if (checked) 0.dp else 1.5.dp, cs.outline.copy(alpha = 0.68f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(checked, enter = scaleIn(Motion.snappy()) + fadeIn(tween(120)), exit = fadeOut(tween(100))) {
                Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(14.dp))
            }
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (checked) cs.onSurface else cs.onSurfaceVariant,
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
