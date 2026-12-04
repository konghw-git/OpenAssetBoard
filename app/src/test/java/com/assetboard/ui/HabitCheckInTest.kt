package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.HabitCheck
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.domain.Habit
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

@RunWith(RobolectricTestRunner::class)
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

    private fun waitFor(label: String) = compose.waitUntil(5_000) {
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
}
