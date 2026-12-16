package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.HabitCheck
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
import com.assetboard.domain.Mood
import com.assetboard.ui.diary.DiaryScreen
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.TodoHomeScreen
import kotlinx.coroutines.flow.first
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class HabitCheckInTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(compose).around(CloseTestContainers())

    private fun show(c: AppContainer, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, true) { content() }
            }
        }
    }

    private fun waitFor(label: String) = compose.waitUntil(8_000) {
        compose.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun checkWaterAndClose(c: AppContainer) {
        waitFor("今日打卡")
        compose.onNode(hasText("喝够水") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { Habit.WATER.key in c.habits.observe(AppClock.today()).first() } }
        compose.onNodeWithContentDescription("关闭打卡").performClick()
    }

    @Test fun diaryCheckInReturnsToItsUpdatedSummaryAndHistoryStaysReadOnly() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val yesterday = AppClock.today().minusDays(1)
        runBlocking(c.gate.bound()) {
            c.db.habitDao().insert(HabitCheck(yesterday.toString(), Habit.SLEEP.key, AppClock.millis()))
        }
        show(c) { DiaryScreen(null, {}, {}, {}, {}) }
        waitFor("每日指标")
        compose.onNodeWithText("每日指标").performClick()
        compose.onNodeWithText("去打卡").performScrollTo().performClick()
        checkWaterAndClose(c)
        waitFor("1 / 5")
        compose.onNodeWithText("去打卡").assertExists()
        compose.onNodeWithContentDescription("前一天").performClick()
        waitFor("这天心情")
        compose.onNodeWithText("每日指标").performClick()
        waitFor("早睡早起")
        compose.onNodeWithText("去打卡").assertDoesNotExist()
        assertEquals(setOf(Habit.SLEEP.key), runBlocking { c.habits.observe(yesterday).first() })
    }

    @Test fun compactTodoCanCheckInWithoutChangingLayout() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.compactTodos, true)
        show(c) { TodoHomeScreen({}, {}) }
        waitFor("打卡")
        compose.onNodeWithText("打卡").performClick()
        checkWaterAndClose(c)
        assertTrue(c.settings.compactTodos.value)
        compose.onNodeWithText("打卡").assertExists()
    }

    /** The 每日 pill opens the habit editor; a new habit saves its name and rubric lines. */
    @Test fun habitEditorAddsNewHabitWithRubric() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        show(c) { TodoHomeScreen({}, {}, initialView = "today") }
        compose.waitUntil(10_000) { c.todos.data.value != null }
        waitFor("吃补剂")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("每日").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("每日打卡").assertExists()
        compose.onNodeWithText("添加打卡").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        // The name, then the rubric under it.
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("读书")
        compose.onAllNodes(hasSetTextAction())[1].performTextReplacement("每天 20 页\n做笔记")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        // The form is taller with the rubric: bring the button into view first.
        compose.onNodeWithText("添加").performScrollTo().performClick()
        compose.waitUntil(5_000) { runBlocking { c.habits.observeActive().first().size } == 6 }
        assertEquals(
            listOf("每天 20 页", "做笔记"),
            runBlocking { c.habits.observeActive().first().last().conditions },
        )
    }

    @Test fun diaryHabitRestDayShowsRestBadgeAndExcludesFromTotal() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        val habits = Habit.DEFAULTS
        runBlocking(c.gate.bound()) {
            c.habits.add("阅读半小时", "book", 0xFF2A9D8F)
            habits.take(3).forEach { c.habits.toggle(it) }
            c.habits.toggleSkip(habits.last())
            c.diary.setMood(today, Mood.CALM.value)
        }
        show(c) { DiaryScreen(null, {}, {}, {}, {}) }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("3 / 5")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("3 / 5").assertExists()
        compose.onNodeWithText("每日指标").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("休", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("去打卡").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("今日打卡").assertExists()
    }

    @Test fun holdingAHabitShowsItsRubric() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        runBlocking(c.gate.bound()) {
            c.habits.update(
                Habit.WORKOUT.key,
                Habit.WORKOUT.label,
                Habit.WORKOUT.icon,
                Habit.WORKOUT.color,
                "不少于 30 分钟\n心率进入有氧区间\n结束后拉伸",
            )
            c.habits.toggle(Habit.SUPPLEMENTS)
        }
        show(c) { TodoHomeScreen({}, {}, initialView = "today") }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        waitFor("健身")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("健身").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_200)
        compose.waitForIdle()
        waitFor("心率进入有氧区间")
        compose.onNodeWithText("心率进入有氧区间").assertExists()
        // The cell, not the floating card's title.
        compose.onAllNodesWithText("健身")[0].performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        // Gone with the finger, and the hold checked nothing.
        assertTrue(
            "the rubric goes when the finger lifts",
            compose.onAllNodesWithText("心率进入有氧区间").fetchSemanticsNodes().isEmpty(),
        )
        assertEquals(
            setOf(Habit.SUPPLEMENTS.key),
            runBlocking { c.habits.observe(today).first() },
        )
    }
}
