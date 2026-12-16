package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.Note
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.ui.notes.NoteLayout
import com.assetboard.ui.notes.NotesScreen
import com.assetboard.ui.notes.NotesViewModel
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * End-to-end behavior tests for the redesigned Notes tab: list/grid layout toggle & persistence,
 * default UPDATED sorting, QuickNoteSheet capture, `#tag` list filter sheet, edit-mode `#tag`
 * autocomplete bar, in-note find bar, and exporting unchecked note tasks to the todo inbox.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class NotesFeaturesTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private fun openShell(c: AppContainer) {
        c.settings.setBool(c.settings.networkEnabled, false)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("资产")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("笔记").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription("搜索笔记")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitFor(text: String, substring: Boolean = false) =
        compose.waitUntil(8_000) { compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun listAndGridLayoutTogglePersistsAcrossReload() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val now = AppClock.millis()
        runBlocking(c.gate.bound()) {
            c.db.noteDao().insert(Note("n1", null, "卡片甲\n第一篇摘要内容", bodyRev = 1, position = 0, createdAt = now - 10_000, updatedAt = now - 1_000))
            c.db.noteDao().insert(Note("n2", null, "卡片乙\n第二篇摘要内容", bodyRev = 1, position = 1, createdAt = now - 20_000, updatedAt = now - 2_000))
        }
        var generation by mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    androidx.compose.runtime.key(generation) {
                        NotesScreen({}, {}, {}, {})
                    }
                }
            }
        }
        waitFor("卡片甲")
        waitFor("卡片乙")

        // Default is single-column list view: cards stacked vertically at the same left edge.
        compose.onNodeWithContentDescription("切换为双列视图").assertExists()
        val listFirst = compose.onNode(hasText("卡片甲") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val listSecond = compose.onNode(hasText("卡片乙") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals("list cards share left edge", listFirst.left, listSecond.left, 2f)
        assertTrue("second card sits below first in list view", listSecond.top >= listFirst.bottom - 1f)

        // Toggle to two-column grid view: cards sit side by side and setting is persisted.
        compose.onNodeWithContentDescription("切换为双列视图").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("切换为列表视图")).fetchSemanticsNodes().isNotEmpty() }
        val gridFirst = compose.onNode(hasText("卡片甲") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val gridSecond = compose.onNode(hasText("卡片乙") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals("grid pair aligns at top", gridFirst.top, gridSecond.top, 2f)
        assertTrue("second card sits to the right in grid view", gridSecond.left > gridFirst.right)
        assertEquals(NoteLayout.GRID.name, c.settings.string("note_layout"))

        // Rebuilding ViewModel from persisted SettingsStore keeps grid view.
        val freshVm = NotesViewModel(c)
        assertEquals(NoteLayout.GRID, freshVm.layout.value)
        compose.runOnIdle { generation++ }
        waitFor("卡片甲")
        compose.onNodeWithContentDescription("切换为列表视图").assertExists()
        val reloadedFirst = compose.onNode(hasText("卡片甲") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val reloadedSecond = compose.onNode(hasText("卡片乙") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("grid persists after reload", reloadedSecond.left > reloadedFirst.right)

        // Switching back persists LIST.
        compose.onNodeWithContentDescription("切换为列表视图").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("切换为双列视图")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(NoteLayout.LIST.name, c.settings.string("note_layout"))
    }

    @Test fun defaultUpdatedSortMovesEditedOldNoteAndNewNoteToTop() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val now = AppClock.millis()
        val day = 86_400_000L
        runBlocking(c.gate.bound()) {
            c.db.noteDao().insert(Note("old", null, "旧笔记\n前天写下", bodyRev = 1, position = 0, createdAt = now - 2 * day, updatedAt = now - 2 * day))
            c.db.noteDao().insert(Note("newer", null, "较新笔记\n昨天写下", bodyRev = 1, position = 1, createdAt = now - day, updatedAt = now - day))
        }
        openShell(c)
        waitFor("旧笔记")
        waitFor("较新笔记")

        fun topOf(title: String) = compose.onNode(hasText(title) and hasClickAction()).fetchSemanticsNode().boundsInRoot.top
        assertTrue("newer note starts above older note by default UPDATED sort", topOf("较新笔记") < topOf("旧笔记"))

        // Edit the older note and return: it should jump to the top.
        compose.onNode(hasText("旧笔记") and hasClickAction()).performClick()
        waitFor("编辑")
        compose.onNodeWithText("编辑").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextReplacement("旧笔记\n刚刚更新了内容")
        compose.onNodeWithText("完成").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("编辑")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("返回").performClick()
        waitFor("较新笔记")
        compose.waitUntil(5_000) { topOf("旧笔记") < topOf("较新笔记") }

        // Create a brand new note: it should move above both.
        compose.onNodeWithText("新建笔记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextReplacement("刚写的笔记\n全新内容")
        compose.onNodeWithContentDescription("返回").performClick()
        waitFor("刚写的笔记")
        compose.waitUntil(5_000) { topOf("刚写的笔记") < topOf("旧笔记") }
    }

    @Test fun quickNoteSheetCapturesTopicAndTagDirectlyIntoNotesList() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val investId = runBlocking(c.gate.bound()) {
            val id = c.notes.createTopic("投资")
            c.notes.create("已有记录\n保持记录 #复盘", null, topicId = id)
            id
        }
        openShell(c)
        waitFor("已有记录")

        compose.onNodeWithContentDescription("随手记").performClick()
        waitFor("第一行作为标题，支持 #标签")
        compose.onNode(hasSetTextAction()).performTextInput("买菜清单\n牛奶和鸡蛋 ")
        compose.onNodeWithText("#复盘").performClick()
        compose.onAllNodes(hasText("投资")).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        // Pick the topic chip inside the quick-capture sheet (last match sits in the top sheet window).
        val topicNodes = compose.onAllNodes(hasText("投资") and hasClickAction())
        topicNodes[topicNodes.fetchSemanticsNodes().lastIndex].performClick()
        compose.onNodeWithText("保存").performClick()

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("第一行作为标题，支持 #标签")).fetchSemanticsNodes().isEmpty() }
        waitFor("买菜清单")

        val saved = runBlocking { c.db.noteDao().all() }.first { it.title == "买菜清单" && it.deletedAt == null }
        assertEquals(investId, saved.topicId)
        assertTrue("quick note should include picked #复盘 tag: ${saved.body}", saved.body.contains("#复盘"))
    }

    @Test fun tagFilterSheetFiltersNotesAndClearsInOneTap() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create("定投复盘\n继续执行纪律 #投资 #复盘", null)
            c.notes.create("晨跑记录\n五公里配速稳定 #健身", null)
            c.notes.create("普通备忘\n没有打任何标签", null)
        }
        openShell(c)
        waitFor("定投复盘")

        compose.onNodeWithTag("topic-filter-rail").performScrollToKey("tags")
        compose.onNode(hasText("标签") and isSelectable()).performClick()
        waitFor("按标签筛选")
        compose.onNodeWithText("#投资").assertIsDisplayed()
        compose.onNodeWithText("#健身").assertIsDisplayed()

        compose.onNodeWithText("#投资").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("晨跑记录")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("定投复盘").assertExists()
        compose.onNodeWithText("普通备忘").assertDoesNotExist()
        compose.onNodeWithText("已筛选 #投资").assertExists()
        compose.onNodeWithText("1 篇").assertExists()

        compose.onNodeWithContentDescription("清除标签筛选").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("晨跑记录")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("普通备忘").assertExists()
        compose.onNodeWithText("已筛选 #投资").assertDoesNotExist()
    }

    @Test fun typingHashInEditorShowsTagSuggestionsAndCompletesOnTap() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create("旧记录\n关于 #长期主义 与 #读书笔记 的思考", null)
        }
        openShell(c)
        waitFor("旧记录")

        compose.onNodeWithText("新建笔记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

        val field = compose.onNode(hasSetTextAction())
        val draft = "投资备忘\n坚持 #长"
        field.performTextReplacement(draft)
        field.performTextInputSelection(TextRange(draft.length))

        compose.waitUntil(5_000) { compose.onAllNodes(hasText("#长期主义")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("#读书笔记").assertDoesNotExist()
        compose.onNodeWithText("#长期主义").performClick()

        field.assertTextContains("投资备忘\n坚持 #长期主义 ", substring = false)
    }

    @Test fun readingModeMoreMenuSupportsInNoteFindAndExportTasksToTodos() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create(
                """
                # 复盘会议
                这次复盘重点看预算，下周继续复盘进度。
                - [x] 发送会议纪要
                - [ ] 核对预算表
                - [ ] 预约下周会议室
                """.trimIndent(),
                null,
            )
        }
        openShell(c)
        waitFor("复盘会议")
        compose.onNodeWithText("复盘会议").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription("更多操作")).fetchSemanticsNodes().isNotEmpty() }

        // 1. In-note find: match count, cycling next/prev, no-result state, and close.
        compose.onNodeWithContentDescription("更多操作").performClick()
        waitFor("页内查找")
        compose.onNodeWithText("页内查找").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("在笔记中查找")).fetchSemanticsNodes().isNotEmpty() }

        compose.onNode(hasSetTextAction()).performTextReplacement("复盘")
        waitFor("1 / 3")
        compose.onNodeWithContentDescription("下一处").performClick()
        waitFor("2 / 3")
        compose.onNodeWithContentDescription("下一处").performClick()
        waitFor("3 / 3")
        compose.onNodeWithContentDescription("上一处").performClick()
        waitFor("2 / 3")

        compose.onNode(hasSetTextAction()).performTextReplacement("不存在的关键词")
        waitFor("无结果")
        compose.onNodeWithContentDescription("关闭查找").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("关闭查找")).fetchSemanticsNodes().isEmpty() }

        // 2. Export only unchecked tasks into container.todos with origin reference.
        compose.onNodeWithContentDescription("更多操作").performClick()
        waitFor("将 2 条未完成待办转入待办清单")
        compose.waitForIdle()
        compose.onNodeWithText("将 2 条未完成待办转入待办清单").performClick()

        waitFor("已添加 2 条到待办")
        val exported = runBlocking { c.todos.loadOnce().todos.filter { it.deletedAt == null } }
        assertEquals(listOf("核对预算表", "预约下周会议室"), exported.map { it.title })
        assertTrue("exported todos carry origin note reference", exported.all { it.notes == "来自笔记《复盘会议》" })
        assertTrue("checked task is not exported", exported.none { it.title == "发送会议纪要" })
    }

    @Test fun artHeaderKeepsHeadingSemanticsAndSharesOneRowWithActions() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create("读书卡片\n把重点写清楚", null)
        }
        openShell(c)
        waitFor("读书卡片")
        val titleBounds = compose.onNode(hasText("笔记") and isHeading()).fetchSemanticsNode().boundsInRoot
        val searchBounds = compose.onNodeWithContentDescription("搜索笔记").fetchSemanticsNode().boundsInRoot
        assertTrue("Notes art header should stay left of the first action chip", titleBounds.right <= searchBounds.left)
        assertTrue("Notes art header and actions should share the top row", searchBounds.top < titleBounds.bottom)
    }

    @Test fun reviewCardSurfacesSixWeekOldNote() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val read = c.notes.createTopic("读书")
            c.notes.create("近期笔记\n今天写下的想法", null)
            // Written six weeks ago and not touched since: today's review.
            val longAgo = AppClock.millis() - 42L * 24 * 60 * 60 * 1000
            c.db.noteDao().insert(
                Note(
                    "old",
                    read,
                    "复利的耐心\n真正难的不是算清楚，而是在什么都没发生的那些年里不下车。#长期主义",
                    bodyRev = 1,
                    position = 99,
                    createdAt = longAgo,
                    updatedAt = longAgo,
                ),
            )
        }
        openShell(c)
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription("今日回顾")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNode(hasContentDescription("今日回顾") and hasText("复利的耐心")).assertIsDisplayed()
    }

    @Test fun outlineShowsHeadingsInReadingMode() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create(
                "# 年度复盘\n## 做成了\n- [x] 存下三个月开销\n## 没做成\n- [ ] 跑完半马",
                null,
            )
        }
        openShell(c)
        waitFor("年度复盘")
        compose.onNodeWithText("年度复盘").performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasContentDescription("大纲")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("大纲").performClick()
        waitFor("3 个小标题", substring = true)
        compose.waitForIdle()
        compose.onNodeWithText("3 个小标题", substring = true).assertIsDisplayed()
    }

    @Test fun pullDownOpensNewNoteEditor() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create("火锅局的启发\n换工作之前，先想清楚自己要的是什么。", null)
        }
        openShell(c)
        waitFor("火锅局的启发")
        // Halfway down: the hint shows; past the threshold it changes, and letting go opens a new note.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("全部").performTouchInput { down(center); moveBy(Offset(0f, 40f)); moveBy(Offset(0f, 120f)) }
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("全部").performTouchInput { moveBy(Offset(0f, 200f)); moveBy(Offset(0f, 200f)) }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("松手新建笔记", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("全部").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        waitFor("标题")
        compose.onNodeWithText("标题").assertExists()
    }

    @Test fun draftsBannerOpensUnhandledDraftsSheet() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.notes.create("普通笔记\n保持记录", null)
            c.notes.saveDraft(null, "一段没能存进正文的文字", "保存失败：磁盘已满")
        }
        openShell(c)
        waitFor("有 1 份草稿未处理")
        compose.onNodeWithText("有 1 份草稿未处理").performClick()
        waitFor("未处理的草稿")
        compose.waitForIdle()
        compose.onNodeWithText("未处理的草稿").assertIsDisplayed()
        compose.onNodeWithText("一段没能存进正文的文字").assertExists()
    }

    @Test fun notesAreSelectedDraggedAndDeletedTogether() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            // Fixed recent times so none surfaces as 今日回顾.
            val at = AppClock.today().minusDays(1).atTime(12, 0).atZone(AppClock.clock.zone).toInstant().toEpochMilli()
            listOf("周计划", "读书摘录", "旅行清单", "灵感").forEachIndexed { i, t ->
                c.db.noteDao().insert(Note("n$i", null, "$t\n正文", bodyRev = 1, position = i.toLong(), createdAt = at, updatedAt = at))
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { NotesScreen({}, {}, {}, {}) }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        waitFor("周计划")
        // Default sort is UPDATED; switch to custom order so drag-reordering is enabled.
        compose.onNodeWithContentDescription("排序").performClick()
        waitFor("自定义顺序")
        compose.onNodeWithText("自定义顺序").performClick()
        compose.mainClock.advanceTimeBy(400)
        // A long press held still on a row selects it.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("周计划", useUnmergedTree = true).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("周计划", useUnmergedTree = true).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("旅行清单").performClick()
        compose.mainClock.advanceTimeBy(500)
        waitFor("已选 2 篇")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("周计划").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        repeat(16) {
            compose.onNodeWithText("周计划").performTouchInput { moveBy(Offset(0f, 30f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("2 篇").assertExists()
        compose.onNodeWithText("周计划").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) {
            runBlocking { c.db.noteDao().all().filter { it.deletedAt == null }.sortedBy { it.position }.map { it.title } }
                .let { it.indexOf("旅行清单") == it.indexOf("周计划") + 1 }
        }
        compose.onNodeWithContentDescription("删除选中的笔记").performClick()
        compose.waitUntil(5_000) { runBlocking { c.db.noteDao().all().count { it.deletedAt != null } } == 2 }
    }
}
