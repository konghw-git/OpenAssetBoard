package com.assetboard.domain

import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Pure offline HTML5 exporter for full AI conversations.
 * Generates a single self-contained HTML file (inline CSS + inline SVG brand mark, auto light/dark
 * via `prefers-color-scheme`) with strict HTML escaping, rich Markdown rendering, collapsible
 * thinking & tool-step traces, generative cards, receipts, proposals, and cited sources.
 */
object AssistantHtmlExporter {
    private val FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
    private val DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val SCOPE_LABELS = mapOf("assets" to "资产", "todos" to "待办", "diary" to "日记", "notes" to "笔记")

    private val HEADING = Regex("""^\s{0,3}(#{1,6})\s+(.*)$""")
    private val CHECK = Regex("""^(\s*)[-*+]\s+\[([ xX])\]\s*(.*)$""")
    private val BULLET = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val NUMBERED = Regex("""^(\s*)(\d+[.)])\s+(.*)$""")
    private val QUOTE = Regex("""^\s*>\s?(.*)$""")
    private val DIVIDER = Regex("""^\s*([-*_])(?:\s*\1){2,}\s*$""")
    private val TABLE_SEP = Regex("""^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$""")
    private val INLINE_TOKEN = Regex(
        """`([^`\n]+)`|\[([^\]\n]+)\]\(([^)\n]+)\)|\*\*([^*\n]+?)\*\*|__([^_\n]+?)__|~~([^~\n]+?)~~|(?<![*\p{IsLatin}\p{N}_])\*([^*\n]+?)\*(?!\*)""",
    )

    fun suggestedFileName(
        conversation: AssistantConversation,
        exportedAtMillis: Long = AppClock.millis(),
    ): String {
        val rawTitle = conversation.title.trim().ifEmpty { "对话记录" }
        val safeTitle = rawTitle
            .replace(Regex("""[\\/:*?"<>|\r\n\t]+"""), "_")
            .replace(Regex("""\s+"""), "_")
            .trim('_')
            .take(32)
            .ifEmpty { "对话记录" }
        val stamp = Instant.ofEpochMilli(exportedAtMillis).atZone(AppClock.clock.zone).format(FILE_DATE)
        return "日盈AI_${safeTitle}_$stamp.html"
    }

    fun export(
        conversation: AssistantConversation,
        model: String = "",
        exportedAtMillis: Long = AppClock.millis(),
    ): String {
        val title = conversation.title.trim().ifEmpty { "日盈 AI 对话" }
        val exportedAt = formatTime(exportedAtMillis)
        val updatedAt = formatTime(conversation.updatedAt)
        val scopesText = conversation.scopes.mapNotNull { SCOPE_LABELS[it] }.joinToString(" · ").ifEmpty { "未授权本地资料" }
        val messageCount = conversation.messages.size

        return buildString(8192) {
            append("<!DOCTYPE html>\n")
            append("<html lang=\"zh-CN\">\n<head>\n")
            append("<meta charset=\"UTF-8\">\n")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n")
            append("<title>").append(escapeHtml(title)).append(" · 日盈 AI 对话导出</title>\n")
            append("<style>\n").append(CSS).append("\n</style>\n")
            append("</head>\n<body>\n")
            append("<div class=\"page\">\n")
            append("<header class=\"doc-header\">\n")
            append("<div class=\"brand-row\">\n")
            append(BRAND_SVG)
            append("<div class=\"brand-meta\">\n")
            append("<div class=\"brand-kicker\">日盈 · Gain AI 完整对话导出</div>\n")
            append("<h1>").append(escapeHtml(title)).append("</h1>\n")
            append("</div>\n</div>\n")
            append("<div class=\"meta-strip\">\n")
            if (model.isNotBlank()) append("<span class=\"meta-pill\">模型：").append(escapeHtml(model)).append("</span>")
            append("<span class=\"meta-pill\">资料范围：").append(escapeHtml(scopesText)).append("</span>")
            append("<span class=\"meta-pill\">共 ").append(messageCount).append(" 条消息</span>")
            if (updatedAt.isNotEmpty()) append("<span class=\"meta-pill\">更新于 ").append(escapeHtml(updatedAt)).append("</span>")
            append("<span class=\"meta-pill\">导出于 ").append(escapeHtml(exportedAt)).append("</span>")
            append("</div>\n</header>\n")

            append("<main class=\"timeline\">\n")
            if (conversation.messages.isEmpty()) {
                append("<div class=\"empty\">当前对话暂无消息记录。</div>\n")
            } else {
                conversation.messages.forEach { msg -> appendMessage(this, msg) }
            }
            append("</main>\n")
            append("<footer class=\"doc-footer\">由 日盈（Gain）离线生成 · 仅包含此段对话内容</footer>\n")
            append("</div>\n</body>\n</html>\n")
        }
    }

    private fun appendMessage(sb: StringBuilder, msg: AssistantMessage) {
        if (msg.role == "user") {
            sb.append("<article class=\"turn turn-user\">\n")
            sb.append("<div class=\"user-bubble\">\n")
            if (msg.attachmentLabels.isNotEmpty()) {
                sb.append("<div class=\"attachments\">📎 ")
                    .append(escapeHtml(msg.attachmentLabels.joinToString(" · ")))
                    .append("</div>\n")
            }
            sb.append("<div class=\"user-text\">")
                .append(escapeHtml(msg.text).replace("\n", "<br>"))
                .append("</div>\n")
            val userTime = formatTime(msg.createdAt)
            if (userTime.isNotEmpty()) {
                sb.append("<div class=\"msg-time user-time\">").append(escapeHtml(userTime)).append("</div>\n")
            }
            sb.append("</div>\n</article>\n")
            return
        }

        sb.append("<article class=\"turn turn-assistant\">\n")
        sb.append("<div class=\"ai-header\">")
            .append(BRAND_SVG_SMALL)
            .append("<span class=\"ai-name\">日盈 AI</span>")
        val aiTime = formatTime(msg.createdAt)
        if (aiTime.isNotEmpty()) {
            sb.append("<span class=\"msg-time ai-time\">").append(escapeHtml(aiTime)).append("</span>")
        }
        if (msg.status == "interrupted") {
            sb.append("<span class=\"status-badge status-warn\">已停止 · 未完成</span>")
        } else if (msg.status == "error") {
            sb.append("<span class=\"status-badge status-err\">生成异常</span>")
        }
        sb.append("</div>\n")

        if (msg.reasoning.isNotBlank() || msg.steps.isNotEmpty()) {
            val summary = buildString {
                if (msg.steps.isNotEmpty()) append("已执行 ${msg.steps.size} 步本地操作")
                if (msg.steps.isNotEmpty() && msg.reasoning.isNotBlank()) append(" · ")
                if (msg.reasoning.isNotBlank()) append("深度思考过程")
            }
            sb.append("<details class=\"thinking-box\">\n")
            sb.append("<summary>").append(escapeHtml(summary)).append("</summary>\n")
            sb.append("<div class=\"thinking-body\">\n")
            if (msg.steps.isNotEmpty()) {
                sb.append("<ul class=\"steps\">\n")
                msg.steps.forEach { step ->
                    val cls = when (step.status) {
                        "error" -> "step-err"
                        else -> "step-ok"
                    }
                    val icon = if (step.status == "error") "✕" else "✓"
                    val meta = listOfNotNull(
                        step.detail.takeIf { it.isNotBlank() },
                        step.resultSummary.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    val dur = if (step.durationMs > 0L) {
                        if (step.durationMs < 1000) "${step.durationMs}ms" else "${"%.1f".format(step.durationMs / 1000.0)}s"
                    } else ""
                    sb.append("<li class=\"").append(cls).append("\">")
                        .append("<span class=\"step-dot\">").append(icon).append("</span>")
                        .append("<strong>").append(escapeHtml(step.label)).append("</strong>")
                    if (meta.isNotBlank()) sb.append("<span class=\"step-meta\">").append(escapeHtml(meta)).append("</span>")
                    if (dur.isNotBlank()) sb.append("<span class=\"step-dur\">").append(escapeHtml(dur)).append("</span>")
                    sb.append("</li>\n")
                }
                sb.append("</ul>\n")
            }
            if (msg.reasoning.isNotBlank()) {
                sb.append("<div class=\"reasoning-text\">")
                    .append(escapeHtml(msg.reasoning.trim()).replace("\n", "<br>"))
                    .append("</div>\n")
            }
            sb.append("</div>\n</details>\n")
        }

        if (msg.cards.isNotEmpty()) {
            msg.cards.forEach { card ->
                sb.append("<section class=\"card gen-card\">\n")
                sb.append("<div class=\"card-title\">").append(escapeHtml(card.title)).append("</div>\n")
                if (card.subtitle.isNotBlank()) {
                    sb.append("<div class=\"card-sub\">").append(escapeHtml(card.subtitle)).append("</div>\n")
                }
                if (card.metrics.isNotEmpty()) {
                    sb.append("<div class=\"metrics\">")
                    card.metrics.forEach { m ->
                        sb.append("<div class=\"metric\"><span class=\"m-label\">")
                            .append(escapeHtml(m.label))
                            .append("</span><span class=\"m-val\">")
                            .append(escapeHtml(m.value))
                            .append("</span></div>")
                    }
                    sb.append("</div>\n")
                }
                if (card.items.isNotEmpty()) {
                    sb.append("<ul class=\"card-items\">")
                    card.items.forEach { item ->
                        val check = if (card.kind == "todo_list") (if (item.checked) "☑ " else "☐ ") else ""
                        sb.append("<li><span>").append(check).append(escapeHtml(item.title))
                        if (item.subtitle.isNotBlank()) {
                            sb.append(" <small>").append(escapeHtml(item.subtitle)).append("</small>")
                        }
                        sb.append("</span>")
                        if (item.trailing.isNotBlank()) {
                            sb.append("<span class=\"item-trail\">").append(escapeHtml(item.trailing)).append("</span>")
                        }
                        sb.append("</li>")
                    }
                    sb.append("</ul>\n")
                }
                sb.append("</section>\n")
            }
        }

        if (msg.text.isNotBlank()) {
            sb.append("<div class=\"ai-card markdown\">\n")
            sb.append(markdownToHtml(msg.text))
            sb.append("</div>\n")
        }

        if (msg.receipts.isNotEmpty()) {
            msg.receipts.forEach { r ->
                val stateLabel = if (r.reverted) "已撤回" else "已执行"
                sb.append("<div class=\"receipt").append(if (r.reverted) " reverted" else "").append("\">")
                    .append("<strong>").append(escapeHtml(r.title)).append(" · ").append(stateLabel).append("</strong>")
                    .append("<div>").append(escapeHtml(r.summary)).append("</div>")
                    .append("</div>\n")
            }
        }

        if (msg.actions.isNotEmpty()) {
            msg.actions.forEach { a ->
                val st = when (msg.actionStates[a.id]) {
                    "applied" -> "已执行"
                    "rejected" -> "已放弃"
                    "pending" -> "待确认"
                    else -> "已过期"
                }
                sb.append("<div class=\"proposal\">")
                    .append("<strong>").append(escapeHtml(a.title)).append("（").append(st).append("）</strong>")
                    .append("<div>").append(escapeHtml(a.summary)).append("</div>")
                    .append("</div>\n")
            }
        }

        if (msg.proposals.isNotEmpty()) {
            msg.proposals.forEach { p ->
                val st = when (msg.actionStates[p.id]) {
                    "applied" -> "已保存"
                    "rejected" -> "已放弃"
                    "pending" -> "待确认"
                    else -> "已过期"
                }
                sb.append("<details class=\"proposal\"><summary>")
                    .append(escapeHtml("${p.date} · 日记修改建议（$st）"))
                    .append("</summary><div class=\"proposal-body\">")
                    .append(markdownToHtml(p.after))
                    .append("</div></details>\n")
            }
        }

        if (msg.sources.isNotEmpty()) {
            sb.append("<details class=\"sources-box\"><summary>引用来源 · ")
                .append(msg.sources.size)
                .append("</summary><ul>")
            msg.sources.forEach { s ->
                sb.append("<li><strong>").append(escapeHtml(s.title)).append("</strong>")
                if (s.excerpt.isNotBlank()) sb.append("<p>").append(escapeHtml(s.excerpt)).append("</p>")
                sb.append("</li>")
            }
            sb.append("</ul></details>\n")
        }

        sb.append("</article>\n")
    }

    internal fun markdownToHtml(raw: String): String {
        val lines = raw.replace("\r\n", "\n").split('\n')
        val out = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }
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
                out.append("<div class=\"code-block\">")
                if (lang.isNotEmpty()) out.append("<div class=\"code-lang\">").append(escapeHtml(lang)).append("</div>")
                out.append("<pre><code>").append(escapeHtml(buf.joinToString("\n"))).append("</code></pre></div>\n")
                continue
            }
            if ('|' in line && i + 1 < lines.size && TABLE_SEP.matches(lines[i + 1])) {
                val headers = splitTableRow(line)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().isNotEmpty() && '|' in lines[i]) {
                    rows += splitTableRow(lines[i])
                    i++
                }
                if (headers.isNotEmpty()) {
                    out.append("<div class=\"table-wrap\"><table><thead><tr>")
                    headers.forEach { h -> out.append("<th>").append(inlineToHtml(h)).append("</th>") }
                    out.append("</tr></thead><tbody>")
                    rows.forEach { row ->
                        out.append("<tr>")
                        for (c in headers.indices) {
                            out.append("<td>").append(inlineToHtml(row.getOrElse(c) { "" })).append("</td>")
                        }
                        out.append("</tr>")
                    }
                    out.append("</tbody></table></div>\n")
                    continue
                }
            }
            if (DIVIDER.matches(line)) {
                out.append("<hr>\n")
                i++
                continue
            }
            HEADING.matchEntire(line)?.let { m ->
                val level = m.groupValues[1].length.coerceIn(1, 6)
                out.append("<h$level>").append(inlineToHtml(m.groupValues[2].trim())).append("</h$level>\n")
                i++
                continue
            }
            if (CHECK.matches(line) || BULLET.matches(line)) {
                out.append("<ul>\n")
                while (i < lines.size) {
                    val cm = CHECK.matchEntire(lines[i])
                    val bm = if (cm == null) BULLET.matchEntire(lines[i]) else null
                    if (cm != null) {
                        val done = cm.groupValues[2] != " "
                        out.append("<li class=\"check-item\">")
                            .append(if (done) "☑ " else "☐ ")
                            .append(inlineToHtml(cm.groupValues[3]))
                            .append("</li>\n")
                        i++
                    } else if (bm != null) {
                        out.append("<li>").append(inlineToHtml(bm.groupValues[2])).append("</li>\n")
                        i++
                    } else break
                }
                out.append("</ul>\n")
                continue
            }
            if (NUMBERED.matches(line)) {
                out.append("<ol>\n")
                while (i < lines.size) {
                    val nm = NUMBERED.matchEntire(lines[i]) ?: break
                    out.append("<li>").append(inlineToHtml(nm.groupValues[3])).append("</li>\n")
                    i++
                }
                out.append("</ol>\n")
                continue
            }
            if (QUOTE.matches(line)) {
                val qLines = mutableListOf<String>()
                while (i < lines.size) {
                    val qm = QUOTE.matchEntire(lines[i]) ?: break
                    qLines += qm.groupValues[1]
                    i++
                }
                out.append("<blockquote>")
                    .append(qLines.joinToString("<br>") { inlineToHtml(it) })
                    .append("</blockquote>\n")
                continue
            }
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
            if (para.isNotEmpty()) {
                out.append("<p>").append(para.joinToString("<br>") { inlineToHtml(it) }).append("</p>\n")
            }
        }
        return out.toString()
    }

    internal fun inlineToHtml(text: String): String {
        val out = StringBuilder()
        var cursor = 0
        for (match in INLINE_TOKEN.findAll(text)) {
            if (match.range.first > cursor) out.append(escapeHtml(text.substring(cursor, match.range.first)))
            val g = match.groups
            when {
                g[1] != null -> out.append("<code>").append(escapeHtml(g[1]!!.value)).append("</code>")
                g[2] != null -> {
                    val url = g[3]?.value?.trim().orEmpty()
                    val label = escapeHtml(g[2]!!.value)
                    if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                        out.append("<a href=\"").append(escapeHtml(url)).append("\" target=\"_blank\" rel=\"noopener noreferrer\">")
                            .append(label).append("</a>")
                    } else {
                        out.append(label)
                    }
                }
                g[4] != null || g[5] != null -> out.append("<strong>").append(escapeHtml((g[4] ?: g[5])!!.value)).append("</strong>")
                g[6] != null -> out.append("<del>").append(escapeHtml(g[6]!!.value)).append("</del>")
                g[7] != null -> out.append("<em>").append(escapeHtml(g[7]!!.value)).append("</em>")
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) out.append(escapeHtml(text.substring(cursor)))
        return out.toString()
    }

    internal fun escapeHtml(text: String): String = buildString(text.length + 16) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    private fun formatTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return Instant.ofEpochMilli(epochMillis).atZone(AppClock.clock.zone).format(DISPLAY_TIME)
    }

    private val BRAND_SVG = """
        <svg class="brand-logo" viewBox="0 0 108 108" width="44" height="44" aria-hidden="true">
          <defs>
            <linearGradient id="bgG" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#22604F"/><stop offset="100%" stop-color="#0F3A31"/></linearGradient>
            <linearGradient id="sunG" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#F8DB9C"/><stop offset="100%" stop-color="#DDA449"/></linearGradient>
          </defs>
          <rect width="108" height="108" rx="28" fill="url(#bgG)"/>
          <g transform="translate(54 54) scale(1.42) translate(-54 -54)">
            <path fill="#F4EFE6" d="M38.92,57.34 C38.73,57.03 38.10,56.13 37.79,55.46 C37.48,54.80 37.22,54.06 37.05,53.32 C36.88,52.59 36.78,51.80 36.76,51.03 C36.75,50.25 36.81,49.45 36.95,48.68 C37.09,47.91 37.32,47.13 37.62,46.40 C37.91,45.66 38.30,44.95 38.74,44.29 C39.18,43.63 39.70,43.01 40.26,42.45 C40.82,41.90 41.45,41.40 42.10,40.98 C42.76,40.56 43.47,40.20 44.18,39.92 C44.89,39.65 45.65,39.44 46.38,39.32 C47.12,39.20 47.88,39.16 48.60,39.20 C49.31,39.24 50.06,39.37 50.68,39.55 C51.30,39.72 51.72,39.85 52.31,40.26 C52.91,40.66 53.70,41.48 54.27,41.98 C54.84,42.48 55.30,42.84 55.75,43.27 C56.20,43.69 56.58,44.10 56.95,44.52 C57.31,44.93 57.64,45.34 57.94,45.75 C58.25,46.16 58.52,46.57 58.79,46.97 C59.06,47.37 59.30,47.77 59.55,48.16 C59.79,48.56 60.02,48.95 60.25,49.34 C60.48,49.74 60.70,50.13 60.93,50.52 C61.16,50.92 61.38,51.31 61.60,51.71 C61.83,52.11 62.05,52.51 62.27,52.94 C62.48,53.36 62.70,53.78 62.91,54.24 C63.11,54.69 63.31,55.16 63.50,55.66 C63.68,56.17 63.88,56.77 64.02,57.26 C64.16,57.75 64.28,58.37 64.34,58.60 L68.46,57.78 C68.37,57.42 68.12,56.32 67.92,55.65 C67.72,54.98 67.50,54.35 67.27,53.76 C67.04,53.17 66.79,52.63 66.55,52.11 C66.30,51.59 66.05,51.12 65.81,50.66 C65.57,50.20 65.33,49.77 65.10,49.35 C64.86,48.93 64.63,48.54 64.40,48.13 C64.17,47.73 63.94,47.33 63.70,46.92 C63.45,46.51 63.21,46.10 62.94,45.66 C62.67,45.23 62.39,44.78 62.08,44.32 C61.76,43.86 61.42,43.38 61.04,42.89 C60.66,42.40 60.25,41.89 59.78,41.39 C59.32,40.88 58.81,40.36 58.25,39.86 C57.70,39.35 57.13,38.91 56.45,38.34 C55.77,37.78 55.03,36.96 54.14,36.46 C53.26,35.96 52.16,35.58 51.15,35.33 C50.14,35.09 49.11,34.99 48.08,34.99 C47.06,34.99 46.00,35.10 44.98,35.32 C43.97,35.53 42.94,35.86 41.98,36.29 C41.01,36.72 40.06,37.25 39.20,37.87 C38.33,38.50 37.51,39.22 36.78,40.01 C36.05,40.80 35.39,41.68 34.83,42.60 C34.28,43.52 33.81,44.52 33.45,45.53 C33.10,46.55 32.84,47.62 32.70,48.67 C32.56,49.73 32.53,50.82 32.60,51.88 C32.67,52.93 32.86,53.99 33.15,55.00 C33.43,56.00 33.83,56.99 34.31,57.90 C34.79,58.81 35.54,59.81 36.04,60.45 C36.54,61.10 37.09,61.53 37.31,61.74 Z M64.36,65.56 C64.18,65.87 63.70,66.86 63.27,67.46 C62.83,68.06 62.31,68.64 61.75,69.14 C61.18,69.65 60.55,70.12 59.88,70.51 C59.21,70.91 58.47,71.24 57.73,71.49 C56.99,71.74 56.19,71.92 55.41,72.02 C54.62,72.11 53.81,72.13 53.02,72.06 C52.23,71.99 51.44,71.84 50.68,71.62 C49.93,71.40 49.18,71.09 48.50,70.72 C47.81,70.36 47.15,69.91 46.57,69.42 C45.98,68.93 45.44,68.37 44.98,67.79 C44.52,67.20 44.12,66.56 43.81,65.92 C43.49,65.28 43.25,64.51 43.10,63.93 C42.95,63.35 42.83,63.16 42.89,62.44 C42.96,61.72 43.32,60.39 43.48,59.60 C43.64,58.81 43.72,58.29 43.87,57.70 C44.01,57.11 44.18,56.58 44.36,56.06 C44.54,55.54 44.73,55.06 44.94,54.59 C45.14,54.13 45.35,53.69 45.57,53.26 C45.78,52.83 46.01,52.42 46.23,52.01 C46.45,51.61 46.68,51.21 46.90,50.82 C47.13,50.42 47.35,50.03 47.58,49.64 C47.81,49.25 48.04,48.86 48.27,48.46 C48.51,48.07 48.75,47.67 49.01,47.27 C49.27,46.87 49.53,46.47 49.83,46.07 C50.12,45.66 50.43,45.25 50.78,44.84 C51.13,44.43 51.58,43.94 51.92,43.59 C52.26,43.24 52.66,42.89 52.81,42.75 L50.04,39.59 C49.78,39.85 48.94,40.61 48.46,41.12 C47.98,41.63 47.56,42.14 47.16,42.63 C46.76,43.12 46.42,43.61 46.09,44.08 C45.76,44.55 45.48,45.00 45.20,45.44 C44.92,45.88 44.67,46.30 44.43,46.71 C44.18,47.13 43.95,47.52 43.72,47.93 C43.48,48.33 43.26,48.73 43.02,49.14 C42.79,49.56 42.55,49.98 42.31,50.43 C42.07,50.88 41.82,51.34 41.58,51.85 C41.34,52.35 41.09,52.88 40.86,53.46 C40.62,54.03 40.39,54.64 40.18,55.30 C39.98,55.95 39.79,56.66 39.63,57.39 C39.47,58.12 39.36,58.83 39.22,59.71 C39.07,60.58 38.73,61.63 38.74,62.65 C38.74,63.66 38.96,64.80 39.25,65.80 C39.55,66.80 39.98,67.74 40.49,68.63 C41.00,69.52 41.63,70.38 42.33,71.15 C43.02,71.92 43.82,72.65 44.67,73.27 C45.53,73.89 46.47,74.44 47.44,74.88 C48.41,75.32 49.45,75.67 50.49,75.91 C51.54,76.14 52.64,76.28 53.71,76.30 C54.79,76.32 55.89,76.22 56.94,76.03 C58.00,75.83 59.05,75.51 60.04,75.11 C61.02,74.70 61.99,74.19 62.86,73.59 C63.74,73.00 64.56,72.31 65.29,71.56 C66.02,70.81 66.67,69.98 67.22,69.10 C67.77,68.23 68.26,67.08 68.57,66.33 C68.88,65.57 68.97,64.88 69.05,64.59 Z M58.83,39.25 C59.19,39.25 60.29,39.17 61.02,39.25 C61.76,39.32 62.52,39.48 63.24,39.72 C63.97,39.95 64.69,40.27 65.36,40.65 C66.04,41.04 66.69,41.51 67.28,42.02 C67.87,42.54 68.42,43.14 68.90,43.77 C69.37,44.40 69.79,45.10 70.13,45.82 C70.47,46.53 70.73,47.30 70.92,48.06 C71.10,48.83 71.21,49.63 71.23,50.40 C71.26,51.18 71.20,51.97 71.07,52.73 C70.94,53.48 70.72,54.23 70.45,54.92 C70.17,55.61 69.82,56.28 69.42,56.87 C69.02,57.46 68.48,58.05 68.05,58.47 C67.63,58.89 67.52,59.09 66.86,59.40 C66.21,59.70 64.87,60.05 64.11,60.31 C63.35,60.56 62.86,60.76 62.27,60.92 C61.69,61.09 61.14,61.22 60.60,61.32 C60.06,61.43 59.55,61.49 59.04,61.55 C58.54,61.61 58.05,61.64 57.57,61.67 C57.10,61.70 56.63,61.71 56.17,61.72 C55.70,61.73 55.25,61.74 54.79,61.74 C54.34,61.74 53.89,61.74 53.43,61.74 C52.98,61.74 52.53,61.74 52.07,61.73 C51.61,61.72 51.15,61.71 50.67,61.69 C50.20,61.66 49.72,61.63 49.22,61.58 C48.72,61.53 48.21,61.47 47.68,61.37 C47.15,61.28 46.47,61.12 46.03,61.01 C45.58,60.90 45.17,60.75 45.00,60.70 L43.50,64.63 C43.85,64.73 44.93,65.07 45.61,65.23 C46.29,65.40 46.95,65.51 47.57,65.61 C48.20,65.71 48.80,65.76 49.36,65.81 C49.93,65.86 50.47,65.88 50.99,65.90 C51.51,65.92 51.99,65.93 52.48,65.93 C52.96,65.94 53.42,65.94 53.88,65.94 C54.35,65.94 54.81,65.94 55.28,65.94 C55.76,65.93 56.24,65.93 56.75,65.91 C57.26,65.89 57.79,65.88 58.34,65.83 C58.90,65.79 59.49,65.74 60.10,65.65 C60.72,65.57 61.36,65.46 62.03,65.31 C62.70,65.16 63.41,64.98 64.12,64.75 C64.84,64.53 65.50,64.26 66.33,63.95 C67.17,63.64 68.24,63.41 69.12,62.90 C70.00,62.38 70.87,61.62 71.59,60.87 C72.31,60.12 72.91,59.27 73.42,58.38 C73.94,57.49 74.37,56.52 74.69,55.53 C75.01,54.54 75.24,53.49 75.35,52.44 C75.46,51.39 75.47,50.30 75.37,49.24 C75.26,48.18 75.05,47.11 74.73,46.08 C74.41,45.06 73.97,44.04 73.45,43.10 C72.93,42.16 72.30,41.25 71.60,40.44 C70.91,39.63 70.11,38.87 69.26,38.22 C68.42,37.56 67.49,36.99 66.54,36.53 C65.59,36.07 64.57,35.70 63.56,35.44 C62.55,35.19 61.50,35.04 60.47,35.00 C59.44,34.96 58.20,35.11 57.39,35.22 C56.59,35.33 55.93,35.59 55.64,35.67 Z"/>
            <circle cx="54" cy="54" r="5.84" fill="url(#sunG)"/>
          </g>
        </svg>
    """.trimIndent()

    private val BRAND_SVG_SMALL = BRAND_SVG
        .replace("width=\"44\" height=\"44\"", "width=\"24\" height=\"24\"")
        .replace("class=\"brand-logo\"", "class=\"ai-avatar\"")

    private val CSS = """
        :root {
          --bg: #F6F5F0;
          --card: #FFFFFF;
          --card-border: #E5E2D9;
          --ink: #181C1A;
          --ink-muted: #5F6662;
          --accent: #144D40;
          --accent-soft: #E5F1EC;
          --gold: #C28A32;
          --user-bg: linear-gradient(135deg, #175647, #113F34);
          --user-ink: #FFFFFF;
          --think-bg: #F2F3FA;
          --think-border: #DFE1F0;
          --think-accent: #555CB3;
          --think-ink: #474B6E;
          --code-bg: #F3F2EC;
          --code-head: #E8E5DC;
          --err: #B82920;
        }
        @media (prefers-color-scheme: dark) {
          :root {
            --bg: #0E1211;
            --card: #161C1A;
            --card-border: #26302D;
            --ink: #EEF3F0;
            --ink-muted: #98A69F;
            --accent: #6CD4B5;
            --accent-soft: #1B362E;
            --gold: #E8BC6B;
            --user-bg: linear-gradient(135deg, #1E6B58, #165143);
            --user-ink: #F7FBF9;
            --think-bg: #181B29;
            --think-border: #2B3048;
            --think-accent: #9198F0;
            --think-ink: #B8BCD8;
            --code-bg: #1D2522;
            --code-head: #242E2A;
            --err: #F28B82;
          }
        }
        * { box-sizing: border-box; }
        body {
          margin: 0;
          background: var(--bg);
          color: var(--ink);
          font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", "PingFang SC", "Noto Sans CJK SC", "Microsoft YaHei", sans-serif;
          line-height: 1.65;
          -webkit-font-smoothing: antialiased;
        }
        .page { max-width: 820px; margin: 0 auto; padding: 24px 16px 48px; }
        .doc-header {
          background: var(--card);
          border: 1px solid var(--card-border);
          border-radius: 20px;
          padding: 20px;
          margin-bottom: 24px;
          box-shadow: 0 2px 12px rgba(0,0,0,0.04);
        }
        .brand-row { display: flex; align-items: center; gap: 14px; }
        .brand-logo { flex-shrink: 0; border-radius: 12px; }
        .brand-kicker { font-size: 12px; font-weight: 600; color: var(--gold); letter-spacing: 0.02em; }
        h1 { margin: 2px 0 0; font-size: 20px; line-height: 1.3; }
        .meta-strip { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px; }
        .meta-pill {
          font-size: 12px;
          color: var(--ink-muted);
          background: var(--bg);
          border: 1px solid var(--card-border);
          padding: 3px 10px;
          border-radius: 999px;
        }
        .timeline { display: flex; flex-direction: column; gap: 20px; }
        .turn-user { display: flex; justify-content: flex-end; }
        .user-bubble {
          max-width: min(85%, 600px);
          background: var(--user-bg);
          color: var(--user-ink);
          padding: 12px 16px;
          border-radius: 20px 20px 6px 20px;
          box-shadow: 0 4px 14px rgba(17, 63, 52, 0.16);
          word-break: break-word;
        }
        .attachments { font-size: 12px; opacity: 0.85; margin-bottom: 4px; }
        .turn-assistant { display: flex; flex-direction: column; gap: 10px; }
        .ai-header { display: flex; align-items: center; gap: 8px; }
        .ai-avatar { border-radius: 7px; }
        .ai-name { font-size: 14px; font-weight: 600; color: var(--accent); }
        .msg-time { font-size: 11px; font-variant-numeric: tabular-nums; }
        .user-time { text-align: right; margin-top: 6px; opacity: 0.72; }
        .ai-time { color: var(--ink-muted); margin-left: auto; }
        .status-badge { font-size: 11px; padding: 2px 8px; border-radius: 999px; font-weight: 500; }
        .status-warn { background: rgba(194,138,50,0.16); color: var(--gold); }
        .status-err { background: rgba(184,41,32,0.14); color: var(--err); }
        .thinking-box {
          background: var(--think-bg);
          border: 1px solid var(--think-border);
          border-left: 3px solid var(--think-accent);
          border-radius: 14px;
          overflow: hidden;
        }
        .thinking-box summary {
          cursor: pointer;
          padding: 10px 14px;
          font-size: 13px;
          font-weight: 600;
          color: var(--think-accent);
          user-select: none;
        }
        .thinking-body { padding: 0 14px 12px; color: var(--think-ink); font-size: 13px; }
        .steps { list-style: none; padding: 0; margin: 0 0 8px; display: flex; flex-direction: column; gap: 4px; }
        .steps li { display: flex; align-items: baseline; gap: 6px; flex-wrap: wrap; }
        .step-ok .step-dot { color: var(--accent); font-weight: 700; }
        .step-err .step-dot { color: var(--err); font-weight: 700; }
        .step-meta, .step-dur { color: var(--ink-muted); font-size: 12px; }
        .step-dur { margin-left: auto; }
        .reasoning-text { border-top: 1px solid var(--think-border); padding-top: 8px; line-height: 1.6; }
        .ai-card {
          background: var(--card);
          border: 1px solid var(--card-border);
          border-radius: 18px;
          padding: 16px 18px;
          box-shadow: 0 1px 6px rgba(0,0,0,0.03);
        }
        .markdown h1, .markdown h2, .markdown h3, .markdown h4 { margin: 14px 0 6px; line-height: 1.35; }
        .markdown h1:first-child, .markdown h2:first-child, .markdown h3:first-child, .markdown p:first-child { margin-top: 0; }
        .markdown p { margin: 8px 0; }
        .markdown ul, .markdown ol { margin: 8px 0; padding-left: 22px; }
        .markdown li.check-item { list-style: none; margin-left: -18px; }
        .markdown blockquote {
          margin: 10px 0;
          padding: 8px 14px;
          border-left: 3px solid var(--accent);
          background: var(--bg);
          border-radius: 0 10px 10px 0;
          color: var(--ink-muted);
        }
        .markdown code {
          font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
          font-size: 0.9em;
          background: var(--code-bg);
          padding: 1px 5px;
          border-radius: 5px;
        }
        .code-block {
          margin: 10px 0;
          border: 1px solid var(--card-border);
          border-radius: 12px;
          overflow: hidden;
          background: var(--code-bg);
        }
        .code-lang {
          font-size: 11px;
          color: var(--ink-muted);
          background: var(--code-head);
          padding: 4px 12px;
          font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
        }
        .code-block pre { margin: 0; padding: 12px; overflow-x: auto; font-size: 13px; line-height: 1.5; }
        .code-block pre code { background: none; padding: 0; }
        .table-wrap { overflow-x: auto; margin: 10px 0; }
        table { width: 100%; border-collapse: collapse; font-size: 14px; }
        th, td { border: 1px solid var(--card-border); padding: 7px 10px; text-align: left; }
        th { background: var(--bg); font-weight: 600; }
        .markdown a { color: var(--accent); text-decoration: underline; }
        .markdown hr { border: none; border-top: 1px solid var(--card-border); margin: 14px 0; }
        .gen-card, .receipt, .proposal, .sources-box {
          background: var(--card);
          border: 1px solid var(--card-border);
          border-radius: 14px;
          padding: 12px 14px;
          font-size: 14px;
        }
        .card-title { font-weight: 700; font-size: 15px; }
        .card-sub { color: var(--ink-muted); font-size: 12px; margin-top: 2px; }
        .metrics { display: flex; flex-wrap: wrap; gap: 16px; margin-top: 10px; }
        .metric { display: flex; flex-direction: column; }
        .m-label { font-size: 11px; color: var(--ink-muted); }
        .m-val { font-weight: 600; }
        .card-items { list-style: none; padding: 0; margin: 10px 0 0; border-top: 1px solid var(--card-border); }
        .card-items li { display: flex; justify-content: space-between; gap: 10px; padding: 6px 0; border-bottom: 1px solid var(--card-border); }
        .card-items li:last-child { border-bottom: none; }
        .item-trail { font-variant-numeric: tabular-nums; font-weight: 600; }
        .receipt { background: var(--accent-soft); border-color: transparent; }
        .receipt.reverted { background: var(--card); border-color: var(--card-border); opacity: 0.78; }
        .sources-box summary, .proposal summary { cursor: pointer; font-weight: 600; color: var(--accent); }
        .sources-box ul { margin: 8px 0 0; padding-left: 18px; }
        .sources-box p { margin: 2px 0 6px; color: var(--ink-muted); font-size: 13px; }
        .empty { text-align: center; color: var(--ink-muted); padding: 48px 16px; }
        .doc-footer { margin-top: 32px; text-align: center; font-size: 12px; color: var(--ink-muted); }
    """.trimIndent()
}
