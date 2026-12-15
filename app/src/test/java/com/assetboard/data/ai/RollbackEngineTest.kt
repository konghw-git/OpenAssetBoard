package com.assetboard.data.ai

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.FlowKind
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodUnit
import com.assetboard.data.MeasurementDraft
import com.assetboard.data.MoneyFlow
import com.assetboard.data.TodoDraft
import com.assetboard.data.newId
import com.assetboard.data.sync.Merge
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantAgent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class RollbackEngineTest {
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers())

    private fun newContainer(): AppContainer = TestContainers.open(ApplicationProvider.getApplicationContext())

    @Test fun undoAndRedoInsertedTodoWritesSyncTombstoneAndRestoresCleanly() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val (todoId, cp) = withContext(epoch) {
            c.rollbackEngine.record(
                turnId = "turn-1",
                conversationId = "conv-1",
                messageId = "msg-1",
                kind = "create_todo",
                title = "新建待办",
                summary = "买牛奶",
                domain = UndoDomain.TODOS,
            ) {
                c.todos.create(TodoDraft(title = "买牛奶", important = true))
            }
        }
        assertNotNull(cp)
        assertEquals(1, c.todos.loadOnce().todos.size)

        // Undo insert -> row deleted AND tombstone emitted for sync!
        val undone = c.rollbackEngine.undo(cp!!.id)
        assertTrue(undone is RollbackOutcome.Applied)
        assertTrue(c.todos.loadOnce().todos.isEmpty())
        assertTrue(c.db.dao().tombstones().any { it.table == "todos" && it.rowKey == "todos#$todoId" })

        // Redo -> row resurrected with fresh stamp AND tombstone cleared!
        val redone = c.rollbackEngine.redo(cp.id)
        assertTrue(redone is RollbackOutcome.Applied)
        val restored = c.todos.loadOnce().todos
        assertEquals(1, restored.size)
        assertEquals("买牛奶", restored.single().title)
        assertTrue(restored.single().important)
        assertFalse(c.db.dao().tombstones().any { it.table == "todos" && it.rowKey == "todos#$todoId" })
    }

    @Test fun undoDeletedAccountCascadeResurrectsAccountValuationsFlowsAndWinsCloudLwwMerge() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val (acctId, flowId) = withContext(epoch) {
            c.repository.seedDefaultGroups()
            val groups = c.repository.loadOnce().groups
            val group = groups.first { !it.isLiability }
            val now = AppClock.millis()
            val a1 = c.repository.createAccount(
                AccountDraft(groupId = group.id, name = "招行主卡", purpose = "日常"),
                baselineAt = now - 86_400_000L * 5,
                baselineDisplay = 100_000L,
                baselineCostDisplay = null,
            )
            val a2 = c.repository.createAccount(
                AccountDraft(groupId = group.id, name = "支付宝", purpose = "消费"),
                baselineAt = now - 86_400_000L * 5,
                baselineDisplay = 20_000L,
                baselineCostDisplay = null,
            )
            val flow = MoneyFlow(
                id = newId(),
                kind = FlowKind.TRANSFER,
                fromAccountId = a1,
                toAccountId = a2,
                amount = 15_000L,
                at = now - 3_600_000L,
                note = "转入零花",
                createdAt = now - 3_600_000L,
            )
            c.repository.saveFlow(flow)
            a1 to flow.id
        }

        // Agent performs cascade delete of account a1
        val (_, cp) = withContext(epoch) {
            c.rollbackEngine.record(
                turnId = "turn-del",
                conversationId = "conv-1",
                messageId = "msg-2",
                kind = "delete_account",
                title = "删除账户",
                summary = "删除招行主卡",
                domain = UndoDomain.ASSETS,
            ) {
                c.repository.deleteAccountCascade(acctId)
            }
        }
        assertNotNull(cp)
        assertNull(c.db.dao().account(acctId))

        // Simulate cloud snapshot captured right after delete (contains the tombstone for a1!)
        val cloudAfterDelete = Json.parseToJsonElement(c.backup.exportJson()).jsonObject
        assertTrue(cloudAfterDelete["tombstones"]!!.jsonArray.any { it.jsonObject["rowKey"]!!.jsonPrimitive.content == "accounts#$acctId" })

        // Now user clicks Undo!
        val undone = c.rollbackEngine.undo(cp!!.id)
        assertTrue(undone is RollbackOutcome.Applied)
        assertNotNull(c.db.dao().account(acctId))
        val restoredFlow = c.db.dao().flow(flowId)
        assertNotNull(restoredFlow)
        assertEquals(FlowKind.TRANSFER, restoredFlow!!.kind)
        assertEquals(acctId, restoredFlow.fromAccountId)

        // Verify LWW cloud sync merge: local resurrected account MUST beat the cloud tombstone!
        val localAfterUndo = Json.parseToJsonElement(c.backup.exportJson()).jsonObject
        val merged = Merge.merge(localAfterUndo, cloudAfterDelete)
        assertTrue(
            "Resurrected account must survive LWW merge against cloud tombstone",
            merged.data["accounts"]!!.jsonArray.any { it.jsonObject["id"]!!.jsonPrimitive.content == acctId },
        )
        assertFalse(
            "Stale cloud tombstone must be dropped after resurrection wins",
            merged.data["tombstones"]!!.jsonArray.any { it.jsonObject["rowKey"]!!.jsonPrimitive.content == "accounts#$acctId" },
        )
    }

    @Test fun undoDualStampStateTableBumpsBothChangedAndStateStamps() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val noteId = withContext(epoch) { c.notes.create("重要笔记内容", null) }
        val before = c.notes.note(noteId)!!
        assertFalse(before.pinned)

        // Agent pins the note (modifies state field `pinned` -> bumps stateAt/stateId)
        val (_, cp) = withContext(epoch) {
            c.rollbackEngine.record(
                turnId = "turn-pin",
                conversationId = "conv-1",
                messageId = "msg-3",
                kind = "pin_note",
                title = "置顶笔记",
                summary = "置顶",
                domain = UndoDomain.NOTES,
            ) {
                c.notes.setPinned(noteId, true)
            }
        }
        val afterPin = c.notes.note(noteId)!!
        assertTrue(afterPin.pinned)
        val cloudPinned = Json.parseToJsonElement(c.backup.exportJson()).jsonObject

        // Undo pin -> must bump stateAt/stateId strictly greater than afterPin.stateAt
        val undone = c.rollbackEngine.undo(cp!!.id)
        assertTrue(undone is RollbackOutcome.Applied)
        val afterUndo = c.notes.note(noteId)!!
        assertFalse(afterUndo.pinned)
        assertTrue(afterUndo.stateAt > afterPin.stateAt)

        // Merge with cloud snapshot that had pinned=true -> unpinned MUST win!
        val localUnpinned = Json.parseToJsonElement(c.backup.exportJson()).jsonObject
        val merged = Merge.merge(localUnpinned, cloudPinned)
        val mergedNote = merged.data["notes"]!!.jsonArray.single { it.jsonObject["id"]!!.jsonPrimitive.content == noteId }.jsonObject
        assertEquals("false", mergedNote["pinned"]!!.jsonPrimitive.content)
    }

    @Test fun staleConflictDetectionProtectsManualEditsAndSupportsSkipStale() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val (ids, cp) = withContext(epoch) {
            c.rollbackEngine.record(
                turnId = "turn-batch",
                conversationId = "conv-1",
                messageId = "msg-4",
                kind = "create_todos",
                title = "批量新建待办",
                summary = "2条待办",
                domain = UndoDomain.TODOS,
                itemCount = 2,
            ) {
                val id1 = c.todos.create(TodoDraft(title = "任务A"))
                val id2 = c.todos.create(TodoDraft(title = "任务B"))
                id1 to id2
            }
        }
        // User manually edits 任务A after the AI created it
        withContext(epoch) { c.todos.setTitle(ids.first, "任务A（用户已手工修改）") }

        // Default ABORT_ON_STALE detects conflict and touches nothing!
        val conflict = c.rollbackEngine.undo(cp!!.id, RollbackPolicy.ABORT_ON_STALE)
        assertTrue(conflict is RollbackOutcome.StaleConflict)
        val sc = conflict as RollbackOutcome.StaleConflict
        assertEquals(1, sc.conflicts.size)
        assertEquals(1, sc.cleanCount)
        assertEquals(2, c.todos.loadOnce().todos.size)

        // SKIP_STALE deletes untouched 任务B while keeping user-edited 任务A!
        val skipped = c.rollbackEngine.undo(cp.id, RollbackPolicy.SKIP_STALE)
        assertTrue(skipped is RollbackOutcome.Applied)
        val remaining = c.todos.loadOnce().todos
        assertEquals(1, remaining.size)
        assertEquals("任务A（用户已手工修改）", remaining.single().title)
    }

    @Test fun undoGoalAndLifeMutationsAndCoreMemoryStoreWorkEndToEnd() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val today = AppClock.today()

        // Goal set + undo
        val (_, goalCp) = withContext(epoch) {
            c.rollbackEngine.record("turn-g", "conv-1", "m-g", "set_goal", "设置目标", "100万", UndoDomain.ASSETS) {
                c.goal.set(100_000_000L)
            }
        }
        assertEquals(100_000_000L, c.goal.observe().first())
        assertTrue(c.rollbackEngine.undo(goalCp!!.id) is RollbackOutcome.Applied)
        assertNull(c.goal.observe().first())

        // Health + Food log + undoTurn
        val (_, cp1) = withContext(epoch) {
            c.rollbackEngine.record("turn-life", "conv-1", "m-l", "body", "记录体重", "68.5kg", UndoDomain.LIFE) {
                c.health.save(MeasurementDraft(null, today, 68_500L, 1850, "晨起"), overwrite = true)
            }
        }
        val (_, cp2) = withContext(epoch) {
            c.rollbackEngine.record("turn-life", "conv-1", "m-l", "food", "记录饮食", "鸡胸肉", UndoDomain.LIFE) {
                c.food.save(FoodDraft(null, today, "鸡胸肉", 100, 150, FoodUnit.G, 165_000L, false, 31_000L, 3_600L, 0L, 70L))
            }
        }
        assertNotNull(cp1)
        assertNotNull(cp2)
        assertNotNull(c.health.onDate(today))
        assertEquals(1, c.food.onDate(today).size)

        val turnUndone = c.rollbackEngine.undoTurn("turn-life")
        assertTrue(turnUndone is RollbackOutcome.Applied)
        assertNull(c.health.onDate(today))
        assertTrue(c.food.onDate(today).isEmpty())

        // Core Memory store CRUD
        val item = c.assistantMemory.add("每月 10 号发薪，记账默认用招行卡", "finance")
        assertEquals(1, c.assistantMemory.load().size)
        assertTrue(c.assistantMemory.formatForPrompt().contains("每月 10 号发薪"))
        c.assistantMemory.update(item.id, "每月 15 号发薪", "finance")
        assertTrue(c.assistantMemory.formatForPrompt().contains("15 号"))
        assertTrue(c.assistantMemory.delete(item.id))
        assertTrue(c.assistantMemory.load().isEmpty())
    }

    @Test fun stuckDetectorIdentifiesDuplicatesPingPongAndRepeatedErrors() {
        val detector = AssistantAgent.StuckDetector()
        assertNull(detector.record("read_todos", "{status=open}", true))
        assertNull(detector.record("read_todos", "{status=open}", true))
        assertNotNull(detector.record("read_todos", "{status=open}", true))

        val pingPong = AssistantAgent.StuckDetector()
        assertNull(pingPong.record("read_assets", "{}", true))
        assertNull(pingPong.record("read_todos", "{}", true))
        assertNull(pingPong.record("read_assets", "{}", true))
        assertNotNull(pingPong.record("read_todos", "{}", true))

        val errors = AssistantAgent.StuckDetector()
        assertNull(errors.record("manage_bill", "{id=bad}", false))
        assertNotNull(errors.record("manage_bill", "{id=bad2}", false))
    }

    @Test fun undoRedoUndoCycleOnUpdatedAndInsertedRowsHasNoFalseStaleConflict() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val todoId = withContext(epoch) { c.todos.create(TodoDraft(title = "原标题")) }

        // Agent updates the todo
        val (_, cpUpdate) = withContext(epoch) {
            c.rollbackEngine.record("turn-u", "conv-1", "m-u", "update_todo", "更新待办", "改标题", UndoDomain.TODOS) {
                c.todos.setTitle(todoId, "新标题")
            }
        }
        assertNotNull(cpUpdate)
        assertEquals("新标题", c.todos.todo(todoId)!!.title)

        // Undo -> title reverts to 原标题
        val u1 = c.rollbackEngine.undo(cpUpdate!!.id, RollbackPolicy.ABORT_ON_STALE)
        assertTrue("First undo must apply cleanly, got $u1", u1 is RollbackOutcome.Applied)
        assertEquals("原标题", c.todos.todo(todoId)!!.title)

        // Redo with ABORT_ON_STALE -> MUST NOT trigger false StaleConflict!
        val r1 = c.rollbackEngine.redo(cpUpdate.id, RollbackPolicy.ABORT_ON_STALE)
        assertTrue("Redo after undo must not falsely report StaleConflict, got $r1", r1 is RollbackOutcome.Applied)
        assertEquals("新标题", c.todos.todo(todoId)!!.title)

        // Second Undo with ABORT_ON_STALE -> MUST ALSO apply cleanly!
        val u2 = c.rollbackEngine.undo(cpUpdate.id, RollbackPolicy.ABORT_ON_STALE)
        assertTrue("Second undo after redo must not falsely report StaleConflict, got $u2", u2 is RollbackOutcome.Applied)
        assertEquals("原标题", c.todos.todo(todoId)!!.title)
    }

    @Test fun undoTurnAndRollbackToBeforeHandleMultipleCheckpointsTouchingSameRow() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()

        // Same turn creates a todo and then updates it in a second checkpoint
        val (todoId, cpCreate) = withContext(epoch) {
            c.rollbackEngine.record("turn-chain", "conv-1", "m-c", "create_todos", "新建待办", "草稿", UndoDomain.TODOS) {
                c.todos.create(TodoDraft(title = "草稿任务"))
            }
        }
        val (_, cpEdit) = withContext(epoch) {
            c.rollbackEngine.record("turn-chain", "conv-1", "m-c", "update_todo", "更新待办", "终稿", UndoDomain.TODOS) {
                c.todos.setTitle(todoId, "终稿任务")
            }
        }
        assertNotNull(cpCreate)
        assertNotNull(cpEdit)
        assertEquals("终稿任务", c.todos.todo(todoId)!!.title)

        // undoTurn with ABORT_ON_STALE must cleanly undo BOTH checkpoints and delete the created todo!
        val undone = c.rollbackEngine.undoTurn("turn-chain", RollbackPolicy.ABORT_ON_STALE)
        assertTrue("undoTurn on chained same-row checkpoints must succeed, got $undone", undone is RollbackOutcome.Applied)
        assertNull("Todo created and updated in the same turn must be removed after undoTurn", c.todos.todo(todoId))
    }

    @Test fun webFetcherBlocksPrivateCgnatAndIpv6UlaAddresses() {
        val blocked = listOf(
            "127.0.0.1",
            "0.0.0.0",
            "10.0.0.1",
            "100.64.0.1",
            "169.254.169.254",
            "192.168.1.1",
            "fc00::1",
            "fd12:3456::1",
            "::1",
        )
        for (ip in blocked) {
            val failed = runCatching { AssistantWebFetcher.ensurePublicHost(ip) }.isFailure
            assertTrue("Address $ip must be blocked by SSRF guard", failed)
        }
        // Public IPv4 literal must be allowed
        AssistantWebFetcher.ensurePublicHost("93.184.216.34")
    }
}
