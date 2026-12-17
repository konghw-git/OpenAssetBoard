package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
import com.assetboard.domain.todo.RepeatRule
import com.assetboard.domain.todo.RepeatType
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.TodoHomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

/**
 * Todo home gestures and multi-selection actions: pull-to-add composer, drag reordering,
 * long-press selection without triggering inline edit, dragging selected rows as one stack,
 * gathering/merging into checklists, dissolving a checklist, and undoing a gathering in place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class TodoSelectionAndActionsTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private val today: LocalDate get() = AppClock.today()

    private fun container(): AppContainer = TestContainers.open(ApplicationProvider.getApplicationContext())

    private val habitsShown: () -> Boolean = {
        compose.onAllNodes(hasText("吃补剂")).fetchSemanticsNodes().isNotEmpty()
    }

    private fun show(container: AppContainer, until: () -> Boolean = { true }, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { content() }
            }
        }
        compose.waitUntil(10_000) { container.todos.data.value != null }
        compose.waitUntil(30_000, until)
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun waitFor(text: String) = compose.waitUntil(8_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun seedTodayDemo(c: AppContainer) = runBlocking(c.gate.bound()) {
        val t = c.todos
        val listId = t.createList("论文 XYTX")
        t.updateList(listId, "论文 XYTX", "", today.plusDays(3))
        val s1 = t.createSection(listId, "实验")
        val s2 = t.createSection(listId, "写作")
        t.create(TodoDraft("整理数据集", listId = listId, sectionId = s1, planDate = today))
        t.create(TodoDraft("跑对照实验", listId = listId, sectionId = s1, deadline = today.plusDays(2), important = true))
        t.create(TodoDraft("写引言", listId = listId, sectionId = s2, planDate = today.plusDays(3)))
        t.create(TodoDraft("画图 3", listId = listId, sectionId = s2))
        t.create(TodoDraft("给导师发周报", planDate = today.minusDays(1), remindTime = LocalTime.of(9, 0)))
        t.create(TodoDraft("交水电费", deadline = today, important = true))
        val gym = t.create(TodoDraft("健身", planDate = today, remindTime = LocalTime.of(19, 30), strongRemind = true))
        t.setRepeat(gym, RepeatRule(RepeatType.WEEKLY, weekdays = listOf(1, 3, 5, today.dayOfWeek.value)))
        val detail = t.create(
            TodoDraft(
                "准备组会 PPT",
                listId = listId,
                planDate = today,
                remindTime = LocalTime.of(14, 0),
                deadline = today.plusDays(1),
                notes = "重点讲消融实验和下一步计划",
            ),
        )
        t.addChecklistItem(detail, "实验结果表")
        t.toggleChecklist(t.addChecklistItem(detail, "消融实验图"))
        t.addChecklistItem(detail, "下一步计划")
        for (x in listOf("相关工作两页", "复现基线的坑", "时间线", "问导师的三个问题")) {
            t.addChecklistItem(detail, x)
        }
        t.create(TodoDraft("买猫粮"))
        t.create(TodoDraft("看《置身事内》", someday = true))
        t.create(TodoDraft("办护照", planDate = today.plusDays(5)))
        val done = t.create(TodoDraft("回邮件", planDate = today))
        t.complete(done, t.todo(done)!!.stateSeq)
        c.habits.toggle(Habit.SUPPLEMENTS)
        c.habits.toggle(Habit.WORKOUT)
        c.habits.toggle(Habit.WATER)
    }

    private fun seedTodayGatherTodos(c: AppContainer) = runBlocking(c.gate.bound()) {
        val t = c.todos
        val ppt = t.create(TodoDraft("准备组会 PPT", planDate = today, remindTime = LocalTime.of(14, 0)))
        t.addChecklistItem(ppt, "实验结果表")
        t.toggleChecklist(t.addChecklistItem(ppt, "消融实验图"))
        t.addChecklistItem(ppt, "下一步计划")
        t.create(TodoDraft("交水电费", planDate = today, important = true))
        t.create(TodoDraft("给导师发周报", planDate = today))
        c.habits.toggle(Habit.SUPPLEMENTS)
        c.habits.toggle(Habit.WORKOUT)
        c.habits.toggleSkip(Habit.DIET)
    }

    /** Four todos in the inbox, in this order; the third with a checklist of two. */
    private fun inbox(c: AppContainer): List<String> = runBlocking(c.gate.bound()) {
        val ids = listOf("回邮件", "订机票", "采购清单", "整理桌面").map { c.todos.create(TodoDraft(it)) }
        c.todos.addChecklistItem(ids[2], "牛奶")
        c.todos.addChecklistItem(ids[2], "面包")
        ids
    }

    private fun titlesInOrder(c: AppContainer): List<String> = runBlocking {
        c.todos.loadOnce().todos
            .filter { it.deletedAt == null && it.completedAt == null }
            .sortedBy { it.sortOrder }
            .map { it.title }
    }

    /** A long press held still on [text]'s row: on a row that can move, that selects it. */
    private fun hold(text: String) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(text, useUnmergedTree = true).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText(text, useUnmergedTree = true).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(500)
    }

    private fun more(item: String) {
        compose.onNodeWithContentDescription("更多操作").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(item).performClick()
        compose.mainClock.advanceTimeBy(500)
    }

    /** Pulling the list down opens the new-todo field; pulling again while it is open opens nothing more. */
    @Test fun todoPullOpensTheComposer() {
        val c = container()
        seedTodayDemo(c)
        show(c, until = habitsShown) { TodoHomeScreen({}, {}, initialView = "today") }
        compose.onAllNodes(hasText("准备做什么？")).assertCountEquals(0)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("待办").performTouchInput {
            down(center)
            moveBy(Offset(0f, 40f))
            repeat(6) { moveBy(Offset(0f, 100f)) }
        }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("松手新建待办", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("待办").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("准备做什么？")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        // Open already: the list stops at its top (the title does not move) and there is still one field.
        fun titleTop() = compose.onNodeWithText("待办").fetchSemanticsNode().boundsInRoot.top
        val before = titleTop()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("待办").performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(0f, 100f)) }
        }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        assertEquals("the list should not pull while the field is open", before, titleTop(), 0f)
        compose.onNodeWithText("待办").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.onAllNodes(hasText("准备做什么？")).assertCountEquals(1)
    }

    /** Press and drag on the top-right handle: the lower row of a band moves above the upper one, and stays there. */
    @Test fun todoDragReordersToday() {
        val c = container()
        seedTodayDemo(c)
        show(c, until = habitsShown) { TodoHomeScreen({}, {}, initialView = "today") }
        compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(6)
        compose.mainClock.advanceTimeBy(500)
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val (upper, lower) = listOf("准备组会 PPT", "整理数据集").sortedBy(::top)
        val gap = top(lower) - top(upper)
        // While a row is held the list keeps watching its edges every frame: step the clock by hand.
        compose.mainClock.autoAdvance = false
        val handle = compose.onNodeWithContentDescription("拖动排序：$lower", useUnmergedTree = true)
        handle.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(32)
        handle.performTouchInput { moveBy(Offset(0f, -gap / 2)) }
        compose.mainClock.advanceTimeBy(100)
        handle.performTouchInput { moveBy(Offset(0f, -gap / 2 - 20f)) }
        compose.mainClock.advanceTimeBy(300)
        handle.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) {
            val order = runBlocking { c.todos.loadOnce().todos }.associate { it.title to it.sortOrder }
            order.getValue(lower) < order.getValue(upper)
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertTrue("$lower should now be above $upper", top(lower) < top(upper))
    }

    @Test fun longPressSelectsOnlyAndGathersIntoChecklist() {
        val c = container()
        seedTodayGatherTodos(c)
        show(c, until = habitsShown) { TodoHomeScreen({}, {}, initialView = "today") }
        waitFor("交水电费")
        // Frame by frame: an edit started by the lift would show for a frame before the selection ends it.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("交水电费").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("交水电费").performTouchInput { up() }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("保存").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(500)
        // Selected, not edited as well.
        compose.onNodeWithText("已选 1 条").assertExists()
        compose.onNodeWithText("保存").assertDoesNotExist()
        compose.onNodeWithText("给导师发周报").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText("已选 2 条").assertExists()
        compose.onNodeWithContentDescription("更多操作").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("作为检查项创建新待办").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("给新待办起个标题")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("这周杂事")
        // Today is in the hand-set order: the new todo stands where the first of the two did, below the screen's edge here.
        compose.onNodeWithText("保存").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            runBlocking { c.todos.loadOnce().todos.any { it.title == "这周杂事" && it.deletedAt == null } }
        }
        val d = runBlocking { c.todos.loadOnce() }
        val made = d.todos.first { it.title == "这周杂事" }
        assertEquals(
            "the two in screen order",
            listOf("交水电费", "给导师发周报"),
            d.checklist.filter { it.todoId == made.id }.sortedBy { it.sortOrder }.map { it.text },
        )
    }

    @Test fun selectedTodosAreDraggedAsOne() {
        val c = container()
        inbox(c)
        show(c) { TodoHomeScreen({}, {}, initialView = "inbox") }
        waitFor("回邮件")
        hold("回邮件")
        compose.onNodeWithText("订机票").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("已选 2 条").assertExists()
        // Picked up by the first of the two via its top-right drag handle, dragged down past the other two rows.
        compose.mainClock.autoAdvance = false
        val grip = compose.onNodeWithContentDescription("拖动排序：回邮件", useUnmergedTree = true)
        grip.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(32)
        // Folding the second selection changes the distance to the last card. Drag to its
        // measured title after the fold; the checklist above it can have any row height.
        val target = compose.onNodeWithText("整理桌面", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val travel = target.bottom - grip.fetchSemanticsNode().boundsInRoot.center.y
        repeat(18) {
            grip.performTouchInput { moveBy(Offset(0f, travel / 18)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("2 条").assertExists()
        grip.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { titlesInOrder(c) == listOf("采购清单", "整理桌面", "回邮件", "订机票") }
        assertEquals(listOf("采购清单", "整理桌面", "回邮件", "订机票"), titlesInOrder(c))
    }

    @Test fun selectedTodosJoinAnotherOnesChecklist() {
        val c = container()
        val ids = inbox(c)
        show(c) { TodoHomeScreen({}, {}, initialView = "inbox") }
        waitFor("回邮件")
        hold("回邮件")
        compose.onNodeWithText("订机票").performClick()
        compose.mainClock.advanceTimeBy(500)
        more("并入已有待办的检查项")
        waitFor("并入哪条待办的检查项")
        compose.onNodeWithText("已有 2 个检查项").performClick()
        compose.waitUntil(5_000) {
            runBlocking {
                c.todos.loadOnce().checklistByTodo[ids[2]].orEmpty().sortedBy { it.sortOrder }.map { it.text }
            } == listOf("牛奶", "面包", "回邮件", "订机票")
        }
    }

    @Test fun aChecklistIsLetGoAsTodos() {
        val c = container()
        val ids = inbox(c)
        show(c) { TodoHomeScreen({}, {}, initialView = "inbox") }
        waitFor("采购清单")
        hold("采购清单")
        more("解散检查项")
        compose.waitUntil(5_000) { titlesInOrder(c) == listOf("回邮件", "订机票", "牛奶", "面包", "整理桌面") }
        assertNotNull("the todo itself goes", runBlocking { c.todos.todo(ids[2])!!.deletedAt })
    }

    @Test fun aGatheringIsUndoneFromItsEditor() {
        val c = container()
        inbox(c)
        show(c) { TodoHomeScreen({}, {}, initialView = "inbox") }
        waitFor("回邮件")
        hold("回邮件")
        compose.onNodeWithText("整理桌面").performClick()
        compose.mainClock.advanceTimeBy(500)
        more("作为检查项创建新待办")
        waitFor("给新待办起个标题")
        // Past the snackbar's undo: the editor still offers its own.
        compose.mainClock.advanceTimeBy(4_000)
        compose.waitUntil(8_000) { compose.onAllNodesWithText("撤销").fetchSemanticsNodes().size == 1 }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        compose.onNodeWithText("撤销").performClick()
        compose.waitUntil(5_000) { titlesInOrder(c) == listOf("回邮件", "订机票", "采购清单", "整理桌面") }
        compose.onNodeWithText("给新待办起个标题").assertDoesNotExist()
    }
}
