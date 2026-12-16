package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.SourceRef
import com.assetboard.data.ThemeMode
import com.assetboard.domain.todo.Recurrence
import com.assetboard.ui.notes.dayLabel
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
import java.time.LocalDate

/** The notes tab inside the real shell: topic filter rail, source navigation, and unsaved protection. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class NoteShellTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private fun show(c: AppContainer) {
        c.settings.setBool(c.settings.networkEnabled, false)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("资产")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun aDiaryOpenedForEditingFromSearchReturnsToTheResults() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val date = LocalDate.of(2025, 4, 17)
        runBlocking(c.gate.bound()) { c.diary.saveBody(date, null, null, "复查游记里的路线") }
        show(c)
        compose.onNodeWithText("日记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("搜索")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("搜索").performClick()
        waitFor("搜索日记")
        compose.onNode(hasSetTextAction()).performTextReplacement("游记")
        waitFor(date.toString())
        compose.onNodeWithText(date.toString()).performClick()
        compose.onNodeWithText("打开日记").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("复查游记里的路线")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("返回搜索结果").performClick()
        waitFor("1 篇日记")
        compose.onNodeWithText(date.toString()).assertExists()
    }

    @Test fun newNoteButtonOpensAnEmptyEditor() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        show(c)
        compose.onNodeWithText("笔记").performClick()
        waitFor("还没有笔记")
        compose.onNodeWithText("新建笔记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("输入后自动保存").assertExists()
    }

    @Test fun sourceChipOpensThatDiaryDay() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val day = LocalDate.now().minusDays(3)
        runBlocking(c.gate.bound()) { c.notes.create("复盘里的结论\n要早睡", SourceRef.day(day)) }
        show(c)
        compose.onNodeWithText("笔记").performClick()
        waitFor("复盘里的结论")
        compose.onNodeWithText("复盘里的结论").performClick()
        waitFor("${dayLabel(day)}的日记")
        compose.onNodeWithText("${dayLabel(day)}的日记").performClick()
        waitFor("${day.monthValue}月 · ${Recurrence.weekName(day.dayOfWeek)}")
        // The diary tab is the one selected; its page title says 日记 too.
        compose.onNode(hasText("日记") and isSelected()).assertExists()
    }

    @Test fun theTopicRailStartsAlignedWithTheNoteCardsUnderIt() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val topic = c.notes.createTopic("读书")
            c.notes.create("一本书的摘要", null, topicId = topic)
        }
        show(c)
        compose.onNodeWithText("笔记").performClick()
        waitFor("一本书的摘要")
        val allChip = compose.onNode(hasText("全部") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val note = compose.onNode(hasText("一本书的摘要") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals("the topic rail should start where the notes do", note.left, allChip.left, 1f)
        compose.onNodeWithContentDescription("管理主题").assertExists()
    }

    @Test fun theTopicRailFiltersToThePickedTopicAndShowsCounts() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val topic = c.notes.createTopic("读书")
            c.notes.create("一本书的摘要", null, topicId = topic)
            c.notes.create("没有主题的想法", null)
        }
        show(c)
        compose.onNodeWithText("笔记").performClick()
        waitFor("一本书的摘要")

        val readingChip = compose.onNode(hasText("读书") and isSelectable()).fetchSemanticsNode()
        val readingText = readingChip.config[androidx.compose.ui.semantics.SemanticsProperties.Text].map { it.text }
        assertTrue("the topic capsule should show count 1: $readingText", readingText.contains("1"))

        compose.onNode(hasText("读书") and isSelectable()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("没有主题的想法")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("一本书的摘要").assertExists()
        compose.onNode(hasText("读书") and isSelectable()).assertIsSelected()

        compose.onNode(hasText("全部") and isSelectable()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("没有主题的想法")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Todo lists always open in list-only mode, leaving the notes tab's topic rail and management sheet untouched. */
    @Test fun todoDeckModeAndNotesTopicManagementWorkIndependently() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.todos.createList("搬家")
            c.todos.createList("论文")
            val topic = c.notes.createTopic("读书")
            c.notes.create("一本书的摘要", null, topicId = topic)
        }
        show(c)
        // Todo lists always open directly in list mode with no carousel toggle.
        compose.onNodeWithText("待办").performClick()
        waitFor("清单")
        compose.onNodeWithText("清单").performClick()
        waitFor("点一行打开 · 右滑编辑 · 左滑删除 · 长按拖动排序")
        compose.onNodeWithText("左右滑动浏览，点中间那张打开").assertDoesNotExist()
        compose.onNodeWithContentDescription("列表展示").assertDoesNotExist()
        compose.onNodeWithContentDescription("环绕展示").assertDoesNotExist()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("点一行打开 · 右滑编辑 · 左滑删除 · 长按拖动排序")).fetchSemanticsNodes().isEmpty() }

        compose.onNodeWithText("笔记").performClick()
        waitFor("一本书的摘要")
        compose.onNodeWithTag("topic-filter-rail").performScrollToKey("manage")
        compose.onNodeWithContentDescription("管理主题").performClick()
        waitFor("管理主题")
        compose.onNodeWithContentDescription("重命名 读书").assertExists()
        compose.onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(centerX, 10f)) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("管理主题")).fetchSemanticsNodes().isEmpty() }

        compose.onNodeWithText("待办").performClick()
        waitFor("清单")
        compose.onNodeWithText("清单").performClick()
        waitFor("点一行打开 · 右滑编辑 · 左滑删除 · 长按拖动排序")
        compose.onNodeWithContentDescription("环绕展示").assertDoesNotExist()
    }

    @Test fun unsavedNoteAsksBeforeGoingBack() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) { c.notes.create("写不进去", null) }
        show(c)
        compose.onNodeWithText("笔记").performClick()
        waitFor("写不进去")
        compose.onNodeWithText("写不进去").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("更多操作")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("编辑").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        c.notes.failBodyWrites = true
        c.notes.failDraftWrites = true
        try {
            compose.onNode(hasSetTextAction()).performTextReplacement("写不进去，又写了一句")
            compose.waitUntil(8_000) { compose.onAllNodes(hasText("无法保存，请先复制内容")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("返回").performClick()
            waitFor("这篇笔记的内容没能保存")
            compose.onNodeWithText("取消").performClick()
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitFor("这篇笔记的内容没能保存")
            compose.onNodeWithText("取消").performClick()
            // Even when switching back to read view, delete is withheld while the buffer is unsaved.
            compose.onNodeWithText("完成").performClick()
            compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("更多操作")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("更多操作").performClick()
            waitFor("页内查找")
            compose.onNodeWithText("删除这篇").assertDoesNotExist()
        } finally {
            c.notes.failBodyWrites = false
            c.notes.failDraftWrites = false
        }
    }
}
