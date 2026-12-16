package com.assetboard.ui.assistant

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantMarkdownTest {
    @Test fun parsesHeadingsListsQuotesCodeBlocksAndTables() {
        val sample = """
            # 资产概览

            - 现金：**10,000 元**
            - [x] 已核对

            > 以上为本地记录。

            | 分类 | 金额 |
            | --- | --- |
            | 餐饮 | 320.00 |
            | 交通 | 85.00 |

            ```kotlin
            val sum = 405
            ```
        """.trimIndent()
        val blocks = ChatMarkdownParser.parse(sample)
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 1 && it.text == "资产概览" })
        assertTrue(blocks.any { it is MdBlock.BulletItem })
        assertTrue(blocks.any { it is MdBlock.CheckItem && it.checked })
        assertTrue(blocks.any { it is MdBlock.Quote })
        val table = blocks.filterIsInstance<MdBlock.Table>().single()
        assertEquals(listOf("分类", "金额"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("餐饮", "320.00"), table.rows[0])
        val code = blocks.filterIsInstance<MdBlock.CodeBlock>().single()
        assertEquals("kotlin", code.lang)
        assertEquals("val sum = 405", code.code)
    }

    @Test fun inlineRenderingContainsNoZeroWidthWordJoiners() {
        val styled = ChatMarkdownParser.inline("重点是 **现金流**、`qwen-plus` 与 ~~旧方案~~。", Color.Black, Color.LightGray)
        assertFalse("Rendered chat text must never pollute copy/paste with U+2060", '\u2060' in styled.text)
        assertTrue(styled.text.contains("现金流"))
        assertTrue(styled.text.contains("qwen-plus"))
        assertTrue(styled.text.contains("旧方案"))
    }

    @Test fun lineDiffMarksAddedRemovedAndUnchangedLines() {
        val diff = computeLineDiff("第一行\n旧的第二行\n第三行", "第一行\n新的第二行\n第三行\n第四行")
        assertTrue(diff.any { it.kind == ' ' && it.text == "第一行" })
        assertTrue(diff.any { it.kind == '-' && it.text == "旧的第二行" })
        assertTrue(diff.any { it.kind == '+' && it.text == "新的第二行" })
        assertTrue(diff.any { it.kind == '+' && it.text == "第四行" })
    }

    @Test fun inlineCodeHasNoInjectedSpacesAndHttpLinksCarryUrlAnnotation() {
        val styled = ChatMarkdownParser.inline("使用`qwen-plus`并查看[日盈](https://gain.magnusk.top/)", Color.Black, Color.LightGray)
        assertEquals("使用qwen-plus并查看日盈", styled.text)
        val links = styled.getLinkAnnotations(0, styled.length)
        assertEquals(1, links.size)
        assertEquals("https://gain.magnusk.top/", (links.single().item as androidx.compose.ui.text.LinkAnnotation.Url).url)
    }

    @Test fun incrementalMarkdownCacheMatchesFullParseAcrossStreamingChunksAndFencedCode() {
        val full = """
            ### 第一段标题

            这是第一段正文内容。

            ```kotlin
            val a = 1

            val b = 2
            ```

            - 要点一
            - 要点二

            收尾总结段落。
        """.trimIndent()
        val cache = IncrementalMarkdownCache()
        for (len in 1..full.length step 7) {
            val chunk = full.take(len)
            assertEquals("Mismatch at length $len", ChatMarkdownParser.parse(chunk), cache.parse(chunk))
        }
        assertEquals(ChatMarkdownParser.parse(full), cache.parse(full))
    }
}
