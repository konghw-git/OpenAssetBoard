package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.trend.TrendScreen
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StocktakeReceiptTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    @Test fun firstPointInRangeExplainsHowToSeeChange() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            val now = AppClock.millis()
            val account = c.repository.createAccount(AccountDraft(group, "钱包"), now - 2000, 100_00, null)
            c.repository.createSnapshot(now - 1000, listOf(StocktakeEntry(account, 120_00)))
        }
        compose.waitUntil(10_000) { c.repository.ledger.value?.snapshots?.size == 1 }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TrendScreen({}, {}, {}) }
            }
        }
        compose.onNodeWithText("已记录第一次盘点，下次盘点后可以比较净资产变化。").assertExists()
    }

    @Test fun savingReturnsToTheCallingPageWithTheChangeBetweenStocktakes() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val hidden = mutableStateOf(false)
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            val now = AppClock.millis()
            val a = c.repository.createAccount(AccountDraft(group, "钱包"), now - 3000, 120_00, null)
            c.repository.createSnapshot(now - 2000, listOf(StocktakeEntry(a, 120_00)))
            c.repository.addValuation(a, now - 1000, 155_00, null)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c, LocalHideAmounts provides hidden.value) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(OpenRequest.Stocktake, {}) }
            }
        }
        fun waitFor(text: String) = compose.waitUntil(10_000) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        waitFor("确认无变化，保存")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("确认无变化，保存").performClick()
        waitFor("较前次 +35.00")
        compose.onNode(hasText("资产") and isHeading()).assertExists()
        compose.runOnIdle { hidden.value = true }
        waitFor("金额已隐藏")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("+35.00", substring = true).assertDoesNotExist()
        compose.onNodeWithText("明细").performClick()
        waitFor("本次盘点变化")
        compose.onNodeWithText("余额 · **** → ****").assertExists()
        compose.onNodeWithText("155.00", substring = true).assertDoesNotExist()
    }

    @Test fun trendAccountDrilldownKeepsItsPeriodAndCanShowAllRecords() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val day = 86_400_000L
        val now = AppClock.millis()
        val start = now - 8 * day
        val end = now - 6 * day
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            val a = c.repository.createAccount(AccountDraft(group, "钱包"), now - 10 * day, 100_00, null)
            c.repository.createSnapshot(start, listOf(StocktakeEntry(a, 120_00)))
            c.repository.addValuation(a, now - 7 * day, 150_00, "期间的记录")
            c.repository.createSnapshot(end, listOf(StocktakeEntry(a, 155_00)))
            c.repository.addValuation(a, now - 3 * day, 200_00, "更晚的记录")
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(null, {}) }
            }
        }
        compose.onNodeWithContentDescription("净值趋势").performClick()
        compose.onNode(hasScrollAction()).performScrollToIndex(4)
        compose.onNodeWithText("现金").performClick()
        compose.onNodeWithText("钱包").performScrollTo().performClick()
        compose.onNodeWithText("期间记录（2）").assertExists()
        compose.onNodeWithText("${Dates.dateTime(start)} 盘点后，至 ${Dates.dateTime(end)}").assertExists()
        compose.onNodeWithText("期间的记录", substring = true).assertExists()
        compose.onNodeWithText("更晚的记录", substring = true).assertDoesNotExist()
        compose.onNodeWithText("查看全部记录").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("更晚的记录", substring = true))
        compose.onNodeWithText("更晚的记录", substring = true).assertExists()
    }

    @Test fun trendStepperNavigatesBetweenStocktakes() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val day = 86_400_000L
        val now = AppClock.millis()
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            val a = c.repository.createAccount(AccountDraft(group, "钱包"), now - 200 * day, 100_00, null)
            for (i in 1..3) {
                c.repository.createSnapshot(now - (4 - i) * 30 * day, listOf(StocktakeEntry(a, 100_00L + i * 25_00L)))
            }
        }
        compose.waitUntil(10_000) { c.repository.ledger.value?.snapshots?.size == 3 }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { TrendScreen({}, {}, {}) }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToIndex(2)
        compose.onNodeWithContentDescription("下一次盘点").assertIsNotEnabled()
        compose.onNodeWithContentDescription("上一次盘点").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("下一次盘点").assertIsEnabled().performClick().assertIsNotEnabled()
    }
}
