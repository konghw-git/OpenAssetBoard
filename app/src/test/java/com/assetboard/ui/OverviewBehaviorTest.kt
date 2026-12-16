package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ThemeMode
import com.assetboard.data.newId
import com.assetboard.data.seedDemo
import com.assetboard.domain.AppClock
import com.assetboard.domain.Money
import com.assetboard.ui.overview.OverviewScreen
import com.assetboard.ui.theme.AssetBoardTheme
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
import java.time.Clock
import java.time.Instant

/** Behavioral tests for the Overview screen: hero allocation, folding groups, swipes, and cash breakdown. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class OverviewBehaviorTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(composeRule)
    private val compose get() = composeRule

    private val day = 24L * 3600 * 1000
    private val noop: () -> Unit = {}

    private fun demoContainer(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val repo = c.repository
        runBlocking(c.gate.bound()) {
            repo.seedDemo()
            val now = AppClock.millis()
            val start = now - 200 * day
            var l = repo.loadOnce()
            for (a in l.accounts) {
                val display = l.toDisplay(a.id, l.currentBalance(a.id))
                repo.updateBaseline(a.id, start, display - 3_000_00L.coerceAtMost(display), null)
            }
            l = repo.loadOnce()
            val byName = l.accounts.associateBy { it.name }
            for (i in 1..5) {
                val t = start + i * 36 * day
                val entries = l.stocktakeAccounts(t).map { a ->
                    val target = l.toDisplay(a.id, l.currentBalance(a.id))
                    val base = l.toDisplay(a.id, l.balanceAt(a.id, start) ?: 0)
                    StocktakeEntry(a.id, base + (target - base) * i / 6 + (i % 2) * 37_00L * (if (target > 0) 1 else 0))
                }
                repo.createSnapshot(t, entries)
            }
            repo.saveFlow(
                MoneyFlow(
                    newId(), FlowKind.BUY, byName.getValue("余额宝").id, byName.getValue("招商产业债券A").id,
                    2_000_00, fee = 3_00, at = now - 40 * day, createdAt = now,
                ),
            )
            repo.createSnapshot(now - 1000, repo.loadOnce().let { x ->
                x.stocktakeAccounts(now).map { a -> StocktakeEntry(a.id, x.toDisplay(a.id, x.currentBalance(a.id))) }
            })
        }
        return c
    }

    private fun show(container: AppContainer, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { content() }
            }
        }
        compose.waitUntil(10_000) { container.repository.ledger.value?.snapshots?.isNotEmpty() == true }
        compose.waitUntil(30_000) {
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
                .fetchSemanticsNodes().isEmpty()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    /** The shares ride on the hero beside the figure: a dot and a percentage per group, no ring. */
    @Test fun allocationSitsOnTheHero() {
        val c = demoContainer()
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNodeWithText("配置", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("资产配置").assertExists()
        val l = runBlocking { c.repository.loadOnce() }
        val groups = l.groups.filter { !it.isLiability }.map { g ->
            g.name to l.accounts.filter { it.groupId == g.id && it.includeInTotal && !it.isDisabled }
                .sumOf { maxOf(0L, l.toDisplay(it.id, l.currentBalance(it.id))) }
        }.filter { it.second > 0 }
        val top = groups.maxBy { it.second }
        val total = groups.sumOf { it.second }
        assertTrue(compose.onAllNodesWithText(top.first, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText(Money.percent(top.second, total), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** The compact legend still names every asset group; none is folded away behind 其他. */
    @Test fun everyAssetGroupIsNamedOnTheHero() {
        val c = demoContainer()
        val names = listOf("饮食", "出行", "学习", "礼物")
        runBlocking(c.gate.bound()) {
            names.forEachIndexed { i, name ->
                val group = c.repository.createGroup(name, false, i + 3)
                c.repository.createAccount(AccountDraft(group, "${name}账户"), AppClock.millis(), (i + 1) * 100_00L, null)
            }
        }
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        names.forEach { name ->
            assertTrue(
                "the hero should name $name",
                compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            )
        }
        assertTrue(
            "no group should be folded into 其他",
            compose.onAllNodesWithText("其他", useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    /** Groups start folded; one opens on tap, and the header opens them all. */
    @Test fun overviewGroupsFold() {
        val c = demoContainer()
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNodeWithText("农行①").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToKey("accounts")
        compose.mainClock.advanceTimeBy(1_500)
        // The group is named at the top in the hero legend too; the accounts card has the last one.
        compose.onAllNodesWithText("储蓄账户").onLast().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("农行①").assertExists()
        compose.onNodeWithText("全部展开").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("全部收起").assertExists()
    }

    /**
     * A right swipe on an account turns its pane into the amount field and saving writes a
     * valuation now; a left swipe on one with history disables it, with an undo.
     */
    @Test fun accountSwipes() {
        val c = demoContainer()
        val lastValuation = runBlocking { c.repository.loadOnce() }.valuations.maxOf { it.at }
        AppClock.clock = Clock.fixed(Instant.ofEpochMilli(lastValuation + 1_000), AppClock.clock.zone)
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNode(hasScrollAction()).performScrollToKey("accounts")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("全部展开").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("农行①").performTouchInput { down(center); repeat(6) { moveBy(Offset(30f, 0f)) }; repeat(4) { moveBy(Offset(220f, 0f)) }; up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("改余额").assertExists()
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement("123.45")
        input.assertTextContains("123.45")
        compose.onNodeWithContentDescription("保存").assertIsEnabled().performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        val saved = runBlocking { c.repository.loadOnce() }
        assertEquals(123_45L, saved.currentBalance(saved.accounts.single { it.name == "农行①" }.id))
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("改余额").assertDoesNotExist()

        // The clock by hand from here: waiting for idle would run the undo's time out at once.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("农行②").performTouchInput { down(center); repeat(6) { moveBy(Offset(-30f, 0f)) }; repeat(4) { moveBy(Offset(-220f, 0f)) }; up() }
        repeat(60) {
            if (compose.onAllNodes(hasText("撤销")).fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(20)
                compose.mainClock.advanceTimeByFrame()
            }
        }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        assertTrue(c.repository.ledger.value!!.accounts.first { it.name == "农行②" }.isDisabled)
        compose.onNodeWithText("撤销").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { compose.onAllNodesWithText("农行②").fetchSemanticsNodes().isNotEmpty() }
        val restored = runBlocking { c.repository.loadOnce() }
        assertFalse(restored.accounts.single { it.name == "农行②" }.isDisabled)
    }

    /** Tapping 可用现金 opens the cash account breakdown. */
    @Test fun overviewCashBreakdown() {
        val c = demoContainer()
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNodeWithText("可用现金").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("现金账户 · ", substring = true).assertExists()
    }
}
