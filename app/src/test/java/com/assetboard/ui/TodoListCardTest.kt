package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.TodoHomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * The lists dialog opens directly as a clean one-tap list without any carousel mode or mode
 * toggle: every list sits on its own row with its deadline under its name, tapping opens it
 * immediately, right-swipe edits, left-swipe deletes to an undo, and long-press drags it into
 * order. The lists' order lives in the repository, archived ones last.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class TodoListCardTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private val listHint = "点一行打开 · 右滑编辑 · 左滑删除 · 长按拖动排序"

    private fun show(setup: suspend (AppContainer) -> Unit = {}): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.todos.createList("搬家")
            val paper = c.todos.createList("论文")
            c.todos.updateList(paper, "论文", "", LocalDate.now().plusDays(2))
            c.todos.createList("旅行")
            setup(c)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "inbox") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("清单")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        return c
    }

    private fun lists(c: AppContainer) = runBlocking { c.db.todoDao().liveLists() }
    private fun shown(c: AppContainer) = lists(c).filter { it.archivedAt == null }.sortedBy { it.sortOrder }.map { it.name }

    private fun inDeck(text: String, useUnmergedTree: Boolean = false) =
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog()), useUnmergedTree = useUnmergedTree)

    private fun openDeck() {
        compose.onNodeWithText("清单").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(listHint)).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(800)
    }

    /** Opening 清单 goes straight to the list mode with no carousel hint or mode toggle. */
    @Test fun theDeckOpensDirectlyAsAListWithoutCarouselToggle() {
        show()
        openDeck()
        inDeck(listHint).assertIsDisplayed()
        inDeck("共 3 个").assertIsDisplayed()
        inDeck("搬家").assertIsDisplayed()
        inDeck("论文").assertIsDisplayed()
        inDeck("旅行").assertIsDisplayed()
        compose.onNodeWithText("左右滑动浏览，点中间那张打开").assertDoesNotExist()
        compose.onNodeWithContentDescription("环绕展示").assertDoesNotExist()
        compose.onNodeWithContentDescription("列表展示").assertDoesNotExist()
        // Closing and reopening stays directly in list mode.
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(listHint)).fetchSemanticsNodes().isEmpty() }
        openDeck()
        compose.onNodeWithText("左右滑动浏览，点中间那张打开").assertDoesNotExist()
        compose.onNodeWithContentDescription("环绕展示").assertDoesNotExist()
        compose.onNodeWithContentDescription("列表展示").assertDoesNotExist()
    }

    @Test fun theDeckShowsTheNameWithTheDeadlineUnderIt() {
        show()
        openDeck()
        val name = inDeck("论文", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val tag = compose.onNode(
            hasText("截止 ${LocalDate.now().plusDays(2)}（当天结束）", substring = true) and hasAnyAncestor(isDialog()),
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot
        assert(tag.top >= name.bottom - 1f) { "the tag should be under the name: $name, $tag" }
    }

    @Test fun pickingACardOpensThatList() {
        show()
        openDeck()
        inDeck("论文").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(listHint)).fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("清单菜单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("清单菜单").assertExists()
    }

    /** Home keeps individual lists inside the 清单 dialog instead of exposing list chips on the strip. */
    @Test fun homeScreenKeepsListsInsideTheListDialog() {
        show()
        compose.onNodeWithText("搬家").assertDoesNotExist()
        compose.onNodeWithText("论文").assertDoesNotExist()
        compose.onNodeWithText("旅行").assertDoesNotExist()
        openDeck()
        inDeck("搬家").assertIsDisplayed()
        inDeck("论文").assertIsDisplayed()
        inDeck("旅行").assertIsDisplayed()
        inDeck("论文").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(listHint)).fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("清单菜单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("清单菜单").assertExists()
    }

    @Test fun aNewListMadeFromTheDeckOpens() {
        val c = show()
        openDeck()
        compose.onNodeWithText("新建清单").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextInput("假期")
        compose.onNodeWithText("创建").performClick()
        compose.waitUntil(5_000) { runBlocking { lists(c) }.any { it.name == "假期" } }
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("清单菜单")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun anEmptyDeckMakesTheFirstList() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "inbox") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("清单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("清单").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("还没有清单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("环绕展示").assertDoesNotExist()
        compose.onNodeWithContentDescription("列表展示").assertDoesNotExist()
        compose.onNodeWithText("新建清单").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextInput("第一个清单")
        compose.onNodeWithText("创建").performClick()
        compose.waitUntil(5_000) { runBlocking { lists(c) }.any { it.name == "第一个清单" } }
    }

    /** Each row shows how many open todos live in the list, without opening it. */
    @Test fun theListRowShowsOpenCountWithoutOpening() {
        show { c ->
            val moving = c.todos.loadOnce().lists.first { it.name == "搬家" }
            c.todos.create(TodoDraft("打包书架", listId = moving.id))
            c.todos.create(TodoDraft("预约搬家车", listId = moving.id))
            c.todos.create(TodoDraft("改地址", listId = moving.id))
        }
        openDeck()
        inDeck("3 项未完成", useUnmergedTree = true).assertIsDisplayed()
        inDeck("3", useUnmergedTree = true).assertIsDisplayed()
    }

    /** Many lists open directly as a list of rows without a carousel toggle, and one tap picks the list. */
    @Test fun manyListsOpenAsAListAndPickInOneTap() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) { (1..8).forEach { c.todos.createList("项目$it") } }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "inbox") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("清单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("清单").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(listHint)).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("共 8 个").assertExists()
        compose.onNodeWithText("左右滑动浏览，点中间那张打开").assertDoesNotExist()
        compose.onNodeWithContentDescription("环绕展示").assertDoesNotExist()
        compose.onNodeWithContentDescription("列表展示").assertDoesNotExist()
        compose.onNodeWithText("项目8").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("清单菜单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("清单菜单").assertExists()
    }

    /** The order saved leaves the archived lists, not on screen, after the rest. */
    @Test fun theOrderSavedPutsTheArchivedLast() {
        val c = show()
        runBlocking(c.gate.bound()) {
            val all = lists(c).associateBy { it.name }
            c.todos.setArchived(all.getValue("搬家").id, true)
            c.todos.reorderLists(listOf(all.getValue("旅行").id, all.getValue("论文").id))
        }
        assertEquals(listOf("旅行", "论文", "搬家"), lists(c).sortedBy { it.sortOrder }.map { it.name })
    }

    /** Short of the full-swipe threshold, so the action button shows instead of running. */
    private fun revealRight(text: String) {
        inDeck(text).performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(10f, 0f)) }
            repeat(4) { moveBy(Offset(20f, 0f)) }
            up()
        }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    /** A deliberate drag past the threshold, which turns the row to dust. */
    private fun swipeAway(text: String) {
        inDeck(text).performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(-10f, 0f)) }
            moveBy(Offset(-400f, 0f)); moveBy(Offset(-400f, 0f)); up()
        }
    }

    /** Held, then moved by [dx], [dy] in a few steps before letting go. */
    private fun drag(text: String, dx: Float, dy: Float) {
        compose.mainClock.autoAdvance = false
        val node = inDeck(text)
        node.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(800)
        repeat(6) {
            node.performTouchInput { moveBy(Offset(dx / 6, dy / 6)) }
            compose.mainClock.advanceTimeBy(50)
        }
        compose.mainClock.advanceTimeBy(100)
        node.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.autoAdvance = true
    }

    /** The row's right swipe opens the list's edit dialog, the one the header menu opens. */
    @Test fun editingFromADeckRowOpensTheListDialog() {
        val c = show()
        openDeck()
        revealRight("搬家")
        compose.onNodeWithText("编辑").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("编辑清单")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction() and hasText("搬家")).performTextReplacement("搬新家")
        compose.onNodeWithText("保存").performClick()
        compose.waitUntil(5_000) { lists(c).any { it.name == "搬新家" } }
    }

    /** A swiped-away list goes to the trash as one undo, from the deck's own undo bar. */
    @Test fun swipeDeletingAListFromTheDeckCanUndo() {
        val c = show()
        openDeck()
        swipeAway("搬家")
        compose.waitUntil(5_000) { lists(c).none { it.name == "搬家" } }
        // Pushed frame by frame: waiting idle would run the undo bar's five seconds out. The
        // screen's bar collects the same event behind the deck; either undo runs it.
        compose.mainClock.autoAdvance = false
        repeat(90) {
            if (compose.onAllNodes(hasText("撤销")).fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(20)
                compose.mainClock.advanceTimeByFrame()
            }
        }
        compose.onAllNodes(hasText("撤销"))[0].performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { lists(c).any { it.name == "搬家" } }
    }

    /** A long press drags a row into order, and the order is what the repository saves. */
    @Test fun draggingDeckRowsSavesTheListOrder() {
        val c = show()
        openDeck()
        drag("搬家", dx = 0f, dy = 260f)
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("论文", "搬家", "旅行"), shown(c))
    }
}
