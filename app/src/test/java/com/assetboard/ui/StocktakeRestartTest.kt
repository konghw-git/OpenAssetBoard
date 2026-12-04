package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.PinnedClock
import com.assetboard.data.AccountDraft
import com.assetboard.data.AppDatabase
import com.assetboard.data.Valuation
import com.assetboard.data.backup.BackupFile
import com.assetboard.domain.AppClock
import com.assetboard.ui.stocktake.StocktakeViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Before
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
import java.time.Clock

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StocktakeRestartTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(compose)
    private lateinit var c: AppContainer

    @Before fun fixLedgerInstant() {
        // The test and activity threads must see the same as-of date across process restarts.
        // A host clock correction can otherwise move the form before the account's baseline.
        val clock = AppClock.clock
        AppClock.clock = Clock.fixed(clock.instant(), clock.zone)
    }

    private fun open() {
        c = AppContainer(ApplicationProvider.getApplicationContext(), dbName = "stocktake-restart.db")
    }

    private fun restart() {
        val old = c.gate.epochNow()
        c.close()
        open()
        assertTrue(c.gate.epochNow() > old)
    }

    private fun form(): StocktakeViewModel {
        val vm = compose.runOnIdle { StocktakeViewModel(c, null) }
        compose.waitUntil(10_000) { compose.runOnIdle { vm.ui.value.loaded } }
        return vm
    }

    private fun startDraft(): Pair<String, StocktakeViewModel> {
        open()
        val id = runBlocking(c.gate.bound()) {
            val group = c.repository.createGroup("现金", false, 0)
            c.repository.createAccount(AccountDraft(group, "银行卡"), AppClock.millis() - 10000, 970_00, null)
        }
        compose.waitUntil(10_000) { c.repository.ledger.value?.currentBalance(id) == 970_00L }
        val vm = form()
        assertEquals("970.00", vm.ui.value.rows.single().input)
        compose.runOnIdle { vm.onInput(id, "980") }
        assertTrue(vm.ui.value.hasDraft)
        return id to vm
    }

    @After fun close() { if (::c.isInitialized) c.close() }

    private fun mergeGroupChange() = runBlocking {
        val codec = Json { encodeDefaults = true }
        val local = codec.decodeFromString<BackupFile>(c.backup.exportJson())
        val groups = local.groups.map { it.copy(name = "同步后的分组", changedAt = it.changedAt + 100, changeId = "remote") }
        val old = c.gate.epochNow()
        c.backup.mergeFromJson(codec.encodeToString(local.copy(groups = groups)))
        assertTrue("the merge must actually write data", c.gate.epochNow() > old)
    }

    @Test fun newAppContainerRecoversDraftWithoutPostingIt() {
        val (id, _) = startDraft()
        restart()
        val vm = form()
        assertEquals("980", vm.ui.value.rows.single().input)
        assertTrue(vm.ui.value.resumed)
        assertEquals(970_00L, runBlocking { c.repository.loadOnce() }.currentBalance(id))
    }

    @Test fun openingFormReadsTheCommittedBalanceBeforeItsFlowRefreshes() {
        val now = AppClock.millis()
        val (id, old) = startDraft()
        compose.runOnIdle { old.discardDraft() }
        // A second Room connection lets us hold the first connection's observer at the old
        // value, just as it is between a successful commit and its invalidation notification.
        val writer = AppDatabase.build(ApplicationProvider.getApplicationContext(), "stocktake-restart.db")
        val valuationAt = now - 1000
        try {
            runBlocking {
                writer.dao().insertValuation(Valuation("new-balance", id, valuationAt, 990_00, createdAt = AppClock.millis()))
            }
            assertEquals(970_00L, c.repository.ledger.value!!.currentBalance(id))
            assertEquals(990_00L, runBlocking { c.repository.loadOnce() }.currentBalance(id))
            val fresh = form()
            assertEquals("990.00", fresh.ui.value.rows.single().input)
            compose.runOnIdle {
                fresh.setDate(valuationAt - 1)
                assertEquals("970.00", fresh.ui.value.rows.single().input)
                fresh.setDate(now)
                fresh.onInput(id, "999")
                fresh.discardDraft()
                assertEquals(now, fresh.ui.value.at)
                assertEquals("990.00", fresh.ui.value.rows.single().input)
            }
        } finally {
            writer.close()
        }
    }

    @Test fun restoredSameAccountInvalidatesDraftAcrossProcesses() {
        val (id, stale) = startDraft()
        runBlocking { c.backup.restoreFromJson(c.backup.exportJson()) }
        compose.runOnIdle { stale.onInput(id, "990") }
        mergeGroupChange()
        restart()
        val vm = form()
        assertFalse(vm.ui.value.hasDraft)
        assertEquals("970.00", vm.ui.value.rows.single().input)
    }

    @Test fun ordinaryMergeKeepsTheDraftButHistoryResetInvalidatesIt() {
        startDraft()
        mergeGroupChange()
        restart()
        assertEquals("980", form().ui.value.rows.single().input)
        runBlocking { c.backup.resetLedgerHistory() }
        restart()
        assertFalse(form().ui.value.hasDraft)
    }
}
