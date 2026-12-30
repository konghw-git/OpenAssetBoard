package com.assetboard.ui.notes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteMarkdown.Kind
import com.assetboard.domain.notes.NoteTags
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import kotlin.math.roundToInt

/**
 * The writing surface the note and diary pages share: one text field showing a rendered Markdown
 * subset, with the real checkboxes, dividers and quote bars drawn over it. The text itself is the
 * plain Markdown the session saves, so autosave, sync and backup are untouched; the hosts keep
 * their own chrome (banners, footers, menus) and hand the differences in as slots.
 */
@Composable
fun MarkdownBody(
    state: NoteEditorState,
    modifier: Modifier = Modifier,
    minHeight: Dp = 360.dp,
    lineHeight: TextUnit = 30.sp,
    focusRequester: FocusRequester? = null,
    /** Extra modifiers on the text field itself: the diary's selection menu, say. */
    fieldExtras: Modifier = Modifier,
    onFocus: (Boolean) -> Unit = {},
    /** Said instead of the text when the body is empty. */
    hint: @Composable (TextStyle) -> Unit = {},
    /** False on the diary, whose first line is plain text rather than an implicit title. */
    promoteTitle: Boolean = true,
    readOnly: Boolean = false,
    onToggleTask: ((NoteMarkdown.Line) -> Unit)? = state::toggleTask,
    onReadClick: (() -> Unit)? = null,
    highlightRange: TextRange? = null,
    highlightVisible: Boolean = true,
    highlightAlpha: Float = 1f,
    footer: @Composable () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val value = state.value
    val doc = state.document()
    val activeLines = remember(doc, value.selection, state.focused) {
        if (state.focused) doc.lineIndexRange(value.selection.start, value.selection.end) else null
    }
    val look = remember(doc, activeLines, cs, promoteTitle) {
        if (!promoteTitle && doc.plainProse) androidx.compose.ui.text.input.VisualTransformation.None else NoteBodyLook(
            doc = doc,
            activeLines = activeLines,
            bodySize = 17.sp,
            titleSize = 26.sp,
            textColor = cs.onSurface,
            mutedColor = cs.onSurfaceVariant,
            faintColor = cs.outline,
            accent = cs.primary,
            codeBackground = cs.primary.copy(alpha = 0.06f),
            promoteTitle = promoteTitle,
        )
    }
    val density = LocalDensity.current
    val context = LocalContext.current
    val targets = remember(state.layout, doc, density) { taskTargets(state.layout, doc, density) }
    var activeLink by remember { mutableStateOf<ClickedLink?>(null) }
    val style = MaterialTheme.typography.bodyLarge.copy(
        color = cs.onSurface,
        fontSize = 17.sp,
        lineHeight = lineHeight,
        letterSpacing = 0.3.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val outerReadTap = if (readOnly && onReadClick != null) {
        Modifier.pointerInput(onReadClick, doc) {
            detectTapGestures {
                state.placeCursor(doc.text.length)
                onReadClick()
            }
        }
    } else {
        Modifier
    }
    Column(modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 6.dp)) {
        if (readOnly && doc.tables.isNotEmpty()) {
            SegmentedMarkdownReadView(
                doc = doc,
                state = state,
                style = style,
                minHeight = minHeight,
                promoteTitle = promoteTitle,
                onToggleTask = onToggleTask,
                onReadClick = onReadClick,
                onLinkClick = { activeLink = it },
                highlightRange = highlightRange,
                highlightVisible = highlightVisible,
                highlightAlpha = highlightAlpha,
            )
        } else {
            DisposableEffect(state, readOnly, doc.tables.isEmpty()) {
                state.resolveOffsetTop = null
                onDispose {}
            }
            Box(Modifier.fillMaxWidth().heightIn(min = minHeight).then(outerReadTap)) {
                Canvas(Modifier.matchParentSize()) {
                    val layout = state.layout ?: return@Canvas
                    drawCodeBlocks(
                        doc = doc,
                        layout = layout,
                        bgColor = cs.surfaceContainerHighest.copy(alpha = 0.55f),
                        borderColor = cs.outline.copy(alpha = 0.16f),
                    )
                    if (doc.tables.isNotEmpty()) {
                        drawTableBlocks(
                            doc = doc,
                            layout = layout,
                            bgColor = cs.surfaceContainerHigh.copy(alpha = 0.52f),
                            headerBgColor = cs.primary.copy(alpha = 0.08f),
                            borderColor = cs.outline.copy(alpha = 0.22f),
                        )
                    }
                }
                if (value.text.isEmpty()) hint(style)
                val showHighlight = highlightVisible && highlightAlpha > 0.01f
                if (readOnly) {
                    val readable = remember(value.text, look, highlightRange) {
                        val styled = look.filter(AnnotatedString(value.text)).text
                        if (highlightRange == null) styled else {
                            // A URL or markup token may be hidden by the Markdown preview.
                            val original = value.text.substring(highlightRange.start, highlightRange.end)
                            if (styled.text.regionMatches(highlightRange.start, original, 0, original.length)) styled
                            else AnnotatedString(styled.text.replaceRange(highlightRange.start, highlightRange.end, original),
                                styled.spanStyles, styled.paragraphStyles)
                        }
                    }
                    val rendered = remember(readable, highlightRange, showHighlight, highlightAlpha, cs) {
                        if (highlightRange == null || !showHighlight) readable else AnnotatedString.Builder(readable).apply {
                            addStyle(
                                SpanStyle(
                                    background = cs.primaryContainer.copy(alpha = highlightAlpha.coerceIn(0f, 1f)),
                                    color = if (highlightAlpha > 0.45f) cs.onPrimaryContainer else Color.Unspecified,
                                ),
                                highlightRange.start,
                                highlightRange.end,
                            )
                        }.toAnnotatedString()
                    }
                    val textTapModifier = Modifier
                        .pointerInput(doc, onReadClick, density) {
                            detectTapGestures { pos ->
                                val lay = state.layout
                                val link = if (lay != null) findLinkAtTap(doc, lay, pos, 0, density) else null
                                if (link != null) {
                                    activeLink = link
                                } else if (onReadClick != null) {
                                    val offset = lay?.getOffsetForPosition(pos)?.coerceIn(0, doc.text.length) ?: doc.text.length
                                    state.placeCursor(offset)
                                    onReadClick()
                                }
                            }
                        }
                        .semantics {
                            if (onReadClick != null) {
                                onClick {
                                    state.placeCursor(0)
                                    onReadClick()
                                    true
                                }
                            }
                        }
                    SelectionContainer {
                        Text(rendered, Modifier.fillMaxWidth().then(textTapModifier), style = style, onTextLayout = { state.layout = it })
                    }
                } else BasicTextField(
                    value = value,
                    onValueChange = state::edit,
                    textStyle = style,
                    cursorBrush = SolidColor(cs.primary),
                    visualTransformation = look,
                    onTextLayout = { state.layout = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minHeight)
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged {
                            state.focused = it.isFocused
                            onFocus(it.isFocused)
                        }
                        .then(fieldExtras),
                )
                Canvas(Modifier.matchParentSize()) {
                    val layout = state.layout ?: return@Canvas
                    if (onToggleTask == null) {
                        drawTaskBoxes(targets, cs.primary, cs.onPrimary, cs.outline)
                    }
                    drawDividers(doc, activeLines, layout, cs.outline)
                    drawQuoteBars(doc, activeLines, layout, cs.primary)
                }
                if (onToggleTask != null) targets.forEach { target ->
                    TaskToggle(target, cs.primary, cs.onPrimary, cs.outline) { onToggleTask(target.line) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        footer()
    }
    activeLink?.let { link ->
        AlertDialog(
            onDismissRequest = { activeLink = null },
            title = { Text(link.label.ifBlank { "链接操作" }, maxLines = 1) },
            text = { Text(link.url, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) },
            confirmButton = {
                TextButton(
                    onClick = {
                        activeLink = null
                        val normalized = if ("://" in link.url || link.url.startsWith("mailto:") || link.url.startsWith("tel:")) {
                            link.url
                        } else {
                            "https://${link.url}"
                        }
                        val ok = runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, normalized.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.isSuccess
                        if (!ok) Toast.makeText(context, "无法打开该链接", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("打开链接") }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    if (onReadClick != null) {
                        TextButton(
                            onClick = {
                                val offset = link.editOffset
                                activeLink = null
                                state.placeCursor(offset)
                                onReadClick()
                            },
                        ) { Text("编辑") }
                    }
                    TextButton(
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("链接", link.url))
                            Toast.makeText(context, "已复制链接", Toast.LENGTH_SHORT).show()
                            activeLink = null
                        },
                    ) { Text("复制链接") }
                }
            },
        )
    }
}

private data class ClickedLink(val label: String, val url: String, val editOffset: Int)

private fun findLinkAtTap(
    doc: NoteMarkdown.Doc,
    layout: TextLayoutResult,
    pos: Offset,
    segmentStart: Int,
    density: Density,
): ClickedLink? {
    val segLen = layout.layoutInput.text.length
    if (segLen == 0) return null
    val localOffset = layout.getOffsetForPosition(pos).coerceIn(0, segLen - 1)
    val visualLine = layout.getLineForOffset(localOffset)
    val tolerance = with(density) { 6.dp.toPx() }
    if (pos.y < layout.getLineTop(visualLine) - tolerance || pos.y > layout.getLineBottom(visualLine) + tolerance) return null
    if (pos.x < layout.getLineLeft(visualLine) - tolerance || pos.x > layout.getLineRight(visualLine) + tolerance) return null
    val docOffset = (segmentStart + localOffset).coerceIn(0, doc.text.length)
    val line = doc.lineAt(docOffset)
    for (mark in NoteMarkdown.inlineMarks(doc.text, line)) {
        if (mark.kind != NoteMarkdown.Inline.LINK) continue
        if (mark.openStart > line.start && doc.text[mark.openStart - 1] == '!') continue
        if (docOffset in mark.openStart until mark.closeEnd) {
            val label = doc.text.substring(mark.contentStart, mark.contentEnd)
            val rawTarget = doc.text.substring(mark.closeStart, mark.closeEnd)
            val url = rawTarget.removePrefix("](").removeSuffix(")").trim()
            if (url.isNotEmpty()) {
                return ClickedLink(label, url, mark.contentEnd)
            }
        }
    }
    return null
}

private sealed interface ReadSegment {
    val start: Int
    val end: Int

    data class TextRun(
        override val start: Int,
        override val end: Int,
        val text: String,
        val hasTitle: Boolean,
        val origTasksByLineIndex: Map<Int, NoteMarkdown.Line>,
    ) : ReadSegment

    data class Table(val block: NoteMarkdown.TableBlock) : ReadSegment {
        override val start: Int get() = block.start
        override val end: Int get() = block.end
    }
}

private fun buildReadSegments(doc: NoteMarkdown.Doc, promoteTitle: Boolean): List<ReadSegment> {
    if (doc.tables.isEmpty()) return emptyList()
    val out = ArrayList<ReadSegment>()
    val titleIndex = doc.titleLine?.index
    var cursorLine = 0

    fun emitTextRun(fromLine: Int, toLineInclusive: Int) {
        if (fromLine > toLineInclusive) return
        // Trim pure leading/trailing blank lines that only separate the table from prose so spacing stays tidy.
        var a = fromLine
        var b = toLineInclusive
        if (out.isNotEmpty()) {
            while (a <= b && doc.lines[a].kind == Kind.BLANK) a++
        }
        if (toLineInclusive < doc.lines.lastIndex) {
            while (b >= a && doc.lines[b].kind == Kind.BLANK) b--
        }
        if (a > b) return
        val startOffset = doc.lines[a].start
        val endOffset = doc.lines[b].end
        val slice = doc.text.substring(startOffset, endOffset)
        val taskMap = LinkedHashMap<Int, NoteMarkdown.Line>()
        for (i in a..b) {
            val line = doc.lines[i]
            if (line.kind == Kind.CHECKLIST) taskMap[i - a] = line
        }
        out += ReadSegment.TextRun(
            start = startOffset,
            end = endOffset,
            text = slice,
            hasTitle = promoteTitle && titleIndex != null && titleIndex in a..b,
            origTasksByLineIndex = taskMap,
        )
    }

    for (table in doc.tables) {
        emitTextRun(cursorLine, table.startLine - 1)
        out += ReadSegment.Table(table)
        cursorLine = table.endLine + 1
    }
    emitTextRun(cursorLine, doc.lines.lastIndex)
    return out
}

@Composable
private fun SegmentedMarkdownReadView(
    doc: NoteMarkdown.Doc,
    state: NoteEditorState,
    style: TextStyle,
    minHeight: Dp,
    promoteTitle: Boolean,
    onToggleTask: ((NoteMarkdown.Line) -> Unit)?,
    onReadClick: (() -> Unit)?,
    onLinkClick: (ClickedLink) -> Unit,
    highlightRange: TextRange?,
    highlightVisible: Boolean,
    highlightAlpha: Float,
) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val segments = remember(doc, promoteTitle) { buildReadSegments(doc, promoteTitle) }
    val segmentTops = remember(doc) { mutableStateMapOf<Int, Float>() }
    val segmentLayouts = remember(doc) { mutableStateMapOf<Int, TextLayoutResult>() }
    val showHighlight = highlightVisible && highlightAlpha > 0.01f
    val outerTap = if (onReadClick != null) {
        Modifier.pointerInput(onReadClick, doc) {
            detectTapGestures {
                state.placeCursor(doc.text.length)
                onReadClick()
            }
        }
    } else {
        Modifier
    }

    DisposableEffect(state, doc, segments) {
        state.resolveOffsetTop = { offset ->
            val segIdx = segments.indexOfFirst { offset in it.start..it.end }
                .takeIf { it >= 0 }
                ?: segments.indexOfLast { it.start <= offset }.coerceAtLeast(0)
            val segTop = segmentTops[segIdx]
            val seg = segments.getOrNull(segIdx)
            when {
                segTop == null || seg == null -> null
                seg is ReadSegment.TextRun -> {
                    val lay = segmentLayouts[segIdx]
                    if (lay != null && lay.layoutInput.text.isNotEmpty()) {
                        val rel = (offset - seg.start).coerceIn(0, lay.layoutInput.text.length - 1)
                        segTop + lay.getLineTop(lay.getLineForOffset(rel))
                    } else segTop
                }
                else -> segTop
            }
        }
        onDispose { state.resolveOffsetTop = null }
    }

    val highlightQuery = remember(doc.text, highlightRange, showHighlight) {
        if (highlightRange != null && showHighlight && highlightRange.start < highlightRange.end) {
            doc.text.substring(
                highlightRange.start.coerceIn(0, doc.text.length),
                highlightRange.end.coerceIn(0, doc.text.length),
            )
        } else null
    }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(outerTap),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        segments.forEachIndexed { idx, segment ->
            key(idx, segment.start, segment.end) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { segmentTops[idx] = it.positionInParent().y },
                ) {
                    when (segment) {
                        is ReadSegment.TextRun -> {
                            val subDoc = remember(segment.text) { NoteMarkdown.parse(segment.text) }
                            val subLook = remember(subDoc, cs, segment.hasTitle) {
                                NoteBodyLook(
                                    doc = subDoc,
                                    activeLines = null,
                                    bodySize = 17.sp,
                                    titleSize = 26.sp,
                                    textColor = cs.onSurface,
                                    mutedColor = cs.onSurfaceVariant,
                                    faintColor = cs.outline,
                                    accent = cs.primary,
                                    codeBackground = cs.primary.copy(alpha = 0.06f),
                                    promoteTitle = segment.hasTitle,
                                )
                            }
                            val subHighlight = remember(highlightRange, segment.start, segment.end) {
                                if (highlightRange != null &&
                                    highlightRange.start >= segment.start &&
                                    highlightRange.end <= segment.end &&
                                    highlightRange.start < highlightRange.end
                                ) {
                                    TextRange(highlightRange.start - segment.start, highlightRange.end - segment.start)
                                } else null
                            }
                            val readable = remember(segment.text, subLook, subHighlight) {
                                val styled = subLook.filter(AnnotatedString(segment.text)).text
                                if (subHighlight == null) styled else {
                                    val original = segment.text.substring(subHighlight.start, subHighlight.end)
                                    if (styled.text.regionMatches(subHighlight.start, original, 0, original.length)) styled
                                    else AnnotatedString(
                                        styled.text.replaceRange(subHighlight.start, subHighlight.end, original),
                                        styled.spanStyles,
                                        styled.paragraphStyles,
                                    )
                                }
                            }
                            val rendered = remember(readable, subHighlight, showHighlight, highlightAlpha, cs) {
                                if (subHighlight == null || !showHighlight) readable else AnnotatedString.Builder(readable).apply {
                                    addStyle(
                                        SpanStyle(
                                            background = cs.primaryContainer.copy(alpha = highlightAlpha.coerceIn(0f, 1f)),
                                            color = if (highlightAlpha > 0.45f) cs.onPrimaryContainer else Color.Unspecified,
                                        ),
                                        subHighlight.start,
                                        subHighlight.end,
                                    )
                                }.toAnnotatedString()
                            }
                            val subLayout = segmentLayouts[idx]
                            val targets = remember(subLayout, subDoc, density) { taskTargets(subLayout, subDoc, density) }
                            val segTapMod = Modifier
                                .pointerInput(doc, segment.start, onReadClick, density) {
                                    detectTapGestures { pos ->
                                        val lay = segmentLayouts[idx]
                                        val link = if (lay != null) findLinkAtTap(doc, lay, pos, segment.start, density) else null
                                        if (link != null) {
                                            onLinkClick(link)
                                        } else if (onReadClick != null) {
                                            val localOff = lay?.getOffsetForPosition(pos)?.coerceIn(0, segment.text.length) ?: 0
                                            state.placeCursor(segment.start + localOff)
                                            onReadClick()
                                        }
                                    }
                                }
                                .semantics {
                                    if (onReadClick != null) {
                                        onClick {
                                            state.placeCursor(segment.start)
                                            onReadClick()
                                            true
                                        }
                                    }
                                }
                            Box(Modifier.fillMaxWidth()) {
                                Canvas(Modifier.matchParentSize()) {
                                    val lay = subLayout ?: return@Canvas
                                    drawCodeBlocks(
                                        doc = subDoc,
                                        layout = lay,
                                        bgColor = cs.surfaceContainerHighest.copy(alpha = 0.55f),
                                        borderColor = cs.outline.copy(alpha = 0.16f),
                                    )
                                }
                                SelectionContainer {
                                    Text(
                                        rendered,
                                        Modifier.fillMaxWidth().then(segTapMod),
                                        style = style,
                                        onTextLayout = {
                                            segmentLayouts[idx] = it
                                            if (idx == 0) state.layout = it
                                        },
                                    )
                                }
                                Canvas(Modifier.matchParentSize()) {
                                    val lay = subLayout ?: return@Canvas
                                    if (onToggleTask == null) {
                                        drawTaskBoxes(targets, cs.primary, cs.onPrimary, cs.outline)
                                    }
                                    drawDividers(subDoc, null, lay, cs.outline)
                                    drawQuoteBars(subDoc, null, lay, cs.primary)
                                }
                                if (onToggleTask != null) targets.forEach { target ->
                                    val origLine = segment.origTasksByLineIndex[target.line.index] ?: target.line
                                    TaskToggle(target, cs.primary, cs.onPrimary, cs.outline) { onToggleTask(origLine) }
                                }
                            }
                        }
                        is ReadSegment.Table -> {
                            val tableHighlighted = highlightRange != null &&
                                showHighlight &&
                                highlightRange.start < segment.end &&
                                highlightRange.end > segment.start
                            NoteMarkdownTable(
                                doc = doc,
                                block = segment.block,
                                highlightQuery = if (tableHighlighted) highlightQuery else null,
                                highlightAlpha = highlightAlpha,
                                onTapRowOffset = onReadClick?.let { click ->
                                    { targetOffset ->
                                        state.placeCursor(targetOffset)
                                        click()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteMarkdownTable(
    doc: NoteMarkdown.Doc,
    block: NoteMarkdown.TableBlock,
    highlightQuery: String?,
    highlightAlpha: Float,
    onTapRowOffset: ((Int) -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val colCount = maxOf(block.headers.size, block.rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val allRows = remember(block) { listOf(block.headers) + block.rows }
    val rowCount = allRows.size
    val rowBottoms = remember(block) { IntArray(rowCount) }
    val cardBg = if (dark) cs.surfaceContainerLow else cs.surfaceContainerLowest
    val headerBg = cs.primary.copy(alpha = if (dark) 0.14f else 0.08f)
    val zebraBg = cs.onSurface.copy(alpha = if (dark) 0.04f else 0.025f)
    val dividerColor = cs.outlineVariant.copy(alpha = if (dark) 0.55f else 0.65f)
    val colDividerColor = cs.outlineVariant.copy(alpha = if (dark) 0.28f else 0.35f)
    val codeBg = cs.primary.copy(alpha = 0.08f)
    val tapMod = if (onTapRowOffset != null) {
        Modifier
            .pointerInput(block, doc, onTapRowOffset) {
                detectTapGestures { pos ->
                    val tappedRow = rowBottoms.indexOfFirst { pos.y <= it }.takeIf { it >= 0 } ?: 0
                    // Row 0 is header (startLine), row 1+ skips separator line (startLine + 1).
                    val targetLineIdx = if (tappedRow == 0) block.startLine else (block.startLine + 1 + tappedRow).coerceAtMost(block.endLine)
                    val targetOffset = doc.lines.getOrNull(targetLineIdx)?.start ?: block.start
                    onTapRowOffset(targetOffset)
                }
            }
            .semantics {
                onClick {
                    onTapRowOffset(block.start)
                    true
                }
            }
    } else Modifier

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(0.75.dp, dividerColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note-markdown-table")
            .then(tapMod),
    ) {
        SelectionContainer {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val minTableWidth = maxWidth
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Layout(
                        content = {
                            for (r in 0 until rowCount) {
                                val bg = when {
                                    r == 0 -> headerBg
                                    r % 2 == 0 -> zebraBg
                                    else -> Color.Transparent
                                }
                                Box(
                                    Modifier
                                        .background(bg)
                                        .drawBehind {
                                            if (r > 0) {
                                                drawLine(
                                                    color = dividerColor,
                                                    start = Offset(0f, 0f),
                                                    end = Offset(size.width, 0f),
                                                    strokeWidth = (if (r == 1) 0.9.dp else 0.5.dp).toPx(),
                                                )
                                            }
                                        },
                                )
                            }
                            for (c in 1 until colCount) {
                                Box(Modifier.background(colDividerColor))
                            }
                            for (r in 0 until rowCount) {
                                val row = allRows[r]
                                for (c in 0 until colCount) {
                                    val cell = row.getOrElse(c) { "" }
                                    val align = block.alignments.getOrElse(c) { NoteMarkdown.TableAlign.LEFT }
                                    val textAlign = when (align) {
                                        NoteMarkdown.TableAlign.LEFT -> TextAlign.Start
                                        NoteMarkdown.TableAlign.CENTER -> TextAlign.Center
                                        NoteMarkdown.TableAlign.RIGHT -> TextAlign.End
                                    }
                                    val renderedCell = remember(cell, cs.primary, codeBg, highlightQuery, highlightAlpha, cs.primaryContainer, cs.onPrimaryContainer) {
                                        renderNoteTableCell(
                                            cell = cell,
                                            accent = cs.primary,
                                            codeBg = codeBg,
                                            highlightQuery = highlightQuery,
                                            highlightBg = cs.primaryContainer.copy(alpha = highlightAlpha.coerceIn(0f, 1f)),
                                            highlightFg = if (highlightAlpha > 0.45f) cs.onPrimaryContainer else Color.Unspecified,
                                        )
                                    }
                                    Text(
                                        text = renderedCell,
                                        style = if (r == 0) {
                                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                                        } else {
                                            MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp)
                                        },
                                        color = if (r == 0) cs.onSurface else cs.onSurface.copy(alpha = 0.92f),
                                        textAlign = textAlign,
                                    )
                                }
                            }
                        },
                    ) { measurables, constraints ->
                        val minColPx = 74.dp.roundToPx()
                        val maxColPx = 210.dp.roundToPx()
                        val padHPx = 12.dp.roundToPx()
                        val colGapPx = 18.dp.roundToPx()
                        val headerPadVPx = 10.dp.roundToPx()
                        val dataPadVPx = 9.dp.roundToPx()
                        val minTablePx = minTableWidth.roundToPx()
                        val vDividerOffset = rowCount
                        val cellsOffset = rowCount + (colCount - 1)

                        val cellConstraints = Constraints(minWidth = 0, maxWidth = maxColPx)
                        val cells = Array(rowCount) { r ->
                            Array(colCount) { c ->
                                measurables[cellsOffset + r * colCount + c].measure(cellConstraints)
                            }
                        }
                        val colWidths = IntArray(colCount) { c ->
                            var w = minColPx
                            for (r in 0 until rowCount) w = maxOf(w, cells[r][c].width)
                            w
                        }
                        val naturalWidth = padHPx * 2 + colWidths.sum() + colGapPx * (colCount - 1)
                        if (naturalWidth < minTablePx) {
                            val extra = minTablePx - naturalWidth
                            val perCol = extra / colCount
                            for (c in 0 until colCount) colWidths[c] += perCol
                        }
                        val rowHeights = IntArray(rowCount) { r ->
                            val padV = if (r == 0) headerPadVPx else dataPadVPx
                            var h = 0
                            for (c in 0 until colCount) h = maxOf(h, cells[r][c].height)
                            h + padV * 2
                        }
                        val totalWidth = maxOf(
                            constraints.minWidth,
                            minTablePx,
                            padHPx * 2 + colWidths.sum() + colGapPx * (colCount - 1),
                        )
                        val totalHeight = rowHeights.sum()
                        val rowBackgrounds = Array(rowCount) { r ->
                            measurables[r].measure(Constraints.fixed(totalWidth, rowHeights[r]))
                        }
                        val vDividerWidth = 0.5.dp.roundToPx().coerceAtLeast(1)
                        val vDividers = Array(colCount - 1) { c ->
                            measurables[vDividerOffset + c].measure(Constraints.fixed(vDividerWidth, totalHeight))
                        }
                        layout(totalWidth, totalHeight) {
                            var y = 0
                            for (r in 0 until rowCount) {
                                rowBackgrounds[r].placeRelative(0, y)
                                y += rowHeights[r]
                                rowBottoms[r] = y
                            }
                            var vx = padHPx
                            for (c in 0 until colCount - 1) {
                                vx += colWidths[c]
                                vDividers[c].placeRelative(vx + colGapPx / 2, 0)
                                vx += colGapPx
                            }
                            y = 0
                            for (r in 0 until rowCount) {
                                val padV = if (r == 0) headerPadVPx else dataPadVPx
                                var x = padHPx
                                for (c in 0 until colCount) {
                                    val cellPlaceable = cells[r][c]
                                    val align = block.alignments.getOrElse(c) { NoteMarkdown.TableAlign.LEFT }
                                    val cellX = when (align) {
                                        NoteMarkdown.TableAlign.LEFT -> x
                                        NoteMarkdown.TableAlign.CENTER -> x + (colWidths[c] - cellPlaceable.width) / 2
                                        NoteMarkdown.TableAlign.RIGHT -> x + (colWidths[c] - cellPlaceable.width)
                                    }
                                    val cellY = y + (rowHeights[r] - cellPlaceable.height) / 2
                                    cellPlaceable.placeRelative(cellX, cellY.coerceAtLeast(y + padV))
                                    x += colWidths[c] + colGapPx
                                }
                                y += rowHeights[r]
                            }
                        }
                    }
                }
            }
        }
    }
}

private val NOTE_CELL_INLINE = Regex(
    """`([^`\n]+)`|!\[([^\]\n]*)\]\(([^)\n]+)\)|\[([^\]\n]+)\]\(([^)\n]+)\)|\*\*([^*\n]+?)\*\*|__([^_\n]+?)__|~~([^~\n]+?)~~|(?<![*\p{IsLatin}\p{N}_])\*([^*\n]+?)\*(?!\*)""",
)
private val CELL_BARE_URL = Regex("""https?://[^\s)\]>]+""")

private fun renderNoteTableCell(
    cell: String,
    accent: Color,
    codeBg: Color,
    highlightQuery: String?,
    highlightBg: Color,
    highlightFg: Color,
): AnnotatedString {
    val excludedTagRanges = ArrayList<IntRange>()
    val base = buildAnnotatedString {
        var cursor = 0
        for (m in NOTE_CELL_INLINE.findAll(cell)) {
            if (m.range.first > cursor) append(cell.substring(cursor, m.range.first))
            val g = m.groups
            when {
                g[1] != null -> {
                    val spanStart = length
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg))
                    append(g[1]!!.value)
                    pop()
                    excludedTagRanges += spanStart until length
                }
                g[2] != null -> {
                    val spanStart = length
                    pushStyle(SpanStyle(background = codeBg, fontWeight = FontWeight.Medium))
                    append(g[2]!!.value.ifEmpty { "图片" })
                    pop()
                    excludedTagRanges += spanStart until length
                }
                g[4] != null -> {
                    pushStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
                    append(g[4]!!.value)
                    pop()
                }
                g[6] != null || g[7] != null -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append((g[6] ?: g[7])!!.value)
                    pop()
                }
                g[8] != null -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(g[8]!!.value)
                    pop()
                }
                g[9] != null -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(g[9]!!.value)
                    pop()
                }
            }
            cursor = m.range.last + 1
        }
        if (cursor < cell.length) append(cell.substring(cursor))
        val plain = this.toAnnotatedString().text
        if ('#' in plain) {
            for (url in CELL_BARE_URL.findAll(plain)) {
                excludedTagRanges += url.range
            }
            for (tag in NoteTags.TAG.findAll(plain)) {
                val ts = tag.range.first
                val te = tag.range.last + 1
                if (excludedTagRanges.any { ts < it.last + 1 && te > it.first }) continue
                addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Medium), ts, te)
            }
        }
        if (!highlightQuery.isNullOrEmpty()) {
            for (hit in NoteMarkdown.findMatches(plain, highlightQuery)) {
                addStyle(SpanStyle(background = highlightBg, color = highlightFg), hit.first, hit.last + 1)
            }
        }
    }
    return base
}

private data class TaskTarget(
    val line: NoteMarkdown.Line,
    val boxLeft: Float,
    val boxTop: Float,
    val boxSize: Float,
    val touchLeft: Int,
    val touchTop: Int,
    val touchWidth: Int,
    val touchHeight: Int,
)

private fun taskTargets(layout: TextLayoutResult?, doc: NoteMarkdown.Doc, density: Density): List<TaskTarget> {
    if (layout == null || doc.tasks.isEmpty() || layout.layoutInput.text.isEmpty()) return emptyList()
    // The layout is built from the transformed text (zero-width markers and spaces), which has
    // the same length and offsets as the body; a length check is enough to rule out a stale one.
    val textLen = layout.layoutInput.text.length
    if (textLen != doc.text.length) return emptyList()
    val touch = with(density) { 44.dp.toPx() }.roundToInt()
    return doc.tasks.mapNotNull { line ->
        val marker = line.markerStart.coerceIn(0, textLen - 1)
        val lineIndex = layout.getLineForOffset(marker)
        val top = layout.getLineTop(lineIndex)
        val bottom = layout.getLineBottom(lineIndex)
        val left = layout.getBoundingBox(marker).left
        val boxSize = with(density) { 19.dp.toPx() }
        val boxLeft = left + with(density) { 1.dp.toPx() }
        val boxTop = (top + bottom) / 2f - boxSize / 2f
        val contentOffset = line.contentStart.coerceIn(0, textLen)
        val contentLeft = if (contentOffset < textLen && contentOffset < line.end) {
            layout.getBoundingBox(contentOffset).left
        } else {
            layout.getHorizontalPosition(contentOffset, usePrimaryDirection = true)
        }
        val desiredLeft = (boxLeft + boxSize / 2f - touch / 2f).roundToInt().coerceAtLeast(0)
        // Stop strictly before contentStart so tapping the first character of the task text places the cursor.
        val maxRight = maxOf((boxLeft + boxSize).roundToInt(), contentLeft.roundToInt() - 1)
        val touchRight = minOf(desiredLeft + touch, maxRight)
        val touchWidth = (touchRight - desiredLeft).coerceAtLeast(boxSize.roundToInt())
        val touchHeight = minOf(touch, (bottom - top).roundToInt().coerceAtLeast(boxSize.roundToInt()))
        val touchTop = ((top + bottom) / 2f).roundToInt() - touchHeight / 2
        TaskTarget(
            line = line,
            boxLeft = boxLeft,
            boxTop = boxTop,
            boxSize = boxSize,
            touchLeft = desiredLeft,
            touchTop = touchTop,
            touchWidth = touchWidth,
            touchHeight = touchHeight,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCodeBlocks(
    doc: NoteMarkdown.Doc,
    layout: TextLayoutResult,
    bgColor: Color,
    borderColor: Color,
) {
    val len = layout.layoutInput.text.length
    if (len == 0 || len != doc.text.length) return
    val maxOff = len - 1
    val padV = 4.dp.toPx()
    val radius = CornerRadius(10.dp.toPx())
    val borderStroke = Stroke(width = 0.75.dp.toPx())
    var i = 0
    while (i < doc.lines.size) {
        if (doc.lines[i].kind != Kind.CODE) {
            i++
            continue
        }
        val first = doc.lines[i]
        var j = i
        while (j + 1 < doc.lines.size && doc.lines[j + 1].kind == Kind.CODE) j++
        val last = doc.lines[j]
        val firstVisualLine = layout.getLineForOffset(first.start.coerceIn(0, maxOff))
        val lastOffset = if (last.end > last.start) (last.end - 1) else last.start
        val lastVisualLine = layout.getLineForOffset(lastOffset.coerceIn(0, maxOff))
        val top = (layout.getLineTop(firstVisualLine) - padV).coerceAtLeast(0f)
        val bottom = layout.getLineBottom(lastVisualLine) + padV
        val height = (bottom - top).coerceAtLeast(24.dp.toPx())
        drawRoundRect(bgColor, Offset(0f, top), Size(size.width, height), radius)
        drawRoundRect(borderColor, Offset(0f, top), Size(size.width, height), radius, style = borderStroke)
        i = j + 1
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTableBlocks(
    doc: NoteMarkdown.Doc,
    layout: TextLayoutResult,
    bgColor: Color,
    headerBgColor: Color,
    borderColor: Color,
) {
    val len = layout.layoutInput.text.length
    if (len == 0 || len != doc.text.length) return
    val maxOff = len - 1
    val padV = 4.dp.toPx()
    val radius = CornerRadius(10.dp.toPx())
    val borderStroke = Stroke(width = 0.75.dp.toPx())
    for (table in doc.tables) {
        val first = doc.lines.getOrNull(table.startLine) ?: continue
        val last = doc.lines.getOrNull(table.endLine) ?: continue
        val firstVisualLine = layout.getLineForOffset(first.start.coerceIn(0, maxOff))
        val headerEndOffset = if (first.end > first.start) (first.end - 1) else first.start
        val headerLastVisualLine = layout.getLineForOffset(headerEndOffset.coerceIn(0, maxOff))
        val lastOffset = if (last.end > last.start) (last.end - 1) else last.start
        val lastVisualLine = layout.getLineForOffset(lastOffset.coerceIn(0, maxOff))
        val top = (layout.getLineTop(firstVisualLine) - padV).coerceAtLeast(0f)
        val headerBottom = layout.getLineBottom(headerLastVisualLine) + 2.dp.toPx()
        val bottom = layout.getLineBottom(lastVisualLine) + padV
        val height = (bottom - top).coerceAtLeast(28.dp.toPx())
        drawRoundRect(bgColor, Offset(0f, top), Size(size.width, height), radius)
        drawRoundRect(headerBgColor, Offset(0f, top), Size(size.width, (headerBottom - top).coerceAtMost(height)), radius)
        drawRoundRect(borderColor, Offset(0f, top), Size(size.width, height), radius, style = borderStroke)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTaskBoxes(
    targets: List<TaskTarget>,
    accent: Color,
    onAccent: Color,
    border: Color,
) {
    val radius = CornerRadius(6.dp.toPx())
    for (target in targets) {
        val topLeft = Offset(target.boxLeft, target.boxTop)
        val size = Size(target.boxSize, target.boxSize)
        if (target.line.checked) {
            drawRoundRect(accent, topLeft, size, radius)
            val p = Path().apply {
                moveTo(target.boxLeft + target.boxSize * 0.24f, target.boxTop + target.boxSize * 0.52f)
                lineTo(target.boxLeft + target.boxSize * 0.43f, target.boxTop + target.boxSize * 0.70f)
                lineTo(target.boxLeft + target.boxSize * 0.77f, target.boxTop + target.boxSize * 0.31f)
            }
            drawPath(p, onAccent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawRoundRect(border.copy(alpha = 0.52f), topLeft, size, radius, style = Stroke(width = 1.6.dp.toPx()))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDividers(
    doc: NoteMarkdown.Doc,
    activeLines: IntRange?,
    layout: TextLayoutResult,
    hair: Color,
) {
    if (layout.layoutInput.text.length != doc.text.length) return
    for (line in doc.lines) {
        if (line.kind != Kind.DIVIDER || activeLines?.contains(line.index) == true) continue
        val lineIndex = layout.getLineForOffset(line.start.coerceIn(0, layout.layoutInput.text.length - 1))
        val y = (layout.getLineTop(lineIndex) + layout.getLineBottom(lineIndex)) / 2f
        drawLine(
            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, hair.copy(alpha = 0.30f), hair.copy(alpha = 0.30f), Color.Transparent)),
            Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawQuoteBars(
    doc: NoteMarkdown.Doc,
    activeLines: IntRange?,
    layout: TextLayoutResult,
    accent: Color,
) {
    if (layout.layoutInput.text.length != doc.text.length) return
    for (line in doc.lines) {
        if (line.kind != Kind.QUOTE || activeLines?.contains(line.index) == true) continue
        val first = layout.getLineForOffset(line.start.coerceIn(0, layout.layoutInput.text.length - 1))
        val last = layout.getLineForOffset((line.end - 1).coerceIn(line.start, layout.layoutInput.text.length - 1))
        val top = layout.getLineTop(first)
        val bottom = layout.getLineBottom(last)
        val x = layout.getBoundingBox(line.markerStart.coerceIn(0, layout.layoutInput.text.length - 1)).left + 1.dp.toPx()
        val barTop = top + 5.dp.toPx()
        val barHeight = (bottom - top - 10.dp.toPx()).coerceAtLeast(4.dp.toPx())
        drawRoundRect(
            accent.copy(alpha = 0.30f), Offset(x, barTop), Size(2.5.dp.toPx(), barHeight), CornerRadius(2.dp.toPx()),
        )
    }
}

@Composable
private fun TaskToggle(
    target: TaskTarget,
    accent: Color,
    onAccent: Color,
    border: Color,
    onToggle: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reducedMotion = rememberReducedMotion()
    val source = remember { MutableInteractionSource() }
    val progress by animateFloatAsState(
        targetValue = if (target.line.checked) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else Motion.snappy(),
        label = "taskCheck",
    )
    Box(
        Modifier
            .offset { IntOffset(target.touchLeft, target.touchTop) }
            .size(
                width = with(density) { target.touchWidth.toDp() },
                height = with(density) { target.touchHeight.toDp() },
            )
            .focusProperties { canFocus = false }
            .toggleable(
                value = target.line.checked,
                interactionSource = source,
                indication = null,
                role = Role.Checkbox,
                onValueChange = { next ->
                    haptic.performHapticFeedback(
                        if (next) HapticFeedbackType.Confirm else HapticFeedbackType.TextHandleMove,
                    )
                    onToggle()
                },
            )
            .semantics { contentDescription = "待办：${target.line.content.trim().ifEmpty { "空待办" }}" },
    ) {
        Canvas(Modifier.matchParentSize().pressScale(source, 0.88f)) {
            val radius = CornerRadius(6.dp.toPx())
            val localLeft = target.boxLeft - target.touchLeft
            val localTop = target.boxTop - target.touchTop
            val boxSize = target.boxSize
            val topLeft = Offset(localLeft, localTop)
            val boxRect = Size(boxSize, boxSize)
            if (progress < 0.99f) {
                drawRoundRect(
                    color = border.copy(alpha = 0.52f * (1f - progress * 0.65f)),
                    topLeft = topLeft,
                    size = boxRect,
                    cornerRadius = radius,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            if (progress > 0.01f) {
                val popScale = 0.86f + 0.14f * progress
                val scaledSize = boxSize * popScale
                val inset = (boxSize - scaledSize) * 0.5f
                drawRoundRect(
                    color = accent.copy(alpha = progress.coerceIn(0f, 1f)),
                    topLeft = Offset(localLeft + inset, localTop + inset),
                    size = Size(scaledSize, scaledSize),
                    cornerRadius = radius,
                )
                val p1 = Offset(localLeft + boxSize * 0.24f, localTop + boxSize * 0.52f)
                val p2 = Offset(localLeft + boxSize * 0.43f, localTop + boxSize * 0.70f)
                val p3 = Offset(localLeft + boxSize * 0.77f, localTop + boxSize * 0.31f)
                val path = Path().apply {
                    moveTo(p1.x, p1.y)
                    val firstLeg = (progress / 0.45f).coerceIn(0f, 1f)
                    lineTo(p1.x + (p2.x - p1.x) * firstLeg, p1.y + (p2.y - p1.y) * firstLeg)
                    if (progress > 0.45f) {
                        val secondLeg = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        lineTo(p2.x + (p3.x - p2.x) * secondLeg, p2.y + (p3.y - p2.y) * secondLeg)
                    }
                }
                drawPath(
                    path,
                    onAccent.copy(alpha = progress.coerceIn(0f, 1f)),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}
