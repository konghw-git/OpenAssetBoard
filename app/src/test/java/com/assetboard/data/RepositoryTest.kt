package com.assetboard.data

import android.app.Application
import com.assetboard.data.backup.BackupFile
import com.assetboard.data.backup.BackupManager
import com.assetboard.data.backup.RestoreEffects
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.assetboard.domain.LedgerException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RepositoryTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var repo: LedgerRepository
    private lateinit var gate: WriteGate
    private var now = 1_000_000L

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        gate = WriteGate(db, crashOnMissingEpoch = true)
        repo = LedgerRepository(db, gate, scope, clock = { now })
    }

    @After fun tearDown() {
        // The scope's queries end before the database closes, or they throw into the next test.
        runBlocking { withTimeoutOrNull(3_000) { scope.coroutineContext[Job]!!.cancelAndJoin() } }
        db.close()
    }

    private inline fun expectRule(block: () -> Unit) {
        try {
            block()
            fail("expected LedgerException")
        } catch (e: LedgerException) {
            // expected
        }
    }

    private fun backupManager() = BackupManager(
        context, db, SettingsStore(context), gate, DiaryRepository(db, gate), NoteRepository(db, gate, EditorRegistry()), EditorRegistry(),
        calendar = { com.assetboard.domain.calendar.WeekdaysOnly },
        effects = object : RestoreEffects { override suspend fun afterRestore(oldTodoIds: List<String>) {} },
        onRestored = {},
    )

    private suspend fun group(liability: Boolean = false) = repo.createGroup(if (liability) "负债" else "资产", liability, 0)

    @Test fun liabilityIsStoredNegativeAndShownPositive() = runBlocking(gate.bound()) {
        val g = group(liability = true)
        val id = repo.createAccount(AccountDraft(g, "校园贷款"), baselineAt = 0, baselineDisplay = 20_000_00, baselineCostDisplay = null)
        val l = repo.loadOnce()
        assertEquals(-20_000_00L, l.currentBalance(id))
        assertEquals(20_000_00L, l.toDisplay(id, l.currentBalance(id)))
        assertEquals(-20_000_00L, l.currentTotals().netWorth)
    }

    @Test fun anAccountKeepsTheIconItsOwnerPicked() = runBlocking(gate.bound()) {
        val g = group()
        val id = repo.createAccount(AccountDraft(g, "钱包", icon = "wallet"), 0, 100_00, null)
        assertEquals("wallet", repo.loadOnce().accountById[id]!!.icon)
        repo.updateAccount(id, AccountDraft(g, "钱包", icon = "savings"))
        assertEquals("savings", repo.loadOnce().accountById[id]!!.icon)
        // Clearing it goes back to following the name and institution.
        repo.updateAccount(id, AccountDraft(g, "钱包"))
        assertEquals(null, repo.loadOnce().accountById[id]!!.icon)
    }

    @Test fun case6_flowBeforeBaselineIsRejected() = runBlocking(gate.bound()) {
        val g = group()
        val cash = repo.createAccount(AccountDraft(g, "cash"), 0, 10_000_00, null)
        val fund = repo.createAccount(AccountDraft(g, "fund", kind = AccountKind.INVESTMENT), 100, 0, null)
        expectRule {
            repo.saveFlow(MoneyFlow(newId(), FlowKind.BUY, cash, fund, 1_000_00, at = 50, createdAt = 0))
        }
        repo.saveFlow(MoneyFlow(newId(), FlowKind.BUY, cash, fund, 1_000_00, at = 150, createdAt = 0))
        assertEquals(1, repo.loadOnce().flows.size)
    }

    @Test fun case10_backfilledStocktakeUsesThatDaysBalance() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "bank"), 0, 800_00, null)
        repo.addValuation(a, 200, 1_000_00, null)
        val l = repo.loadOnce()
        assertEquals(800_00L, l.balanceAt(a, 100))
        val sid = repo.createSnapshot(100, listOf(StocktakeEntry(a, l.balanceAt(a, 100)!!)))
        val after = repo.loadOnce()
        assertEquals(800_00L, after.snapshotTotals(sid).netWorth)
        assertEquals(1_000_00L, after.currentBalance(a))
    }

    @Test fun case11_existingStocktakeKeepsItsOwnAccountList() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val sid = repo.createSnapshot(10, listOf(StocktakeEntry(a, 100_00)))
        repo.createAccount(AccountDraft(g, "b"), 0, 500_00, null)
        val l = repo.loadOnce()
        assertEquals(1, l.itemsOf(sid).size)
        assertEquals(100_00L, l.snapshotTotals(sid).netWorth)
    }

    @Test fun stocktakeIsAnchoredAgainstLaterEditsElsewhere() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val vid = repo.addValuation(a, 5, 200_00, null)
        val sid = repo.createSnapshot(10, listOf(StocktakeEntry(a, 200_00)))
        repo.updateValuation(vid, 5, 999_00, null)
        assertEquals(200_00L, repo.loadOnce().snapshotTotals(sid).netWorth)
    }

    @Test fun case12_accountWithRecordsCannotBeDeleted() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val b = repo.createAccount(AccountDraft(g, "b"), 0, 0, null)
        repo.saveFlow(MoneyFlow(newId(), FlowKind.TRANSFER, a, b, 10_00, at = 5, createdAt = 0))
        assertFalse(repo.canDelete(a))
        expectRule { repo.deleteAccount(a) }
        val empty = repo.createAccount(AccountDraft(g, "empty"), 0, 0, null)
        assertTrue(repo.canDelete(empty))
        repo.deleteAccount(empty)
        assertEquals(2, repo.loadOnce().accounts.size)
    }

    @Test fun aDeletedAccountComesBackWithItsBaseline() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "钱包"), 0, 320_00, null)
        val gone = repo.deleteAccount(a)
        assertTrue(repo.loadOnce().accounts.isEmpty())
        repo.restoreAccount(gone)
        val l = repo.loadOnce()
        assertEquals(listOf("钱包"), l.accounts.map { it.name })
        assertEquals(320_00L, l.currentBalance(a))
        // Undoing twice does nothing more.
        repo.restoreAccount(gone)
        assertEquals(1, repo.loadOnce().accounts.size)
    }

    @Test fun case13_disablingDoesNotTouchHistory() = runBlocking(gate.bound()) {
        val g = group()
        val fund = repo.createAccount(AccountDraft(g, "fund", kind = AccountKind.INVESTMENT), 0, 10_000_00, null)
        val sid = repo.createSnapshot(10, listOf(StocktakeEntry(fund, 10_000_00)))
        val valuationsBefore = repo.loadOnce().valuations.size
        repo.setDisabled(fund, true)
        val l = repo.loadOnce()
        assertEquals(valuationsBefore, l.valuations.size)
        assertEquals(0L, l.currentTotals().netWorth)
        assertEquals(10_000_00L, l.snapshotTotals(sid).netWorth)
    }

    @Test fun stocktakeAtBaselineInstantAdoptsTheBaselineAndDeletingKeepsIt() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 50, 300_00, null)
        val sid = repo.createSnapshot(50, listOf(StocktakeEntry(a, 300_00)))
        assertEquals(1, repo.loadOnce().valuations.size)
        repo.deleteSnapshot(sid)
        val l = repo.loadOnce()
        assertEquals(1, l.valuations.size)
        assertEquals(300_00L, l.currentBalance(a))
    }

    @Test fun editingStocktakeDateMovesItsValuations() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val sid = repo.createSnapshot(10, listOf(StocktakeEntry(a, 150_00)))
        repo.updateSnapshot(sid, 20, listOf(StocktakeEntry(a, 160_00)))
        val l = repo.loadOnce()
        val v = l.valuations.single { it.snapshotId == sid }
        assertEquals(20L, v.at)
        assertEquals(160_00L, v.value)
        assertEquals(100_00L, l.balanceAt(a, 15))
    }

    @Test fun deletingStocktakeRemovesItsValuations() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val sid = repo.createSnapshot(10, listOf(StocktakeEntry(a, 150_00)))
        repo.deleteSnapshot(sid)
        val l = repo.loadOnce()
        assertTrue(l.snapshots.isEmpty())
        assertEquals(100_00L, l.currentBalance(a))
    }

    @Test fun groupWithAccountsCannotFlipLiability() = runBlocking(gate.bound()) {
        val g = group()
        repo.createAccount(AccountDraft(g, "a"), 0, 0, null)
        expectRule { repo.updateGroup(g, "x", true, 0) }
        expectRule { repo.deleteGroup(g) }
    }

    @Test fun accountsCannotCrossTheLiabilityLine() = runBlocking(gate.bound()) {
        val assets = group()
        val debts = group(liability = true)
        val a = repo.createAccount(AccountDraft(assets, "a"), 0, 0, null)
        expectRule { repo.updateAccount(a, AccountDraft(debts, "a")) }
    }

    @Test fun baselineMovesOnlyEarlier() = runBlocking(gate.bound()) {
        val g = group()
        val fund = repo.createAccount(AccountDraft(g, "fund", kind = AccountKind.INVESTMENT), 100, 1_200_00, 1_000_00)
        expectRule { repo.updateBaseline(fund, 200, 1_200_00, null) }
        repo.updateBaseline(fund, 50, 900_00, 900_00)
        val l = repo.loadOnce()
        val acc = l.accountById.getValue(fund)
        assertEquals(50L, acc.baselineAt)
        assertEquals(900_00L, acc.baselineCost)
        assertEquals(2, l.valuationsOf(fund).size)
        assertEquals(1_200_00L, l.currentBalance(fund))
    }

    @Test fun case14_restoreRejectsUnknownFormatAndKeepsData() = runBlocking(gate.bound()) {
        val g = group()
        repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val backup = backupManager()
        val json = backup.exportJson().replace("\"formatVersion\":${BackupManager.FORMAT_VERSION}", "\"formatVersion\":99")
        val file = File(context.cacheDir, "bad.json").apply { writeText(json) }
        expectRule { backup.restore(Uri.fromFile(file)) }
        assertEquals(1, repo.loadOnce().accounts.size)
    }

    @Test fun case15_failedRestoreRollsBack() = runBlocking(gate.bound()) {
        val g = group()
        repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val backup = backupManager()
        val codec = Json { encodeDefaults = true }
        val good = codec.decodeFromString(BackupFile.serializer(), backup.exportJson())
        val broken = good.copy(
            flows = listOf(MoneyFlow(newId(), FlowKind.TRANSFER, "missing", null, 1_00, at = 5, createdAt = 0)),
        )
        val file = File(context.cacheDir, "broken.json").apply { writeText(codec.encodeToString(BackupFile.serializer(), broken)) }
        try {
            backup.restore(Uri.fromFile(file))
            fail("restore should fail")
        } catch (e: Exception) {
            // expected: rule or foreign key violation
        }
        val l = repo.loadOnce()
        assertEquals(1, l.accounts.size)
        assertEquals("a", l.accounts.single().name)
    }

    @Test fun restoreRoundTrip() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        repo.createSnapshot(10, listOf(StocktakeEntry(a, 120_00)))
        val backup = backupManager()
        val file = File(context.cacheDir, "good.json").apply { writeText(backup.exportJson()) }
        repo.createAccount(AccountDraft(g, "later"), 0, 1_00, null)
        backup.restore(Uri.fromFile(file))
        val l = repo.loadOnce()
        assertEquals(listOf("a"), l.accounts.map { it.name })
        assertEquals(1, l.snapshots.size)
        assertEquals(120_00L, l.currentBalance(a))
    }

    @Test fun demoMatchesTheScreenshotTotals() = runBlocking(gate.bound()) {
        repo.seedDemo()
        val t = repo.loadOnce().currentTotals()
        assertEquals(38_482_13L, t.assets)
        assertEquals(-20_000_00L, t.liabilities)
        assertEquals(18_482_13L, t.netWorth)
    }

    private fun expense(from: String, amount: Long, at: Long, category: String? = "food") =
        MoneyFlow(newId(), FlowKind.EXPENSE, from, null, amount, at = at, createdAt = at, category = category)

    @Test fun spendingLowersTheBalanceAndEarningRaisesIt() = runBlocking(gate.bound()) {
        val cash = repo.createAccount(AccountDraft(group(), "钱包"), 0, 1_000_00, null)
        repo.saveFlow(expense(cash, 35_00, 100))
        repo.saveFlow(MoneyFlow(newId(), FlowKind.INCOME, null, cash, 500_00, at = 200, createdAt = 200, category = "salary"))
        val l = repo.loadOnce()
        assertEquals(1_465_00L, l.currentBalance(cash))
        assertEquals(listOf("food", "salary"), l.flows.sortedBy { it.at }.map { it.category })
    }

    @Test fun spendingOnACardRaisesItsDebt() = runBlocking(gate.bound()) {
        val card = repo.createAccount(AccountDraft(group(liability = true), "信用卡"), 0, 200_00, null)
        repo.saveFlow(expense(card, 50_00, 100))
        val l = repo.loadOnce()
        assertEquals(250_00L, l.toDisplay(card, l.currentBalance(card)))
    }

    @Test fun billsKeepTheirShape() = runBlocking(gate.bound()) {
        val g = group()
        val a = repo.createAccount(AccountDraft(g, "a"), 0, 100_00, null)
        val b = repo.createAccount(AccountDraft(g, "b"), 0, 100_00, null)
        // 支出 goes out of one account to nowhere, 收入 the other way; only they have a category.
        expectRule { repo.saveFlow(MoneyFlow(newId(), FlowKind.EXPENSE, a, b, 1_00, at = 100, createdAt = 0, category = "food")) }
        expectRule { repo.saveFlow(MoneyFlow(newId(), FlowKind.INCOME, a, null, 1_00, at = 100, createdAt = 0, category = "salary")) }
        expectRule { repo.saveFlow(MoneyFlow(newId(), FlowKind.TRANSFER, a, b, 1_00, at = 100, createdAt = 0, category = "food")) }
        expectRule { repo.saveFlow(MoneyFlow(newId(), FlowKind.EXPENSE, a, null, 2_00, fee = 1_00, at = 100, createdAt = 0, category = "food")) }
        assertEquals(0, repo.loadOnce().flows.size)
    }

    /** A stocktake has the last word: a bill dated before it is kept but leaves today's balance alone. */
    @Test fun aBillBeforeTheLatestBalanceRecordLeavesTheBalanceAlone() = runBlocking(gate.bound()) {
        val cash = repo.createAccount(AccountDraft(group(), "钱包"), 0, 1_000_00, null)
        repo.addValuation(cash, 500, 800_00, null)
        repo.saveFlow(expense(cash, 35_00, 300))
        repo.saveFlow(expense(cash, 10_00, 700))
        assertEquals(790_00L, repo.loadOnce().currentBalance(cash))
    }

    @Test fun cascadeDeletePreservesCounterpartBalancesAndSupportsFullUndo() = runBlocking(gate.bound()) {
        val g = group()
        val cash = repo.createAccount(AccountDraft(g, "招商银行"), 0, 10_000_00, null)
        val fund = repo.createAccount(AccountDraft(g, "沪深300", kind = AccountKind.INVESTMENT), 0, 0, 0)
        // Buy with fee on TO, buy with fee on FROM, sell with fee on FROM, plus an expense bill on cash.
        repo.saveFlow(MoneyFlow(newId(), FlowKind.BUY, cash, fund, 2_000_00, fee = 20_00, feeOn = FeeOn.TO, at = 10, createdAt = 10))
        repo.saveFlow(MoneyFlow(newId(), FlowKind.TRANSFER, cash, fund, 1_000_00, fee = 10_00, feeOn = FeeOn.FROM, at = 20, createdAt = 20))
        repo.saveFlow(MoneyFlow(newId(), FlowKind.SELL, fund, cash, 500_00, fee = 5_00, feeOn = FeeOn.FROM, at = 30, createdAt = 30))
        repo.saveFlow(expense(cash, 88_00, 40))
        val snapBoth = repo.createSnapshot(50, listOf(StocktakeEntry(cash, 7_412_00), StocktakeEntry(fund, 2_600_00)))
        repo.saveFlow(MoneyFlow(newId(), FlowKind.BUY, cash, fund, 300_00, fee = 3_00, feeOn = FeeOn.TO, at = 60, createdAt = 60))

        val before = repo.loadOnce()
        val fundBalanceBefore = before.currentBalance(fund)
        val fundInvestedBefore = before.netInvested(before.accountById.getValue(fund))

        now = 2_000_000L
        val deleted = repo.deleteAccountCascade(cash)

        val after = repo.loadOnce()
        assertEquals(listOf(fund), after.accounts.map { it.id })
        assertEquals(fundBalanceBefore, after.currentBalance(fund))
        assertEquals(fundInvestedBefore, after.netInvested(after.accountById.getValue(fund)))
        assertEquals(listOf(snapBoth), after.snapshots.map { it.id })

        // Export & restore validates all foreign-key and ledger invariants on the post-delete state.
        val bm = backupManager()
        val exported = bm.exportJson()
        val checkFile = File(context.cacheDir, "cascade-check.json").apply { writeText(exported) }
        assertEquals(1, bm.inspect(Uri.fromFile(checkFile)).accounts)

        // Full undo brings back the deleted account, its valuations, stocktake items and original flows.
        now = 3_000_000L
        repo.restoreAccount(deleted)
        val restored = repo.loadOnce()
        assertEquals(2, restored.accounts.size)
        assertEquals(before.currentBalance(cash), restored.currentBalance(cash))
        assertEquals(fundBalanceBefore, restored.currentBalance(fund))
        assertEquals(fundInvestedBefore, restored.netInvested(restored.accountById.getValue(fund)))
    }

    @Test fun groupWithAccountsCanMoveOrCascadeDelete() = runBlocking(gate.bound()) {
        val g1 = repo.createGroup("银行卡", false, 0)
        val g2 = repo.createGroup("零钱", false, 1)
        val a = repo.createAccount(AccountDraft(g1, "建行"), 0, 500_00, null)
        repo.deleteGroupWithAccounts(g1, moveToGroupId = g2)
        assertEquals(g2, repo.loadOnce().accountById.getValue(a).groupId)

        repo.deleteGroupWithAccounts(g2, moveToGroupId = null)
        assertTrue(repo.loadOnce().accounts.isEmpty())
        assertTrue(repo.loadOnce().groups.isEmpty())
    }
}
