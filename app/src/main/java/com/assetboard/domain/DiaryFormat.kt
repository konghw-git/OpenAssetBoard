package com.assetboard.domain

/**
 * 一键排版 for a plain-text diary: tidies how the text sits without changing what it says, and
 * gives the same result run twice. Line by line:
 *
 * - spaces at either end go (the ideographic one too), runs inside fold to one, and none stays
 *   between two Chinese characters or beside Chinese punctuation;
 * - full-width digits and letters become plain ones;
 * - after Chinese, half-width `, ? ! : ;` become `，？！：；`, a `.` that ends a sentence `。`, dots
 *   or a lone `…` an ellipsis `……`, and parentheses around Chinese `（）`; a time keeps `10:30`;
 *
 * then blank lines fold to one and none is left at either end, and every paragraph starts with
 * two ideographic spaces, except a list item, a line starting with a time, a Markdown block
 * marker (indented, the renderer would stop reading it as one), and a short first line without
 * closing punctuation that reads as a title. The text's own line breaks stay: nothing is joined
 * and no blank line is added.
 */
object DiaryFormat {
    const val INDENT = "　　"

    fun tidy(text: String): String {
        val rawLines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        data class Entry(val text: String, val verbatim: Boolean)
        val kept = mutableListOf<Entry>()
        var fenceChar: Char? = null
        var fenceLen = 0
        for (raw in rawLines) {
            val fence = FENCE.matchEntire(raw)
            if (fenceChar != null) {
                kept += Entry(raw, verbatim = true)
                if (fence != null && fence.groupValues[1][0] == fenceChar && fence.groupValues[1].length >= fenceLen && fence.groupValues[2].isBlank()) {
                    fenceChar = null
                    fenceLen = 0
                }
                continue
            }
            if (fence != null && '`' !in fence.groupValues[2]) {
                fenceChar = fence.groupValues[1][0]
                fenceLen = fence.groupValues[1].length
                kept += Entry(raw, verbatim = true)
                continue
            }
            val leadTrimmed = raw.trim { it.isWhitespace() || it == '\u00A0' }
            if (TABLE.containsMatchIn(leadTrimmed)) {
                kept += Entry(leadTrimmed, verbatim = true)
                continue
            }
            val cleaned = clean(raw)
            if (cleaned.isEmpty() && (kept.isEmpty() || (kept.last().text.isEmpty() && !kept.last().verbatim))) continue
            kept += Entry(cleaned, verbatim = false)
        }
        while (kept.lastOrNull()?.let { !it.verbatim && it.text.isEmpty() } == true) kept.removeAt(kept.lastIndex)
        val titled = kept.size > 1 && !kept.first().verbatim && isTitle(kept.first().text)
        return kept.mapIndexed { i, e ->
            val l = e.text
            if (e.verbatim || l.isEmpty() || (i == 0 && titled) || isBlockOrListLine(l)) l else INDENT + l
        }.joinToString("\n")
    }

    /**
     * Normalizes paragraph indentation for AI-authored diaries without rewriting punctuation, URLs,
     * inline code, or Markdown structure. Every ordinary prose paragraph — including the very first
     * paragraph — starts with [INDENT] (`　　`), while Markdown headings, lists, blockquotes,
     * horizontal rules, tables, leading timestamps, and fenced code blocks stay flush/verbatim.
     */
    fun indentParagraphs(text: String): String {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var first = 0
        while (first < lines.size && lines[first].isBlank()) first++
        var last = lines.lastIndex
        while (last >= first && lines[last].isBlank()) last--
        if (first > last) return ""

        val out = ArrayList<String>(last - first + 1)
        var fenceChar: Char? = null
        var fenceLen = 0
        for (idx in first..last) {
            val raw = lines[idx]
            val fence = FENCE.matchEntire(raw)
            if (fenceChar != null) {
                out += raw
                if (fence != null && fence.groupValues[1][0] == fenceChar && fence.groupValues[1].length >= fenceLen && fence.groupValues[2].isBlank()) {
                    fenceChar = null
                    fenceLen = 0
                }
                continue
            }
            if (fence != null) {
                fenceChar = fence.groupValues[1][0]
                fenceLen = fence.groupValues[1].length
                out += raw
                continue
            }
            val leadTrimmed = raw.trimStart { it.isWhitespace() || it == '\u00A0' }
            if (leadTrimmed.isEmpty()) {
                out += ""
            } else if (isBlockOrListLine(leadTrimmed)) {
                out += raw
            } else {
                out += INDENT + leadTrimmed
            }
        }
        return out.joinToString("\n")
    }

    /**
     * Repairs the common LLM omission where paragraph 2+ are indented with full-width spaces (`　`)
     * while paragraph 1 starts flush. Leaves deliberately unindented text untouched unless [forceMultiParagraph]
     * is true and the text contains multiple paragraphs.
     */
    fun normalizeMissingFirstParagraphIndent(text: String, forceMultiParagraph: Boolean = false): String {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val hasFullWidthIndent = normalized.lineSequence().any { it.startsWith('　') }
        val isMultiParagraph = forceMultiParagraph && normalized.contains("\n\n")
        return if (hasFullWidthIndent || isMultiParagraph) indentParagraphs(normalized) else text
    }

    private fun isBlockOrListLine(leadTrimmed: String): Boolean =
        LIST.containsMatchIn(leadTrimmed) || MARKDOWN.containsMatchIn(leadTrimmed) || TABLE.containsMatchIn(leadTrimmed)

    /** One line as [tidy] leaves it, before the indent; inline code spans and Markdown/HTTP URLs stay untouched. */
    internal fun clean(line: String): String {
        val trimmed = line.trim { it.isWhitespace() || it == ' ' }
        if (trimmed.isEmpty()) return ""
        val tokens = mutableListOf<String>()
        val masked = PROTECTED_SPAN.replace(trimmed) { m ->
            val idx = tokens.size
            val raw = m.value
            // Inside `[label](url)`, tidy the label if it is prose, while keeping `(url)` verbatim.
            val mdLink = MD_LINK.matchEntire(raw)
            tokens += if (mdLink != null) {
                "[${cleanPlainSegment(mdLink.groupValues[1])}](${mdLink.groupValues[2]})"
            } else {
                raw
            }
            "\uE000$idx\uE001"
        }
        val cleaned = cleanPlainSegment(masked)
        return TOKEN_PLACEHOLDER.replace(cleaned) { tokens[it.groupValues[1].toInt()] }
    }

    private fun cleanPlainSegment(segment: String): String {
        var s = buildString(segment.length) { for (c in segment) append(halfWidth(c)) }
        s = SPACES.replace(s, " ")
        s = punctuation(s)
        s = NEAR_PUNCT.replace(s) { it.groupValues[1] }
        s = BETWEEN_HAN.replace(s, "$1")
        s = HAN_TO_TOKEN_SPACE.replace(s, "$1$2")
        s = TOKEN_TO_HAN_SPACE.replace(s, "$1$2")
        return s
    }

    private fun punctuation(s: String): String {
        val out = StringBuilder(s.length)
        for (i in s.indices) {
            val c = s[i]
            val prev = out.lastOrNull { it != ' ' }
            val next = (i + 1 until s.length).firstOrNull { s[it] != ' ' }?.let { s[it] }
            val afterChinese = isHan(prev) || (prev != null && prev in CHINESE_PUNCT)
            out.append(
                when (c) {
                    ',' -> if (afterChinese || isHan(next)) '，' else c
                    '?' -> if (afterChinese) '？' else c
                    '!' -> if (afterChinese) '！' else c
                    ':' -> if (isHan(prev)) '：' else c
                    ';' -> if (isHan(prev)) '；' else c
                    '.' -> if (isHan(prev) && (next == null || isHan(next))) '。' else c
                    else -> c
                },
            )
        }
        var r = ELLIPSIS.replace(out.toString(), "……")
        r = PARENS.replace(r) { "（${it.groupValues[1]}）" }
        return TIME.replace(r, "$1:$2")
    }

    /** Short, nothing closing it, and not a list item or a Markdown block: a heading over what follows. */
    private fun isTitle(line: String): Boolean =
        line.length <= TITLE_MAX && line.last() !in CLOSING && !LIST.containsMatchIn(line) && !MARKDOWN.containsMatchIn(line)

    private fun isHan(c: Char?): Boolean = c != null && Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN

    /** Full-width digits and Latin letters to their plain forms; everything else as it is. */
    private fun halfWidth(c: Char): Char =
        if (c in '０'..'９' || c in 'Ａ'..'Ｚ' || c in 'ａ'..'ｚ') (c.code - 0xFEE0).toChar() else c

    private const val TITLE_MAX = 16
    private const val CHINESE_PUNCT = "，。、！？：；（）「」《》【】"
    private const val CLOSING = "。！？…；，、.!?;,:："
    private val SPACES = Regex("[\\s　 ]+")
    private val NEAR_PUNCT = Regex(" ?([，。、！？：；（）「」《》【】]) ?")
    private val BETWEEN_HAN = Regex("(\\p{IsHan}) (?=\\p{IsHan})")
    private val ELLIPSIS = Regex("(?<=[\\p{IsHan}，])(?:\\.{2,}|。{2,}|…+)")
    private val PARENS = Regex("\\(([^()]*\\p{IsHan}[^()]*)\\)")
    private val TIME = Regex("(\\d)：(\\d)")
    private val PROTECTED_SPAN = Regex("`+[^`]+`+|!?\\[[^\\]\\n]*]\\([^)\\s]+\\)|https?://\\S+")
    private val MD_LINK = Regex("^(!?\\[)([^\\]\\n]*)]\\(([^)\\s]+)\\)$")
        .let { Regex("^\\[([^\\]\\n]*)]\\(([^)\\s]+)\\)$") }
    private val TOKEN_PLACEHOLDER = Regex("\uE000(\\d+)\uE001")
    private val HAN_TO_TOKEN_SPACE = Regex("(\\p{IsHan}) (\uE000\\d+\uE001)")
    private val TOKEN_TO_HAN_SPACE = Regex("(\uE000\\d+\uE001) (\\p{IsHan})")

    /** Bullets, numbering (not a decimal), 一、 headings and a leading time: these sit flush. */
    private val LIST = Regex("^(?:[-*·•] |\\d{1,3}[.、)）](?!\\d)|[（(]\\d{1,3}[)）]|[①-⑳]|[一二三四五六七八九十]{1,3}、|\\d{1,2}:\\d{2})")

    /** Markdown block markers: indented, the renderer would stop reading them as blocks. */
    private val MARKDOWN = Regex("^(?:#{1,6} |> ?|-{3,}$|\\*{3,}$|_{3,}$)")

    /** Markdown table rows stay flush. */
    private val TABLE = Regex("^\\|.*\\|?$")

    /** Fenced code block delimiter (backticks or tildes, up to 3 leading spaces). */
    private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
}
