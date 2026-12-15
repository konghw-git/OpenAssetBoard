package com.assetboard.data.ai

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.AssistantToolset
import com.assetboard.domain.todo.TodoViews
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class AssistantSuperToolsTest {
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers())

    private fun newContainer(): AppContainer = TestContainers.open(ApplicationProvider.getApplicationContext())

    private suspend fun AssistantTools.runJson(name: String, body: JsonObject): JsonObject {
        val tool = tools().single { it.name == name }
        val raw = tool.runJson?.invoke(body) ?: tool.run(body.mapValues { it.value.jsonPrimitive.content })
        return Json.parseToJsonElement(raw).jsonObject
    }

    @Test fun dynamicToolsetPreActivationAndRuntimeLoadToolsetWork() = runBlocking {
        val c = newContainer()
        val tools = AssistantTools.forSuperAgent(c, initialPrompt = "帮我记一笔午饭 45 元")
        assertTrue(AssistantToolset.ASSETS in tools.activeToolsets())
        assertFalse(AssistantToolset.NOTES in tools.activeToolsets())
        assertTrue(tools.tools().any { it.name == "manage_bill" })
        assertFalse(tools.tools().any { it.name == "write_note" })

        val loaded = tools.runJson("load_toolset", buildJsonObject {
            put("toolsets", JsonArray(listOf(JsonPrimitive("notes"), JsonPrimitive("todos"))))
        })
        assertEquals("true", loaded["ok"]!!.jsonPrimitive.content)
        assertTrue(AssistantToolset.NOTES in tools.activeToolsets())
        assertTrue(AssistantToolset.TODOS in tools.activeToolsets())
        assertTrue(tools.tools().any { it.name == "write_note" })
        assertTrue(tools.tools().any { it.name == "create_todos" })
    }

    @Test fun smartModeAutoExecutesTier1WithUndoReceiptAndConfirmsTier2AndTier3() = runBlocking {
        val c = newContainer()
        val tools = AssistantTools.forSuperAgent(c, autonomyMode = AssistantAutonomyMode.SMART, initialPrompt = "整理待办")

        // Tier 1: Create 2 todos with checklist -> auto-executes immediately & records Undo Receipt!
        val created = tools.runJson("create_todos", buildJsonObject {
            put("items", JsonArray(listOf(
                buildJsonObject {
                    put("title", "准备季度汇报")
                    put("important", true)
                    put("checklist", JsonArray(listOf(JsonPrimitive("汇总数据"), JsonPrimitive("做 PPT"))))
                },
                buildJsonObject { put("title", "预约牙医") },
            )))
        })
        assertEquals("executed", created["status"]!!.jsonPrimitive.content)
        assertEquals("true", created["undoable"]!!.jsonPrimitive.content)
        assertEquals(1, tools.receipts.size)
        val allTodos = c.todos.loadOnce().todos
        assertEquals(2, allTodos.size)
        val reportTodo = allTodos.first { it.title == "准备季度汇报" }
        assertEquals(2, c.todos.loadOnce().checklistByTodo[reportTodo.id]?.size)

        // Tier 1: Edit title + complete + reopen auto-execute!
        val edited = tools.runJson("update_todos", buildJsonObject {
            put("action", "edit")
            put("id", reportTodo.id)
            put("title", "准备 Q4 季度汇报")
            put("notes", "重点讲增长")
        })
        assertEquals("executed", edited["status"]!!.jsonPrimitive.content)
        assertEquals("准备 Q4 季度汇报", c.todos.todo(reportTodo.id)!!.title)

        val completed = tools.runJson("complete_or_reopen_todos", buildJsonObject {
            put("action", "complete")
            put("id", reportTodo.id)
        })
        assertEquals("executed", completed["status"]!!.jsonPrimitive.content)
        assertFalse(TodoViews.isOpen(c.todos.todo(reportTodo.id)!!))

        val reopened = tools.runJson("complete_or_reopen_todos", buildJsonObject {
            put("action", "reopen")
            put("id", reportTodo.id)
        })
        assertEquals("executed", reopened["status"]!!.jsonPrimitive.content)
        assertTrue(TodoViews.isOpen(c.todos.todo(reportTodo.id)!!))

        // Tier 3: Delete todo -> MUST generate high-risk confirmation proposal (not deleted yet!)
        val delProp = tools.runJson("manage_todo_lists_and_sections", buildJsonObject {
            put("action", "delete_todos")
            put("id", reportTodo.id)
        })
        assertEquals("awaiting_user_confirmation", delProp["status"]!!.jsonPrimitive.content)
        assertEquals("high", tools.actions.last().riskTier)
        assertNotNull(c.todos.todo(reportTodo.id)?.takeIf { it.deletedAt == null })

        // Confirm delete -> soft-deleted AND returns undoable receipt -> Undo brings it right back!
        val applied = tools.applyAction(tools.actions.last()) as ActionApplyResult.Applied
        assertNotNull(applied.receipt)
        assertTrue(c.todos.todo(reportTodo.id)!!.deletedAt != null)

        val undoDel = c.rollbackEngine.undo(applied.receipt!!.checkpointId)
        assertTrue(undoDel is RollbackOutcome.Applied)
        assertTrue(c.todos.todo(reportTodo.id)!!.deletedAt == null)
    }

    @Test fun fullAssetFlowsStocktakeLifeAndNotePatchToolsWorkWithRollback() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val (acc1, acc2) = withContext(epoch) {
            c.repository.seedDefaultGroups()
            val g = c.repository.loadOnce().groups.first { !it.isLiability }
            val now = AppClock.millis()
            val a1 = c.repository.createAccount(AccountDraft(g.id, "招行储蓄卡"), now - 86_400_000L * 3, 500_000L, null)
            val a2 = c.repository.createAccount(AccountDraft(g.id, "微信零钱"), now - 86_400_000L * 3, 50_000L, null)
            a1 to a2
        }

        val tools = AssistantTools.forSuperAgent(c, autonomyMode = AssistantAutonomyMode.SMART, initialPrompt = "")
        // Read assets emits Generative Card
        tools.tools().single { it.name == "read_assets" }.run(emptyMap())
        assertTrue(tools.cards.any { it.kind == "asset_snapshot" })

        // Tier 1: Bill create auto-executes
        val billRes = tools.runJson("manage_bill", buildJsonObject {
            put("action", "create")
            put("kind", "expense")
            put("amountYuan", "68.5")
            put("category", "餐饮")
            put("accountName", "微信零钱")
            put("note", "晚饭")
        })
        assertEquals("executed", billRes["status"]!!.jsonPrimitive.content)

        // Tier 2: Multi-account stocktake requires confirmation, then executes cleanly
        val stockRes = tools.runJson("record_valuation_or_stocktake", buildJsonObject {
            put("mode", "stocktake")
            put("entries", JsonArray(listOf(
                buildJsonObject { put("accountId", acc1); put("balanceYuan", "5200") },
                buildJsonObject { put("accountId", acc2); put("balanceYuan", "600") },
            )))
            put("note", "月底盘点")
        })
        assertEquals("awaiting_user_confirmation", stockRes["status"]!!.jsonPrimitive.content)
        val stockApplied = tools.applyAction(tools.actions.last())
        assertTrue(stockApplied is ActionApplyResult.Applied)
        assertEquals(580_000L, c.repository.loadOnce().currentTotals().netWorth)

        // Life tools: mood, habit toggle, body weight, food log, countdown all auto-execute in SMART mode!
        assertEquals("executed", tools.runJson("write_diary", buildJsonObject { put("action", "set_mood"); put("mood", 5) })["status"]!!.jsonPrimitive.content)
        assertEquals(5, c.diary.entryOn(AppClock.today())?.mood)
        assertEquals("executed", tools.runJson("manage_habits", buildJsonObject { put("action", "toggle_today"); put("habit", "健身") })["status"]!!.jsonPrimitive.content)
        assertEquals("executed", tools.runJson("manage_health_and_body", buildJsonObject { put("action", "save_measurement"); put("weightKg", "70.2") })["status"]!!.jsonPrimitive.content)
        assertEquals("executed", tools.runJson("manage_food_logs", buildJsonObject { put("action", "create"); put("name", "拿铁"); put("kcal", "180") })["status"]!!.jsonPrimitive.content)
        assertEquals("executed", tools.runJson("manage_countdowns", buildJsonObject { put("action", "create"); put("title", "春节"); put("date", "2027-02-06") })["status"]!!.jsonPrimitive.content)

        // Note create (Tier 1) + exact snippet Patch (Tier 2 with Diff preview!)
        assertEquals("executed", tools.runJson("write_note", buildJsonObject {
            put("mode", "create")
            put("content", "读书笔记\n第一章：保持专注。")
            put("topicName", "阅读")
        })["status"]!!.jsonPrimitive.content)
        val note = c.notes.observeNotes().first().single()
        val patchRes = tools.runJson("write_note", buildJsonObject {
            put("mode", "patch")
            put("noteId", note.id)
            put("oldText", "保持专注")
            put("newText", "深度专注与复盘")
        })
        assertEquals("awaiting_user_confirmation", patchRes["status"]!!.jsonPrimitive.content)
        val patchProposal = tools.actions.last()
        assertEquals("保持专注", patchProposal.diffBefore)
        assertEquals("深度专注与复盘", patchProposal.diffAfter)
        assertTrue(tools.applyAction(patchProposal) is ActionApplyResult.Applied)
        assertTrue(c.notes.note(note.id)!!.body.contains("深度专注与复盘"))
    }

    @Test fun readOnlyModeExposesZeroWriteTools() = runBlocking {
        val c = newContainer()
        val roTools = AssistantTools.forSuperAgent(c, autonomyMode = AssistantAutonomyMode.READ_ONLY)
        val names = roTools.tools().map { it.name }.toSet()
        assertTrue("read_assets" in names)
        assertTrue("read_todos" in names)
        assertFalse("manage_bill" in names)
        assertFalse("create_todos" in names)
        assertFalse("write_note" in names)
        assertFalse("write_diary" in names)
    }

    @Test fun trashPurgeEnforcesScopeMemoryHonorsConfirmAllAndPatchPreservesIndentation() = runBlocking {
        val c = newContainer()
        val epoch = c.gate.bound()
        val diaryId = withContext(epoch) {
            c.diary.saveBody(AppClock.today(), null, null, "私密日记内容")
            val entry = c.diary.entryOn(AppClock.today())!!
            c.diary.delete(entry.id)
            entry.id
        }
        val batchId = c.todos.trash.first().single { it.diary.any { d -> d.id == diaryId } }.batch

        // Tools with ONLY todos scope must NOT be able to purge a diary trash batch!
        val todoOnly = AssistantTools.forSuperAgent(c, scopes = setOf("todos"), autonomyMode = AssistantAutonomyMode.SMART)
        val purgeRes = todoOnly.runJson("trash_manage", buildJsonObject {
            put("action", "purge")
            put("batchId", batchId)
        })
        assertEquals("false", purgeRes["ok"]?.jsonPrimitive?.content)

        // Memory manage in CONFIRM_ALL must generate a proposal instead of writing directly!
        val confirmTools = AssistantTools.forSuperAgent(c, autonomyMode = AssistantAutonomyMode.CONFIRM_ALL)
        val memRes = confirmTools.runJson("memory_manage", buildJsonObject {
            put("action", "add")
            put("content", "我每月 10 号发薪")
            put("category", "finance")
        })
        assertEquals("awaiting_user_confirmation", memRes["status"]?.jsonPrimitive?.content)
        assertTrue(c.assistantMemory.load().isEmpty())
        assertTrue(confirmTools.applyAction(confirmTools.actions.last()) is ActionApplyResult.Applied)
        assertEquals(1, c.assistantMemory.load().size)

        // write_note(patch) must preserve leading indentation!
        val noteId = withContext(epoch) { c.notes.create("清单\n  - 原条目\n  - 保留", null) }
        val noteTools = AssistantTools.forSuperAgent(c, autonomyMode = AssistantAutonomyMode.SMART, initialPrompt = "修改笔记")
        val patchRes = noteTools.runJson("write_note", buildJsonObject {
            put("mode", "patch")
            put("noteId", noteId)
            put("oldText", "  - 原条目")
            put("newText", "  - 新条目")
        })
        assertEquals("awaiting_user_confirmation", patchRes["status"]?.jsonPrimitive?.content)
        assertTrue(noteTools.applyAction(noteTools.actions.last()) is ActionApplyResult.Applied)
        assertEquals("清单\n  - 新条目\n  - 保留", c.notes.note(noteId)!!.body)

        // update_todos with unknown listName must return LIST_NOT_FOUND instead of moving to Inbox!
        val tId = withContext(epoch) {
            val lId = c.todos.createList("工作")
            c.todos.create(com.assetboard.data.TodoDraft(title = "周报", listId = lId))
        }
        val todoTools = AssistantTools.forSuperAgent(c, autonomyMode = AssistantAutonomyMode.SMART, initialPrompt = "整理待办")
        val moveErr = todoTools.runJson("update_todos", buildJsonObject {
            put("action", "move")
            put("id", tId)
            put("listName", "不存在的清单")
        })
        assertEquals("LIST_NOT_FOUND", moveErr["error_code"]?.jsonPrimitive?.content)
        assertNotNull("Todo must stay in its original list", c.todos.todo(tId)!!.listId)

        // get_live_context must hide net worth when hideAmounts is enabled!
        c.settings.setBool(c.settings.hideAmounts, true)
        withContext(epoch) {
            c.repository.seedDefaultGroups()
            val g = c.repository.loadOnce().groups.first { !it.isLiability }
            c.repository.createAccount(AccountDraft(g.id, "私密卡"), AppClock.millis(), 987_654_00L, null)
        }
        val ctxRes = AssistantTools.forSuperAgent(c).runJson("get_live_context", buildJsonObject {})
        assertFalse(ctxRes["summary"]!!.jsonPrimitive.content.contains("987,654"))
    }
}
