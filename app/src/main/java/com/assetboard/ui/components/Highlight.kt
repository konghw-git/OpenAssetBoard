package com.assetboard.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

private val MarkdownLinePrefixRegex = Regex("""(?m)^\s*(?:#{1,6}\s+|[-*+]\s+\[[ xX]\]\s+|(?:[-*+]|>)\s+)""")
private val MarkdownLinkRegex = Regex("""\[([^\]]+)]\([^)]+\)""")
private val MarkdownInlineSyntaxRegex = Regex("""\*\*|__|~~|`""")
private val WhitespaceRunRegex = Regex("""\s+""")

private fun cleanSnippetText(raw: String): String =
    raw
        .replace(MarkdownLinePrefixRegex, "")
        .replace(MarkdownLinkRegex, "$1")
        .replace(MarkdownInlineSyntaxRegex, "")
        .replace(WhitespaceRunRegex, " ")
        .trim()

/** About 40 characters on either side of the first hit, cleaned to a single readable line. */
fun snippet(body: String, q: String): String {
    val cleaned = cleanSnippetText(body)
    if (q.isBlank()) {
        return if (cleaned.length > 120) cleaned.take(120).trimEnd() + "…" else cleaned
    }
    val cleanedHit = cleaned.indexOf(q, ignoreCase = true)
    if (cleanedHit >= 0) {
        val from = (cleanedHit - 40).coerceAtLeast(0)
        val to = (cleanedHit + q.length + 80).coerceAtMost(cleaned.length)
        return (if (from > 0) "…" else "") + cleaned.substring(from, to) + (if (to < cleaned.length) "…" else "")
    }
    val rawOneLine = body.replace(WhitespaceRunRegex, " ").trim()
    val rawHit = rawOneLine.indexOf(q, ignoreCase = true)
    if (rawHit >= 0) {
        val from = (rawHit - 40).coerceAtLeast(0)
        val to = (rawHit + q.length + 80).coerceAtMost(rawOneLine.length)
        return (if (from > 0) "…" else "") + rawOneLine.substring(from, to) + (if (to < rawOneLine.length) "…" else "")
    }
    return if (cleaned.length > 120) cleaned.take(120).trimEnd() + "…" else cleaned
}

/**
 * Every hit of [q] in [text], rendered SemiBold on a theme-calibrated wash of [color]
 * (0.24 alpha for bright dark-mode accents so hits pop clearly against dark cards).
 */
fun highlight(
    text: String,
    q: String,
    color: Color,
    dark: Boolean = color.luminance() > 0.35f,
): AnnotatedString = buildAnnotatedString {
    if (q.isBlank()) {
        append(text)
        return@buildAnnotatedString
    }
    val washAlpha = if (dark) 0.24f else 0.14f
    var start = 0
    while (true) {
        val i = text.indexOf(q, start, ignoreCase = true)
        if (i < 0) {
            append(text.substring(start))
            break
        }
        append(text.substring(start, i))
        withStyle(
            SpanStyle(
                color = color,
                fontWeight = FontWeight.SemiBold,
                background = color.copy(alpha = washAlpha),
            ),
        ) {
            append(text.substring(i, i + q.length))
        }
        start = i + q.length
    }
}
