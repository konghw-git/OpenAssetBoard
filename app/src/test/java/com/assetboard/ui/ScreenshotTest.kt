package com.assetboard.ui

import com.assetboard.domain.AppClock
import com.assetboard.PinnedClock
import com.assetboard.ui.theme.AppTheme
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.ThemeMode
import com.assetboard.data.newId
import com.assetboard.data.seedDemo
import com.assetboard.domain.Money
import com.assetboard.ui.account.AccountDetailScreen
import com.assetboard.ui.account.AccountEditScreen
import com.assetboard.ui.overview.OverviewScreen
import com.assetboard.ui.record.FlowEditScreen
import com.assetboard.ui.settings.SettingsScreen
import com.assetboard.ui.sync.AccountScreen
import com.assetboard.ui.stocktake.StocktakeScreen
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.trend.TrendScreen
import com.assetboard.ui.health.FoodScreen
import com.assetboard.ui.health.HealthScreen
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodUnit
import com.assetboard.domain.health.Energy
import com.assetboard.data.MeasurementDraft
import com.assetboard.data.Sex
import java.time.LocalDate
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the main screens with realistic data into screenshots/ (the baselines the tests are checked against).
 * Not an assertion suite: run with `./gradlew testDebugUnitTest --tests '*ScreenshotTest*'`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class ScreenshotTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(composeRule)
    private val compose get() = composeRule

    private val day = 24L * 3600 * 1000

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
            // Five monthly stocktakes drifting toward today's balances.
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

    /** [show], then the page (or its sheet) as the baseline [name]. */
    private fun shot(name: String, container: AppContainer, dark: Boolean = false, sheet: Boolean = false, until: () -> Boolean = { true }, content: @Composable () -> Unit) {
        show(container, dark, sheet, until, content)
        (if (sheet) compose.onAllNodes(isRoot()).onLast() else compose.onRoot()).captureRoboImage("screenshots/$name.png", roborazziOptions = SHOT_OPTIONS)
    }

    /**
     * The page loaded and settled, not captured: a test that goes on to interact starts here, since
     * its first frame is the page's own baseline already.
     */
    private fun show(container: AppContainer, dark: Boolean = false, sheet: Boolean = false, until: () -> Boolean = { true }, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                AssetBoardTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, upIsRed = true) { content() }
            }
        }
        compose.waitUntil(10_000) { container.repository.ledger.value?.snapshots?.isNotEmpty() == true }
        // Food and health load independently of the ledger. Never accept their loading spinner
        // as a page screenshot, even when the test clock has already advanced its animations.
        compose.waitUntil(30_000) {
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
                .fetchSemanticsNodes().isEmpty()
        }
        // The ledger may be ready before the page's independent repository emits its data.
        compose.waitUntil(30_000, until)
        // A sheet is a window of its own, attached a moment after the page: wait for it, then take it.
        if (sheet) compose.waitUntil(10_000) { compose.onAllNodes(isRoot()).fetchSemanticsNodes().size > 1 }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private val noop: () -> Unit = {}

    /**
     * 40 ms on and one frame drawn, not kept: Robolectric draws only when something captures, and
     * an animation starts on the first frame drawn after the tap. That frame still shows the page as
     * it was, the page's own baseline; the frames after it show the switch.
     */
    private fun firstFrame() {
        compose.mainClock.advanceTimeBy(40)
        compose.onRoot().captureToImage()
    }

    @Test fun overview() {
        val c = demoContainer()
        shot("01-overview", c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
    }

    /** The shares ride on the hero beside the figure: a dot and a percentage per group, no ring. */
    @Test fun allocationSitsOnTheHero() {
        val c = demoContainer()
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        // The ring's centre label went with the separate card; the legend is named directly on the hero.
        compose.onNodeWithText("配置", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("资产配置").assertExists()
        // The largest group is named with its share without scrolling, and nothing else is needed
        // to read the rest: their percentages follow it at the top of the page.
        val l = runBlocking { c.repository.loadOnce() }
        val groups = l.groups.filter { !it.isLiability }.map { g ->
            g.name to l.accounts.filter { it.groupId == g.id && it.includeInTotal && !it.isDisabled }
                .sumOf { maxOf(0L, l.toDisplay(it.id, l.currentBalance(it.id))) }
        }.filter { it.second > 0 }
        val top = groups.maxBy { it.second }
        val total = groups.sumOf { it.second }
        assert(compose.onAllNodesWithText(top.first, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assert(compose.onAllNodesWithText(Money.percent(top.second, total), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** The compact legend still names every asset group; none is folded away behind 其他. */
    @Test fun everyAssetGroupIsNamedOnTheHero() {
        val c = demoContainer()
        val names = listOf("饮食", "出行", "学习", "礼物")
        runBlocking(c.gate.bound()) {
            names.forEachIndexed { i, name ->
                val group = c.repository.createGroup(name, false, i + 3)
                c.repository.createAccount(com.assetboard.data.AccountDraft(group, "${name}账户"), AppClock.millis(), (i + 1) * 100_00L, null)
            }
        }
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        names.forEach { name ->
            assert(compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                "the hero should name $name"
            }
        }
        assert(compose.onAllNodesWithText("其他", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            "no group should be folded into 其他"
        }
    }

    /** Groups start folded; one opens on tap, and the header opens them all. */
    @Test fun overviewGroupsFold() {
        val c = demoContainer()
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNodeWithText("农行①").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToKey("accounts")
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/01c-overview-accounts.png", roborazziOptions = SHOT_OPTIONS)
        // The group is named at the top in the hero legend too; the accounts card has the last one.
        compose.onAllNodesWithText("储蓄账户").onLast().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("农行①").assertExists()
        compose.onNodeWithText("全部展开").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("全部收起").assertExists()
        compose.onRoot().captureRoboImage("screenshots/01d-overview-accounts-open.png", roborazziOptions = SHOT_OPTIONS)
    }

    /**
     * A right swipe on an account turns its pane into the amount field and saving writes a
     * valuation now; a left swipe on one with history disables it, with an undo.
     */
    @Test fun accountSwipes() {
        val c = demoContainer()
        // Moving a baseline back keeps its original valuation. Give the edit its own later
        // timestamp on both the test thread and the activity thread.
        val lastValuation = runBlocking { c.repository.loadOnce() }.valuations.maxOf { it.at }
        AppClock.clock = java.time.Clock.fixed(java.time.Instant.ofEpochMilli(lastValuation + 1_000), AppClock.clock.zone)
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNode(hasScrollAction()).performScrollToKey("accounts")
        compose.mainClock.advanceTimeBy(1_000)
        // Its click action rather than a touch: a touch leaves a ripple that the hand-run clock
        // below sometimes still shows in 01h and sometimes not.
        compose.onNodeWithText("全部展开").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("农行①").performTouchInput { down(center); repeat(6) { moveBy(Offset(30f, 0f)) }; repeat(4) { moveBy(Offset(220f, 0f)) }; up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("改余额").assertExists()
        compose.onRoot().captureRoboImage("screenshots/01g-account-edit-inline.png", roborazziOptions = SHOT_OPTIONS)
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement("123.45")
        input.assertTextContains("123.45")
        compose.onNodeWithContentDescription("保存").assertIsEnabled().performClick()
        // The editor closes from the success callback, after the Room transaction commits.
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        val saved = runBlocking { c.repository.loadOnce() }
        org.junit.Assert.assertEquals(123_45L, saved.currentBalance(saved.accounts.single { it.name == "农行①" }.id))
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
        assert(c.repository.ledger.value!!.accounts.first { it.name == "农行②" }.isDisabled)
        compose.onRoot().captureRoboImage("screenshots/01h-account-disabled-undo.png", roborazziOptions = SHOT_OPTIONS)
        compose.onNodeWithText("撤销").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { compose.onAllNodesWithText("农行②").fetchSemanticsNodes().isNotEmpty() }
        val restored = runBlocking { c.repository.loadOnce() }
        org.junit.Assert.assertFalse(restored.accounts.single { it.name == "农行②" }.isDisabled)
    }

    /** Pulling the assets list down past its top is 记一笔; the hint says so while armed. 新建账户 stays in the header. */
    @Test fun overviewPullRecordsABill() {
        val c = demoContainer()
        var added = 0
        show(c) { OverviewScreen({}, noop, {}, noop, noop, { added++ }) }
        compose.onNode(hasScrollAction()).performTouchInput { down(center); moveBy(Offset(0f, 40f)); repeat(6) { moveBy(Offset(0f, 100f)) } }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("松手记一笔").assertExists()
        compose.onRoot().captureRoboImage("screenshots/01i-overview-pull-armed.png", roborazziOptions = SHOT_OPTIONS)
        compose.onNode(hasScrollAction()).performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("再记").assertExists()
        compose.onNodeWithText("交通").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("2").performClick()
        compose.onNodeWithContentDescription("8").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("screenshots/01m-bill-entry.png", roborazziOptions = SHOT_OPTIONS)
        assert(added == 0) { "pull opened the new account page $added times" }
    }

    /** The scroll bar on the right edge, while the list moves. */
    @Test fun overviewScrollBar() {
        val c = demoContainer()
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.mainClock.autoAdvance = false
        compose.onNode(hasScrollAction()).performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, -60f)) } }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        compose.onRoot().captureRoboImage("screenshots/01j-overview-scrollbar.png", roborazziOptions = SHOT_OPTIONS)
        compose.onNode(hasScrollAction()).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
    }

    @Test fun overviewGoal() {
        val c = demoContainer()
        runBlocking(c.gate.bound()) { c.goal.set(c.repository.loadOnce().currentTotals().netWorth * 5 / 2) }
        shot("01f-overview-goal", c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
    }

    @Test fun overviewDark() {
        val c = withHealth(demoContainer())
        runBlocking(c.gate.bound()) { c.goal.set(c.repository.loadOnce().currentTotals().netWorth * 5 / 2) }
        shot("02-overview-dark", c, dark = true) { OverviewScreen({}, noop, {}, noop, noop, {}) }
    }

    @Config(qualifiers = "w850dp-h900dp-xhdpi")
    @Test fun overviewUnfolded() {
        val c = withHealth(demoContainer())
        shot("03-overview-unfolded", c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
    }

    /** Every seeded account's tile, light and dark, to check that no two look alike. */
    @Test fun accountIcons() = accountIcons(dark = false)

    @Test fun accountIconsDark() = accountIcons(dark = true)

    private fun accountIcons(dark: Boolean) {
        val c = demoContainer()
        run {
            shot(if (dark) "04b-account-icons-dark" else "04a-account-icons", c, dark) {
                val l = c.repository.ledger.collectAsState().value
                androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.padding(16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
                    ) {
                        l?.accounts.orEmpty().forEach { a ->
                            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.width(80.dp)) {
                                com.assetboard.ui.components.AccountAvatar(a, AppTheme.extra.group(l!!.groupById[a.groupId]?.colorIndex ?: 0), size = 48.dp)
                                androidx.compose.material3.Text(a.name, maxLines = 1, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun stocktake() {
        val c = demoContainer()
        shot("04-stocktake", c) { StocktakeScreen(snapshotId = null, onBack = noop) }
    }

    @Test fun stocktakeDark() {
        val c = demoContainer()
        shot("04b-stocktake-dark", c, dark = true) { StocktakeScreen(snapshotId = null, onBack = noop) }
    }

    @Test fun trend() {
        val c = demoContainer()
        shot("05-trend", c) { TrendScreen(noop, {}, noop) }
        compose.onNode(hasScrollAction()).performScrollToIndex(2)
        compose.onNodeWithContentDescription("下一次盘点").assertIsNotEnabled()
        compose.onNodeWithContentDescription("上一次盘点").performClick()
        compose.onNodeWithContentDescription("下一次盘点").assertIsEnabled().performClick().assertIsNotEnabled()
    }

    /** Mid-switch from 1年 to 3月: the thumb sliding and the line morphing, its ticks never stacked. */
    @Test fun trendSwitchMidway() {
        val c = demoContainer()
        show(c) { TrendScreen(noop, {}, noop) }
        compose.mainClock.autoAdvance = false
        compose.onNode(hasText("3月") and hasClickAction()).performClick()
        firstFrame()
        for (ms in listOf(80, 160)) {
            compose.mainClock.advanceTimeBy(if (ms == 160) 80 else 40)
            compose.onRoot().captureRoboImage("screenshots/05d-trend-switch-${ms}ms.png", roborazziOptions = SHOT_OPTIONS)
        }
        compose.mainClock.autoAdvance = true
    }

    @Test fun trendLower() {
        val c = demoContainer()
        show(c) { TrendScreen(noop, {}, noop) }
        // Items: headline, range, net worth chart, assets and debts, change.
        compose.onNode(hasScrollAction()).performScrollToIndex(3)
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/05b-trend-balance.png", roborazziOptions = SHOT_OPTIONS)
        compose.onNode(hasScrollAction()).performScrollToIndex(4)
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/05c-trend-change.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun investmentDetail() {
        val c = demoContainer()
        val id = runBlocking { c.repository.loadOnce().accounts.first { it.name == "招商产业债券A" }.id }
        shot("06-account-investment", c) { AccountDetailScreen(id, noop, noop, noop, {}, {}, {}, {}) }
    }

    @Test fun cashDetail() {
        val c = demoContainer()
        val id = runBlocking { c.repository.loadOnce().accounts.first { it.name == "微信钱包" }.id }
        shot("07-account-cash", c) { AccountDetailScreen(id, noop, noop, noop, {}, {}, {}, {}) }
    }

    @Test fun accountEdit() {
        val c = demoContainer()
        val id = runBlocking { c.repository.loadOnce().accounts.first { it.name == "农行②" }.id }
        shot("08-account-edit", c) { AccountEditScreen(id, null, noop, {}, noop, {}) }
    }

    /** A new account can wear any icon in the picker, and it is stored with the account. */
    @Test fun newAccountPicksAnIcon() {
        val c = demoContainer()
        val group = runBlocking { c.repository.loadOnce().groups.first { !it.isLiability }.id }
        val created = androidx.compose.runtime.mutableStateOf<String?>(null)
        show(c) {
            if (created.value == null) AccountEditScreen(null, group, noop, { created.value = it }, noop, {})
            else androidx.compose.material3.Text("已创建账户")
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("图标").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("图标").performClick()
        compose.onNodeWithContentDescription("钱包").performClick()
        assert(compose.onNodeWithContentDescription("钱包").fetchSemanticsNode().config[SemanticsProperties.Selected])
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
        org.junit.Assert.assertEquals("测试钱包", ledger.accountById.getValue(id).name)
        org.junit.Assert.assertEquals("wallet", ledger.accountById.getValue(id).icon)
        org.junit.Assert.assertEquals(10_000L, ledger.currentBalance(id))
    }

    @Test fun flowEdit() {
        val c = demoContainer()
        val id = runBlocking { c.repository.loadOnce().accounts.first { it.name == "招商产业债券A" }.id }
        shot("09-flow-buy", c) { FlowEditScreen(id, null, "BUY", noop) }
        compose.onNodeWithText("流水类型").performClick()
        compose.onNodeWithText("赎回").performClick()
        compose.onNodeWithText("记一笔赎回").assertExists()
    }

    @Test fun settings() {
        val c = demoContainer()
        shot("10-settings", c) { SettingsScreen(noop, noop) }
    }

    @Test fun syncAccount() {
        val c = demoContainer()
        shot("90-sync-account", c) { AccountScreen(onBack = noop) }
    }

    /**
     * About three months of weigh-ins toward today's 92.1 kg: most mornings, body fat on most of
     * them, and two trips with nothing recorded at all.
     */
    private fun withHealth(c: AppContainer, profile: Boolean = true): AppContainer {
        runBlocking(c.gate.bound()) {
            if (profile) c.health.saveProfile(Sex.MALE, LocalDate.of(2001, 8, 2), 1820, null)
            val today = AppClock.today()
            for (i in 90 downTo 0) {
                if (i in 40..49 || i in 12..15 || i % 5 == 3) continue
                val g = 92_100L + i * 32L + ((i * 37) % 7 - 3) * 120L
                val fat = if (i % 3 == 1) null else 2_580 + i * 4 + ((i * 13) % 5 - 2) * 10
                c.health.save(MeasurementDraft(null, today.minusDays(i.toLong()), g, fat, null))
            }
        }
        return c
    }

    @Test fun health() {
        val c = withHealth(demoContainer())
        shot("11-health", c) { HealthScreen(noop) }
    }

    @Test fun healthLower() {
        val c = withHealth(demoContainer())
        show(c) { HealthScreen(noop) }
        // Items: hero, selectors, trend, figures, target, body type, records.
        compose.onNode(hasScrollAction()).performScrollToIndex(3)
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/11b-health-figures.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun healthBodyFat() {
        val c = withHealth(demoContainer())
        show(c) { HealthScreen(noop) }
        compose.onNode(hasText("体脂率") and hasClickAction()).performClick()
        compose.onNode(hasText("全部") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/11d-health-bodyfat.png", roborazziOptions = SHOT_OPTIONS)
    }

    /** Mid-switch frames: the thumb on its way and the weight line morphing into body fat. */
    @Test fun healthSwitchMidway() {
        val c = withHealth(demoContainer())
        show(c, until = {
            compose.onAllNodes(hasText("体脂率") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }) { HealthScreen(noop) }
        compose.mainClock.autoAdvance = false
        compose.onNode(hasText("体脂率") and hasClickAction()).performClick()
        firstFrame()
        for (ms in listOf(80, 120, 160, 200, 260)) {
            compose.mainClock.advanceTimeBy(if (ms == 260) 60 else 40)
            compose.onRoot().captureRoboImage("screenshots/11e-health-switch-${ms}ms.png", roborazziOptions = SHOT_OPTIONS)
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage("screenshots/11g-health-switch-done.png", roborazziOptions = SHOT_OPTIONS)
        compose.mainClock.autoAdvance = true
    }

    @Test fun healthDark() {
        val c = withHealth(demoContainer())
        shot("12-health-dark", c, dark = true) { HealthScreen(noop) }
    }

    @Test fun healthEdit() {
        val c = withHealth(demoContainer())
        shot("13-health-edit", c, sheet = true) { HealthScreen(noop, startRecording = true) }
    }

    /** No profile yet: weight only, and the first visit asks for the profile. */
    @Test fun healthWithoutProfile() {
        val c = withHealth(demoContainer(), profile = false)
        shot("14-health-profile", c, sheet = true) { HealthScreen(noop) }
    }

    /** A single weigh-in has no line yet: the tile shows a dashed level ending in that day's dot. */
    @Test fun overviewOneWeighIn() {
        val c = demoContainer()
        runBlocking(c.gate.bound()) {
            c.health.saveProfile(Sex.MALE, LocalDate.of(2001, 8, 2), 1820, null)
            c.health.save(MeasurementDraft(null, AppClock.today(), 92_100, null, null))
        }
        showOverviewHealthTiles(c, "01e-overview-one-weigh-in")
    }

    private fun showOverviewHealthTiles(c: AppContainer, name: String) {
        show(c) { OverviewScreen({}, noop, {}, noop, noop, {}) }
        compose.onNode(hasScrollAction()).performScrollToKey("tiles")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("BMI ", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/$name.png", roborazziOptions = SHOT_OPTIONS)
    }

    /** A week of eating: labels and portions most days, one day not recorded at all. */
    private fun withFood(c: AppContainer): AppContainer {
        runBlocking(c.gate.bound()) {
            val today = AppClock.today()
            // Entries are stamped with the clock; two in one millisecond would swap places in
            // 最近吃过 from one run to the next.
            suspend fun label(d: LocalDate, name: String, per: Int, amount: Int, unit: FoodUnit, cal: Long, p: Long, f: Long, carb: Long, na: Long?, kj: Boolean = true) =
                c.food.save(FoodDraft(null, d, name, per, amount, unit, cal, kj, p, f, carb, na)).also { Thread.sleep(2) }
            suspend fun portion(d: LocalDate, name: String, cal: Long) = c.food.save(FoodDraft(null, d, name, null, null, null, cal, false, null, null, null, null)).also { Thread.sleep(2) }
            for (i in 6 downTo 0) {
                if (i == 4) continue
                val d = today.minusDays(i.toLong())
                label(d, "燕麦奶", 100, 500, FoodUnit.ML, 40_870, 600, 1_600, 6_000, 40)
                label(d, "全麦面包", 100, 80, FoodUnit.G, 250_960, 11_200, 4_100, 47_000, 380)
                portion(d, "午饭 · 鸡胸肉沙拉", 520_000L + i * 35_000L)
                if (i != 0) portion(d, "晚饭", 610_000L + (i % 3) * 90_000L)
                // Two eggs: one portion's numbers, counted.
                if (i == 1) c.food.save(FoodDraft(null, d, "水煮蛋", Energy.SERVING_PER, 4, FoodUnit.SERVING, 70_000, false, 6_500, 5_000, 600, 70))
            }
            label(today, "希腊酸奶", 100, 150, FoodUnit.G, 97_000, 9_000, 4_000, 6_200, 45, kj = false)
        }
        return c
    }

    @Test fun food() {
        val c = withFood(withHealth(demoContainer()))
        shot("15-food", c) { FoodScreen(noop) }
        compose.onNode(hasScrollAction()).performScrollToIndex(3)
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("screenshots/15b-food-week.png", roborazziOptions = SHOT_OPTIONS)
    }

    @Test fun foodDark() {
        val c = withFood(withHealth(demoContainer()))
        shot("15c-food-dark", c, dark = true) { FoodScreen(noop) }
    }

    /** Picking something eaten before fills the label in; the result works itself out. */
    @Test fun foodEdit() {
        val c = withFood(withHealth(demoContainer()))
        shot("16-food-edit", c, sheet = true) { FoodScreen(noop, startRecording = true) }
        // A cell of the recent grid: the name over its kcal.
        compose.onNode(hasText("希腊酸奶") and hasClickAction() and hasText("kcal", substring = true)).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(hasSetTextAction() and hasText("希腊酸奶")).assertExists()
        // The sheet is a window of its own; capture it rather than the page under it.
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("screenshots/16b-food-edit-filled.png", roborazziOptions = SHOT_OPTIONS)
    }

    /** Most food has no label: a guessed kcal is all it takes, every other number stays empty. */
    @Test fun foodQuickEstimate() {
        val c = withHealth(demoContainer())
        shot("16d-food-quick-open", c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("350")
        compose.mainClock.advanceTimeBy(500)
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("screenshots/16d-food-quick.png", roborazziOptions = SHOT_OPTIONS)
        compose.onNode(hasText("保存 · 350 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        val e = runBlocking { c.food.onDate(AppClock.today()) }.single()
        org.junit.Assert.assertEquals(350_000L, e.energyCal)
        org.junit.Assert.assertNull(e.per)
        org.junit.Assert.assertNull(e.proteinMg)
        org.junit.Assert.assertNull(e.name)
    }

    @Test fun pastedDecimalInFoodKeepsItsValue() {
        val c = withHealth(demoContainer())
        show(c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("40,5")
        compose.onNode(hasText("保存 · 41 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        org.junit.Assert.assertEquals(40_500L, runBlocking { c.food.onDate(AppClock.today()) }.single().energyCal)
    }

    /** 水煮蛋 × 2: one portion's kcal and a tap on +; the nutrients open and fold again. */
    @Test fun foodServings() {
        val c = withHealth(demoContainer())
        show(c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("70")
        compose.onNode(hasContentDescription("多一份") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction() and hasText("每份热量 kcal")).assertExists()
        compose.onNode(hasText("营养素") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNode(hasSetTextAction() and hasText("蛋白质 g")).performTextInput("6.5")
        compose.mainClock.advanceTimeBy(500)
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("screenshots/16e-food-servings.png", roborazziOptions = SHOT_OPTIONS)
        compose.onNode(hasText("营养素") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNode(hasSetTextAction() and hasText("蛋白质 g")).assertDoesNotExist()
        compose.onNode(hasText("已填 1 项")).assertExists()
        compose.onNode(hasText("保存 · 140 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        val e = runBlocking { c.food.onDate(AppClock.today()) }.single()
        org.junit.Assert.assertEquals(FoodUnit.SERVING, e.unit)
        org.junit.Assert.assertEquals(4, e.amount)
        org.junit.Assert.assertEquals(70_000L, e.energyCal)
        org.junit.Assert.assertEquals(140_000L, Energy.energyOf(e))
        org.junit.Assert.assertEquals(13_000L, Energy.proteinOf(e))
    }

    /** No profile: the food page still records, and asks for the profile for the burn. */
    @Test fun foodWithoutProfile() {
        val c = withFood(demoContainer())
        shot("16c-food-no-profile", c, until = {
            compose.onAllNodes(hasText("填写健康档案后估算基础代谢")).fetchSemanticsNodes().isNotEmpty()
        }) { FoodScreen(noop) }
    }

    @Test fun overviewCashAndHealth() {
        val c = withFood(withHealth(demoContainer()))
        showOverviewHealthTiles(c, "01a-overview-health")
        compose.onNode(hasScrollAction()).performScrollToIndex(0)
        compose.onNodeWithText("可用现金").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("现金账户 · ", substring = true).assertExists()
        compose.onRoot().captureRoboImage("screenshots/01b-overview-cash.png", roborazziOptions = SHOT_OPTIONS)
    }
}
