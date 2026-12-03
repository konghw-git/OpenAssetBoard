package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.AccountDraft
import com.assetboard.domain.AppClock
import com.assetboard.ui.stocktake.StocktakeScreen
import com.assetboard.ui.stocktake.StocktakeViewModel
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StocktakeEntryTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)
    private lateinit var vm: StocktakeViewModel

    private fun open(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            c.repository.createAccount(AccountDraft(group, "测试账户"), AppClock.millis() - 86_400_000L, 0, null)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    vm = viewModel(key = "stocktake-null") { StocktakeViewModel(c, null) }
                    StocktakeScreen(null, {})
                }
            }
        }
        compose.waitUntil(10_000) { compose.runOnIdle { ::vm.isInitialized && vm.ui.value.loaded } }
        assertEquals("The committed account must be eligible at the form date", "测试账户", vm.ui.value.rows.single().account.name)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        return c
    }

    @Test fun reopenedStocktakeRecoversInputWithoutPostingIt() {
        val c = open()
        val snapshots = runBlocking { c.repository.loadOnce() }.snapshots.size
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("123+")
        val reopened = compose.runOnIdle { StocktakeViewModel(c, null) }
        compose.waitUntil(10_000) { compose.runOnIdle { reopened.ui.value.loaded } }
        assertEquals("123+", reopened.ui.value.rows.first().input)
        assertEquals(snapshots, runBlocking { c.repository.loadOnce() }.snapshots.size)
        compose.runOnIdle { reopened.discardDraft() }
        val fresh = compose.runOnIdle { StocktakeViewModel(c, null) }
        compose.waitUntil(10_000) { compose.runOnIdle { fresh.ui.value.loaded } }
        assertEquals(false, fresh.ui.value.hasDraft)
        assertEquals("0.00", fresh.ui.value.rows.first().input)
        assertEquals(snapshots, runBlocking { c.repository.loadOnce() }.snapshots.size)
    }

    @Test fun pastedExpressionKeepsItsMeaning() {
        open()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("3x12")
        compose.runOnIdle { assertEquals(3600L, vm.ui.value.rows.first().parsed) }
    }

    @Test fun invalidPasteCannotSilentlyBecomeAValidBalance() {
        open()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("12元3")
        compose.onNodeWithText("检查 1 项金额后保存").assertIsNotEnabled()
        compose.onNodeWithText("请输入有效金额或算式").assertExists()
        compose.onNodeWithText("待核对").assertExists()
    }

    @Test fun emptyHistoricalDateCanBeChangedInPlace() {
        open()
        compose.runOnIdle { vm.setDate(0L) }
        compose.onNodeWithText("更改盘点日期").performClick()
        compose.onNodeWithText("确定").assertExists()
    }

    @Test fun temporarilyUnavailableAccountKeepsItsDraft() {
        open()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("123+")
        compose.runOnIdle {
            val original = vm.ui.value
            vm.setDate(0L)
            vm.setDate(original.at)
            assertEquals("123+", vm.ui.value.rows.first().input)
        }
    }
}
