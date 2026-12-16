package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.seedDemo
import com.assetboard.ui.account.AccountEditScreen
import com.assetboard.ui.record.FlowEditScreen
import com.assetboard.ui.theme.AssetBoardTheme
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

/** Behavioral UI tests for account creation/editing and flow kind switching. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class AccountAndFlowUiTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(composeRule)
    private val compose get() = composeRule

    private val noop: () -> Unit = {}

    private fun demoContainer(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) { c.repository.seedDemo() }
        return c
    }

    private fun show(container: AppContainer, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { content() }
            }
        }
        compose.waitUntil(10_000) { container.repository.ledger.value != null }
        compose.waitUntil(30_000) {
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
                .fetchSemanticsNodes().isEmpty()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    /** A new account can wear any icon in the picker, and it is stored with the account. */
    @Test fun newAccountPicksAnIcon() {
        val c = demoContainer()
        val group = runBlocking { c.repository.loadOnce().groups.first { !it.isLiability }.id }
        val created = mutableStateOf<String?>(null)
        show(c) {
            if (created.value == null) AccountEditScreen(null, group, noop, { created.value = it }, noop, {})
            else Text("已创建账户")
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("图标").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("图标").performClick()
        compose.onNodeWithContentDescription("钱包").performClick()
        assertTrue(compose.onNodeWithContentDescription("钱包").fetchSemanticsNode().config[SemanticsProperties.Selected])
        val name = compose.onNode(hasSetTextAction() and hasText("名称"))
        name.performTextReplacement("测试钱包")
        name.assertTextContains("测试钱包")
        val balance = compose.onNode(hasSetTextAction() and hasText("期初余额"))
        balance.performTextReplacement("100")
        balance.assertTextContains("100")
        compose.onNodeWithText("保存").assertIsEnabled().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("已创建账户").fetchSemanticsNodes().isNotEmpty() }
        val id = compose.runOnIdle { checkNotNull(created.value) }
        val ledger = runBlocking { c.repository.loadOnce() }
        assertEquals("测试钱包", ledger.accountById.getValue(id).name)
        assertEquals("wallet", ledger.accountById.getValue(id).icon)
        assertEquals(10_000L, ledger.currentBalance(id))
    }

    @Test fun flowEditSwitchesKind() {
        val c = demoContainer()
        val id = runBlocking { c.repository.loadOnce().accounts.first { it.name == "招商产业债券A" }.id }
        show(c) { FlowEditScreen(id, null, "BUY", noop) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("流水类型").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("流水类型").performClick()
        compose.onNodeWithText("赎回").performClick()
        compose.onNodeWithText("记一笔赎回").assertExists()
    }
}
