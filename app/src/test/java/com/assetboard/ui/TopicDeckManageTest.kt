package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.ui.notes.NotesScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Note topics through the horizontal capsule filter rail and the topic management bottom sheet:
 * one-tap filtering by topic/未归类/全部, plus create, rename, move up/down, and undoable delete.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class TopicDeckManageTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private fun show(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val reading = c.notes.createTopic("读书")
            c.notes.createTopic("健身")
            c.notes.createTopic("投资")
            c.notes.create("一本书的摘要", null, topicId = reading)
            c.notes.create("没有主题的想法", null)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { NotesScreen({}, {}, {}, {}) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("一本书的摘要")).fetchSemanticsNodes().isNotEmpty() }
        return c
    }

    private fun openManageSheet() {
        compose.onNodeWithTag("topic-filter-rail").performScrollToKey("manage")
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("管理主题")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("管理主题").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("管理主题")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun topics(c: AppContainer) = runBlocking { c.db.noteDao().topics() }.map { it.name }
    private fun noteTopic(c: AppContainer, title: String) =
        runBlocking { c.db.noteDao().observeLive().first() }.first { it.title == title }.topicId

    @Test fun topicCapsulesFilterNotesInOneTap() {
        val c = show()
        compose.onNode(hasText("读书") and isSelectable()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("没有主题的想法")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("一本书的摘要").assertExists()
        compose.onNode(hasText("读书") and isSelectable()).assertIsSelected()

        compose.onNodeWithTag("topic-filter-rail").performScrollToKey("-")
        compose.onNode(hasText("未归类") and isSelectable()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("没有主题的想法")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("一本书的摘要").assertDoesNotExist()
        compose.onNode(hasText("未归类") and isSelectable()).assertIsSelected()

        compose.onNodeWithTag("topic-filter-rail").performScrollToKey("*")
        compose.onNode(hasText("全部") and isSelectable()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("一本书的摘要")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("没有主题的想法").assertExists()
        assertEquals(listOf("读书", "健身", "投资"), topics(c))
    }

    @Test fun topicManageSheetCreatesAndRenamesTopics() {
        val c = show()
        openManageSheet()

        compose.onNodeWithText("新建主题").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextReplacement("写作")
        compose.onNodeWithText("保存").performClick()
        compose.waitUntil(5_000) { topics(c) == listOf("读书", "健身", "投资", "写作") }

        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("重命名 读书")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("重命名 读书").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("重命名主题")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextReplacement("阅读")
        compose.onNodeWithText("保存").performClick()
        compose.waitUntil(5_000) { topics(c) == listOf("阅读", "健身", "投资", "写作") }
    }

    @Test fun topicManageSheetReordersTopicsWithMoveButtons() {
        val c = show()
        openManageSheet()

        compose.onNodeWithContentDescription("上移 读书").assertIsNotEnabled()
        compose.onNodeWithContentDescription("下移 投资").assertIsNotEnabled()

        compose.onNodeWithContentDescription("下移 读书").performClick()
        compose.waitUntil(5_000) { topics(c) == listOf("健身", "读书", "投资") }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("上移 投资").performClick()
        compose.waitUntil(5_000) { topics(c) == listOf("健身", "投资", "读书") }
    }

    @Test fun topicManageSheetDeletesTopicAndUndoRestoresTopicAndNotes() {
        val c = show()
        val reading = runBlocking { c.db.noteDao().topics() }.first { it.name == "读书" }
        openManageSheet()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("删除 读书").performClick()
        repeat(60) {
            if (topics(c) != listOf("健身", "投资") || compose.onAllNodes(hasText("撤销")).fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(20)
                compose.mainClock.advanceTimeByFrame()
            }
        }
        assertEquals(listOf("健身", "投资"), topics(c))
        assertEquals(null, noteTopic(c, "一本书的摘要"))

        compose.onAllNodes(hasText("撤销"))[0].performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { topics(c) == listOf("读书", "健身", "投资") }
        val back = runBlocking { c.db.noteDao().topics() }.first { it.name == "读书" }
        assertEquals(reading.id, back.id)
        compose.waitUntil(5_000) { noteTopic(c, "一本书的摘要") == back.id }
    }
}
