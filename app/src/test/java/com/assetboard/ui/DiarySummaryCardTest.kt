package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.DiarySession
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
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xxhdpi")
class DiarySummaryCardTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(compose).around(CloseTestContainers())

    @Test fun normalPhoneWithLargerFontKeepsTwoColumnsAndLeavesRoomForWriting() {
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
        val doneTop = compose.onNodeWithText("完成待办", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Two summary tiles should stay on one row (tops: $stocktakeTop, $doneTop)",
            abs(stocktakeTop - doneTop) < 8f,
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
        compose.onNodeWithText("完成待办").assertDoesNotExist()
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
        compose.onNodeWithText("完成待办", useUnmergedTree = true).assertExists()
    }

    @Test
    @Config(sdk = [35], application = Application::class, qualifiers = "w320dp-h880dp-xxhdpi")
    fun narrowDiaryHeaderStaysCompleteAndHabitsFold() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            c.habits.toggle(Habit.SUPPLEMENTS)
            c.habits.toggle(Habit.WORKOUT)
            c.habits.toggle(Habit.WATER)
            c.habits.add("读二十分钟", "book", 0xFF2A9D8F)
            val s = DiarySession(c.diary, today, c.appScope + c.gate.bound())
            s.open(null)
            s.onInput("早上六点半起床，跑了五公里。")
            s.saveNow()
            s.close()
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalContainer provides c,
                LocalDensity provides Density(LocalDensity.current.density, 1.3f),
            ) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasText("定位不可用 · 选城市")).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasText("3 / 6"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertTrue(
            "Streak line should be removed from diary header",
            compose.onAllNodesWithText("已连续记录", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
        for (expectedText in listOf("10月 · 周日", "定位不可用 · 选城市")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(expectedText, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val last = layout.lineCount - 1
            assertFalse("'$expectedText' must not ellipsize on narrow layout", layout.isLineEllipsized(last))
            assertEquals(layout.layoutInput.text.length, layout.getLineEnd(last, visibleEnd = true))
        }
        compose.onNodeWithText("吃补剂").assertDoesNotExist()
        compose.onNodeWithText("3 / 6", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("每日指标").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("吃补剂", useUnmergedTree = true).assertExists()
        assertEquals(3, compose.onAllNodesWithText("1天", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("每日指标").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("吃补剂").assertDoesNotExist()
    }

    @Test fun habitGridKeepsFiveCharLabelSingleLineAndAlignsProgressBadges() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        runBlocking(c.gate.bound()) {
            c.habits.update(Habit.SUPPLEMENTS.key, "支付宝打卡", Habit.SUPPLEMENTS.icon, Habit.SUPPLEMENTS.color)
            c.habits.update(Habit.WORKOUT.key, "去研究院", Habit.WORKOUT.icon, Habit.WORKOUT.color)
            c.habits.update(Habit.DIET.key, "补剂饮食", Habit.DIET.icon, Habit.DIET.color)
            c.habits.update(Habit.WATER.key, "一桶大水", Habit.WATER.icon, Habit.WATER.color)
            c.habits.toggle(Habit.SUPPLEMENTS)
            c.habits.toggle(Habit.DIET)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("每日指标"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("每日指标").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()

        val labelLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("支付宝打卡", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(labelLayouts) }
        assertEquals("Five-char habit label should stay on a single line", 1, labelLayouts.single().lineCount)
        assertFalse("Five-char habit label should not ellipsize", labelLayouts.single().isLineEllipsized(0))

        val leftTopBadge = compose.onNodeWithTag("habit-progress-${Habit.SUPPLEMENTS.key}", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val rightTopBadge = compose.onNodeWithTag("habit-progress-${Habit.WORKOUT.key}", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val leftSecondBadge = compose.onNodeWithTag("habit-progress-${Habit.DIET.key}", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertTrue(
            "Left and right badges in the same row should align vertically (${leftTopBadge.center.y} vs ${rightTopBadge.center.y})",
            abs(leftTopBadge.center.y - rightTopBadge.center.y) < 2f,
        )
        assertTrue(
            "Badges in the same column should share the same right edge (${leftTopBadge.right} vs ${leftSecondBadge.right})",
            abs(leftTopBadge.right - leftSecondBadge.right) < 2f,
        )
    }

    @Test fun countdownsShowInMoodCardExpandPinAndFoldIntoStrip() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        val today = AppClock.today()
        lateinit var nearId: String
        lateinit var farId: String
        runBlocking(c.gate.bound()) {
            nearId = c.countdowns.save(null, "英语考试", today.plusDays(12), yearly = false, pinned = false)
            farId = c.countdowns.save(null, "恋爱纪念日", today.plusDays(95), yearly = true, pinned = false)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { DiaryScreen(null, {}, {}, {}, {}) }
            }
        }
        compose.waitUntil(8_000) {
            compose.onAllNodes(hasText("还有 12 天"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        // Collapsed countdown strip shows nearest countdown and count badge.
        compose.onNodeWithText("英语考试", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+1", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("恋爱纪念日", useUnmergedTree = true).assertDoesNotExist()

        // Expand countdowns inside mood card -> shows all items and add action.
        compose.onNodeWithTag("diary-countdown-strip").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithText("恋爱纪念日", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("添加倒数日", useUnmergedTree = true).assertExists()

        // Tapping pin on the second item promotes it to featured and persists in CountdownRepository.
        compose.onNodeWithContentDescription("置顶倒数日：恋爱纪念日").performClick()
        compose.waitUntil(5_000) {
            runBlocking { c.countdowns.get(farId)?.pinned == true && c.countdowns.get(nearId)?.pinned == false }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("还有 95 天"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Folding the whole mood card surfaces the pinned countdown inside the single-line summary strip.
        compose.onNodeWithContentDescription("收起今日概览").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("恋爱纪念日 95天", substring = true).assertExists()
    }
}
