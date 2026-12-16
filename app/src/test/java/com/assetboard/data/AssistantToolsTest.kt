package com.assetboard.data

import android.app.Application
import com.assetboard.data.ai.AssistantTools
import com.assetboard.domain.AppClock
import com.assetboard.domain.DiaryProposal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AssistantToolsTest {
    private val f = Fixture()
    private val day = LocalDate.parse("2026-10-20")

    @After fun close() = f.close()

    private fun tools(scopes: Set<String> = AssistantTools.DEFAULT_SCOPES) = AssistantTools(
        f.ledger, f.todos, f.diary, f.notes, f.editors, f.gate, scopes,
        habits = f.habits,
        health = f.health,
        food = f.food,
        countdowns = CountdownRepository(f.db, f.gate, clock = { f.now }),
        goal = GoalRepository(f.db, f.gate, clock = { f.now }),
    )

    private suspend fun AssistantTools.call(name: String, vararg args: Pair<String, String>): JsonObject =
        Json.parseToJsonElement(tools().single { it.name == name }.run(args.toMap())).jsonObject

    private suspend fun AssistantTools.proposal(body: String = "修改后的日记"): DiaryProposal {
        call("read_diary", "date" to day.toString())
        call("propose_diary", "date" to day.toString(), "body" to body)
        return proposals.last()
    }

    private suspend fun failsWith(text: String, block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertNotNull("expected failure containing $text", error)
        assertTrue(error!!.message.orEmpty(), error.message.orEmpty().contains(text))
    }

    @Test fun scopesAreCopiedAndNoUnavailableModuleCanBeCalled() = f.run {
        val scopes = mutableSetOf("notes")
        val tools = tools(scopes)
        scopes += "diary"
        assertEquals(setOf("search_notes", "read_note", "propose_note"), tools.tools().map { it.name }.toSet())
        failsWith("未允许访问日记") { tools.apply(DiaryProposal("fake", day.toString(), "", "偷偷写入")) }
        assertNull(f.diary.entryOn(day))
        assertTrue(tools.sources.isEmpty())
    }

    @Test fun invalidArgumentsNeverFallBackToTodaysDiary() = f.run {
        val tools = tools()
        failsWith("日期必须") { tools.call("read_diary", "date" to "today") }
        failsWith("日期无效") { tools.call("read_diary", "date" to "2026-02-30") }
        failsWith("date 必填") { tools.call("read_diary") }
        failsWith("参数不支持") { tools.call("read_assets", "uploadAll" to "true") }
        failsWith("offset 必须") { tools.call("search_notes", "query" to "词", "offset" to "-1") }
        failsWith("from 不能") { tools.call("search_diaries", "query" to "词", "from" to "2026-11-01", "to" to "2026-10-01") }
        assertTrue(tools.sources.isEmpty())
    }

    @Test fun proposalDoesNotWriteUntilConfirmedAndKeepsRecoverableOriginal() = f.run {
        f.diary.saveBody(day, null, null, "原始记录")
        val tools = tools()
        val proposal = tools.proposal()
        assertEquals("原始记录", f.diary.entryOn(day)!!.body)
        assertTrue(f.diary.observeDrafts().first().isEmpty())
        assertEquals("原始记录", proposal.before)
        assertTrue(tools.apply(proposal) is BodySave.Saved)
        assertEquals("修改后的日记", f.diary.entryOn(day)!!.body)
        assertEquals("原始记录", f.diary.observeDrafts().first().single().text)
        assertTrue(tools.apply(proposal) is BodySave.Conflict)
        assertEquals(1, f.diary.observeDrafts().first().size)
    }

    @Test fun creatingAnEmptyDayRequiresAReadAndDoesNotSaveAnEmptyHistoryDraft() = f.run {
        val tools = tools()
        failsWith("先调用 read_diary") { tools.call("propose_diary", "date" to day.toString(), "body" to "新日记") }
        val proposal = tools.proposal("新日记")
        assertNull(f.diary.entryOn(day))
        assertTrue(tools.apply(proposal) is BodySave.Saved)
        assertEquals("新日记", f.diary.entryOn(day)!!.body)
        assertTrue(f.diary.observeDrafts().first().isEmpty())
    }

    @Test fun proposeDiaryRestoresMissingFirstParagraphIndentWhenLaterParagraphsAreIndented() = f.run {
        val tools = tools()
        val proposal = tools.proposal("早上跑了五公里。\n\n　　晚上和朋友吃了火锅。")
        assertEquals("　　早上跑了五公里。\n\n　　晚上和朋友吃了火锅。", proposal.after)
    }

    @Test fun forgedAndTamperedProposalsCannotWrite() = f.run {
        val tools = tools()
        val proposal = tools.proposal()
        assertTrue(tools.apply(proposal.copy(after = "未展示过的正文")) is BodySave.Conflict)
        assertTrue(tools().apply(proposal) is BodySave.Conflict)
        assertNull(f.diary.entryOn(day))
        assertTrue(tools.apply(proposal) is BodySave.Saved)
    }

    @Test fun changedBodyWithSameRevisionCannotBeOverwritten() = f.run {
        f.diary.saveBody(day, null, null, "原文")
        val tools = tools()
        val proposal = tools.proposal()
        val entry = f.diary.entryOn(day)!!
        // Simulates a synced same-revision body: the repository must compare content too.
        f.gate.write { f.db.diaryDao().update(entry.copy(body = "同步后的原文")) }
        assertTrue(tools.apply(proposal) is BodySave.Conflict)
        assertEquals("同步后的原文", f.diary.entryOn(day)!!.body)
        assertTrue(f.diary.observeDrafts().first().isEmpty())
    }

    @Test fun newlyCreatedOrDeletedEntryInvalidatesPreview() = f.run {
        val tools = tools()
        val proposal = tools.proposal()
        f.diary.saveBody(day, null, null, "用户刚写的文字")
        assertTrue(tools.apply(proposal) is BodySave.Conflict)
        val nextTools = tools()
        val next = nextTools.proposal()
        f.diary.delete(f.diary.entryOn(day)!!.id)
        assertTrue(nextTools.apply(next) is BodySave.Conflict)
        assertNull(f.diary.entryOn(day))
    }

    @Test fun preservationFailureLeavesBothOriginalAndDraftListUnchanged() = f.run {
        f.diary.saveBody(day, null, null, "原文")
        val tools = tools()
        val proposal = tools.proposal()
        f.diary.failDraftWrites = true
        failsWith("模拟写盘失败") { tools.apply(proposal) }
        assertEquals("原文", f.diary.entryOn(day)!!.body)
        assertTrue(f.diary.observeDrafts().first().isEmpty())
        f.diary.failDraftWrites = false
        assertTrue(tools.apply(proposal) is BodySave.Saved)
    }

    @Test fun unsavedEditorTextIsReadInsteadOfStaleDatabaseAndCannotBeReplaced() = f.run {
        f.diary.saveBody(day, null, null, "已保存的正文")
        val session = DiarySession(f.diary, day, TestScope(f.gate.bound()))
        session.open(f.diary.entryOn(day))
        session.onInput("正在输入还未保存")
        try {
            val tools = tools()
            val result = tools.call("read_diary", "date" to day.toString())
            assertEquals("正在输入还未保存", result["body"]!!.jsonPrimitive.content)
            assertTrue(result["unsavedEditor"]!!.jsonPrimitive.boolean)
            failsWith("先调用 read_diary") { tools.call("propose_diary", "date" to day.toString(), "body" to "替换") }
            assertEquals("已保存的正文", f.diary.entryOn(day)!!.body)
        } finally { session.close() }
    }

    @Test fun typingAfterPreviewBlocksConfirmationAndPreservesEditor() = f.run {
        f.diary.saveBody(day, null, null, "原文")
        val tools = tools()
        val proposal = tools.proposal()
        val session = DiarySession(f.diary, day, TestScope(f.gate.bound()))
        session.open(f.diary.entryOn(day))
        session.onInput("确认前继续写的文字")
        try {
            assertTrue(tools.apply(proposal) is BodySave.Conflict)
            assertEquals("确认前继续写的文字", session.text.value)
            assertEquals("原文", f.diary.entryOn(day)!!.body)
            assertTrue(f.diary.observeDrafts().first().isEmpty())
        } finally { session.close() }
    }

    @Test fun allDiaryPagesMustBeReadBeforeReplacementAndBodiesAreBounded() = f.run {
        val original = "正文".repeat(3_200)
        f.diary.saveBody(day, null, null, original)
        val tools = tools()
        val first = tools.call("read_diary", "date" to day.toString())
        assertEquals(6_000, first["body"]!!.jsonPrimitive.content.length)
        assertEquals(6_000, first["nextOffset"]!!.jsonPrimitive.int)
        failsWith("尚未读完") { tools.call("propose_diary", "date" to day.toString(), "body" to "新正文") }
        tools.call("read_diary", "date" to day.toString(), "offset" to "6000")
        tools.call("propose_diary", "date" to day.toString(), "body" to "新正文")
        assertEquals(original, tools.proposals.single().before)
        failsWith("参数过长") { tools.call("propose_diary", "date" to day.toString(), "body" to "长".repeat(30_001)) }
        assertEquals(original, f.diary.entryOn(day)!!.body)
    }

    @Test fun epochChangeInvalidatesReadsAndPendingProposals() = f.run {
        val tools = tools()
        val proposal = tools.proposal()
        val next = f.gate.write { f.gate.bumpEpochInTransaction() }
        f.gate.epochCommitted(next)
        failsWith("重新发起提问") { tools.call("read_diary", "date" to day.toString()) }
        assertTrue(tools.apply(proposal) is BodySave.Conflict)
        assertNull(f.diary.entryOn(day))
    }

    @Test fun escapedDiaryPagesStayBelowTransportLimitAndOnlyReadCharactersCount() = f.run {
        val body = "\u0001".repeat(3_000)
        f.diary.saveBody(day, null, null, body)
        val tools = tools()
        val first = tools.call("read_diary", "date" to day.toString())
        assertTrue(first.toString().length < 12_000)
        val next = first["nextOffset"]!!.jsonPrimitive.int
        assertTrue(next in 1 until body.length)
        failsWith("尚未读完") { tools.call("propose_diary", "date" to day.toString(), "body" to "新日记") }
        var offset = next
        while (offset < body.length) {
            val page = tools.call("read_diary", "date" to day.toString(), "offset" to offset.toString())
            assertTrue(page.toString().length < 12_000)
            offset += page["body"]!!.jsonPrimitive.content.length
        }
        tools.call("propose_diary", "date" to day.toString(), "body" to "新日记")
        assertEquals(body, tools.proposals.single().before)
    }

    @Test fun noteSearchHasRealSourcesPaginationAndDeletedNotesStayPrivate() = f.run {
        val ids = (0..22).map { index ->
            f.now++
            f.notes.create("# 笔记 $index\n\n有 100%_目标 的原文 $index", null)
        }
        f.notes.delete(ids.last())
        val tools = tools()
        val first = tools.call("search_notes", "query" to "%_")
        assertEquals(10, first["items"]!!.jsonArray.size)
        assertTrue(first["hasMore"]!!.jsonPrimitive.boolean)
        val second = tools.call("search_notes", "query" to "%_", "offset" to "10")
        val third = tools.call("search_notes", "query" to "%_", "offset" to "20")
        val results = listOf(first, second, third).flatMap { it["items"]!!.jsonArray }.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        assertEquals(22, results.distinct().size)
        assertFalse(results.contains(ids.last()))
        assertEquals(results.toSet(), tools.sources.map { it.id }.toSet())
        failsWith("不存在或已删除") { tools.call("read_note", "id" to ids.last()) }
        val longId = f.notes.create("x".repeat(6_001), null)
        val long = tools.call("read_note", "id" to longId)
        assertTrue(long["truncated"]!!.jsonPrimitive.boolean)
        assertEquals("x", tools.call("read_note", "id" to longId, "offset" to "6000")["body"]!!.jsonPrimitive.content)
    }

    @Test fun diarySearchHonorsDateBoundsAndProvidesNavigableDateSources() = f.run {
        f.diary.saveBody(day.minusDays(1), null, null, "目标在昨天")
        f.diary.saveBody(day, null, null, "目标在今天")
        f.diary.saveBody(day.plusDays(1), null, null, "目标在明天")
        val tools = tools()
        val result = tools.call("search_diaries", "query" to "目标", "from" to day.toString(), "to" to day.toString())
        assertEquals(1, result["items"]!!.jsonArray.size)
        assertEquals(day.toString(), tools.sources.single().id)
        assertEquals("diary", tools.sources.single().kind)
    }

    @Test fun blankNoteQueryBrowsesRecentNotesWithStablePagination() = f.run {
        val ids = (0..12).map { f.notes.create("# 最近笔记 $it\n\n内容 $it", null) }
        val removed = f.notes.create("# 删除的笔记", null)
        f.notes.delete(removed)
        val tools = tools()
        val first = tools.call("search_notes")
        val same = tools.call("search_notes", "query" to "  ")
        assertEquals("recent", first["mode"]!!.jsonPrimitive.content)
        assertEquals(first["items"], same["items"])
        val second = tools.call("search_notes", "query" to "", "offset" to "10")
        val found = (first["items"]!!.jsonArray + second["items"]!!.jsonArray)
            .map { it.jsonObject["id"]!!.jsonPrimitive.content }
        assertEquals(ids.sorted(), found)
        assertFalse(second["hasMore"]!!.jsonPrimitive.boolean)
        assertFalse(tools.sources.any { it.id == removed })
        assertTrue(first.toString().length < 12_000)
    }

    @Test fun noteSearchFallsBackToSpecificChineseFragmentsButKeepsExactMatchesFirst() = f.run {
        val target = f.notes.create("折返计划\n连续五分钟无法推进则停下，记录卡点，再决定要不要继续。", null)
        f.notes.create("普通记录\n记一下今天读过的书。", null)
        val query = "卡住 停下来 记一下"
        val approximate = tools().call("search_notes", "query" to query)
        assertEquals("approximate_keywords", approximate["searchMode"]!!.jsonPrimitive.content)
        assertEquals(target, approximate["items"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
        assertTrue(approximate["notice"]!!.jsonPrimitive.content.contains("近似关键词"))
        assertTrue(approximate["items"]!!.jsonArray.single().jsonObject["matchedTerms"]!!.jsonArray.any { it.jsonPrimitive.content == "停下" })
        val exactId = f.notes.create("原话\n$query", null)
        val exact = tools().call("search_notes", "query" to query)
        assertEquals("exact", exact["searchMode"]!!.jsonPrimitive.content)
        assertEquals(exactId, exact["items"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
    }

    @Test fun genericSearchWordsAndAnAbsentIdentifierNeverBecomeUnrelatedNoteMatches() = f.run {
        f.notes.create("我的笔记\n记录一下今天的普通内容。", null)
        f.notes.create("极光飞船\n这是没有所查编号的航行计划。", null)
        val tools = tools()
        val missing = tools.call("search_notes", "query" to "极光飞船不存在的记录7391")
        assertTrue(missing["items"]!!.jsonArray.isEmpty())
        assertFalse(missing["hasMore"]!!.jsonPrimitive.boolean)
        val generic = tools.call("search_notes", "query" to "关于 我的 笔记 记录 一下")
        assertTrue(generic["items"]!!.jsonArray.isEmpty())
        assertTrue(tools.sources.isEmpty())
    }

    @Test fun approximateNotePagesHaveStableRankingAndDiscloseTheirBoundedCandidatePool() = f.run {
        val ids = (1..45).map { f.notes.create("观察 $it\n遇到问题先停下，写清楚卡点。", null) }
        val removed = f.notes.create("已删除的观察\n先停下，写清楚卡点。", null)
        f.notes.delete(removed)
        val tools = tools()
        val query = "卡住 停下来 记一下"
        val first = tools.call("search_notes", "query" to query)
        assertEquals(first["items"], tools().call("search_notes", "query" to query)["items"])
        assertTrue(first["candidateLimited"]!!.jsonPrimitive.boolean)
        assertTrue(first["notice"]!!.jsonPrimitive.content.contains("不是全部笔记"))
        val pages = listOf(first) + listOf(10, 20, 30).map { tools.call("search_notes", "query" to query, "offset" to it.toString()) }
        val found = pages.flatMap { it["items"]!!.jsonArray }.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        assertEquals(ids.sorted().take(32), found)
        assertEquals(found.size, found.distinct().size)
        assertFalse(pages.last()["hasMore"]!!.jsonPrimitive.boolean)
        assertFalse(tools.sources.any { it.id == removed })
        assertTrue(pages.all { it.toString().length < 12_000 })
    }

    @Test fun todoReadIncludesPriorityDatesAndNotesWithoutDeletedOrCompletedRowsByDefault() = f.run {
        val active = f.todos.create(TodoDraft("处理账单", notes = "保留凭证", planDate = day, remindTime = java.time.LocalTime.of(9, 30), deadline = day.plusDays(1), important = true))
        f.todos.addChecklistItem(active, "确认扣款账户")
        val completed = f.todos.create(TodoDraft("已完成"))
        f.todos.complete(completed, null)
        val removed = f.todos.create(TodoDraft("已删除"))
        f.todos.delete(removed)
        val tools = tools()
        val row = tools.call("read_todos")["items"]!!.jsonArray.single().jsonObject
        assertEquals(active, row["id"]!!.jsonPrimitive.content)
        assertTrue(row["important"]!!.jsonPrimitive.boolean)
        assertEquals("保留凭证", row["notes"]!!.jsonPrimitive.content)
        assertEquals(day.toString(), row["planDate"]!!.jsonPrimitive.content)
        assertEquals(day.plusDays(1).toString(), row["deadline"]!!.jsonPrimitive.content)
        assertEquals("09:30", row["remindTime"]!!.jsonPrimitive.content)
        assertEquals("确认扣款账户", row["checklist"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals(2, tools.call("read_todos", "status" to "all")["items"]!!.jsonArray.size)
        assertFalse(tools.sources.any { it.id == removed })
    }

    @Test fun defaultPlanningIncludesUnscheduledImportantTasksAndDoesNotInventDurations() = f.run {
        val important = f.todos.create(TodoDraft("整理研究资料", important = true))
        val scheduled = f.todos.create(TodoDraft("交还借来的工具", planDate = day))
        val tools = tools()
        val all = tools.call("read_todos")
        assertEquals(setOf(important, scheduled), all["items"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }.toSet())
        assertFalse(all["hasStructuredDurationEstimates"]!!.jsonPrimitive.boolean)
        assertTrue(all["durationBasis"]!!.jsonPrimitive.content.contains("不能从标题"))
        val dated = tools.call("read_todos", "date" to day.toString())
        assertEquals(listOf(scheduled), dated["items"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content })
        assertTrue(dated["planningBasis"]!!.jsonPrimitive.content.contains("未排期的重要事项"))
    }

    @Test fun assetsUseLedgerTotalsAndPositiveDebtWithFreshnessInsteadOfInventedReturns() = f.run {
        val assetGroup = f.ledger.createGroup("现金", false, 0)
        val debtGroup = f.ledger.createGroup("负债", true, 1)
        f.ledger.createAccount(AccountDraft(assetGroup, "存款"), f.now - 10_000, 10_000, null)
        val debt = f.ledger.createAccount(AccountDraft(debtGroup, "信用卡"), f.now - 10_000, 2_500, null)
        val locked = f.ledger.createAccount(AccountDraft(assetGroup, "锁定存款", lockedUntil = AppClock.millis() + 86_400_000L), f.now - 10_000, 4_000, null)
        val investment = f.ledger.createAccount(AccountDraft(assetGroup, "投资", kind = AccountKind.INVESTMENT), f.now - 10_000, 8_000, 7_000)
        val tools = tools()
        val result = tools.call("read_assets")
        assertEquals("220.00", result["assetsYuan"]!!.jsonPrimitive.content)
        assertEquals("25.00", result["liabilitiesYuan"]!!.jsonPrimitive.content)
        assertEquals("195.00", result["netWorthYuan"]!!.jsonPrimitive.content)
        assertEquals("100.00", result["availableCashYuan"]!!.jsonPrimitive.content)
        assertEquals("80.00", result["investmentAssetsYuan"]!!.jsonPrimitive.content)
        assertEquals("40.00", result["lockedNonInvestmentYuan"]!!.jsonPrimitive.content)
        assertEquals("36.36%", result["investmentShareOfTotalAssets"]!!.jsonPrimitive.content)
        assertTrue(result["allocationBasis"]!!.jsonPrimitive.content.contains("分母统一为总资产"))
        val investmentRow = result["items"]!!.jsonArray.map { it.jsonObject }.single { it["id"]!!.jsonPrimitive.content == investment }
        assertEquals("+10.00", investmentRow["recordedCumulativePnlYuan"]!!.jsonPrimitive.content)
        assertNull(investmentRow["recordedPnlYuan"])
        assertEquals("70.00", investmentRow["baselineCostYuan"]!!.jsonPrimitive.content)
        assertEquals("70.00", investmentRow["netInvestedYuan"]!!.jsonPrimitive.content)
        assertEquals("36.36%", investmentRow["assetShareOfTotalAssets"]!!.jsonPrimitive.content)
        assertNotNull(investmentRow["baselineAt"])
        assertTrue(result["pnlBasis"]!!.jsonPrimitive.content.contains("不是单日收益"))
        val lockedRow = result["items"]!!.jsonArray.map { it.jsonObject }.single { it["id"]!!.jsonPrimitive.content == locked }
        assertNotNull(lockedRow["lockedUntil"])
        val debtRow = result["items"]!!.jsonArray.map { it.jsonObject }.single { it["id"]!!.jsonPrimitive.content == debt }
        assertEquals("25.00", debtRow["balanceYuan"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, debtRow["assetShareOfTotalAssets"])
        assertNotNull(debtRow["lastValuationAt"])
        assertEquals(JsonNull, debtRow["lastFlowAt"])
        assertEquals(debtRow["lastValuationAt"], debtRow["lastRecordAt"])
        assertTrue(tools.sources.any { it.kind == "assets" })
        assertTrue(tools.sources.any { it.kind == "account" && it.id == debt })
    }

    @Test fun assetDatesUseTheLocalCalendarAndLastRecordDoesNotInventAFlow() = f.run {
        val originalClock = AppClock.clock
        try {
            AppClock.clock = java.time.Clock.fixed(java.time.Instant.parse("2026-12-03T16:30:00Z"), java.time.ZoneId.of("Asia/Shanghai"))
            val group = f.ledger.createGroup("资产", false, 0)
            val account = f.ledger.createAccount(AccountDraft(group, "现金"), f.now - 10_000, 10_000, null)
            val tools = tools()
            val before = tools.call("read_assets")
            assertEquals("2026-12-03T16:30:00Z", before["asOf"]!!.jsonPrimitive.content)
            assertEquals("2026-12-04", before["asOfLocalDate"]!!.jsonPrimitive.content)
            assertEquals("Asia/Shanghai", before["timeZone"]!!.jsonPrimitive.content)
            val row = before["items"]!!.jsonArray.single().jsonObject
            assertEquals(JsonNull, row["lastFlowAt"])
            assertEquals(row["lastValuationAt"], row["lastRecordAt"])
            assertTrue(before["recordTimeBasis"]!!.jsonPrimitive.content.contains("不证明存在流水"))
            f.ledger.saveFlow(MoneyFlow(newId(), FlowKind.EXTERNAL_IN, null, account, 2_000, at = f.now, createdAt = f.now))
            val after = tools.call("read_assets")["items"]!!.jsonArray.single().jsonObject
            assertEquals(java.time.Instant.ofEpochMilli(f.now).toString(), after["lastFlowAt"]!!.jsonPrimitive.content)
            assertEquals(after["lastFlowAt"], after["lastRecordAt"])
            assertEquals(row["lastValuationAt"], after["lastValuationAt"])
        } finally { AppClock.clock = originalClock }
    }

    @Test fun profitCarriedIntoASameDayOpeningBalanceIsNotPresentedAsOneDaysReturn() = f.run {
        val originalClock = AppClock.clock
        try {
            AppClock.clock = java.time.Clock.fixed(java.time.Instant.ofEpochMilli(f.now), f.zone)
            val group = f.ledger.createGroup("投资", false, 0)
            f.ledger.createAccount(AccountDraft(group, "已有持仓", kind = AccountKind.INVESTMENT), f.now, 1_200_000, 1_000_000)
            val result = tools().call("read_assets")
            val row = result["items"]!!.jsonArray.single().jsonObject
            assertEquals(row["baselineAt"], row["lastValuationAt"])
            assertEquals(result["asOfLocalDate"], row["lastValuationLocalDate"])
            assertEquals("12,000.00", row["balanceYuan"]!!.jsonPrimitive.content)
            assertEquals("10,000.00", row["baselineCostYuan"]!!.jsonPrimitive.content)
            assertEquals("10,000.00", row["netInvestedYuan"]!!.jsonPrimitive.content)
            assertEquals("+2,000.00", row["recordedCumulativePnlYuan"]!!.jsonPrimitive.content)
            assertEquals(JsonNull, row["lastFlowAt"])
            assertFalse(row.containsKey("dailyPnlYuan"))
            val basis = result["pnlBasis"]!!.jsonPrimitive.content
            assertTrue(basis.contains("期初已带入"))
            assertTrue(basis.contains("不是购入日期或收益产生期间"))
            assertTrue(basis.contains("不能据此断言首日"))
        } finally { AppClock.clock = originalClock }
    }

    @Test fun assetFreshnessSeparatesTheQueryDayFromOldRecordsAndCountsOnlyActualLocalDates() = f.run {
        val originalClock = AppClock.clock
        try {
            f.setNow("2026-12-04", "00:30")
            AppClock.clock = java.time.Clock.fixed(java.time.Instant.ofEpochMilli(f.now), f.zone)
            val group = f.ledger.createGroup("资产", false, 0)
            val old = f.ledger.createAccount(AccountDraft(group, "较早核对的账户"), f.at("2026-11-01"), 10_000, null)
            val recent = f.ledger.createAccount(AccountDraft(group, "昨晚核对的账户"), f.at("2026-12-03", "23:30"), 2_000, null)
            val tools = tools()
            val before = tools.call("read_assets")
            val freshness = before["recordFreshness"]!!.jsonObject
            assertEquals("2026-12-04", freshness["queryLocalDate"]!!.jsonPrimitive.content)
            assertEquals(0, freshness["accountsWithRecordsOnQueryDate"]!!.jsonPrimitive.int)
            assertEquals(2, freshness["accountsWithoutFlowRecords"]!!.jsonPrimitive.int)
            assertEquals("2026-11-01", freshness["oldestLatestRecordLocalDate"]!!.jsonPrimitive.content)
            assertEquals("2026-12-03", freshness["newestLatestRecordLocalDate"]!!.jsonPrimitive.content)
            val rows = before["items"]!!.jsonArray.map { it.jsonObject }.associateBy { it["id"]!!.jsonPrimitive.content }
            assertEquals("2026-11-01", rows.getValue(old)["lastRecordLocalDate"]!!.jsonPrimitive.content)
            assertEquals("2026-12-03", rows.getValue(recent)["lastRecordLocalDate"]!!.jsonPrimitive.content)
            assertTrue(rows.values.all { it["lastFlowLocalDate"] == JsonNull && !it["hasRecordOnQueryDate"]!!.jsonPrimitive.boolean })
            f.ledger.saveFlow(MoneyFlow(newId(), FlowKind.EXTERNAL_IN, null, recent, 500, at = f.now, createdAt = f.now))
            val after = tools.call("read_assets")
            val afterFreshness = after["recordFreshness"]!!.jsonObject
            assertEquals(1, afterFreshness["accountsWithRecordsOnQueryDate"]!!.jsonPrimitive.int)
            assertEquals(1, afterFreshness["accountsWithoutFlowRecords"]!!.jsonPrimitive.int)
            assertEquals("2026-12-04", afterFreshness["newestLatestRecordLocalDate"]!!.jsonPrimitive.content)
            val changed = after["items"]!!.jsonArray.map { it.jsonObject }.single { it["id"]!!.jsonPrimitive.content == recent }
            assertEquals("2026-12-03", changed["lastValuationLocalDate"]!!.jsonPrimitive.content)
            assertEquals("2026-12-04", changed["lastFlowLocalDate"]!!.jsonPrimitive.content)
            assertTrue(changed["hasRecordOnQueryDate"]!!.jsonPrimitive.boolean)
        } finally { AppClock.clock = originalClock }
    }

    @Test fun freshnessSummaryCoversAllActiveAccountsRegardlessOfTheCurrentPage() = f.run {
        val originalClock = AppClock.clock
        try {
            AppClock.clock = java.time.Clock.fixed(java.time.Instant.ofEpochMilli(f.now), f.zone)
            val group = f.ledger.createGroup("资产", false, 0)
            repeat(21) { index ->
                f.ledger.createAccount(AccountDraft(group, "账户 $index"), f.now - if (index == 0) 0L else 86_400_000L, 100, null)
            }
            val tools = tools()
            val first = tools.call("read_assets")
            val later = tools.call("read_assets", "offset" to "20")
            assertEquals(first["recordFreshness"], later["recordFreshness"])
            val freshness = first["recordFreshness"]!!.jsonObject
            assertEquals(21, freshness["activeAccountCount"]!!.jsonPrimitive.int)
            assertEquals(1, freshness["accountsWithRecordsOnQueryDate"]!!.jsonPrimitive.int)
            assertEquals(21, freshness["accountsWithoutFlowRecords"]!!.jsonPrimitive.int)
            assertTrue(first.toString().length < 12_000)
        } finally { AppClock.clock = originalClock }
    }

    @Test fun repaymentReducesCashAndDebtWithoutCreatingNetWorth() = f.run {
        val assets = f.ledger.createGroup("资产", false, 0)
        val debts = f.ledger.createGroup("负债", true, 1)
        val cash = f.ledger.createAccount(AccountDraft(assets, "现金"), f.now - 10_000, 10_000, null)
        val debt = f.ledger.createAccount(AccountDraft(debts, "信用卡"), f.now - 10_000, 2_500, null)
        val tools = tools()
        val before = tools.call("read_assets")
        f.ledger.saveFlow(MoneyFlow(newId(), FlowKind.REPAY, cash, debt, 2_500, at = f.now, createdAt = f.now))
        val after = tools.call("read_assets")
        assertEquals(before["netWorthYuan"], after["netWorthYuan"])
        assertEquals("75.00", after["assetsYuan"]!!.jsonPrimitive.content)
        assertEquals("75.00", after["availableCashYuan"]!!.jsonPrimitive.content)
        assertEquals("0.00", after["liabilitiesYuan"]!!.jsonPrimitive.content)
        val basis = after["repaymentBasis"]!!.jsonPrimitive.content
        assertTrue(basis.contains("净资产不变"))
        assertTrue(basis.contains("现金余额实际减少相同金额"))
        assertTrue(basis.contains("不是现金不变的账户重分类"))
        assertTrue(basis.contains("利息与手续费另计"))
        assertTrue(basis.contains("不能把负债余额凭空清零称为还款"))
    }

    @Test fun emptyAssetsDoNotClaimAnAllocationPercentage() = f.run {
        val result = tools().call("read_assets")
        assertEquals(JsonNull, result["availableCashShareOfTotalAssets"])
        assertEquals(JsonNull, result["investmentShareOfTotalAssets"])
        assertEquals(JsonNull, result["lockedNonInvestmentShareOfTotalAssets"])
    }

    @Test fun diaryWeekdayIsCalculatedFromItsDate() = f.run {
        val tools = tools()
        val friday = tools.call("read_diary", "date" to "2026-12-04")
        assertEquals("周五", friday["weekday"]!!.jsonPrimitive.content)
        assertEquals(5, friday["weekdayIso"]!!.jsonPrimitive.int)
        val monday = tools.call("read_diary", "date" to "2026-12-07")
        assertEquals("周一", monday["weekday"]!!.jsonPrimitive.content)
        assertEquals(1, monday["weekdayIso"]!!.jsonPrimitive.int)
    }

    @Test fun readBillsSummarizesExpensesIncomeAndCategoryShares() = f.run {
        val cashGroup = f.ledger.createGroup("现金", false, 0)
        val cash = f.ledger.createAccount(AccountDraft(cashGroup, "支付宝"), f.at("2026-10-01"), 50_000, null)
        f.ledger.saveBill(MoneyFlow(newId(), FlowKind.EXPENSE, cash, null, 3_500, at = f.at("2026-10-20", "12:00"), note = "午饭", createdAt = f.now, category = "food"), null)
        f.ledger.saveBill(MoneyFlow(newId(), FlowKind.EXPENSE, cash, null, 1_500, at = f.at("2026-10-21", "09:00"), note = "地铁", createdAt = f.now, category = "transport"), null)
        f.ledger.saveBill(MoneyFlow(newId(), FlowKind.INCOME, null, cash, 100_000, at = f.at("2026-10-15", "10:00"), note = "兼职", createdAt = f.now, category = "parttime"), null)
        val result = tools().call("read_bills", "from" to "2026-10-01", "to" to "2026-10-31")
        assertEquals(3, result["billCount"]!!.jsonPrimitive.int)
        assertEquals("50.00", result["totalExpenseYuan"]!!.jsonPrimitive.content)
        assertEquals("1,000.00", result["totalIncomeYuan"]!!.jsonPrimitive.content)
        assertEquals("+950.00", result["netBalanceYuan"]!!.jsonPrimitive.content)
        assertEquals("餐饮", result["expenseByCategory"]!!.jsonArray.first().jsonObject["category"]!!.jsonPrimitive.content)
    }

    @Test fun readDiariesRangeReturnsMultipleDaysInOneCall() = f.run {
        f.diary.saveBody(day, null, null, "周二写了代码。")
        f.diary.saveBody(day.minusDays(2), null, null, "周日去公园散步。")
        val res = tools().call("read_diaries_range", "from" to day.minusDays(6).toString(), "to" to day.toString())
        assertEquals(2, res["diaryCount"]!!.jsonPrimitive.int)
        assertEquals(2, res["items"]!!.jsonArray.size)
    }

    @Test fun writeActionProposalsRemainInertUntilConfirmedAndThenWriteOnce() = f.run {
        val cashGroup = f.ledger.createGroup("现金", false, 0)
        f.ledger.createAccount(AccountDraft(cashGroup, "微信零钱"), f.at("2026-10-01"), 20_000, null)
        val t = tools()
        val todoResp = t.call("propose_todo", "title" to "整理报销单", "planDate" to day.toString(), "important" to "true")
        assertEquals("awaiting_user_confirmation", todoResp["status"]!!.jsonPrimitive.content)
        assertTrue(f.todos.loadOnce().todos.isEmpty())

        val billResp = t.call("propose_bill", "kind" to "expense", "amountYuan" to "28.5", "category" to "餐饮", "date" to day.toString(), "note" to "咖啡")
        assertEquals("awaiting_user_confirmation", billResp["status"]!!.jsonPrimitive.content)
        assertTrue(f.ledger.loadOnce().flows.isEmpty())

        val noteResp = t.call("propose_note", "mode" to "create", "content" to "咖啡豆清单\n耶加雪菲味道不错。")
        assertEquals("awaiting_user_confirmation", noteResp["status"]!!.jsonPrimitive.content)
        assertTrue(f.notes.observeNotes().first().isEmpty())

        assertEquals(3, t.actions.size)
        val todoAction = t.actions[0]
        val billAction = t.actions[1]
        val noteAction = t.actions[2]

        val appliedTodo = t.applyAction(todoAction)
        assertTrue(appliedTodo is com.assetboard.data.ai.ActionApplyResult.Applied)
        assertEquals(1, f.todos.loadOnce().todos.size)
        // Re-applying must be rejected as conflict.
        assertTrue(t.applyAction(todoAction) is com.assetboard.data.ai.ActionApplyResult.Conflict)

        assertTrue(t.applyAction(billAction) is com.assetboard.data.ai.ActionApplyResult.Applied)
        assertEquals(1, f.ledger.loadOnce().flows.size)
        assertEquals(2_850L, f.ledger.loadOnce().flows.single().amount)

        assertTrue(t.applyAction(noteAction) is com.assetboard.data.ai.ActionApplyResult.Applied)
        assertEquals(1, f.notes.observeNotes().first().size)
    }

    @Test fun readDiariesRangeReportsReturnedAndHasMoreWhenTruncated() = f.run {
        for (i in 0 until 25) {
            f.diary.saveBody(day.minusDays(i.toLong()), null, null, "第 $i 天记录：" + "很长的生活感悟".repeat(80))
        }
        val res = tools().call("read_diaries_range", "from" to day.minusDays(25).toString(), "to" to day.toString())
        val items = res["items"]!!.jsonArray
        assertTrue("Expected rows to be bounded below 25, got ${items.size}", items.size < 25)
        assertEquals(items.size, res["returned"]?.jsonPrimitive?.int)
        assertEquals(true, res["hasMore"]?.jsonPrimitive?.boolean)
    }

    @Test fun proposeCompleteTodoReturnsConflictWhenTodoModifiedBeforeConfirmation() = f.run {
        val id = f.todos.create(TodoDraft(title = "寄快递", planDate = day))
        val t = tools()
        t.call("propose_complete_todo", "id" to id)
        val action = t.actions.single()
        f.todos.setDeadline(id, day.plusDays(3))
        val outcome = t.applyAction(action)
        assertTrue("Expected Conflict when todo stateSeq changed, got $outcome", outcome is com.assetboard.data.ai.ActionApplyResult.Conflict)
        assertTrue(com.assetboard.domain.todo.TodoViews.isOpen(f.todos.todo(id)!!))
    }

    @Test fun readAssetsAndReadBillsKeepDistinctSources() = f.run {
        val cashGroup = f.ledger.createGroup("现金", false, 0)
        val cash = f.ledger.createAccount(AccountDraft(cashGroup, "储蓄卡"), f.at("2026-10-01"), 50_000, null)
        f.ledger.saveBill(MoneyFlow(newId(), FlowKind.EXPENSE, cash, null, 2_000, at = f.at("2026-10-20", "12:00"), note = "午饭", createdAt = f.now, category = "food"), null)
        val t = tools()
        t.call("read_assets")
        t.call("read_bills", "from" to "2026-10-01", "to" to "2026-10-31")
        assertTrue(t.sources.any { it.title == "资产总览" })
        assertTrue(t.sources.any { it.title.startsWith("资产与账单") })
    }

    @Test fun readAssetsIncludesNetWorthGoalAndRecentStocktakes() = f.run {
        val group = f.ledger.createGroup("现金", false, 0)
        val acct = f.ledger.createAccount(AccountDraft(group, "银行卡"), f.at("2026-10-01"), 500_000, null)
        f.ledger.createSnapshot(f.at("2026-10-10"), listOf(StocktakeEntry(acct, 550_000)))
        f.ledger.createSnapshot(f.at("2026-10-20"), listOf(StocktakeEntry(acct, 600_000)))
        GoalRepository(f.db, f.gate, clock = { f.now }).set(1_200_000)
        val res = tools().call("read_assets")
        assertEquals("12,000.00", res["netWorthGoalYuan"]?.jsonPrimitive?.content)
        assertEquals("50.00%", res["goalProgressPercent"]?.jsonPrimitive?.content)
        val stocktakes = res["recentStocktakes"]!!.jsonArray
        assertEquals(2, stocktakes.size)
        assertEquals("+500.00", stocktakes[1].jsonObject["changeFromPrevYuan"]?.jsonPrimitive?.content)
    }

    @Test fun readLifeSummaryReturnsHabitsHealthFoodAndCountdowns() = f.run {
        val hKey = f.habits.add("早睡", "bedtime", 0xFF2E7D32L)
        val habit = f.habits.observeDay(day).first().shown.first { it.key == hKey }
        f.habits.toggle(habit, displayedDate = day)
        f.health.save(MeasurementDraft(null, day, weightG = 68_500, bodyFatBp = 1850, note = "晨起空腹"))
        f.food.save(FoodDraft(null, day, "鸡胸肉沙拉", null, null, null, energyCal = 450_000, inKj = false, null, null, null, null))
        CountdownRepository(f.db, f.gate, clock = { f.now }).save(null, "体检复查", day.plusDays(10), yearly = false, pinned = true)
        val res = tools().call("read_life_summary", "from" to day.minusDays(6).toString(), "to" to day.toString())
        val habitRow = res["habits"]!!.jsonArray.first { it.jsonObject["habit"]!!.jsonPrimitive.content == "早睡" }.jsonObject
        assertEquals(1, habitRow["done"]!!.jsonPrimitive.int)
        assertEquals("68.5", res["health"]!!.jsonArray.single().jsonObject["weightKg"]!!.jsonPrimitive.content)
        assertEquals("450", res["food"]!!.jsonArray.single().jsonObject["totalKcal"]!!.jsonPrimitive.content)
        assertEquals("体检复查", res["countdowns"]!!.jsonArray.single().jsonObject["title"]!!.jsonPrimitive.content)
    }

    @Test fun proposeNoteAppendChecksRevisionAndAppendsCleanly() = f.run {
        val noteId = f.notes.create("读书摘录\n第一段思考。", null)
        val t = tools()
        val resp = t.call("propose_note", "mode" to "append", "noteId" to noteId, "content" to "第二段补充。")
        assertEquals("awaiting_user_confirmation", resp["status"]!!.jsonPrimitive.content)
        val action = t.actions.single()
        assertEquals("append_note", action.kind)
        val applied = t.applyAction(action)
        assertTrue(applied is com.assetboard.data.ai.ActionApplyResult.Applied)
        val updated = f.notes.note(noteId)!!
        assertTrue(updated.body.contains("第一段思考。"))
        assertTrue(updated.body.contains("第二段补充。"))
    }

    @Test fun applyDiaryProposalSupportsEditedAfterTextAndRejectsBlankEdit() = f.run {
        f.diary.saveBody(day, null, null, "原来的日记")
        val t = tools()
        val proposal = t.proposal("AI 起草的日记")
        assertTrue(t.apply(proposal, editedAfter = "   ") is BodySave.Conflict)
        val saved = t.apply(proposal, editedAfter = "用户微调后的日记  ")
        assertTrue(saved is BodySave.Saved)
        assertEquals("用户微调后的日记", f.diary.entryOn(day)!!.body)
    }

    @Test fun searchDiariesFallsBackToApproximateKeywords() = f.run {
        f.diary.saveBody(day.minusDays(3), null, null, "下午去西湖边慢跑了五公里，顺便喝了美式。")
        val res = tools().call("search_diaries", "query" to "我的西湖跑步记录")
        val items = res["items"]!!.jsonArray
        assertEquals(1, items.size)
        assertEquals(day.minusDays(3).toString(), items.single().jsonObject["date"]!!.jsonPrimitive.content)
        assertTrue(items.single().jsonObject["excerpt"]!!.jsonPrimitive.content.contains("西湖"))
    }
}
