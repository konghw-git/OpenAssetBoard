package com.assetboard.data

import android.app.Application
import com.assetboard.data.backup.BackupManager
import com.assetboard.data.backup.RestoreEffects
import com.assetboard.reminder.Notifier
import com.assetboard.reminder.ReminderToken
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DataBugReproductionTest {
    private lateinit var f: Fixture
    private lateinit var peer: Fixture

    @Before fun setUp() {
        f = Fixture()
        peer = Fixture()
    }

    @After fun tearDown() {
        f.close()
        peer.close()
    }

    @Test
    fun mergeR6PreservesAdoptedBaselineValuationReferencedByStocktake() = f.run {
        // Device A creates an account at t0 and immediately records a stocktake at the exact same instant t0,
        // so createSnapshot adopts the standalone baseline valuation (snapshotId == null).
        val t0 = f.at("2026-10-10", "23:59")
        f.now = t0
        val gid = f.ledger.createGroup("储蓄", false, 0)
        val aid = f.ledger.createAccount(AccountDraft(gid, "招行"), baselineAt = t0, baselineDisplay = 10_000_00L, baselineCostDisplay = null)
        f.ledger.createSnapshot(t0, listOf(StocktakeEntry(aid, 10_000_00L)), "期初盘点")

        val baseJson = f.backup.exportJson()
        withContext(peer.gate.bound()) {
            peer.backup.mergeFromJson(baseJson)
        }

        // Peer moves baseline back to Oct 1 and adds an Oct 5 flow.
        val tEarly = peer.at("2026-10-01", "00:00")
        val tMid = peer.at("2026-10-05", "12:00")
        peer.now = peer.at("2026-10-20", "10:00")
        withContext(peer.gate.bound()) {
            peer.ledger.updateBaseline(aid, tEarly, 10_000_00L, null)
            peer.ledger.saveFlow(
                MoneyFlow(
                    id = newId(),
                    kind = FlowKind.EXPENSE,
                    fromAccountId = aid,
                    toAccountId = null,
                    amount = 50_00L,
                    at = tMid,
                    createdAt = peer.now,
                    category = "food",
                ),
            )
        }
        val peerJson = peer.backup.exportJson()

        // Device A edits the account's name later (at 11:00), so Device A's Account row (still baselineAt = t0) wins LWW!
        f.now = f.at("2026-10-20", "11:00")
        f.ledger.updateAccount(aid, AccountDraft(gid, "招行储蓄卡"))

        // Merging peerJson into f triggers R6 (flow at tMid < baselineAt t0); it must NOT break the adopted snapshot valuation at t0!
        f.backup.mergeFromJson(peerJson)
        val loaded = f.ledger.loadOnce()
        assertEquals("招行储蓄卡", loaded.accountById.getValue(aid).name)
        assertTrue(loaded.accountById.getValue(aid).baselineAt < tMid)
    }

    @Test
    fun todoSnoozeOnlyAdvancesStateStampAndDoesNotOverwriteRemoteTitleEdit() = f.run {
        f.setNow("2026-10-20", "09:00")
        val id = f.todos.create(TodoDraft("买牛奶", planDate = date("2026-10-20"), remindTime = LocalTime.of(10, 0)))
        val initialJson = f.backup.exportJson()

        withContext(peer.gate.bound()) {
            peer.backup.mergeFromJson(initialJson)
        }

        // Peer edits the title at 09:30.
        peer.setNow("2026-10-20", "09:30")
        withContext<Unit>(peer.gate.bound()) {
            peer.todos.setTitle(id, "买脱脂牛奶和鸡蛋")
        }
        val peerJson = peer.backup.exportJson()

        // Local device snoozes the reminder by 10 minutes at 10:01.
        f.setNow("2026-10-20", "10:01")
        val localTodo = f.todos.todo(id)!!
        f.todos.snooze(id, localTodo.stateSeq, 10)

        // Merging must preserve peer's newer content title AND local's newer snooze state!
        f.backup.mergeFromJson(peerJson)
        val merged = f.todos.todo(id)!!
        assertEquals("买脱脂牛奶和鸡蛋", merged.title)
        assertTrue(merged.snoozeAt != null)
    }

    @Test
    fun checklistMoveDoesNotPolluteParentUpdatedAtAndMergePreservesNotesAndSubItems() = f.run {
        f.setNow("2026-10-20", "09:00")
        val parentId = f.todos.create(TodoDraft("整理行李"))
        val item1 = f.todos.addChecklistItem(parentId, "带充电器")
        val item2 = f.todos.addChecklistItem(parentId, "带身份证")
        val item1UpdatedBefore = f.db.todoDao().checklistItem(item1)!!.updatedAt
        val parentUpdatedBeforeMove = f.todos.todo(parentId)!!.updatedAt

        f.setNow("2026-10-20", "11:00")
        f.todos.moveChecklistItem(item2, parentId, item1)
        assertEquals("Reordering checklist items must not mark parent todo as edited", parentUpdatedBeforeMove, f.todos.todo(parentId)!!.updatedAt)

        f.todos.toggleChecklist(item1)
        assertEquals("Toggling a checklist item must not overwrite the item's own edit timestamp", item1UpdatedBefore, f.db.todoDao().checklistItem(item1)!!.updatedAt)

        // Create a source todo with notes AND its own sub-checklist item, then merge into parentId.
        val srcId = f.todos.create(TodoDraft("办理签证", notes = "护照有效期需大于半年"))
        f.todos.addChecklistItem(srcId, "准备白底照片")
        f.todos.mergeInto(parentId, listOf(srcId))

        val parentAfterMerge = f.todos.todo(parentId)!!
        val itemsAfterMerge = f.db.todoDao().checklistOf(parentId).sortedBy { it.sortOrder }.map { it.text }
        assertTrue("Source todo notes must be preserved on merge", parentAfterMerge.notes.contains("护照有效期需大于半年"))
        assertTrue("Source todo sub-checklist items must be preserved on merge", itemsAfterMerge.contains("准备白底照片"))
    }

    @Test
    fun ordinaryReminderNotificationFitsWithinThreeActionButtonsIncludingTomorrow() = f.run {
        Notifier.ensureChannels(f.context)
        val todo = Todo(id = "t1", title = "交房租", createdAt = f.now)
        val notification = Notifier.reminder(
            context = f.context,
            t = todo,
            listName = null,
            token = ReminderToken("t1", 1L, 1L),
            lateMinutes = 0L,
        )
        val titles = notification.actions.orEmpty().map { it.title.toString() }
        assertTrue("Android truncates actions beyond 3; must be <= 3", titles.size <= 3)
        assertTrue("Notification actions must retain '明天'", "明天" in titles)
        assertTrue("Notification actions must retain '完成'", "完成" in titles)
    }

    @Test
    fun overdueReminderDeliveredDuringRestorePersistsRemindedPeriodWhileGateStaysFrozen() = f.run {
        var gateWasFrozenDuringAfterRestore = false
        val overdueId = withContext(peer.gate.bound()) {
            peer.setNow("2026-10-20", "09:50")
            peer.todos.create(TodoDraft("云端逾期提醒", planDate = date("2026-10-20"), remindTime = LocalTime.of(10, 0)))
        }
        val peerJson = peer.backup.exportJson()

        f.setNow("2026-10-20", "10:05")
        val customBackup = BackupManager(
            context = f.context,
            db = f.db,
            settings = f.settings,
            gate = f.gate,
            diary = f.diary,
            notes = f.notes,
            editors = f.editors,
            calendar = { f.calendar },
            effects = object : RestoreEffects {
                override suspend fun afterRestore(oldTodoIds: List<String>) {
                    gateWasFrozenDuringAfterRestore = f.gate.frozen.value
                    val t = f.todos.todo(overdueId)!!
                    f.todos.markRemindedDuringRestore(t.id, t.stateSeq)
                }
            },
            onRestored = {},
            clock = { f.now },
        )
        customBackup.mergeFromJson(peerJson)
        assertTrue("Gate must remain frozen against external writes during afterRestore (R13)", gateWasFrozenDuringAfterRestore)
        assertTrue("Overdue reminder must persist remindedPeriod via coordinator channel", f.todos.todo(overdueId)?.remindedPeriod != null)
    }
}
