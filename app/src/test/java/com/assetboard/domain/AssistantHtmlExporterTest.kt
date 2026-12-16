package com.assetboard.domain

import com.assetboard.data.ai.AssistantConversation
import com.assetboard.data.ai.AssistantMessage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AssistantHtmlExporterTest {
    @Test fun exportsCompleteConversationWithMarkdownThinkingStepsCardsAndEscaping() {
        val msgUser = AssistantMessage(
            id = "u1",
            role = "user",
            text = "帮我分析 <script>alert(1)</script> 支出并整理待办",
            attachmentLabels = listOf("账单截图.jpg"),
            createdAt = Instant.parse("2026-10-25T08:15:00Z").toEpochMilli(),
        )
        val msgAi = AssistantMessage(
            id = "a1",
            role = "assistant",
            text = """
                ### 本月总结

                - **餐饮**：`¥1,280.00`
                - [x] 核对工资卡

                | 分类 | 金额 |
                | --- | --- |
                | 餐饮 | 1280 |

                > 仅供参考 [安全链接](https://gain.magnusk.top/) 和 [坏链接](javascript:alert(1))

                ```kotlin
                val ok = x < 10
                ```
            """.trimIndent(),
            reasoning = "先读取资产与账单，再核对 <tag> 文本。",
            steps = listOf(
                AssistantToolStep("s1", "read_assets", "查阅资产与趋势", detail = "净资产", status = "done", durationMs = 120),
            ),
            sources = listOf(AssistantSource("note", "n1", "预算笔记", "每月餐饮上限 1500")),
            receipts = listOf(AssistantExecutionReceipt("r1", "cp1", "record_bill", "记一笔支出", "餐饮 -¥35.00")),
            cards = listOf(
                AssistantGenerativeCard(
                    id = "c1",
                    kind = "asset_snapshot",
                    title = "净资产 ¥100,000.00",
                    metrics = listOf(GenerativeCardMetric("总资产", "¥100,000.00")),
                ),
            ),
        )
        val conv = AssistantConversation(
            id = "conv-1",
            title = "10月财务复盘",
            messages = listOf(msgUser, msgAi),
            scopes = setOf("assets", "todos"),
            createdAt = Instant.parse("2026-10-25T08:00:00Z").toEpochMilli(),
            updatedAt = Instant.parse("2026-10-25T09:00:00Z").toEpochMilli(),
        )

        val html = AssistantHtmlExporter.export(
            conversation = conv,
            model = "deepseek-v4.1-flash",
            exportedAtMillis = Instant.parse("2026-10-25T10:00:00Z").toEpochMilli(),
        )

        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("10月财务复盘"))
        assertTrue(html.contains("deepseek-v4.1-flash"))
        assertTrue(html.contains("账单截图.jpg"))
        // XSS strictly escaped, javascript: URL blocked
        assertFalse("Raw script tags must be escaped", html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertFalse("javascript: href must never be rendered", html.contains("javascript:alert(1)"))
        assertTrue(html.contains("href=\"https://gain.magnusk.top/\""))
        // Markdown elements rendered
        assertTrue(html.contains("<h3>本月总结</h3>"))
        assertTrue(html.contains("<strong>餐饮</strong>"))
        assertTrue(html.contains("<code>¥1,280.00</code>"))
        assertTrue(html.contains("<table>"))
        assertTrue(html.contains("val ok = x &lt; 10"))
        // Thinking, steps, cards, receipts, sources all included
        assertTrue(html.contains("<details class=\"thinking-box\">"))
        assertTrue(html.contains("查阅资产与趋势"))
        assertTrue(html.contains("先读取资产与账单，再核对 &lt;tag&gt; 文本。"))
        assertTrue(html.contains("净资产 ¥100,000.00"))
        assertTrue(html.contains("记一笔支出"))
        assertTrue(html.contains("预算笔记"))
        // Inline brand SVG, per-message timestamp & dark-mode support
        assertTrue(html.contains("<svg"))
        assertTrue(html.contains("class=\"msg-time user-time\""))
        assertTrue(html.contains("prefers-color-scheme: dark"))
    }

    @Test fun suggestedFileNameSanitizesForbiddenCharacters() {
        val conv = AssistantConversation(
            id = "c",
            title = "资产/盘点:2026*10?  测试",
            createdAt = 1,
            updatedAt = 1,
        )
        val name = AssistantHtmlExporter.suggestedFileName(conv, Instant.parse("2026-10-25T10:00:00Z").toEpochMilli())
        assertTrue(name.startsWith("日盈AI_"))
        assertTrue(name.endsWith(".html"))
        assertFalse('/' in name || ':' in name || '*' in name || '?' in name)
    }
}
