package com.assetboard.ui.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay

internal enum class MdTableAlign { LEFT, CENTER, RIGHT }

internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletItem(val indent: Int, val text: String) : MdBlock
    data class NumberedItem(val indent: Int, val marker: String, val text: String) : MdBlock
    data class CheckItem(val indent: Int, val checked: Boolean, val text: String) : MdBlock
    data class Quote(val lines: List<String>) : MdBlock
    data class CodeBlock(val lang: String, val code: String) : MdBlock
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>,
        val alignments: List<MdTableAlign> = List(headers.size) { MdTableAlign.LEFT },
    ) : MdBlock
    data object Divider : MdBlock
}

internal object ChatMarkdownParser {
    private val HEADING = Regex("""^\s{0,3}(#{1,6})\s+(.*)$""")
    private val CHECK = Regex("""^(\s*)[-*+]\s+\[([ xX])\]\s*(.*)$""")
    private val BULLET = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val NUMBERED = Regex("""^(\s*)(\d+[.)])\s+(.*)$""")
    private val QUOTE = Regex("""^\s*>\s?(.*)$""")
    private val DIVIDER = Regex("""^\s*([-*_])(?:\s*\1){2,}\s*$""")
    private val TABLE_SEP = Regex("""^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$""")

    fun parse(raw: String): List<MdBlock> {
        val lines = raw.replace("\r\n", "\n").split('\n')
        val out = mutableListOf<MdBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }
            // Fenced code block
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val fence = trimmed.take(3)
                val lang = trimmed.substring(3).trim()
                val buf = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                    buf += lines[i]
                    i++
                }
                if (i < lines.size) i++
                out += MdBlock.CodeBlock(lang, buf.joinToString("\n"))
                continue
            }
            // Table: header row + GFM separator row
            if ('|' in line && i + 1 < lines.size && TABLE_SEP.matches(lines[i + 1])) {
                val headers = splitTableRow(line)
                val sepLine = lines[i + 1]
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().isNotEmpty() && '|' in lines[i]) {
                    rows += splitTableRow(lines[i])
                    i++
                }
                if (headers.isNotEmpty()) {
                    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
                    val alignments = parseTableAlignments(sepLine, colCount)
                    out += MdBlock.Table(headers, rows, alignments)
                    continue
                }
            }
            if (DIVIDER.matches(line)) {
                out += MdBlock.Divider
                i++
                continue
            }
            HEADING.matchEntire(line)?.let { m ->
                out += MdBlock.Heading(m.groupValues[1].length, m.groupValues[2].trim())
                i++
                continue
            }
            CHECK.matchEntire(line)?.let { m ->
                out += MdBlock.CheckItem(m.groupValues[1].length / 2, m.groupValues[2] != " ", m.groupValues[3])
                i++
                continue
            }
            BULLET.matchEntire(line)?.let { m ->
                out += MdBlock.BulletItem(m.groupValues[1].length / 2, m.groupValues[2])
                i++
                continue
            }
            NUMBERED.matchEntire(line)?.let { m ->
                out += MdBlock.NumberedItem(m.groupValues[1].length / 2, m.groupValues[2], m.groupValues[3])
                i++
                continue
            }
            if (QUOTE.matches(line)) {
                val qLines = mutableListOf<String>()
                while (i < lines.size) {
                    val m = QUOTE.matchEntire(lines[i]) ?: break
                    qLines += m.groupValues[1]
                    i++
                }
                out += MdBlock.Quote(qLines)
                continue
            }
            // Paragraph: collect contiguous plain lines
            val para = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val t = cur.trim()
                if (t.isEmpty() || t.startsWith("```") || t.startsWith("~~~") ||
                    DIVIDER.matches(cur) || HEADING.matches(cur) || CHECK.matches(cur) ||
                    BULLET.matches(cur) || NUMBERED.matches(cur) || QUOTE.matches(cur) ||
                    ('|' in cur && i + 1 < lines.size && TABLE_SEP.matches(lines[i + 1]))
                ) break
                para += cur
                i++
            }
            if (para.isNotEmpty()) out += MdBlock.Paragraph(para.joinToString("\n"))
        }
        return out
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    private fun parseTableAlignments(sepLine: String, colCount: Int): List<MdTableAlign> {
        val cells = splitTableRow(sepLine)
        return List(colCount) { idx ->
            val token = cells.getOrNull(idx)?.trim().orEmpty()
            when {
                token.startsWith(":") && token.endsWith(":") -> MdTableAlign.CENTER
                token.endsWith(":") -> MdTableAlign.RIGHT
                else -> MdTableAlign.LEFT
            }
        }
    }

    private val INLINE_TOKEN = Regex(
        """`([^`\n]+)`|\[([^\]\n]+)\]\(([^)\n]+)\)|\*\*([^*\n]+?)\*\*|__([^_\n]+?)__|~~([^~\n]+?)~~|(?<![*\p{IsLatin}\p{N}_])\*([^*\n]+?)\*(?!\*)""",
    )

    /** Produces a clean AnnotatedString with zero hidden Word-Joiner characters so copy/paste stays clean. */
    fun inline(text: String, accent: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_TOKEN.findAll(text)) {
            if (match.range.first > cursor) append(text.substring(cursor, match.range.first))
            val g = match.groups
            when {
                g[1] != null -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, background = codeBg))
                    append(g[1]!!.value)
                    pop()
                }
                g[2] != null -> {
                    val url = g[3]?.value?.trim().orEmpty()
                    if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)),
                            ),
                        ) {
                            append(g[2]!!.value)
                        }
                    } else {
                        append(g[2]!!.value)
                    }
                }
                g[4] != null || g[5] != null -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                    append((g[4] ?: g[5])!!.value)
                    pop()
                }
                g[6] != null -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(g[6]!!.value)
                    pop()
                }
                g[7] != null -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(g[7]!!.value)
                    pop()
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}

/**
 * Incremental prefix cache for streaming Markdown: reuses already-parsed blocks before the last
 * blank-line paragraph boundary outside fenced code blocks, so growing essays only parse their tail.
 */
internal class IncrementalMarkdownCache {
    private var stablePrefix: String = ""
    private var stableBlocks: List<MdBlock> = emptyList()

    fun parse(raw: String): List<MdBlock> {
        val normalized = raw.replace("\r\n", "\n")
        val splitAt = findStableSplitIndex(normalized)
        if (splitAt <= 0) {
            stablePrefix = ""
            stableBlocks = emptyList()
            return ChatMarkdownParser.parse(normalized)
        }
        val nextPrefix = normalized.substring(0, splitAt)
        val tail = normalized.substring(splitAt)
        if (nextPrefix != stablePrefix) {
            stableBlocks = if (stablePrefix.isNotEmpty() && nextPrefix.startsWith(stablePrefix)) {
                val delta = nextPrefix.substring(stablePrefix.length)
                stableBlocks + ChatMarkdownParser.parse(delta)
            } else {
                ChatMarkdownParser.parse(nextPrefix)
            }
            stablePrefix = nextPrefix
        }
        return if (tail.isBlank()) stableBlocks else stableBlocks + ChatMarkdownParser.parse(tail)
    }

    private fun findStableSplitIndex(text: String): Int {
        var inFence: String? = null
        var pos = 0
        var lastSafeEnd = 0
        val len = text.length
        while (pos < len) {
            val nl = text.indexOf('\n', pos).let { if (it < 0) len else it }
            val line = text.substring(pos, nl)
            val trimmed = line.trim()
            if (inFence == null) {
                if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                    inFence = trimmed.take(3)
                } else if (trimmed.isEmpty() && pos > 0) {
                    lastSafeEnd = if (nl < len) nl + 1 else nl
                }
            } else if (trimmed.startsWith(inFence)) {
                inFence = null
            }
            pos = nl + 1
        }
        return lastSafeEnd
    }
}

@Composable
internal fun AssistantMarkdown(
    text: String,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val cache = remember { IncrementalMarkdownCache() }
    val blocks = remember(text, streaming) {
        if (streaming) cache.parse(text) else ChatMarkdownParser.parse(text)
    }
    val codeBg = pal.codeBg
    val accent = pal.brandEmerald

    @Composable
    fun renderBlocks() {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEachIndexed { idx, block ->
                key(idx) {
                    RenderMarkdownBlock(block = block, accent = accent, codeBg = codeBg, pal = pal, cs = cs)
                }
            }
        }
    }

    // Avoid SelectionRegistrar thrashing on every frame while tokens are actively streaming.
    if (streaming) {
        renderBlocks()
    } else {
        SelectionContainer { renderBlocks() }
    }
}

@Composable
private fun RenderMarkdownBlock(
    block: MdBlock,
    accent: Color,
    codeBg: Color,
    pal: AssistantPalette,
    cs: ColorScheme,
) {
    when (block) {
        is MdBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = remember(block.text, accent, codeBg) { ChatMarkdownParser.inline(block.text, accent, codeBg) },
                style = style,
                color = pal.replyText,
                modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp),
            )
        }
        is MdBlock.Paragraph -> {
            Text(
                text = remember(block.text, accent, codeBg) { ChatMarkdownParser.inline(block.text, accent, codeBg) },
                style = MaterialTheme.typography.bodyLarge,
                color = pal.replyText,
                lineHeight = 25.sp,
            )
        }
        is MdBlock.BulletItem -> {
            Row(
                modifier = Modifier.padding(start = (block.indent.coerceAtMost(3) * 14).dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text("•", style = MaterialTheme.typography.bodyLarge, color = accent, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
                Text(
                    text = remember(block.text, accent, codeBg) { ChatMarkdownParser.inline(block.text, accent, codeBg) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = pal.replyText,
                    lineHeight = 25.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        is MdBlock.NumberedItem -> {
            Row(
                modifier = Modifier.padding(start = (block.indent.coerceAtMost(3) * 14).dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(block.marker, style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), color = accent, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp)
                Text(
                    text = remember(block.text, accent, codeBg) { ChatMarkdownParser.inline(block.text, accent, codeBg) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = pal.replyText,
                    lineHeight = 25.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        is MdBlock.CheckItem -> {
            Row(
                modifier = Modifier.padding(start = (block.indent.coerceAtMost(3) * 14).dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    if (block.checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (block.checked) accent else cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp).size(18.dp),
                )
                Text(
                    text = remember(block.text, accent, codeBg) { ChatMarkdownParser.inline(block.text, accent, codeBg) },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (block.checked) TextDecoration.LineThrough else null,
                    ),
                    color = if (block.checked) cs.onSurfaceVariant else pal.replyText,
                    lineHeight = 25.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        is MdBlock.Quote -> {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.quoteBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .heightIn(min = 20.dp)
                        .testTag("markdown-quote-bar")
                        .clip(RoundedCornerShape(2.dp))
                        .background(pal.quoteBar),
                )
                Text(
                    text = remember(block.lines, accent, codeBg) {
                        ChatMarkdownParser.inline(block.lines.joinToString("\n"), accent, codeBg)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    lineHeight = 22.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        is MdBlock.CodeBlock -> CodeBlockCard(block.lang, block.code)
        is MdBlock.Table -> MarkdownTable(block.headers, block.rows, block.alignments)
        MdBlock.Divider -> HorizontalDivider(
            thickness = 0.5.dp,
            color = pal.replyBorder,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun CodeBlockCard(lang: String, code: String) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pal.codeBg,
        border = BorderStroke(0.75.dp, pal.replyBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            DisableSelection {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(pal.codeHeader)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        lang.ifBlank { "代码" },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    val copySource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = copySource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                clipboard.setText(AnnotatedString(code))
                                copied = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier
                                .pressScale(copySource, 0.94f)
                                .clip(RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = if (copied) pal.brandEmerald else cs.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (copied) "已复制" else "复制",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copied) pal.brandEmerald else cs.primary,
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    code,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 20.sp,
                    ),
                    color = cs.onSurface,
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    alignments: List<MdTableAlign>,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val codeBg = pal.codeBg
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val allRows = remember(headers, rows) { listOf(headers) + rows }
    val rowCount = allRows.size
    val headerBg = pal.codeHeader.copy(alpha = 0.72f)
    val zebraBg = pal.codeBg.copy(alpha = 0.55f)
    val dividerColor = pal.replyBorder
    val colDividerColor = pal.replyBorder.copy(alpha = 0.65f)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pal.replyCard,
        border = BorderStroke(0.75.dp, pal.replyBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val minTableWidth = maxWidth
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Layout(
                    content = {
                        // 1. [rowCount] children render per-row backgrounds and horizontal hairline dividers.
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
                                                strokeWidth = (if (r == 1) 0.85.dp else 0.5.dp).toPx(),
                                            )
                                        }
                                    },
                            )
                        }
                        // 2. [colCount - 1] children render vertical inter-column hairline dividers.
                        for (c in 1 until colCount) {
                            Box(Modifier.background(colDividerColor))
                        }
                        // 3. [rowCount * colCount] children are the table cells in row-major order.
                        for (r in 0 until rowCount) {
                            val row = allRows[r]
                            for (c in 0 until colCount) {
                                val cell = row.getOrElse(c) { "" }
                                val align = alignments.getOrElse(c) { MdTableAlign.LEFT }
                                val textAlign = when (align) {
                                    MdTableAlign.LEFT -> TextAlign.Start
                                    MdTableAlign.CENTER -> TextAlign.Center
                                    MdTableAlign.RIGHT -> TextAlign.End
                                }
                                Text(
                                    text = remember(cell, cs.primary, codeBg) {
                                        ChatMarkdownParser.inline(cell, cs.primary, codeBg)
                                    },
                                    style = (if (r == 0) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall).merge(NumberStyle),
                                    fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal,
                                    color = cs.onSurface,
                                    textAlign = textAlign,
                                )
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val minColPx = 72.dp.roundToPx()
                    val maxColPx = 190.dp.roundToPx()
                    val padHPx = 11.dp.roundToPx()
                    val colGapPx = 14.dp.roundToPx()
                    val headerPadVPx = 8.dp.roundToPx()
                    val dataPadVPx = 7.dp.roundToPx()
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
                                val align = alignments.getOrElse(c) { MdTableAlign.LEFT }
                                val cellX = when (align) {
                                    MdTableAlign.LEFT -> x
                                    MdTableAlign.CENTER -> x + (colWidths[c] - cellPlaceable.width) / 2
                                    MdTableAlign.RIGHT -> x + (colWidths[c] - cellPlaceable.width)
                                }
                                cellPlaceable.placeRelative(cellX, y + padV)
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

/** Lightweight line-level diff model for diary modification previews. */
internal data class DiffLine(val kind: Char, val text: String)

internal fun computeLineDiff(before: String, after: String): List<DiffLine> {
    if (before.isBlank()) return after.lines().filter { it.isNotEmpty() }.map { DiffLine('+', it) }
    val a = before.replace("\r\n", "\n").lines()
    val b = after.replace("\r\n", "\n").lines()
    // Fast bounded LCS for normal diaries; fall back to side-by-side summary for very long entries.
    if (a.size * b.size > 40_000) {
        return a.map { DiffLine('-', it) } + b.map { DiffLine('+', it) }
    }
    val dp = Array(a.size + 1) { IntArray(b.size + 1) }
    for (i in a.lastIndex downTo 0) {
        for (j in b.lastIndex downTo 0) {
            dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
    }
    val result = mutableListOf<DiffLine>()
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        when {
            a[i] == b[j] -> { result += DiffLine(' ', a[i]); i++; j++ }
            dp[i + 1][j] >= dp[i][j + 1] -> { result += DiffLine('-', a[i]); i++ }
            else -> { result += DiffLine('+', b[j]); j++ }
        }
    }
    while (i < a.size) { result += DiffLine('-', a[i]); i++ }
    while (j < b.size) { result += DiffLine('+', b[j]); j++ }
    return result
}
