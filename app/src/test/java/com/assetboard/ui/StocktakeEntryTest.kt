package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
import kotlin.math.abs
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
@Config(sdk = [35], application = Application::class)
class StocktakeEntryTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)
    private lateinit var vm: StocktakeViewModel

    private fun open(count: Int = 1): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            c.repository.createAccount(AccountDraft(group, "测试账户"), AppClock.millis() - 86_400_000L, 0, null)
            for (i in 2..count) {
                c.repository.createAccount(AccountDraft(group, "账户$i"), AppClock.millis() - 86_400_000L, 0, null)
            }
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
        assertEquals(count, vm.ui.value.rows.size)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(count)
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
        compose.onNodeWithText("检查「测试账户」的金额").performClick()
        compose.onNodeWithContentDescription("测试账户金额").assertIsFocused()
        compose.onNodeWithText("请输入有效金额或算式").assertExists()
        compose.onNodeWithText("待核对").assertExists()
    }

    @Test fun emptyHistoricalDateCanBeChangedInPlace() {
        open()
        compose.runOnIdle { vm.setDate(0L) }
        compose.onNodeWithText("更改盘点日期").performClick()
        compose.onNodeWithText("确定").assertExists()
    }

    @Test fun repairOffscreenAccountsInOrderWithoutChangingOtherInputs() {
        val c = open(20)
        val rows = vm.ui.value.rows
        compose.runOnIdle {
            vm.onInput(rows.first().account.id, "23.45")
            for (i in listOf(16, 19)) vm.onInput(rows[i].account.id, "12元3")
        }
        for (i in listOf(16, 19)) {
            val name = rows[i].account.name
            compose.onNodeWithText("检查「$name」的金额").performClick()
            compose.onNodeWithContentDescription("${name}金额").assertIsFocused().assertIsDisplayed().performTextReplacement("12.30")
        }
        assertEquals("23.45", vm.ui.value.rows.first().input)
        assertEquals(0, runBlocking { c.repository.loadOnce() }.snapshots.size)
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

    @Test fun tappingAccountNameFocusesItsAmountField() {
        open(3)
        compose.onNodeWithText("账户2").performClick()
        compose.onNodeWithContentDescription("账户2金额").assertIsFocused()
    }

    @Test fun accountRowStaysSingleHorizontalRowAtScaledFontOnCompactPhone() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            c.repository.createAccount(AccountDraft(group, "测试账户"), AppClock.millis() - 86_400_000L, 123_45L, null)
        }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalContainer provides c,
                LocalDensity provides Density(density, fontScale = 1.2f),
            ) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    Box(Modifier.width(340.dp)) {
                        vm = viewModel(key = "stocktake-null") { StocktakeViewModel(c, null) }
                        StocktakeScreen(null, {})
                    }
                }
            }
        }
        compose.waitUntil(10_000) { compose.runOnIdle { ::vm.isInitialized && vm.ui.value.loaded } }
        val nameBounds = compose.onNodeWithText("测试账户", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val fieldBounds = compose.onNodeWithContentDescription("测试账户金额", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Amount input should sit horizontally to the right of the account name (field.left=${fieldBounds.left}, name.left=${nameBounds.left})",
            fieldBounds.left > nameBounds.left,
        )
        assertTrue(
            "Amount input and account name should align on the same row (field.y=${fieldBounds.center.y}, name.y=${nameBounds.center.y}, name.h=${nameBounds.height})",
            abs(fieldBounds.center.y - nameBounds.center.y) < nameBounds.height * 1.5f,
        )
    }

    @Test fun calcKeysShowFormattedSum() {
        open()
        val field = compose.onAllNodes(hasSetTextAction())[0]
        field.performClick()
        field.performTextReplacement("12000+350")
        compose.onNodeWithText("= 12,350.00").assertExists()
    }

    @Test fun multipleAccountsHaveClearVerticalSpacingBetweenItems() {
        open(3)
        val first = compose.onNodeWithContentDescription("测试账户金额", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithContentDescription("账户2金额", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Adjacent account rows should have clear spacing (first.bottom=${first.bottom}, second.top=${second.top})",
            second.top - first.bottom >= 12f,
        )
    }
}
