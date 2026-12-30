package com.assetboard.domain.notes

/**
 * Pure `#tag` extraction, corpus-wide frequency counting, and cursor-based autocomplete queries.
 * Uses the exact same `#tag` boundary rule as the editor highlighter so list filters, suggestions,
 * and inline rendering always agree on what constitutes a tag.
 */
object NoteTags {
    /** `#标签` token: `#` not preceded by a letter, digit, underscore or `#`, followed by tag chars. */
    val TAG = Regex("""(?<![\p{L}\p{N}_#])#([\p{L}\p{N}_]+)""")

    /** Active `#` or `#prefix` being typed around the cursor, with the range to replace on pick. */
    data class TagQuery(
        val replaceStart: Int,
        val replaceEnd: Int,
        val prefix: String,
    )

    private val BARE_URL = Regex("""https?://[^\s)\]>]+""")

    /** Deduplicated tag names (without leading `#`) in first-appearance order. */
    fun extract(body: String): List<String> {
        if ('#' !in body) return emptyList()
        val doc = NoteMarkdown.parse(body)
        val seen = LinkedHashSet<String>()
        for (line in doc.lines) {
            for ((_, name) in validTagsInLine(body, line)) {
                seen += name
            }
        }
        return seen.toList()
    }

    /**
     * Single-source tag matcher for one [line] of [body], returning `(absoluteRange, tagName)`.
     * Excludes fenced code, dividers, inline code spans, Markdown link targets, and bare HTTP(S) URLs.
     */
    fun validTagsInLine(body: String, line: NoteMarkdown.Line): List<Pair<IntRange, String>> {
        when (line.kind) {
            NoteMarkdown.Kind.BLANK,
            NoteMarkdown.Kind.DIVIDER,
            NoteMarkdown.Kind.FENCE,
            NoteMarkdown.Kind.CODE,
            -> return emptyList()
            else -> Unit
        }
        if ('#' !in line.raw) return emptyList()
        val from = line.contentStart.coerceIn(0, body.length)
        val to = line.end.coerceIn(from, body.length)
        if (from >= to) return emptyList()
        val excluded = excludedRanges(body, line)
        val result = ArrayList<Pair<IntRange, String>>()
        for (match in TAG.findAll(body.substring(from, to))) {
            val absStart = from + match.range.first
            val absEnd = from + match.range.last + 1
            if (excluded.any { absStart < it.last + 1 && absEnd > it.first }) continue
            val name = match.groupValues[1]
            if (name.isNotEmpty()) result += (absStart until absEnd) to name
        }
        return result
    }

    /** Counts how many notes contain each tag, sorted by note count descending then tag name. */
    fun collectCounts(bodies: Iterable<String>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        for (body in bodies) {
            for (tag in extract(body)) {
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries
            .map { it.key to it.value }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }

    /**
     * Detects a `#` or `#prefix` immediately before [cursor] that can be completed with a tag.
     * Returns null inside fenced code blocks, inline code, links/URLs, after `##`, or inside `a#b`.
     */
    fun activeQuery(text: String, cursor: Int, parsedDoc: NoteMarkdown.Doc? = null): TagQuery? {
        if (text.isEmpty() || cursor <= 0) return null
        val pos = cursor.coerceIn(0, text.length)
        val doc = parsedDoc ?: NoteMarkdown.parse(text)
        val line = doc.lineAt(pos)
        if (line.kind == NoteMarkdown.Kind.CODE || line.kind == NoteMarkdown.Kind.FENCE) return null
        if (pos < line.contentStart) return null

        var start = pos
        while (start > line.contentStart && isTagChar(text[start - 1])) start--
        val hashPos = start - 1
        if (hashPos < line.contentStart || text[hashPos] != '#') return null
        val beforeHash = text.getOrNull(hashPos - 1)
        if (beforeHash != null && (isTagChar(beforeHash) || beforeHash == '#')) return null
        val excluded = excludedRanges(text, line)
        if (excluded.any { hashPos in it }) return null

        var end = pos
        while (end < line.end && isTagChar(text[end])) end++
        val prefix = text.substring(hashPos + 1, pos)
        return TagQuery(replaceStart = hashPos, replaceEnd = end, prefix = prefix)
    }

    /** Filters frequency-sorted tags for [prefix]: prefix matches first, then substring matches. */
    fun filterSuggestions(tags: List<String>, prefix: String, limit: Int = 12): List<String> {
        if (tags.isEmpty() || limit <= 0) return emptyList()
        val clean = prefix.trim().trimStart('#')
        if (clean.isEmpty()) return tags.take(limit)
        val startsWith = ArrayList<String>()
        val contains = ArrayList<String>()
        for (tag in tags) {
            when {
                tag.startsWith(clean, ignoreCase = true) -> startsWith += tag
                tag.contains(clean, ignoreCase = true) -> contains += tag
            }
        }
        return (startsWith + contains).take(limit)
    }

    /** Replaces [query] in [text] with `#tag ` (without doubling an existing trailing space). */
    fun applySuggestion(text: String, query: TagQuery, tag: String): NoteMarkdownEdit.Result {
        val clean = tag.trim().trimStart('#').trim()
        val a = query.replaceStart.coerceIn(0, text.length)
        val b = query.replaceEnd.coerceIn(a, text.length)
        if (clean.isEmpty()) return NoteMarkdownEdit.Result(text, b, b)
        val next = text.getOrNull(b)
        val suffix = if (next == ' ') "" else " "
        val replacement = "#$clean$suffix"
        val updated = text.substring(0, a) + replacement + text.substring(b)
        val cursor = (a + 1 + clean.length + 1).coerceAtMost(updated.length)
        return NoteMarkdownEdit.Result(updated, cursor, cursor)
    }

    private fun excludedRanges(body: String, line: NoteMarkdown.Line): List<IntRange> {
        val marks = NoteMarkdown.inlineMarks(body, line)
        val ranges = ArrayList<IntRange>()
        for (mark in marks) {
            when (mark.kind) {
                NoteMarkdown.Inline.CODE -> ranges += mark.openStart until mark.closeEnd
                NoteMarkdown.Inline.LINK -> ranges += mark.closeStart until mark.closeEnd
                else -> Unit
            }
        }
        val from = line.contentStart.coerceIn(0, body.length)
        val to = line.end.coerceIn(from, body.length)
        if (from < to) {
            for (url in BARE_URL.findAll(body.substring(from, to))) {
                ranges += (from + url.range.first)..(from + url.range.last)
            }
        }
        return ranges
    }

    private fun isTagChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'
}
