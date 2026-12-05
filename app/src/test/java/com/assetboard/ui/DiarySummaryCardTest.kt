package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
import com.assetboard.domain.Mood
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.diary.DiaryScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xxhdpi")
class DiarySummaryCardTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(compose).around(CloseTestContainers())

    @Test fun normalPhoneWithLargerFontKeepsThreeColumnsAndLeavesRoomForWriting() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        val today = AppClock.today()
        val now = AppClock.millis()
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("储蓄", false, 0)
            val account = c.repository.createAccount(AccountDraft(group, "现金"), now - 10 * 86_400_000L, 200_00, null)
            c.repository.createSnapshot(now - 7_200_000L, listOf(StocktakeEntry(account, 350_00)))
            c.repository.createSnapshot(now - 3_600_000L, listOf(StocktakeEntry(account, 416_50)))
            c.diary.setMood(today, Mood.CALM.value)
            c.habits.toggle(Habit.SUPPLEMENTS)
            c.habits.toggle(Habit.WORKOUT)
            val t = c.todos.create(TodoDraft("重要文件整理在一起", planDate = today))
            c.todos.complete(t, c.todos.todo(t)!!.stateSeq)
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalContainer provides c,
                LocalDensity provides Density(LocalDensity.current.density, 1.15f),
            ) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("盘点 2 次"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasText("今天过得怎么样？"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val stocktakeTop = compose.onNodeWithText("盘点 2 次", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val weekTop = compose.onNodeWithText("周复盘", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val doneTop = compose.onNodeWithText("完成待办", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Three summary tiles should stay on one row (tops: $stocktakeTop, $weekTop, $doneTop)",
            abs(stocktakeTop - weekTop) < 8f && abs(weekTop - doneTop) < 8f,
        )
        val rootHeight = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
        val editorTop = compose.onNodeWithText("今天过得怎么样？", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Diary prompt should appear in the upper half (editorTop=$editorTop, rootHeight=$rootHeight)",
            editorTop < rootHeight * 0.56f,
        )
    }

    @Test fun summaryCardFoldsIntoSingleLineStripPersistsAndObeysHiddenAmounts() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        val today = AppClock.today()
        val now = AppClock.millis()
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("储蓄", false, 0)
            val account = c.repository.createAccount(AccountDraft(group, "现金"), now - 10 * 86_400_000L, 200_00, null)
            c.repository.createSnapshot(now - 3_600_000L, listOf(StocktakeEntry(account, 416_50)))
            c.diary.setMood(today, Mood.CALM.value)
            c.habits.toggle(Habit.SUPPLEMENTS)
            c.habits.toggle(Habit.WORKOUT)
            val t = c.todos.create(TodoDraft("重要文件整理在一起", planDate = today))
            c.todos.complete(t, c.todos.todo(t)!!.stateSeq)
        }
        val hide = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c, LocalHideAmounts provides hide.value) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("¥416.50"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val expandedTop = compose.onNodeWithText("今天过得怎么样？", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithContentDescription("收起今日概览").performClick()
        compose.waitForIdle()
        assertTrue(c.settings.compactDiaryCard.value)
        compose.onNodeWithText("周复盘").assertDoesNotExist()
        compose.onNodeWithText("¥416.50", substring = true).assertExists()
        compose.onNodeWithText("2 / 5", substring = true).assertExists()
        val foldedTop = compose.onNodeWithText("今天过得怎么样？", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Folding the card should lift the writing area (expanded=$expandedTop, folded=$foldedTop)",
            foldedTop < expandedTop - 150f,
        )
        compose.runOnIdle { hide.value = true }
        compose.onNodeWithText("¥416.50", substring = true).assertDoesNotExist()
        compose.onNodeWithText("****", substring = true).assertExists()
        compose.onNodeWithContentDescription("展开今日概览").performClick()
        compose.waitForIdle()
        assertFalse(c.settings.compactDiaryCard.value)
        compose.onNodeWithText("周复盘", useUnmergedTree = true).assertExists()
    }
}
