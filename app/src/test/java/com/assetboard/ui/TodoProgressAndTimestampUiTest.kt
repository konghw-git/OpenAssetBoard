package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.domain.AppClock
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.TodoHomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Verifies the dual-track today progress bar (todos + fine-grained checklist steps) and real-time
 * edit/tick timestamps on both checklist items and completed todos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class TodoProgressAndTimestampUiTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(composeRule)
    private val compose get() = composeRule

    @Test fun dualProgressBarTracksTodosAndChecklistStepsAndUpdatesOnTick() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            val parcel = c.todos.create(TodoDraft("拿快递", planDate = today))
            val c1 = c.todos.addChecklistItem(parcel, "拌面酱 上品院")
            c.todos.toggleChecklist(c1)
            c.todos.addChecklistItem(parcel, "雪平锅 澄波街479号上品院驿站 取件码 14-1-0802")
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "today") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("拿快递")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)

        // Dual tracks appear because today's todo carries checklist items: 0/1 todo, 1/2 steps.
        // "1/2" appears in both the lower progress track and the card checklist badge.
        compose.onNodeWithText("任务", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("细项", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("0/1", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithText("1/2", useUnmergedTree = true).assertCountEquals(2)
        compose.onNode(
            hasContentDescription("今日待办已完成 0 项，共 1 项；含检查项细项已完成 1 项，共 2 项"),
        ).assertExists()

        // Ticking the second checklist item fills the step track to 2/2 and shows its tick timestamp (20:30 under PinnedClock).
        compose.onNodeWithContentDescription("雪平锅 澄波街479号上品院驿站 取件码 14-1-0802").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("2/2"), useUnmergedTree = true).fetchSemanticsNodes().size == 2
        }
        compose.onNodeWithText("已全清", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithText("20:30", useUnmergedTree = true).assertCountEquals(2)
        compose.onNode(
            hasContentDescription("今日待办已完成 0 项，共 1 项；含检查项细项已完成 2 项，共 2 项"),
        ).assertExists()

        // Ticking the parent todo completes 1/1 and displays the completion clock time on the completed row.
        compose.onNodeWithContentDescription("拿快递").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("1/1"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("20:30", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun singleProgressBarStaysCompactWhenNoChecklistItemsExist() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            c.todos.create(TodoDraft("买牛奶", planDate = today))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "today") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("买牛奶")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(800)

        compose.onNodeWithText("0/1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("细项", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun dualProgressAndTimestampsStayReadableAtLargeFontScale() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            val id = c.todos.create(TodoDraft("拿快递", planDate = today))
            val ci = c.todos.addChecklistItem(id, "方便面 澄波街479号上品院驿站")
            c.todos.toggleChecklist(ci)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalContainer provides c,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.35f),
            ) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TodoHomeScreen({}, {}, initialView = "today") }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("拿快递")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(800)

        compose.onNodeWithText("细项", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("完成于 20:30", useUnmergedTree = true).assertIsDisplayed()
    }
}
