package com.assetboard.domain

import com.assetboard.domain.notes.NoteTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTagsTest {
    @Test fun extractDeduplicatesInFirstAppearanceOrderAndIgnoresNonTags() {
        val body = """
            # 周末复盘 #投资
            今天梳理了 #定投_2026 和 #投资，参考了 [文档](https://a.test/p#anchor)。
            不是标签：##二级、foo#bar、`#inline_code`
            - [ ] 记账 #财务
            ```python
            #code_comment
            ```
        """.trimIndent()
        assertEquals(listOf("投资", "定投_2026", "财务"), NoteTags.extract(body))
        assertTrue(NoteTags.extract("没有标签的普通正文").isEmpty())
    }

    @Test fun collectCountsSortsByNoteFrequencyDescThenAlphabetically() {
        val bodies = listOf(
            "笔记一 #投资 #投资 #复盘",
            "笔记二 #投资 #读书",
            "笔记三 #读书 #财务",
            "笔记四 #理财",
        )
        assertEquals(
            listOf(
                "投资" to 2,
                "读书" to 2,
                "复盘" to 1,
                "理财" to 1,
                "财务" to 1,
            ),
            NoteTags.collectCounts(bodies),
        )
        assertTrue(NoteTags.collectCounts(emptyList()).isEmpty())
    }

    @Test fun activeQueryRecognizesHashAndPrefixBeforeCursor() {
        // Bare `#` right at the start or after whitespace.
        assertEquals(NoteTags.TagQuery(0, 1, ""), NoteTags.activeQuery("#", 1))
        assertEquals(NoteTags.TagQuery(5, 6, ""), NoteTags.activeQuery("定投复盘 #", 6))

        // `#prefix` at the end of text.
        assertEquals(NoteTags.TagQuery(5, 8, "投资"), NoteTags.activeQuery("定投复盘 #投资", 8))

        // Cursor in the middle of an existing tag captures full token as replaceEnd.
        assertEquals(NoteTags.TagQuery(3, 8, "定投"), NoteTags.activeQuery("记录 #定投计划 结尾", 6))

        // Heading syntax `##` or `# ` does not trigger tag suggestions.
        assertNull(NoteTags.activeQuery("##", 2))
        assertNull(NoteTags.activeQuery("# 标题", 4))
        assertNull(NoteTags.activeQuery("# ", 2))

        // Mid-word `#` and fenced code blocks do not trigger tag suggestions.
        assertNull(NoteTags.activeQuery("abc#def", 7))
        val fenced = "```\n#py"
        assertNull(NoteTags.activeQuery(fenced, fenced.length))

        // After a completed tag followed by space, query is inactive.
        assertNull(NoteTags.activeQuery("记录 #投资 ", 7))
    }

    @Test fun filterSuggestionsPrioritizesPrefixThenSubstring() {
        val all = listOf("长期投资", "投资", "投资笔记", "复盘", "定投")
        assertEquals(all, NoteTags.filterSuggestions(all, ""))
        assertEquals(listOf("投资", "投资笔记", "长期投资"), NoteTags.filterSuggestions(all, "投资"))
        assertEquals(listOf("投资", "投资笔记", "长期投资"), NoteTags.filterSuggestions(all, "#投资"))
        assertTrue(NoteTags.filterSuggestions(all, "不存在").isEmpty())
    }

    @Test fun applySuggestionReplacesActiveQueryAndAvoidsDoubleSpace() {
        val text = "复盘 #投"
        val q = NoteTags.activeQuery(text, text.length)!!
        val applied = NoteTags.applySuggestion(text, q, "投资")
        assertEquals("复盘 #投资 ", applied.text)
        assertEquals(applied.text.length, applied.start)

        // When followed by an existing space, reuse it without doubling.
        val mid = "复盘 #投 后续"
        val qMid = NoteTags.activeQuery(mid, 5)!!
        val appliedMid = NoteTags.applySuggestion(mid, qMid, "投资")
        assertEquals("复盘 #投资 后续", appliedMid.text)
        assertEquals("复盘 #投资 ".length, appliedMid.start)
    }
}
