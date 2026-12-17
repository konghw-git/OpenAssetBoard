package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
 * Todo drag separation:
 * 1. Pressing and dragging a todo's dedicated top-right handle immediately reorders it (including
 *    across sections and with edge auto-scrolling) and never merges it into another todo.
 * 2. Long-pressing a todo card body and dragging it directly onto another open todo merges it into
 *    that todo's checklist without any right-swipe gesture; dragging the body elsewhere never reorders.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class TodoNestTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private fun show(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            c.todos.create(TodoDraft("先写的"))
            c.todos.create(TodoDraft("后写的"))
            c.todos.create(TodoDraft("最后的"))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "inbox") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("最后的")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        return c
    }

    private fun titles(c: AppContainer) = runBlocking { c.todos.loadOnce().todos }
        .filter { it.deletedAt == null }
        .sortedBy { it.sortOrder }
        .map { it.title }

    private fun handleOf(title: String) = compose.onNodeWithContentDescription("拖动排序：$title", useUnmergedTree = true)

    /** Immediate press-and-drag on [title]'s top-right reorder handle (no long-press wait). */
    private fun dragHandle(
        title: String,
        dx: Float,
        dy: Float,
        rest: Long = 100,
        cancelled: Boolean = false,
        beforeUp: () -> Unit = {},
    ) {
        compose.mainClock.autoAdvance = false
        val handle = handleOf(title)
        handle.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(32)
        repeat(8) {
            handle.performTouchInput { moveBy(Offset(dx / 8, dy / 8)) }
            compose.mainClock.advanceTimeBy(40)
        }
        compose.mainClock.advanceTimeBy(rest)
        beforeUp()
        handle.performTouchInput { if (cancelled) cancel() else up() }
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.autoAdvance = true
    }

    /** Long-press [from]'s title and drag directly to [end] in root coordinates to merge. */
    private fun dragToMerge(
        from: String,
        end: Offset,
        rest: Long = 100,
        cancelled: Boolean = false,
        beforeUp: () -> Unit = {},
    ) {
        val start = compose.onNodeWithText(from, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(start) }
        compose.mainClock.advanceTimeBy(800)
        repeat(10) { step ->
            val next = start + (end - start) * ((step + 1) / 10f)
            compose.onRoot().performTouchInput { moveTo(next) }
            compose.mainClock.advanceTimeBy(40)
        }
        compose.mainClock.advanceTimeBy(rest)
        beforeUp()
        compose.onRoot().performTouchInput { if (cancelled) cancel() else up() }
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.autoAdvance = true
    }

    @Test fun draggedDirectlyOntoAnotherTodoItMergesIntoItsChecklist() {
        val c = show()
        val targetCenter = compose.onNodeWithText("先写的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        dragToMerge("后写的", targetCenter, rest = 200) {
            compose.onNodeWithText("并入「先写的」").assertExists()
        }
        compose.waitUntil(5_000) { "后写的" !in titles(c) }
        assertEquals(listOf("先写的", "最后的"), titles(c))
        val d = runBlocking { c.todos.loadOnce() }
        val target = d.todos.first { it.title == "先写的" }
        assertEquals(listOf("后写的"), d.checklistByTodo[target.id].orEmpty().map { it.text })
    }

    @Test fun draggedDirectlyAcrossCardsMergesIntoAnyTargetTodo() {
        val c = show()
        val targetCenter = compose.onNodeWithText("最后的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        dragToMerge("先写的", targetCenter, rest = 200) {
            compose.onNodeWithText("并入「最后的」").assertExists()
        }
        compose.waitUntil(5_000) { "先写的" !in titles(c) }
        assertEquals(listOf("后写的", "最后的"), titles(c))
        val d = runBlocking { c.todos.loadOnce() }
        val target = d.todos.first { it.title == "最后的" }
        assertEquals(listOf("先写的"), d.checklistByTodo[target.id].orEmpty().map { it.text })
    }

    @Test fun draggingCardBodyNotOverAnotherTodoDoesNotMergeOrReorder() {
        val c = show()
        val start = compose.onNodeWithText("先写的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        val lastBottom = compose.onNodeWithText("最后的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.bottom
        // Drag past the last card into empty space below: neither merges nor reorders.
        dragToMerge("先写的", Offset(start.x, lastBottom + 120f)) {
            compose.onNodeWithText("拖到其他待办上，并入为检查项").assertExists()
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("先写的", "后写的", "最后的"), titles(c))
        assertTrue(runBlocking { c.todos.loadOnce() }.checklistByTodo.values.all { it.isEmpty() })
    }

    @Test fun aCancelledMergeDragDoesNotMerge() {
        val c = show()
        val targetCenter = compose.onNodeWithText("先写的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        dragToMerge("后写的", targetCenter, cancelled = true)
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("先写的", "后写的", "最后的"), titles(c))
        assertTrue(runBlocking { c.todos.loadOnce() }.checklistByTodo.values.all { it.isEmpty() })
    }

    @Test fun draggingHandleOverAnotherTodoAndRightOnlyReordersIt() {
        val c = show()
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val distance = top("最后的") - top("先写的")
        // Moving down AND right on the handle while resting never merges; it only reorders.
        dragHandle("先写的", dx = 180f, dy = distance, rest = 1_500)
        compose.waitUntil(5_000) { titles(c) == listOf("后写的", "最后的", "先写的") }
        assertTrue(runBlocking { c.todos.loadOnce() }.checklistByTodo.values.all { it.isEmpty() })
    }

    /** Held on the top-right handle at an edge, [title] rides the scroll until the list ends, then drops. */
    private fun holdHandleAtEdge(title: String, bottom: Boolean) {
        val start = handleOf(title).fetchSemanticsNode().boundsInRoot.center
        val bounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(start) }
        compose.mainClock.advanceTimeBy(32)
        compose.onRoot().performTouchInput { moveTo(Offset(start.x, if (bottom) bounds.bottom - 30f else bounds.top + 30f)) }
        val list = compose.onNode(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        var frames = 0
        while (frames < if (bottom) 1200 else 400) {
            repeat(16) { compose.mainClock.advanceTimeByFrame(); Thread.sleep(2) }
            frames += 16
            if (bottom) {
                val range = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
                if (range.value() >= range.maxValue()) break
            }
        }
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        compose.mainClock.autoAdvance = true
    }

    @Test fun aTodoTravelsPastTallCardsToTheEndWithEdgeScrolling() {
        val c = show()
        runBlocking(c.gate.bound()) {
            repeat(12) { i ->
                val id = c.todos.create(TodoDraft("远处 $i"))
                repeat(4) { c.todos.addChecklistItem(id, "第 $it 步") }
            }
        }
        compose.waitUntil(10_000) { c.todos.data.value?.todos?.size == 15 }
        compose.mainClock.advanceTimeBy(1_000)
        holdHandleAtEdge("先写的", bottom = true)
        compose.waitUntil(5_000) { titles(c).last() == "先写的" }
        assertTrue(runBlocking { c.todos.loadOnce() }.checklistByTodo.values.none { items -> items.any { it.text == "先写的" } })
    }

    @Test fun aTodayRowGoesAboveTheOverdueOnes() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = c.todos.today()
        runBlocking(c.gate.bound()) {
            repeat(5) { i ->
                val id = c.todos.create(TodoDraft("过期 $i", planDate = today.minusDays(1)))
                repeat(i % 3 + 1) { c.todos.addChecklistItem(id, "要点 $it") }
            }
            c.todos.create(TodoDraft("拿两个快递", planDate = today))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "today") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("过期 0")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        // The row is below the screen: scroll the list until it is in view.
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("拿两个快递"))
        compose.mainClock.advanceTimeBy(500)
        holdHandleAtEdge("拿两个快递", bottom = false)
        compose.waitUntil(5_000) {
            com.assetboard.domain.todo.TodoViews.today(c.todos.data.value!!.todos, today).first().todo.title == "拿两个快递"
        }
    }

    @Test fun aListRowCrossesASectionTitleIntoThatSection() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val (listId, sectionId) = runBlocking(c.gate.bound()) {
            val l = c.todos.createList("搬家")
            val s = c.todos.createSection(l, "第二阶段")
            c.todos.create(TodoDraft("打包", listId = l))
            c.todos.create(TodoDraft("约车", listId = l))
            c.todos.create(TodoDraft("搬运", listId = l, sectionId = s))
            l to s
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "list:$listId") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("搬运")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        dragHandle("约车", dx = 0f, dy = top("搬运") - top("约车"))
        compose.waitUntil(5_000) { runBlocking { c.todos.loadOnce() }.todos.first { it.title == "约车" }.sectionId == sectionId }
        val d = runBlocking { c.todos.loadOnce() }
        assertEquals(null, d.todos.first { it.title == "打包" }.sectionId)
    }

    @Test fun selectedRowsMergeDirectlyOntoTargetTodo() {
        val c = show()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("后写的").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("后写的").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("最后的").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("已选 2 条").assertExists()
        val targetCenter = compose.onNodeWithText("先写的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        dragToMerge("最后的", targetCenter, rest = 200) {
            compose.onNodeWithText("2 条并入「先写的」").assertExists()
        }
        compose.waitUntil(5_000) { titles(c) == listOf("先写的") }
        val d = runBlocking { c.todos.loadOnce() }
        val target = d.todos.first { it.title == "先写的" }
        assertEquals(listOf("后写的", "最后的"), d.checklistByTodo[target.id].orEmpty().sortedBy { it.sortOrder }.map { it.text })
    }

    @Test fun aQuickVerticalHandleDropOnlyChangesPlaces() {
        val c = show()
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val gap = top("最后的") - top("后写的")
        dragHandle("最后的", dx = 0f, dy = -gap - 20f, rest = 0)
        compose.waitUntil(5_000) { titles(c) == listOf("先写的", "最后的", "后写的") }
        assertTrue(runBlocking { c.todos.loadOnce() }.checklistByTodo.values.all { it.isEmpty() })
    }

    @Test fun mergeDragAutoScrollsToMergeIntoAnOffScreenTodo() {
        val c = show()
        runBlocking(c.gate.bound()) {
            repeat(12) { i ->
                val id = c.todos.create(TodoDraft("远处 $i"))
                c.todos.addChecklistItem(id, "步骤 $i")
            }
        }
        compose.waitUntil(10_000) { c.todos.data.value?.todos?.size == 15 }
        compose.mainClock.advanceTimeBy(1_000)
        val start = compose.onNodeWithText("先写的", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        val bounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(start) }
        compose.mainClock.advanceTimeBy(900)
        compose.onRoot().performTouchInput { moveTo(Offset(start.x, bounds.bottom - 18f)) }
        repeat(160) {
            compose.mainClock.advanceTimeBy(32)
            Thread.sleep(5)
        }
        assertEquals(0, compose.onAllNodes(hasText("后写的"), useUnmergedTree = true).fetchSemanticsNodes().size)
        val targetCenter = compose.onNodeWithText("远处 11", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { moveTo(targetCenter) }
        compose.mainClock.advanceTimeBy(100)
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { "先写的" !in titles(c) }
        val d = runBlocking { c.todos.loadOnce() }
        val far = d.todos.first { it.title == "远处 11" }
        assertEquals(listOf("步骤 11", "先写的"), d.checklistByTodo[far.id].orEmpty().sortedBy { it.sortOrder }.map { it.text })
    }
}
