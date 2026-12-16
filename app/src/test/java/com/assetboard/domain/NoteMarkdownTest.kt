package com.assetboard.domain

import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteMarkdown.Kind
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.domain.notes.NoteMarkdownEdit.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteMarkdownTest {
    @Test fun proseRenderingKeepsAllMarkdownAndTagFeaturesAvailable() {
        assertTrue(NoteMarkdown.parse("普通的文字。\n\n第二段 123").plainProse)
        for (styled in listOf("# 标题", "- [ ] 任务", "---", "1. 清单", "> 引用", "#投资", "**重点**",
            "_斜体_", "~~完成~~", "`片段`", "[资料](example.test)")) {
            assertTrue(styled, !NoteMarkdown.parse(styled).plainProse)
        }
    }
    @Test fun linesAreParsedByTheirBlock() {
        val doc = NoteMarkdown.parse(
            """
            # 一级
            ## 二级
            普通一段
            - [ ] 买牛奶
            - [x] 跑步
            - 一个圆点
            1. 第一步
            > 一句引用
            ---
            ```kotlin
            val x = 1
            ```
            """.trimIndent(),
        )
        assertEquals(Kind.HEADING, doc.lines[0].kind)
        assertEquals(1, doc.lines[0].level)
        assertEquals(2, doc.lines[1].level)
        assertEquals(Kind.PARAGRAPH, doc.lines[2].kind)
        assertEquals(Kind.CHECKLIST, doc.lines[3].kind)
        assertEquals(false, doc.lines[3].checked)
        assertEquals("买牛奶", doc.lines[3].content)
        assertEquals(true, doc.lines[4].checked)
        assertEquals(Kind.BULLET, doc.lines[5].kind)
        assertEquals(Kind.NUMBERED, doc.lines[6].kind)
        assertEquals(1, doc.lines[6].number)
        assertEquals(Kind.QUOTE, doc.lines[7].kind)
        assertEquals(Kind.DIVIDER, doc.lines[8].kind)
        assertEquals(Kind.FENCE, doc.lines[9].kind)
        assertEquals(Kind.CODE, doc.lines[10].kind)
        assertEquals(2, doc.headings.size)
        assertEquals(2, doc.tasks.size)
        assertEquals(1, doc.doneTasks)
    }

    @Test fun titleAndPreviewDropTheSyntax() {
        assertEquals("周末清单", NoteMarkdown.title("# 周末清单\n- [x] 买菜\n- [ ] 跑步"))
        assertEquals("周末清单", NoteMarkdown.title("\n\n## 周末清单"))
        assertEquals("☑ 买菜 ☐ 跑步", NoteMarkdown.preview("# 周末清单\n- [x] 买菜\n- [ ] 跑步"))
        assertEquals("一句引用", NoteMarkdown.preview("标题\n> 一句引用"))
        assertEquals("正文 第二行", NoteMarkdown.preview("标题\n\n正文\n第二行"))
        assertEquals("把 粗体 去掉", NoteMarkdown.stripInline("把 **粗体** 去掉"))
        assertEquals("看这个", NoteMarkdown.stripInline("看[这个](https://example.com)"))
        assertEquals("买牛奶", NoteMarkdown.title("- [ ] 买牛奶\n- [x] 跑步"))
        assertEquals("☑ 跑步", NoteMarkdown.preview("- [ ] 买牛奶\n- [x] 跑步"))
    }

    @Test fun inlineMarksFindEachPairOnce() {
        val text = "你好 **粗体** 和 *斜体* 与 `code` ~~删掉~~"
        val doc = NoteMarkdown.parse(text)
        val marks = NoteMarkdown.inlineMarks(text, doc.lines[0])
        assertEquals(
            listOf(NoteMarkdown.Inline.BOLD, NoteMarkdown.Inline.ITALIC, NoteMarkdown.Inline.CODE, NoteMarkdown.Inline.STRIKE),
            marks.map { it.kind },
        )
        assertEquals("粗体", text.substring(marks[0].contentStart, marks[0].contentEnd))
        assertEquals("斜体", text.substring(marks[1].contentStart, marks[1].contentEnd))
        assertEquals("code", text.substring(marks[2].contentStart, marks[2].contentEnd))
        assertEquals("删掉", text.substring(marks[3].contentStart, marks[3].contentEnd))
    }

    @Test fun inlineMarksKeepALinkTargetOutOfTheWay() {
        val text = "看 [文档](https://example.com) 吧"
        val marks = NoteMarkdown.inlineMarks(text, NoteMarkdown.parse(text).lines[0])
        assertEquals(1, marks.size)
        assertEquals(NoteMarkdown.Inline.LINK, marks[0].kind)
        assertEquals("文档", text.substring(marks[0].contentStart, marks[0].contentEnd))
        assertEquals("](https://example.com)", text.substring(marks[0].closeStart, marks[0].closeEnd))
    }

    @Test fun headingButtonTogglesAndKeepsTheCursorWithTheWords() {
        val text = "一行正文"
        val h = NoteMarkdownEdit.format(text, 4, 4, Format.H1)!!
        assertEquals("# 一行正文", h.text)
        assertEquals(6, h.start)
        val h2 = NoteMarkdownEdit.format(h.text, h.start, h.end, Format.H2)!!
        assertEquals("## 一行正文", h2.text)
        val off = NoteMarkdownEdit.format(h2.text, h2.start, h2.end, Format.H2)!!
        assertEquals("一行正文", off.text)
    }

    @Test fun checklistButtonTogglesAndConvertsOtherBlocks() {
        val check = NoteMarkdownEdit.format("买牛奶", 1, 1, Format.CHECKLIST)!!
        assertEquals("- [ ] 买牛奶", check.text)
        assertEquals(7, check.start)
        assertEquals("- [x] 买牛奶", NoteMarkdownEdit.setChecked(check.text, NoteMarkdown.parse(check.text).lines[0], true))
        val bullet = NoteMarkdownEdit.format(check.text, 0, 0, Format.BULLET)!!
        assertEquals("- 买牛奶", bullet.text)
        val off = NoteMarkdownEdit.format(bullet.text, 2, 2, Format.BULLET)!!
        assertEquals("买牛奶", off.text)
    }

    @Test fun multiLineChecklistMarksEveryTouchedLine() {
        val text = "甲\n乙\n丙"
        val r = NoteMarkdownEdit.format(text, 1, 3, Format.CHECKLIST)!!
        assertEquals("- [ ] 甲\n- [ ] 乙\n丙", r.text)
    }

    @Test fun boldWrapsAWordOrTheSelection() {
        val text = "你好世界"
        val word = NoteMarkdownEdit.format(text, 1, 1, Format.BOLD)!!
        assertEquals("你**好**世界", word.text)
        assertEquals("好", word.text.substring(word.start, word.end))
        val selected = NoteMarkdownEdit.format("你好世界", 1, 3, Format.ITALIC)!!
        assertEquals("你*好世*界", selected.text)
        val off = NoteMarkdownEdit.format(selected.text, selected.start, selected.end, Format.ITALIC)!!
        assertEquals("你好世界", off.text)
    }

    @Test fun emptySelectionInsertsAnEmptyPair() {
        val r = NoteMarkdownEdit.format(" ", 0, 0, Format.BOLD)!!
        assertEquals("**** ", r.text)
        assertEquals(2, r.start)
    }

    @Test fun inlineFormattingWrapsEverySelectedLine() {
        val text = "甲行\n乙行"
        val bold = NoteMarkdownEdit.format(text, 0, text.length, Format.BOLD)!!
        assertEquals("**甲行**\n**乙行**", bold.text)
        NoteMarkdown.parse(bold.text).lines.forEach { line ->
            assertEquals(listOf(NoteMarkdown.Inline.BOLD), NoteMarkdown.inlineMarks(bold.text, line).map { it.kind })
        }
        assertEquals("甲行", bold.text.substring(bold.start, bold.start + 2))
        val off = NoteMarkdownEdit.format(bold.text, bold.start, bold.end, Format.BOLD)!!
        assertEquals(text, off.text)
        assertEquals(0, off.start)
        assertEquals(text.length, off.end)
    }

    @Test fun italicRendersNextToChineseText() {
        val text = "前文*强调*后文"
        val marks = NoteMarkdown.inlineMarks(text, NoteMarkdown.parse(text).lines[0])
        assertEquals(listOf(NoteMarkdown.Inline.ITALIC), marks.map { it.kind })
        assertEquals("强调", text.substring(marks[0].contentStart, marks[0].contentEnd))
        assertEquals("前文强调后文", NoteMarkdown.stripInline(text))
        // An arithmetic expression is not emphasis, and Latin words stay as they were.
        assertTrue(NoteMarkdown.inlineMarks("2*3*4", NoteMarkdown.parse("2*3*4").lines[0]).isEmpty())
    }

    @Test fun dividerReplacesAnEmptyLineOrGoesBelowTheCurrentOne() {
        val empty = NoteMarkdownEdit.format("", 0, 0, Format.DIVIDER)!!
        assertEquals("---", empty.text)
        val after = NoteMarkdownEdit.format("正文", 2, 2, Format.DIVIDER)!!
        assertEquals("正文\n---\n", after.text)
        val off = NoteMarkdownEdit.format(after.text, after.start, after.end, Format.DIVIDER)!!
        assertEquals("正文", off.text)
    }

    @Test fun enterCarriesTheListMarker() {
        val check = "- [ ] 买牛奶"
        val next = NoteMarkdownEdit.continueList(check, check.length, check.length, check + "\n", check.length + 1, check.length + 1)!!
        assertEquals("- [ ] 买牛奶\n- [ ] ", next.text)
        assertEquals(next.text.length, next.start)

        val bullet = "- 一个点"
        val b = NoteMarkdownEdit.continueList(bullet, bullet.length, bullet.length, bullet + "\n", bullet.length + 1, bullet.length + 1)!!
        assertEquals("- 一个点\n- ", b.text)

        val numbered = "3. 第三步"
        val n = NoteMarkdownEdit.continueList(numbered, numbered.length, numbered.length, numbered + "\n", numbered.length + 1, numbered.length + 1)!!
        assertEquals("3. 第三步\n4. ", n.text)

        val quote = "> 一句"
        val q = NoteMarkdownEdit.continueList(quote, quote.length, quote.length, quote + "\n", quote.length + 1, quote.length + 1)!!
        assertEquals("> 一句\n> ", q.text)
    }

    @Test fun enterOnAnEmptyItemEndsTheList() {
        val text = "- [ ] "
        val r = NoteMarkdownEdit.continueList(text, text.length, text.length, text + "\n", text.length + 1, text.length + 1)!!
        assertEquals("\n", r.text)
        assertEquals(0, r.start)
    }

    @Test fun enterAfterAHeadingStartsAParagraph() {
        val text = "# 标题"
        assertNull(NoteMarkdownEdit.continueList(text, text.length, text.length, text + "\n", text.length + 1, text.length + 1))
    }

    @Test fun cursorInsideAHiddenCheckboxMovesToTheWords() {
        val text = "- [ ] 买牛奶"
        assertEquals(6, NoteMarkdownEdit.snapCursor(text, 2))
        assertEquals(6, NoteMarkdownEdit.snapCursor(text, 3))
        assertEquals(8, NoteMarkdownEdit.snapCursor(text, 8))
    }

    @Test fun backspaceAtAMarkerRemovesTheWholeMarker() {
        val check = "- [ ] 买牛奶"
        val withoutCheck = check.removeRange(5, 6)
        val r = NoteMarkdownEdit.backspaceAtMarker(check, 6, 6, withoutCheck, 5, 5)!!
        assertEquals("买牛奶", r.text)
        assertEquals(0, r.start)

        val heading = "# 标题"
        val withoutSpace = heading.removeRange(1, 2)
        val h = NoteMarkdownEdit.backspaceAtMarker(heading, 2, 2, withoutSpace, 1, 1)!!
        assertEquals("标题", h.text)

        // Anywhere else is an ordinary backspace.
        val middle = "买牛奶"
        assertNull(NoteMarkdownEdit.backspaceAtMarker(middle, 2, 2, middle.removeRange(1, 2), 1, 1))
    }

    @Test fun indentAndOutdentTouchEverySelectedLine() {
        val text = "甲\n乙"
        val indented = NoteMarkdownEdit.format(text, 0, 3, Format.INDENT)!!
        assertEquals("  甲\n  乙", indented.text)
        val outdented = NoteMarkdownEdit.format(indented.text, 0, indented.text.length, Format.OUTDENT)!!
        assertEquals(text, outdented.text)
    }

    @Test fun aBlankLineIsNotATitle() {
        assertNull(NoteMarkdown.parse(" \n ").titleLine)
        assertEquals("", NoteMarkdown.title(" \n "))
        assertTrue(NoteMarkdown.parse("#\n正文").headings.isEmpty())
    }

    @Test fun dividerNeedsTheSameCharacterThreeTimes() {
        assertEquals(Kind.DIVIDER, NoteMarkdown.parse("---").lines[0].kind)
        assertEquals(Kind.DIVIDER, NoteMarkdown.parse("- - -").lines[0].kind)
        assertEquals(Kind.BULLET, NoteMarkdown.parse("- 一项").lines[0].kind)
        assertEquals(Kind.PARAGRAPH, NoteMarkdown.parse("--").lines[0].kind)
    }

    @Test fun activeInlinesTracksEachInlineStyleUnderTheCursor() {
        val text = "你好 **粗体** *斜体* ~~删掉~~ `code` [文档](https://example.com) 结尾"
        val doc = NoteMarkdown.parse(text)
        // Plain text and outside boundaries have no active inline style.
        assertEquals(emptySet<NoteMarkdown.Inline>(), NoteMarkdown.activeInlines(doc, 0))
        assertEquals(emptySet<NoteMarkdown.Inline>(), NoteMarkdown.activeInlines(doc, text.indexOf("**")))
        assertEquals(emptySet<NoteMarkdown.Inline>(), NoteMarkdown.activeInlines(doc, text.indexOf(" 结尾")))

        // Inside each inline span (including both edges of the content).
        val boldStart = text.indexOf("粗体")
        assertEquals(setOf(NoteMarkdown.Inline.BOLD), NoteMarkdown.activeInlines(doc, boldStart))
        assertEquals(setOf(NoteMarkdown.Inline.BOLD), NoteMarkdown.activeInlines(doc, boldStart + 1))
        assertEquals(setOf(NoteMarkdown.Inline.BOLD), NoteMarkdown.activeInlines(doc, boldStart + 2))

        assertEquals(setOf(NoteMarkdown.Inline.ITALIC), NoteMarkdown.activeInlines(doc, text.indexOf("斜体") + 1))
        assertEquals(setOf(NoteMarkdown.Inline.STRIKE), NoteMarkdown.activeInlines(doc, text.indexOf("删掉") + 1))
        assertEquals(setOf(NoteMarkdown.Inline.CODE), NoteMarkdown.activeInlines(doc, text.indexOf("code") + 2))
        assertEquals(setOf(NoteMarkdown.Inline.LINK), NoteMarkdown.activeInlines(doc, text.indexOf("文档") + 1))
        assertEquals(setOf(NoteMarkdown.Inline.LINK), NoteMarkdown.activeInlines(doc, text.indexOf("example")))

        // Fenced code blocks never report inline styles.
        val codeDoc = NoteMarkdown.parse("```\n**not bold**\n```")
        assertEquals(emptySet<NoteMarkdown.Inline>(), NoteMarkdown.activeInlines(codeDoc, codeDoc.text.indexOf("not")))
        // Empty document is safe.
        assertEquals(emptySet<NoteMarkdown.Inline>(), NoteMarkdown.activeInlines(NoteMarkdown.parse(""), 0))
    }

    @Test fun insertTagHandlesLeadingSpaceNamedTagsAndSelections() {
        // Empty text or line start needs no leading space.
        val empty = NoteMarkdownEdit.insertTag("", 0, 0)
        assertEquals("#", empty.text)
        assertEquals(1, empty.start)

        val lineStart = NoteMarkdownEdit.insertTag("标题\n", 3, 3)
        assertEquals("标题\n#", lineStart.text)
        assertEquals(4, lineStart.start)

        // Adjacent to text inserts a leading space; after an existing space does not double it.
        val afterWord = NoteMarkdownEdit.insertTag("定投复盘", 4, 4)
        assertEquals("定投复盘 #", afterWord.text)
        assertEquals(6, afterWord.start)

        val afterSpace = NoteMarkdownEdit.insertTag("定投复盘 ", 5, 5)
        assertEquals("定投复盘 #", afterSpace.text)
        assertEquals(6, afterSpace.start)

        // Named tag adds a trailing space and strips redundant leading `#`.
        val named = NoteMarkdownEdit.insertTag("定投复盘", 4, 4, "投资")
        assertEquals("定投复盘 #投资 ", named.text)
        assertEquals(named.text.length, named.start)

        val dedupHash = NoteMarkdownEdit.insertTag("定投复盘 ", 5, 5, "#长期主义")
        assertEquals("定投复盘 #长期主义 ", dedupHash.text)
        assertEquals(dedupHash.text.length, dedupHash.start)

        // Inserting before an existing space reuses that space without doubling.
        val mid = NoteMarkdownEdit.insertTag("笔记 后面", 2, 2, "投资")
        assertEquals("笔记 #投资 后面", mid.text)
        assertEquals("笔记 #投资 ".length, mid.start)

        // Replacing a selection works cleanly.
        val replaced = NoteMarkdownEdit.insertTag("定投旧词完成", 2, 4, "投资")
        assertEquals("定投 #投资 完成", replaced.text)
        assertEquals("定投 #投资 ".length, replaced.start)
    }

    @Test fun plainTextStripsMarkdownAndKeepsReadableStructure() {
        val md = """
            # 周末计划
            
            先看 **重点** 和 [资料](https://example.com)，再用 `adb`。
            
            - [ ] 买牛奶
            - [x] 跑步 *五公里*
            - 整理桌面
            1. 第一步
            > 一句引用 ~~划掉~~
            ---
            ```kotlin
            val a = **not_bold**
            ```
        """.trimIndent()
        val expected = """
            周末计划

            先看 重点 和 资料，再用 adb。

            ☐ 买牛奶
            ☑ 跑步 五公里
            • 整理桌面
            1. 第一步
            一句引用 划掉

            val a = **not_bold**
        """.trimIndent()
        assertEquals(expected, NoteMarkdown.plainText(md))
        assertEquals("", NoteMarkdown.plainText(""))
        assertEquals("", NoteMarkdown.plainText("\n\n---\n\n"))
    }

    @Test fun findMatchesFindsCaseInsensitiveNonOverlappingRanges() {
        val text = "Hello hello HELLO, 投资与投资"
        val en = NoteMarkdown.findMatches(text, "hello")
        assertEquals(listOf(0..4, 6..10, 12..16), en)
        assertEquals(listOf("Hello", "hello", "HELLO"), en.map { text.substring(it) })

        val zh = NoteMarkdown.findMatches(text, "投资")
        assertEquals(2, zh.size)
        assertEquals(listOf("投资", "投资"), zh.map { text.substring(it) })

        // Non-overlapping matches.
        assertEquals(listOf(0..1, 2..3), NoteMarkdown.findMatches("aaaaa", "aa"))
        // Empty query or text returns empty.
        assertTrue(NoteMarkdown.findMatches(text, "").isEmpty())
        assertTrue(NoteMarkdown.findMatches("", "abc").isEmpty())
        assertTrue(NoteMarkdown.findMatches("abc", "abcd").isEmpty())
    }

    @Test fun markdownTablesParseAlignmentsEscapedPipesPreviewAndPlainText() {
        val md = """
            # 预算表
            
            | 项目 | 预算 | 实际 |
            | :--- | :---: | ---: |
            | 餐饮 | 2000 | **1850** |
            | A\|B | 500 | 420 |
            
            ```
            | 非表格 | 列 |
            | --- | --- |
            ```
        """.trimIndent()
        val doc = NoteMarkdown.parse(md)
        assertEquals(1, doc.tables.size)
        val table = doc.tables.single()
        assertEquals(listOf("项目", "预算", "实际"), table.headers)
        assertEquals(
            listOf(NoteMarkdown.TableAlign.LEFT, NoteMarkdown.TableAlign.CENTER, NoteMarkdown.TableAlign.RIGHT),
            table.alignments,
        )
        assertEquals(listOf(listOf("餐饮", "2000", "**1850**"), listOf("A|B", "500", "420")), table.rows)
        assertEquals(Kind.TABLE_HEADER, doc.lines[table.startLine].kind)
        assertEquals(Kind.TABLE_SEP, doc.lines[table.startLine + 1].kind)
        assertEquals(Kind.TABLE_ROW, doc.lines[table.startLine + 2].kind)
        assertTrue(!doc.plainProse)
        // Preview and plainText omit table separator syntax and markdown emphasis.
        val preview = NoteMarkdown.preview(md)
        assertTrue("preview keeps table values", "餐饮" in preview && "1850" in preview)
        assertTrue("preview omits table separator", ":---" !in preview && "**" !in preview)
        val plain = NoteMarkdown.plainText(md)
        assertTrue("plainText joins cells with tab", "餐饮\t2000\t1850" in plain)
        assertTrue("plainText drops separator row", ":---" !in plain)
    }
}
