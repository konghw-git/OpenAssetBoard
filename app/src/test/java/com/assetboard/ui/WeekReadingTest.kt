package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ThemeMode
import com.assetboard.data.ai.AiGateway
import com.assetboard.domain.AppClock
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.week.WeekScreen
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class WeekReadingTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    @Test fun generationSendsOnlyChosenSourcesAndObeysCurrentAmountVisibility() {
        var prompt = ""
        val ai = object : AiGateway {
            override suspend fun complete(system: String, user: String): String {
                prompt = user
                return "已经生成的复盘"
            }
        }
        val c = TestContainers.open(ApplicationProvider.getApplicationContext(), ai)
        val now = AppClock.millis()
        runBlocking(c.gate.bound()) {
            c.diary.saveBody(AppClock.today(), null, null, "参加了陶艺课")
            val group = c.repository.createGroup("储蓄", false, 0)
            val account = c.repository.createAccount(AccountDraft(group, "工资卡"), now - 10 * 86_400_000L, 100_00, null)
            c.repository.addValuation(account, now - 2 * 86_400_000L, 330_00, null)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { WeekScreen({}, {}, {}) }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("+230.00").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("0 字").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("AI生成复盘").performClick()
        compose.onNodeWithText("净资产变动").performClick()
        compose.onNodeWithText("日记摘录（每天最多 280 字）").performClick()
        compose.runOnIdle { c.settings.setBool(c.settings.hideAmounts, true) }
        compose.onNodeWithText("净资产变动（金额已隐藏）").assertExists()
        assertEquals("", prompt)
        compose.onNodeWithText("发送并生成").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("已经生成的复盘").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(prompt.contains("参加了陶艺课"))
        assertFalse(prompt.contains("230.00"))
        assertFalse(prompt.contains("净资产变动"))
        assertFalse(prompt.contains("体重变化"))
    }

    @Test fun diaryStocktakeOpensItsSavedSnapshot() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.settings.setBool(c.settings.networkEnabled, false)
        val now = AppClock.millis()
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("储蓄", false, 0)
            val account = c.repository.createAccount(AccountDraft(group, "储蓄卡"), now - 10 * 86_400_000L, 100_00, null)
            c.repository.createSnapshot(now - 1000, listOf(StocktakeEntry(account, 330_00)))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(OpenRequest.Diary, {}) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("¥330.00").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("当天盘点").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("编辑盘点").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun weeklyChangeAndItsSourceFollowPrivacyToggle() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val now = AppClock.millis()
        val accountId = runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("储蓄", false, 0)
            val account = c.repository.createAccount(AccountDraft(group, "本周测试账户"), now - 10 * 86_400_000L, 100_00, null)
            c.repository.addValuation(account, now - 1000, 330_00, null)
            account
        }
        val hide = mutableStateOf(false)
        var opened: String? = null
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c, LocalHideAmounts provides hide.value) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { WeekScreen({}, {}, {}, onOpenAccount = { opened = it }) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("+230.00").fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { hide.value = true }
        compose.onNodeWithText("+230.00").assertDoesNotExist()
        compose.onNodeWithText("本周净资产变动").performClick()
        compose.onNodeWithText("本周测试账户").assertExists()
        compose.onNodeWithText("330.00", substring = true).assertDoesNotExist()
        compose.runOnIdle { hide.value = false }
        compose.onNodeWithText("330.00", substring = true).assertExists()
        compose.onNodeWithText("本周测试账户").performClick()
        assertEquals(accountId, opened)
    }
}
