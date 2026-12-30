package com.assetboard.ui

import android.app.Application
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.domain.todo.RepeatRule
import com.assetboard.domain.todo.RepeatType
import com.assetboard.reminder.DiaryReminderReceiver
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Group S (start-up), R14 at the UI level, the built-in holiday data and D8. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class AppShellTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    /** Bumping it throws the whole shell away, as a cold start does. */
    private var launches by mutableIntStateOf(0)

    private fun show(c: AppContainer) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { key(launches) { AppNav(open = null, onOpenHandled = {}) } }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("资产")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun s1_coldStartOpensTheAssetsTab() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        show(c)
        compose.onNodeWithText("日记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("今天过得怎么样？")).fetchSemanticsNodes().isNotEmpty() }
        // A cold start is a fresh shell.
        launches++
        compose.waitForIdle()
        compose.onNode(hasText("资产") and isSelectable()).assertIsSelected()
        compose.onNodeWithText("开始记录你的资产").assertExists()
    }

    /** A finger sliding along the bottom bar drags the tabs with it and settles on the nearest. */
    @Test fun aSlideAlongTheBarTurnsTheTabs() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        show(c)
        compose.onNode(hasText("资产") and isSelectable()).assertIsSelected()
        // From over 资产 to the central AI tab: two tabs along.
        compose.onNode(hasText("资产") and isSelectable()).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width * 0.2f, 0f)) }
            up()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNode(hasText("AI") and isSelectable()).assertIsSelected()
    }

    @Test fun assistantIsBetweenTodosAndDiaryAndKeepsTheFiveTabsReachable() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        show(c)
        val tabLabels = listOf("资产", "待办", "AI", "日记", "笔记")
        val initialTabs = tabLabels.map { label ->
            compose.onNode(hasText(label) and isSelectable()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(
            "The five tabs must keep their intended left-to-right order",
            initialTabs.zipWithNext().all { (left, right) -> left.center.x < right.center.x },
        )
        compose.onNode(hasText("AI") and isSelectable()).performClick()
        compose.waitUntil(8_000) { compose.onAllNodes(hasText("让记录，帮你想清下一步")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNode(hasText("AI") and isSelectable()).assertIsSelected()
        compose.onNodeWithContentDescription("AI 配置").assertExists()
        val tabs = tabLabels.map { label ->
            compose.onNode(hasText(label) and isSelectable()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(
            "The five tabs must keep their intended left-to-right order",
            tabs.zipWithNext().all { (left, right) -> left.center.x < right.center.x },
        )
        assertTrue(
            "The message input must remain above the navigation labels",
            compose.onNodeWithTag("assistant-input").fetchSemanticsNode().boundsInRoot.bottom <= tabs.minOf { it.top },
        )
        compose.onNode(hasText("笔记") and isSelectable()).performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNode(hasText("笔记") and isSelectable()).assertIsSelected()
    }

    /** Leaving the diary while typing ends the typing, so the tabs swipe again afterwards. */
    @Test fun leavingTheDiaryWhileTypingLetsTheTabsSwipe() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        show(c)
        compose.onNodeWithText("日记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("今天过得怎么样？")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("完成")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("资产") and isSelectable()).performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNode(hasText("资产") and isSelectable()).assertIsSelected()
        // A sideways stroke on the page turns to the next tab.
        compose.onRoot().performTouchInput {
            down(Offset(width * 0.85f, height * 0.5f))
            repeat(8) { moveBy(Offset(-width * 0.1f, 0f)) }
            up()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNode(hasText("待办") and isSelectable()).assertIsSelected()
    }

    @Test fun s2_noNetworkNoPermissionsStillShowsAssets() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        show(c)
        compose.onNode(hasText("资产") and isSelectable()).assertIsSelected()
        compose.onNodeWithText("开始记录你的资产").assertExists()
        c.settings.setBool(c.settings.networkEnabled, true)
    }

    @Test fun r14_restoreClosesOpenScreensAndReturnsHome() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) { c.repository.seedDefaultGroups() }
        val file = File(c.db.openHelper.readableDatabase.path!!).parentFile!!.resolve("r14.json")
        runBlocking { file.writeText(c.backup.exportJson()) }
        show(c)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("资产") and isHeading()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("设置").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("备份目录")).fetchSemanticsNodes().isNotEmpty() }
        runBlocking { c.backup.restore(Uri.fromFile(file)) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("备份目录")).fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText("资产") and isHeading()).assertExists()
    }

    @Test fun builtInHolidaysDriveTheWorkdayRule() = runBlocking {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.holidays.init()
        val table = c.holidays.table.value
        assertTrue(table.hasYear(2026))
        assertFalse(table.isWorkday(LocalDate.of(2026, 10, 1)))
        assertTrue(table.isWorkday(LocalDate.of(2026, 10, 10))) // a make-up Saturday
        // P5 with the real schedule.
        val (a, b) = runBlocking(c.gate.bound()) {
            val t = c.todos
            val x = t.create(com.assetboard.data.TodoDraft("周报", planDate = LocalDate.of(2026, 9, 30)))
            t.setRepeat(x, RepeatRule(RepeatType.WORKDAY))
            val y = t.create(com.assetboard.data.TodoDraft("打卡", planDate = LocalDate.of(2026, 10, 9)))
            t.setRepeat(y, RepeatRule(RepeatType.WORKDAY))
            x to y
        }
        val next = com.assetboard.domain.todo.Recurrence.next(RepeatRule(RepeatType.WORKDAY), LocalDate.of(2026, 9, 30), LocalDate.of(2026, 9, 30), LocalDate.of(2026, 9, 30), table)
        assertEquals(LocalDate.of(2026, 10, 8), next)
        val sat = com.assetboard.domain.todo.Recurrence.next(RepeatRule(RepeatType.WORKDAY), LocalDate.of(2026, 10, 9), LocalDate.of(2026, 10, 9), LocalDate.of(2026, 10, 9), table)
        assertEquals(LocalDate.of(2026, 10, 10), sat)
        assertTrue(a.isNotEmpty() && b.isNotEmpty())
    }

    @Test fun d8_noNudgeOnceTodayHasText() {
        assertTrue(DiaryReminderReceiver.needsNudge(null))
        assertTrue(DiaryReminderReceiver.needsNudge("  \n"))
        assertFalse(DiaryReminderReceiver.needsNudge("今天写过了"))
    }

    @Test fun backdropNeverCyclesAcrossHomeTabsAndSecondaryGlassScaffolds() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val g = c.repository.createGroup("储蓄", false, 0)
            c.repository.createAccount(com.assetboard.data.AccountDraft(g, "银行卡"), com.assetboard.domain.AppClock.millis() - 86_400_000L, 50_000, null)
            c.todos.create(com.assetboard.data.TodoDraft("验证图层树", planDate = com.assetboard.domain.AppClock.today()))
        }
        show(c)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("储蓄"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        for (tab in listOf("待办", "AI", "日记", "笔记", "资产")) {
            compose.onNode(hasText(tab) and isSelectable()).performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithContentDescription("净值趋势").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("待办") and isSelectable()).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("搜索待办").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
    }
}
