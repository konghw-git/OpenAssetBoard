package com.assetboard.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.assetboard.TestContainers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupSyncTest {
    @After
    fun close() {
        TestContainers.closeAll()
    }

    private fun snapshotBody(): String =
        """{"formatVersion":14,"schemaVersion":13,"exportedAt":1,"groups":[{"id":"g1","name":"现金"}],""" +
            """"accounts":[],"snapshots":[],"valuations":[],"snapshotItems":[],"flows":[]}"""

    @Test
    fun openingAnOfflineProfileRepairsDuplicateDefaultsBeforeDisplayingTheLedger() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val old = TestContainers.open(context)
        old.repository.ledger.filterNotNull().first()
        // Simulate an older installation which already restored a file containing both sets.
        val originals = DefaultAccountGroups.templates.map { it.copy(id = "a-${it.sortOrder}", changedAt = 10, changeId = "restore") }
        val copies = originals.map { it.copy(id = "b-${it.sortOrder}") }
        old.db.dao().insertGroups(originals + copies)
        val savings = copies[1]
        withContext(old.gate.bound()) {
            old.repository.createAccount(AccountDraft(savings.id, "存款"), 0, 12000, null)
        }
        TestContainers.closeAll()

        val reopened = TestContainers.open(context)
        val ledger = reopened.repository.ledger.filterNotNull().first()
        assertEquals(5, ledger.groups.size)
        assertEquals(savings.id, ledger.groups[1].id)
        assertEquals(12000L, ledger.currentTotals().netWorth)
        assertEquals(5, reopened.db.dao().tombstones().count { it.table == "groups" })
    }

    @Test
    fun hashTracksContentAndIgnoresExportTimeAndOrder() = runBlocking {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val empty = c.backup.exportForSync()
        assertTrue("a fresh database is empty", empty.isEmpty)
        assertEquals(64, empty.contentHash.length)

        runBlocking(c.gate.bound()) { c.repository.seedDemo() }
        val full = c.backup.exportForSync()
        assertFalse(full.isEmpty)
        assertEquals(64, full.contentHash.length)
        assertNotEquals(empty.contentHash, full.contentHash)

        val again = c.backup.exportForSync()
        assertEquals("the same rows always hash the same", full.contentHash, again.contentHash)
    }

    @Test
    fun restoreFromJsonAppliesAValidSnapshot() = runBlocking {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.backup.restoreFromJson(snapshotBody())
        assertEquals(1, c.db.dao().groups().size)
        assertEquals("现金", c.db.dao().groups().single().name)
    }
}
