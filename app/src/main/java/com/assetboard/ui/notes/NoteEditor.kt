package com.assetboard.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FormatIndentDecrease
import androidx.compose.material.icons.outlined.FormatIndentIncrease
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Toc
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.NoteSession
import com.assetboard.domain.AiAction
import com.assetboard.domain.Dates
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteMarkdown.Kind
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.frosted
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The note page's writing block: the shared [MarkdownBody] under the note's own chrome — the
 * unsaved banner, cursor-into-view scrolling, and the outline's jumps into the text.
 */
@Composable
fun NoteEditor(
    session: NoteSession,
    state: NoteEditorState,
    autoFocus: Boolean,
    scrollState: ScrollState,
    onFocus: (Boolean) -> Unit,
    editing: Boolean = true,
    onRequestEdit: (() -> Unit)? = null,
    bottomInset: Dp = 64.dp,
    highlightRange: TextRange? = null,
    highlightVisible: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val status by session.status.collectAsStateWithLifecycle()
    val value = state.value
    // External text (an append from the diary, a restore) lands under the cursor; our own
    // keystrokes are already equal and this is a no-op. Collecting without a state keeps the
    // page from recomposing a second time per keystroke.
    LaunchedEffect(session) {
        session.text.collect { text ->
            if (session.status.value != NoteSession.Status.UNSAVED) state.sync(text)
        }
    }
    val density = LocalDensity.current
    val focus = remember { FocusRequester() }
    var editorTop by remember { mutableIntStateOf(0) }
    var textTop by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    SideEffect {
        val layout = state.layout
        val textLength = value.text.length
        state.jumpTo = { offset ->
            val resolvedTop = state.resolveOffsetTop?.invoke(offset)
            val lineTop = resolvedTop ?: if (layout != null && layout.layoutInput.text.length == textLength && textLength > 0) {
                val line = layout.getLineForOffset(offset.coerceIn(0, textLength - 1))
                layout.getLineTop(line)
            } else null
            if (lineTop != null) {
                scope.launch {
                    val top = editorTop + textTop + lineTop.roundToInt() - with(density) { 20.dp.toPx() }.toInt()
                    scrollState.animateScrollTo(top.coerceAtLeast(0))
                }
            }
        }
    }

    // New notes wait ~260ms for the push transition to settle before raising the keyboard;
    // existing notes focus immediately when the user taps 编辑 or taps the reading body.
    var initialNewNoteFocusPending by remember(session) { mutableStateOf(autoFocus) }
    DelayedFocusEffect(
        focusRequester = focus,
        enabled = editing && initialNewNoteFocusPending,
        onFocused = {
            initialNewNoteFocusPending = false
            keyboard?.show()
        },
    )
    LaunchedEffect(session, editing, initialNewNoteFocusPending) {
        if (editing && !initialNewNoteFocusPending) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    LaunchedEffect(state.focused, value.selection.start, value.selection.end, state.layout, scrollState.viewportSize, bottomInset) {
        if (!state.focused) return@LaunchedEffect
        val layout = state.layout ?: return@LaunchedEffect
        val textLen = value.text.length
        if (layout.layoutInput.text.length != textLen || scrollState.viewportSize <= 0) return@LaunchedEffect
        val safeOffset = value.selection.end.coerceIn(0, textLen)
        val cursorRect = runCatching { layout.getCursorRect(safeOffset) }.getOrNull()
        val lineIndex = layout.getLineForOffset(safeOffset)
        val baseY = editorTop + textTop + with(density) { 8.dp.toPx() }
        val lineTop = baseY + (cursorRect?.top ?: layout.getLineTop(lineIndex))
        val lineBottom = baseY + (cursorRect?.bottom ?: layout.getLineBottom(lineIndex))
        val clearanceBottom = with(density) { (bottomInset + 24.dp).toPx() }
        val clearanceTop = with(density) { 16.dp.toPx() }
        val visibleBottom = scrollState.value + scrollState.viewportSize - clearanceBottom
        val visibleTop = scrollState.value + clearanceTop
        val target = when {
            lineBottom > visibleBottom -> (lineBottom - scrollState.viewportSize + clearanceBottom).roundToInt()
            lineTop < visibleTop -> (lineTop - clearanceTop).roundToInt()
            else -> null
        }
        if (target != null) {
            scrollState.animateScrollTo(target.coerceIn(0, scrollState.maxValue))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { editorTop = it.positionInParent().y.roundToInt() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (status == NoteSession.Status.UNSAVED) {
            val warnShape = MaterialTheme.shapes.large
            Box(
                Modifier
                    .fillMaxWidth()
                    .glass(warnShape, glass, cs.error.copy(alpha = 0.12f))
                    .border(0.75.dp, cs.error.copy(alpha = 0.30f), warnShape)
                    .clip(warnShape),
            ) {
                Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "无法保存，请先复制内容",
                        color = cs.error,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("笔记", value.text))
                    }) { Text("复制全部", color = cs.error, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().onGloballyPositioned { textTop = it.positionInParent().y.roundToInt() }) {
            MarkdownBody(
                state = state,
                minHeight = if (editing) 280.dp else 0.dp,
                lineHeight = 30.sp,
                focusRequester = focus,
                onFocus = onFocus,
                readOnly = !editing,
                onToggleTask = state::toggleTask,
                onReadClick = onRequestEdit,
                highlightRange = highlightRange,
                highlightVisible = highlightVisible,
                hint = { style -> EmptyHint(style, cs.onSurfaceVariant) },
            )
        }
    }
}

@Composable
private fun EmptyHint(style: androidx.compose.ui.text.TextStyle, hint: Color) {
    Column {
        Text("标题", style = style.copy(color = hint, fontSize = 24.sp, fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(6.dp))
        Text("第一行是标题，换行写正文。", style = style.copy(color = hint))
    }
}

@Composable
internal fun LocalSaveStatus(dirty: Boolean, savedAt: Long?, hasText: Boolean) {
    val label = when {
        dirty -> "正在保存到本机…"
        savedAt != null -> "已存本机 " + Dates.time(savedAt)
        hasText -> "已存本机"
        else -> "输入后自动保存"
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Single-row horizontally scrollable `#tag` suggestions shown above [NoteFormatBar] while typing `#`. */
@Composable
fun TagSuggestionBar(
    tags: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val rowScroll = rememberScrollState()
    val barShape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .frosted(LocalBackdrop.current, barShape, glass, elevation = 10.dp)
            .clip(barShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Outlined.Tag,
            contentDescription = null,
            tint = cs.primary,
            modifier = Modifier.size(15.dp),
        )
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rowScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tags.forEach { tag ->
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .focusProperties { canFocus = false }
                        .clickable(
                            interactionSource = source,
                            indication = ripple(bounded = true),
                            role = Role.Button,
                            onClick = { onPick(tag) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .height(32.dp)
                            .pressScale(source, 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = 0.12f))
                            .border(0.6.dp, cs.primary.copy(alpha = 0.22f), RoundedCornerShape(50))
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "#$tag",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Single-row horizontally scrollable formatting bar with a pinned AI menu on the right. */
@Composable
fun NoteFormatBar(
    state: NoteEditorState,
    modifier: Modifier = Modifier,
    onAi: (AiAction) -> Unit = {},
    aiBusy: AiAction? = null,
    onOutline: (() -> Unit)? = null,
    showUndoRedo: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val doc = state.document()
    val line = state.currentLine(doc)
    val activeInlines = remember(doc, state.value.selection.start) {
        NoteMarkdown.activeInlines(doc, state.value.selection.start)
    }
    val rowScroll = rememberScrollState()
    val barShape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .testTag("note-format-bar")
            .frosted(LocalBackdrop.current, barShape, glass, elevation = 12.dp)
            .clip(barShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rowScroll),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            FormatButton(Icons.Outlined.CheckBox, "待办清单", "待办清单：可勾选的待办", line.kind == Kind.CHECKLIST) { state.format(Format.CHECKLIST) }
            FormatButton(Icons.Outlined.FormatListBulleted, "无序列表", "无序列表", line.kind == Kind.BULLET) { state.format(Format.BULLET) }
            FormatButton(Icons.Outlined.FormatListNumbered, "有序列表", "有序列表", line.kind == Kind.NUMBERED) { state.format(Format.NUMBERED) }
            HeadingButton("H1", "一级标题", "一级标题", line.kind == Kind.HEADING && line.level == 1) { state.format(Format.H1) }
            HeadingButton("H2", "二级标题", "二级标题：将当前段落加入大纲", line.kind == Kind.HEADING && line.level == 2) { state.format(Format.H2) }
            HeadingButton("H3", "三级标题", "三级标题", line.kind == Kind.HEADING && line.level == 3) { state.format(Format.H3) }
            FormatButton(Icons.Filled.FormatBold, "加粗", "加粗", NoteMarkdown.Inline.BOLD in activeInlines) { state.format(Format.BOLD) }
            FormatButton(Icons.Filled.FormatItalic, "斜体", "斜体", NoteMarkdown.Inline.ITALIC in activeInlines) { state.format(Format.ITALIC) }
            FormatButton(Icons.Outlined.FormatQuote, "引用", "引用", line.kind == Kind.QUOTE) { state.format(Format.QUOTE) }
            FormatButton(Icons.Outlined.Tag, "标签", "插入 #标签", false) { state.insertTag() }
            FormatButton(Icons.Outlined.Code, "行内代码", "行内代码", NoteMarkdown.Inline.CODE in activeInlines) { state.format(Format.CODE) }
            FormatButton(Icons.Filled.FormatStrikethrough, "删除线", "删除线", NoteMarkdown.Inline.STRIKE in activeInlines) { state.format(Format.STRIKE) }
            FormatButton(Icons.Outlined.HorizontalRule, "分割线", "分割线", line.kind == Kind.DIVIDER) { state.format(Format.DIVIDER) }
            FormatButton(Icons.Outlined.FormatIndentIncrease, "增加缩进", "增加缩进", false) { state.format(Format.INDENT) }
            FormatButton(Icons.Outlined.FormatIndentDecrease, "减少缩进", "减少缩进", false) { state.format(Format.OUTDENT) }
            if (showUndoRedo) {
                FormatButton(Icons.Outlined.Undo, "撤销", "撤销上一步", false, enabled = state.canUndo) { state.undo() }
                FormatButton(Icons.Outlined.Redo, "重做", "重做被撤销的一步", false, enabled = state.canRedo) { state.redo() }
            }
            onOutline?.let {
                FormatButton(Icons.Outlined.Toc, "大纲", "大纲：按标题跳转，也可以用 AI 整理全文结构", false, onClick = it)
            }
        }
        Box(
            Modifier
                .padding(horizontal = 4.dp)
                .width(0.5.dp)
                .height(24.dp)
                .background(cs.outline.copy(alpha = 0.22f)),
        )
        AiMenuButton(aiBusy = aiBusy, onAi = onAi)
    }
}

private typealias Format = NoteMarkdownEdit.Format

/**
 * A bar button: a tap runs it, a long press says what it does. The tip is a small surface above
 * the button, gone again on its own, so it never blocks the writing.
 */
@Composable
private fun TooltippedButton(
    tip: String,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    active: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    var showing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // One timer at a time: a second long press takes over, so the first one's delay cannot
    // hide the new tip early.
    var tipJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    Box(
        Modifier
            .width(size)
            .height(48.dp)
            .then(if (enabled) Modifier.pressScale(source, 0.92f) else Modifier)
            .clip(MaterialTheme.shapes.small)
            .background(if (active) cs.primary.copy(alpha = 0.14f) else Color.Transparent)
            .focusProperties { canFocus = false }
            .semantics { selected = active }
            .combinedClickable(
                interactionSource = source,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showing = true
                    tipJob?.cancel()
                    tipJob = scope.launch {
                        kotlinx.coroutines.delay(TIP_MS)
                        showing = false
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (showing) {
            val density = LocalDensity.current
            val up = with(density) { (size / 2 + 22.dp).roundToPx() }
            Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -up)) {
                Surface(shape = RoundedCornerShape(10.dp), color = cs.inverseSurface, shadowElevation = 6.dp) {
                    Text(
                        tip,
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

private const val TIP_MS = 1_800L

@Composable
private fun HeadingButton(text: String, label: String, tip: String, active: Boolean, size: Dp = 42.dp, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    TooltippedButton(tip, size = size, active = active, onClick = onClick) {
        Box(Modifier.semantics { contentDescription = label }) {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                color = if (active) cs.primary else cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FormatButton(
    icon: ImageVector,
    label: String,
    tip: String,
    active: Boolean,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    TooltippedButton(tip, enabled = enabled, size = size, active = active, onClick = onClick) {
        Box(Modifier.semantics { contentDescription = label }) {
            Icon(
                icon, null,
                tint = (if (active) cs.primary else cs.onSurfaceVariant).copy(alpha = if (enabled) 1f else 0.4f),
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/** Pinned AI menu trigger on the right of the format bar; the stream preview owns progress. */
@Composable
private fun AiMenuButton(
    aiBusy: AiAction?,
    onAi: (AiAction) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    var menuOpen by remember { mutableStateOf(false) }
    val busy = aiBusy != null
    val pulse = if (busy && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "aiBusy")
        transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
            label = "aiPulse",
        ).value
    } else {
        1f
    }
    val source = remember { MutableInteractionSource() }
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .height(48.dp)
                .focusProperties { canFocus = false }
                .semantics { contentDescription = "AI 助手" }
                .clickable(
                    interactionSource = source,
                    indication = null,
                    enabled = !busy,
                    role = Role.Button,
                    onClick = { menuOpen = true },
                )
                .padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .height(34.dp)
                    .then(if (!busy) Modifier.pressScale(source, 0.93f) else Modifier)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (busy) cs.primary.copy(alpha = 0.22f * pulse) else cs.primary.copy(alpha = 0.12f))
                    .border(0.6.dp, cs.primary.copy(alpha = 0.24f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = cs.primary.copy(alpha = pulse),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    if (busy) "AI…" else "AI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary.copy(alpha = pulse),
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = cs.surfaceContainer,
        ) {
            AiMenuItem(
                icon = Icons.Outlined.AutoFixHigh,
                title = "AI 排版",
                subtitle = "整理结构与小标题",
                onClick = {
                    menuOpen = false
                    onAi(AiAction.FORMAT)
                },
            )
            AiMenuItem(
                icon = Icons.Outlined.Spellcheck,
                title = "润色表达",
                subtitle = "保留原意让语句更流畅",
                onClick = {
                    menuOpen = false
                    onAi(AiAction.POLISH)
                },
            )
            AiMenuItem(
                icon = Icons.Outlined.AutoAwesome,
                title = "提炼要点",
                subtitle = "提炼核心结论与待办清单",
                onClick = {
                    menuOpen = false
                    onAi(AiAction.SUMMARIZE)
                },
            )
        }
    }
}

@Composable
private fun AiMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    DropdownMenuItem(
        leadingIcon = {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(cs.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(17.dp))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        },
        onClick = onClick,
    )
}

/** The outline's way in while reading: a frosted glass pill floating above the note text. */
@Composable
fun NoteOutlinePill(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(50)
    Row(
        Modifier
            .height(48.dp)
            .pressScale(source, 0.95f)
            .frosted(LocalBackdrop.current, pillShape, glass, elevation = 10.dp)
            .clip(pillShape)
            .focusProperties { canFocus = false }
            .semantics { contentDescription = "大纲" }
            .clickable(interactionSource = source, indication = ripple(bounded = true), onClick = onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Toc, null, tint = cs.primary, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text("大纲", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
    }
}

/** The document's structure: its headings, and a way to the first unfinished task. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteOutlineSheet(
    doc: NoteMarkdown.Doc,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
    onOrganize: (() -> Unit)? = null,
    onSummarize: (() -> Unit)? = null,
    aiBusy: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "大纲",
                subtitle = buildString {
                    append("${doc.headings.size} 个小标题 · ${doc.wordCount} 字")
                    if (doc.tasks.isNotEmpty()) append(" · 待办 ${doc.doneTasks}/${doc.tasks.size}")
                },
                icon = Icons.Outlined.Toc,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )
            if (onOrganize != null || onSummarize != null) {
                val aiShape = RoundedCornerShape(16.dp)
                val canRun = doc.text.isNotBlank() && !aiBusy
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(aiShape)
                        .background(cs.primary.copy(alpha = 0.065f))
                        .border(0.75.dp, cs.primary.copy(alpha = 0.18f), aiShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(15.dp))
                        Text(
                            "整理结构或一键提炼核心要点与待办。",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onSummarize != null) {
                            OutlineAiPill(
                                icon = Icons.Outlined.AutoAwesome,
                                label = "AI提炼要点",
                                enabled = canRun,
                                onClick = { runAfterHide { onSummarize() } },
                            )
                        }
                        if (onOrganize != null) {
                            OutlineAiPill(
                                icon = Icons.Outlined.AutoFixHigh,
                                label = "AI整理大纲",
                                enabled = canRun,
                                onClick = { runAfterHide { onOrganize() } },
                            )
                        }
                    }
                }
            }
            if (doc.headings.isEmpty()) {
                EmptyOutline()
            } else {
                SheetGroupCard(contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp)) {
                    doc.headings.forEachIndexed { idx, heading ->
                        if (idx > 0) RowDivider(startIndent = (12 + (heading.level - 1) * 14).dp)
                        OutlineRow(heading) { runAfterHide { onJump(heading.offset) } }
                    }
                }
            }
            if (doc.tasks.isNotEmpty()) {
                val first = doc.tasks.firstOrNull { !it.checked }
                val taskSource = remember { MutableInteractionSource() }
                SheetGroupCard(contentPadding = PaddingValues(4.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (first != null) Modifier.pressScale(taskSource, 0.985f) else Modifier)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                enabled = first != null,
                                interactionSource = taskSource,
                                indication = LocalIndication.current,
                            ) { first?.let { runAfterHide { onJump(it.start) } } }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(cs.primary.copy(alpha = 0.11f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.CheckBox, null, tint = cs.primary, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "待办 ${doc.doneTasks}/${doc.tasks.size}",
                                style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                            )
                            Text(
                                if (first != null) "跳到第一条未完成" else "都完成了",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        if (first != null) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.outline, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlineAiPill(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val tint = if (enabled) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.45f)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .then(if (enabled) Modifier.pressScale(source, 0.95f) else Modifier)
                .clip(shape)
                .background(if (enabled) cs.primaryContainer.copy(alpha = 0.85f) else cs.surfaceContainerHigh)
                .border(0.75.dp, if (enabled) cs.primary.copy(alpha = 0.28f) else cs.outlineVariant, shape)
                .padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) cs.onPrimaryContainer else tint, maxLines = 1)
        }
    }
}

@Composable
private fun OutlineRow(heading: NoteMarkdown.Heading, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(start = (10 + (heading.level - 1) * 14).dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(cs.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "H${heading.level.coerceAtMost(6)}",
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = cs.primary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            heading.text,
            style = if (heading.level <= 2) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = if (heading.level <= 2) FontWeight.Medium else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.outline, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun EmptyOutline() {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(54.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Toc, null, tint = cs.primary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("还没有小标题", style = MaterialTheme.typography.titleMedium)
        Text(
            "用 AI 整理全文结构，或在工具栏设置标题。短笔记也可以直接阅读，无需强行分节。",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("# 一级", "## 二级", "### 三级").forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = cs.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}
