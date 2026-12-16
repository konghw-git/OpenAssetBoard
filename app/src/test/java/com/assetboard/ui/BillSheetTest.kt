package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import androidx.room.withTransaction
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.Profile
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerException
import com.assetboard.ui.bill.BillScreen
import com.assetboard.ui.bill.BillViewModel
import com.assetboard.ui.overview.OverviewScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/** 记一笔 from the sheet: keys, category, 保存, 再记, and the overview pull that opens it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class BillSheetTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private lateinit var wallet: String

    private fun container(): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val g = c.repository.createGroup("储蓄", false, 0)
            wallet = c.repository.createAccount(AccountDraft(g, "钱包"), 0, 1_000_00, null)
        }
        return c
    }

    private fun press(vararg keys: String) = keys.forEach { compose.onNodeWithContentDescription(it).performClick() }

    private fun bills(c: AppContainer) = runBlocking { c.repository.loadOnce() }.flows.filter { it.kind.isBill }

    @Test fun launcherShortcutAcceptsFirstNumberAndKeepsItAsADraft() {
        val c = container()
        val request = mutableStateOf<OpenRequest?>(OpenRequest.Bill)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(request.value) { request.value = null } }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasContentDescription("8")).fetchSemanticsNodes().isNotEmpty() }
        press("8")
        compose.onNode(hasContentDescription("金额") and hasText("8")).assertExists()
        assertEquals(emptyList<MoneyFlow>(), bills(c))
    }

    @Test fun interruptedBillContinuesFromTheOtherPageAndSavesOnlyOnce() {
        val c = container()
        val overview = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    if (overview.value) OverviewScreen({}, {}, {}, {}, {}, {}) else BillScreen({}, {})
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("这个月还没有记账")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("记一笔").performClick()
        press("8", "3")
        compose.onNodeWithText("交通").performClick()
        compose.onNodeWithContentDescription("备注").performTextReplacement("往返车费")
        compose.runOnIdle { overview.value = true }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("记一笔")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("记一笔"))[0].performClick()
        compose.onNodeWithText("83").assertExists()
        compose.onNodeWithText("往返车费").assertExists()
        val save = compose.onNodeWithContentDescription("保存").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.runOnIdle { save(); save() }
        compose.waitUntil(5_000) { bills(c).isNotEmpty() }
        val bill = bills(c).single()
        assertEquals(8300L, bill.amount)
        assertEquals("transport", bill.category)
        assertEquals("往返车费", bill.note)
        compose.onAllNodes(hasText("记一笔"))[0].performClick()
        compose.onNodeWithContentDescription("备注").assertExists()
        compose.onNode(hasContentDescription("备注") and hasText("往返车费")).assertDoesNotExist()
        compose.onNodeWithText("已接续上次输入").assertDoesNotExist()
    }

    @Test fun editAndNewDraftsAreIndependentAndDiscardLeavesTheLedgerAlone() = runBlocking {
        val c = container()
        val at = AppClock.millis()
        val existing = MoneyFlow("previous", FlowKind.EXPENSE, wallet, null, 1200L, at = at, createdAt = at, category = "food")
        runBlocking(c.gate.bound()) { c.repository.saveFlow(existing) }
        val ledger = c.repository.loadOnce()
        val original = ledger.flows.single()
        val vm = BillViewModel(c)
        val day = AppClock.today()
        val create = vm.openEditor(ledger, null, day, wallet)
        create.update(create.form.copy(input = "3+", date = day.minusDays(1).toString()))
        val editing = vm.openEditor(ledger, original, day, null)
        assertEquals("12", editing.form.input)
        editing.update(editing.form.copy(input = "45", note = "编辑中的备注"))
        val otherPage = BillViewModel(c)
        val resumedEdit = otherPage.openEditor(ledger, original, day, null)
        assertEquals("编辑中的备注", resumedEdit.form.note)
        resumedEdit.discard()
        assertEquals("12", resumedEdit.form.input)
        assertEquals(false, otherPage.openEditor(ledger, original, day, null).resumed)
        val resumedNew = otherPage.openEditor(ledger, null, day, null)
        assertEquals(create.form, resumedNew.form)
        assertEquals(listOf(original), c.repository.loadOnce().flows)
    }

    @Test fun draftBelongsToItsProfileAndSurvivesOnlyCompatibleEpochs() = runBlocking {
        val c = container()
        val day = AppClock.today()
        val ledger = c.repository.loadOnce()
        val stale = BillViewModel(c).openEditor(ledger, null, day, null)
        stale.update(stale.form.copy(input = "99", note = "旧账本"))
        val separate = Profile("separate", "bill-other.db")
        val other = AppContainer(ApplicationProvider.getApplicationContext(), profile = separate, dbName = separate.dbFile)
        try {
            assertEquals(false, BillViewModel(other).openEditor(other.repository.loadOnce(), null, day, null).resumed)
        } finally {
            other.appScope.coroutineContext[Job]!!.cancelAndJoin()
            other.close()
        }
        suspend fun advance(replace: Boolean) {
            val next = c.db.withTransaction { c.gate.bumpEpochInTransaction(replacingLedger = replace) }
            c.gate.epochCommitted(next)
        }
        advance(false)
        assertEquals("99", BillViewModel(c).openEditor(ledger, null, day, null).form.input)
        advance(true)
        stale.update(stale.form.copy(note = "过期页面"))
        assertEquals(false, BillViewModel(c).openEditor(ledger, null, day, null).resumed)
    }

    @Test fun retryAndStaleEditCannotReplaceACommittedBill() {
        val c = container()
        runBlocking(c.gate.bound()) {
            val now = AppClock.millis()
            val bill = MoneyFlow("stable-id", FlowKind.EXPENSE, wallet, null, 1000L, at = now, createdAt = now)
            c.repository.saveBill(bill, null)
            val before = c.repository.loadOnce().flows.single()
            assertEquals(true, runCatching { c.repository.saveBill(bill, null) }.exceptionOrNull() is LedgerException)
            c.repository.saveBill(before.copy(amount = 1850L), before)
            assertEquals(true, runCatching { c.repository.saveBill(before.copy(amount = 2000L), before) }.exceptionOrNull() is LedgerException)
            assertEquals(1850L, c.repository.loadOnce().flows.single().amount)
        }
    }

    @Test fun categoryFilterUpdatesTheVisibleDayTotal() {
        val c = container()
        val at = AppClock.millis()
        runBlocking(c.gate.bound()) {
            for ((category, amount) in listOf("food" to 3_000L, "transport" to 2_000L)) {
                c.repository.saveFlow(MoneyFlow(category, FlowKind.EXPENSE, wallet, null, amount, at = at, createdAt = at, category = category, note = category))
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) { AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { BillScreen({}, {}) } }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("餐饮")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("餐饮").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("food"))
        compose.onNodeWithText("支 30.00").assertExists()
    }

    @Test fun monthPickerJumpsStraightToAnOlderBill() {
        val c = container()
        val month = YearMonth.from(AppClock.today())
        val old = month.minusMonths(18)
        val at = old.atDay(12).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        runBlocking(c.gate.bound()) {
            c.repository.saveFlow(MoneyFlow("older", FlowKind.EXPENSE, wallet, null, 800L, at = at, createdAt = at, category = "food"))
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) { AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { BillScreen({}, {}) } }
        }
        val current = "${month.year}年${month.monthValue}月"
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(current)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(current).performClick()
        compose.onNodeWithText("${old.year}年${old.monthValue}月").performClick()
        compose.onNodeWithText("${old.monthValue}月支出").assertExists()
        compose.onNodeWithText("跳转月份").assertDoesNotExist()
    }

    @Test fun recordingFromLastMonthKeepsTheBillInThatMonth() {
        val c = container()
        val lastMonth = YearMonth.from(AppClock.today()).minusMonths(1)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) { AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { BillScreen({}, {}) } }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("这个月还没有记账")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("上个月").performClick()
        compose.onNodeWithContentDescription("记一笔").performClick()
        press("1")
        compose.onNodeWithContentDescription("保存").performClick()
        compose.waitUntil(5_000) { bills(c).isNotEmpty() }
        assertEquals(lastMonth.atEndOfMonth(), Dates.localDate(bills(c).single().at))
    }

    @Test fun anAmountAndACategoryAreABill() {
        val c = container()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) { AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { BillScreen({}, {}) } }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("这个月还没有记账")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("记一笔").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("交通")).fetchSemanticsNodes().isNotEmpty() }
        press("2", "0", "+", "1", "5", ".", "5")
        compose.onNodeWithText("交通").performClick()
        // The clock stands still from here, or waiting would run the undo's few seconds out at once.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("保存").performClick()
        repeat(400) {
            if (bills(c).size == 1 && compose.onAllNodes(hasText("撤销")).fetchSemanticsNodes().isNotEmpty()) return@repeat
            compose.mainClock.advanceTimeBy(16)
            Thread.sleep(5)
        }
        val b = bills(c).single()
        assertEquals(FlowKind.EXPENSE, b.kind)
        assertEquals(35_50L, b.amount)
        assertEquals("transport", b.category)
        assertEquals(wallet, b.fromAccountId)
        assertEquals(964_50L, runBlocking { c.repository.loadOnce() }.currentBalance(wallet))
        // 撤销 takes it back, and the balance with it.
        compose.onNode(hasText("已记一笔", substring = true)).assertExists()
        compose.onNodeWithText("撤销").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000) { bills(c).isEmpty() }
        assertEquals(1_000_00L, runBlocking { c.repository.loadOnce() }.currentBalance(wallet))
    }

    @Test fun againSavesAndStaysOpenForTheNext() {
        val c = container()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) { AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { BillScreen({}, {}) } }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("这个月还没有记账")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("记一笔").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("收入")).fetchSemanticsNodes().isNotEmpty() }
        press("1", "2")
        compose.onNodeWithContentDescription("再记").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("已记 1 笔")).fetchSemanticsNodes().isNotEmpty() }
        // Nothing typed yet: 保存 does not save an empty bill.
        compose.onNodeWithContentDescription("保存").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, bills(c).size)
        compose.onNodeWithTag(com.assetboard.ui.bill.KIND_TAG).performTouchInput { click(Offset(width * 0.75f, centerY)) }
        press("8", "0", "0", "0")
        compose.onNodeWithContentDescription("保存").performClick()
        compose.waitUntil(5_000) { bills(c).size == 2 }
        assertEquals(listOf(FlowKind.EXPENSE to 12_00L, FlowKind.INCOME to 8_000_00L), bills(c).sortedBy { it.amount }.map { it.kind to it.amount })
        assertEquals(1_000_00L - 12_00L + 8_000_00L, runBlocking { c.repository.loadOnce() }.currentBalance(wallet))
    }

    /** Pulling the assets list down past its top is 记一笔; the hint says so while armed. 新建账户 stays in the header. */
    @Test fun overviewPullRecordsABill() {
        val c = container()
        var added = 0
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { OverviewScreen({}, {}, {}, {}, {}, { added++ }) }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(hasScrollAction()).performTouchInput { down(center); moveBy(Offset(0f, 40f)); repeat(6) { moveBy(Offset(0f, 100f)) } }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("松手记一笔").assertExists()
        compose.onNode(hasScrollAction()).performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("再记").assertExists()
        compose.onNodeWithText("交通").performClick().assertIsSelected()
        press("2", "8")
        compose.mainClock.advanceTimeBy(500)
        compose.onNode(hasContentDescription("金额") and hasText("28")).assertExists()
        assertEquals("pull opened the new account page $added times", 0, added)
    }
}
