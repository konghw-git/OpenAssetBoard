package com.assetboard.data.ai

import com.assetboard.AppContainer
import com.assetboard.data.BodySave
import com.assetboard.data.DiaryEntry
import com.assetboard.data.DiaryRepository
import com.assetboard.data.DiarySession
import com.assetboard.data.EditorRegistry
import com.assetboard.data.LedgerRepository
import com.assetboard.data.Note
import com.assetboard.data.NoteRepository
import com.assetboard.data.TodoRepository
import com.assetboard.data.WriteGate
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.Ledger
import com.assetboard.domain.Money
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.TodoViews
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate

/**
 * One run's scoped access to local records. Results are bounded pages; no backup or whole-library
 * export is sent to the model. Write proposals remain inert until the user confirms the exact one.
 */
class AssistantTools internal constructor(
    private val ledger: LedgerRepository,
    private val todos: TodoRepository,
    private val diary: DiaryRepository,
    private val notes: NoteRepository,
    private val editors: EditorRegistry,
    private val gate: WriteGate,
    scopes: Set<String> = DEFAULT_SCOPES,
) {
    constructor(container: AppContainer, scopes: Set<String> = DEFAULT_SCOPES) : this(
        container.repository, container.todos, container.diary, container.notes,
        container.editors, container.gate, scopes,
    )

    private val allowed = scopes.toSet()
    private val epoch = gate.bound()
    private val sourceRecords = linkedMapOf<Pair<String, String>, AssistantSource>()
    private val stagedSources = linkedMapOf<Pair<String, String>, AssistantSource>()
    private val proposalRecords = linkedMapOf<String, DiaryProposal>()
    private val consumed = mutableSetOf<String>()
    private val applyLock = Mutex()
    private val toolLock = Mutex()
    private val diaryReads = mutableMapOf<String, DiaryRead>()
    val sources: List<AssistantSource> get() = synchronized(sourceRecords) { sourceRecords.values.toList() }
    val proposals: List<DiaryProposal> get() = synchronized(proposalRecords) { proposalRecords.values.toList() }

    init { require(allowed.all { it in DEFAULT_SCOPES }) { "未知的数据范围" } }

    fun tools(): List<AiAgent.Tool> = buildList {
        if ("assets" in allowed) add(tool("read_assets", "assets", "读取本地账本计算的资产、负债、基金等账户余额和更新时间；用户提到账户或基金时须先读取再回答（结果不是实时行情）", "offset: 从 0 开始的账户序号（可省）", setOf("offset"), ::readAssets))
        if ("todos" in allowed) add(tool("read_todos", "todos", "读取待办标记、日期与备注；规划优先级或有限时间安排时先读取全部未完成，不传 date，以免漏掉未排期重要项；仅用户明确查询某日视图时才按日期筛选", "status: open/completed/all（默认 open）；date: yyyy-MM-dd（可省，规划时默认不传）；offset: 序号（可省）", setOf("status", "date", "offset"), ::readTodos))
        if ("diary" in allowed) {
            add(tool("read_diary", "diary", "读取指定日期日记；长文按字符分页，修改前必须读完全部原文；未保存的编辑会明确标记", "date: yyyy-MM-dd（必填）；offset: 字符位置（可省）", setOf("date", "offset"), ::readDiary))
            add(tool("search_diaries", "diary", "按关键词检索日记原文，返回真实日期及匹配片段", "query: 关键词（必填）；from/to: yyyy-MM-dd（可省）；offset: 结果序号（可省）", setOf("query", "from", "to", "offset"), ::searchDiaries))
            add(tool("propose_diary", "diary", "生成等待用户确认的日记修改预览，不保存、不删除；须先完整读取同一天日记", "date: yyyy-MM-dd（必填）；body: 建议替换后的完整正文（必填，最多 30000 字符）", setOf("date", "body"), ::proposeDiary))
        }
        if ("notes" in allowed) {
            add(tool("search_notes", "notes", "检索笔记并返回真实来源与片段；整句无匹配时有限尝试核心关键词，近似候选须核对原文；不填关键词时浏览最近笔记；按序号翻页", "query: 关键词（可省或空）；offset: 结果序号（可省）", setOf("query", "offset"), ::searchNotes))
            add(tool("read_note", "notes", "读取真实笔记 id 的原文；长文按字符分页", "id: 笔记 id（必填）；offset: 字符位置（可省）", setOf("id", "offset"), ::readNote))
        }
    }

    private fun tool(
        name: String, scope: String, description: String, args: String, keys: Set<String>,
        run: suspend (Map<String, String>) -> String,
    ) = AiAgent.Tool(name, description, args) { values -> toolLock.withLock {
        requireScope(scope)
        require(values.keys.all { it in keys }) { "参数不支持：${values.keys.minus(keys).joinToString().take(80)}" }
        require(values.values.all { it.length <= MAX_BODY }) { "工具参数过长" }
        requireCurrentEpoch()
        stagedSources.clear()
        val result = run(values)
        requireCurrentEpoch()
        val items = (Json.parseToJsonElement(result) as JsonObject)["items"] as? JsonArray
        val returnedIds = items?.mapNotNull { item ->
            val row = item as JsonObject
            ((row["id"] ?: row["date"]) as? JsonPrimitive)?.content
        }?.toSet()
        synchronized(sourceRecords) {
            stagedSources.forEach { (key, source) ->
                if (returnedIds == null || source.kind == "assets" || source.id in returnedIds) sourceRecords[key] = source
            }
        }
        result
    } }

    /** Only previews minted by this instance can be applied; restored chat history is read-only. */
    suspend fun apply(proposal: DiaryProposal): BodySave = applyLock.withLock {
        requireScope("diary")
        if (synchronized(proposalRecords) { proposalRecords[proposal.id] } != proposal || proposal.id in consumed) {
            return@withLock BodySave.Conflict("这份建议已失效或已处理，请重新生成")
        }
        if (gate.epochNow() != epoch.value || gate.frozen.value) {
            return@withLock BodySave.Conflict("数据已恢复或同步更新，请重新生成建议")
        }
        val result = withContext(epoch) {
            diary.applyAssistantProposal(
                strictDate(proposal.date), proposal.entryId, proposal.expectedRev, proposal.before, proposal.after,
            )
        }
        if (result is BodySave.Saved) consumed += proposal.id
        result
    }

    private suspend fun readAssets(args: Map<String, String>): String {
        val offset = offset(args)
        val data = ledger.loadOnce()
        val now = AppClock.millis()
        val localNow = Instant.ofEpochMilli(now).atZone(AppClock.clock.zone)
        val totals = data.currentTotals()
        val liquidity = data.liquidity(now)
        val accounts = data.accounts.filterNot { it.isDisabled }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        fun localDate(at: Long?): LocalDate? = at?.let { Instant.ofEpochMilli(it).atZone(localNow.zone).toLocalDate() }
        val recordDates = accounts.associate { account ->
            val valuations = data.valuationsOf(account.id)
            val flows = data.flowsOf(account.id)
            account.id to AccountRecordDates(
                valuationAt = valuations.maxOfOrNull { it.at },
                flowAt = flows.maxOfOrNull { it.at },
                hasRecordOnQueryDate = valuations.any { localDate(it.at) == localNow.toLocalDate() } ||
                    flows.any { localDate(it.at) == localNow.toLocalDate() },
            )
        }
        val latestDates = recordDates.values.mapNotNull { localDate(it.lastAt) }
        val accountsRecordedToday = recordDates.values.count { it.hasRecordOnQueryDate }
        val page = accounts.drop(offset).take(LIST_PAGE)
        source("assets", "overview", "资产总览", "净资产 ${Money.format(totals.netWorth)} 元")
        val rows = page.map { account ->
            val records = recordDates.getValue(account.id)
            val valueAt = records.valuationAt
            val flowAt = records.flowAt
            val lastAt = records.lastAt
            source("account", account.id, account.name, "${if (data.isLiability(account.id)) "欠款" else "余额"} ${Money.format(data.toDisplay(account.id, data.currentBalance(account.id)))} 元")
            buildJsonObject {
                put("id", account.id); put("name", account.name.take(160))
                put("group", data.groupById[account.groupId]?.name.orEmpty().take(160))
                put("liability", data.isLiability(account.id)); put("includedInTotal", account.includeInTotal)
                put("investment", account.isInvestment)
                put("baselineAt", Instant.ofEpochMilli(account.baselineAt).toString())
                put("lockedUntil", account.lockedUntil?.let { Instant.ofEpochMilli(it).toString() })
                put("balanceYuan", Money.format(data.toDisplay(account.id, data.currentBalance(account.id))))
                put("assetShareOfTotalAssets", if (account.includeInTotal && !data.isLiability(account.id) && totals.assets > 0) {
                    Money.percent(data.currentBalance(account.id), totals.assets)
                } else null)
                put("lastValuationAt", valueAt?.let { Instant.ofEpochMilli(it).toString() })
                put("lastFlowAt", flowAt?.let { Instant.ofEpochMilli(it).toString() })
                put("lastRecordAt", lastAt?.let { Instant.ofEpochMilli(it).toString() })
                put("lastValuationLocalDate", localDate(valueAt)?.toString())
                put("lastFlowLocalDate", localDate(flowAt)?.toString())
                put("lastRecordLocalDate", localDate(lastAt)?.toString())
                put("hasRecordOnQueryDate", records.hasRecordOnQueryDate)
                put("daysSinceLastValuation", valueAt?.let { ((now - it) / DAY_MS).coerceAtLeast(0) })
                if (account.isInvestment) {
                    val baselineCost = account.baselineCost ?: Ledger.baselineValue(account, data.valuationsOf(account.id))
                    put("baselineCostYuan", baselineCost?.let { Money.format(it) })
                    put("netInvestedYuan", data.netInvested(account)?.let { Money.format(it) })
                    put("recordedCumulativePnlYuan", data.pnl(account)?.let { Money.format(it, signed = true) })
                }
            }
        }
        return buildJsonObject {
            put("asOf", Instant.ofEpochMilli(now).toString())
            put("asOfLocalDate", localNow.toLocalDate().toString())
            put("timeZone", localNow.zone.id)
            put("recordFreshness", buildJsonObject {
                put("queryLocalDate", localNow.toLocalDate().toString())
                put("activeAccountCount", accounts.size)
                put("accountsWithRecordsOnQueryDate", accountsRecordedToday)
                put("accountsWithoutFlowRecords", recordDates.values.count { it.flowAt == null })
                put("oldestLatestRecordLocalDate", latestDates.minOrNull()?.toString())
                put("newestLatestRecordLocalDate", latestDates.maxOrNull()?.toString())
                put("basis", "本次查询日期不等于记录日期。汇总覆盖全部未停用账户，不限当前分页；每个账户的最近已记录日期见对应明细。记录日期为估值或流水的业务生效日期，不是本次查询时间，也不是实际录入时间。")
                put("summary", "查询日期：${localNow.toLocalDate()}；该日期有估值或流水记录的账户为 $accountsRecordedToday/${accounts.size} 个。" +
                    if (accountsRecordedToday == 0) "没有当日记录，不能称为当日更新后的余额。" else "不能据此称所有账户均已在当日更新。")
            })
            put("basis", "本地已记录的余额，不是银行实时余额；盈亏基于已录入估值和流水，不代表全部资产变化")
            put("pnlBasis", "recordedCumulativePnlYuan 是余额减净投入 netInvestedYuan 的账本累计盈亏；净投入由期初成本加期初之后的净资金投入构成。期初成本可以来自建账前的真实持有成本，累计盈亏可能包含期初已带入的盈亏。baselineAt 只是账本起点，不是购入日期或收益产生期间；即便期初与最近估值在同一天，也不能据此断言首日、昨日或一天赚了这些金额。它不是单日收益，也不是实时收益。")
            put("recordTimeBasis", "lastRecordAt 是最近估值时间与最近流水时间的较晚者；它不证明存在流水。lastFlowAt 为 null 表示该账户没有已记录流水。时间戳带 Z 的为 UTC，请结合 timeZone 解读本地日期。")
            put("assetsYuan", Money.format(totals.assets)); put("liabilitiesYuan", Money.format(-totals.liabilities))
            put("netWorthYuan", Money.format(totals.netWorth))
            put("availableCashYuan", Money.format(liquidity.cash))
            put("investmentAssetsYuan", Money.format(liquidity.invested))
            put("lockedNonInvestmentYuan", Money.format(liquidity.locked))
            put("liquidityBasis", "可用现金排除投资账户和未解锁账户；投资账户的锁定期另见 lockedUntil，不应当作现金")
            put("repaymentBasis", "用本账本内两个都计入净资产的账户偿还本金时，付款账户资产与负债同额减少，净资产不变；若从现金账户付款，付款账户的现金余额实际减少相同金额（从可用现金账户付款，可用现金同额减少）；这不是现金不变的账户重分类。利息与手续费另计。不能把负债余额凭空清零称为还款，也不能称为净资产增加。")
            put("allocationBasis", "资产配置占比的分母统一为总资产 assetsYuan，不是净资产 netWorthYuan；负债与不计入总额的账户不计算资产占比，总资产不大于 0 时占比为 null。")
            put("availableCashShareOfTotalAssets", if (totals.assets > 0) Money.percent(liquidity.cash, totals.assets) else null)
            put("investmentShareOfTotalAssets", if (totals.assets > 0) Money.percent(liquidity.invested, totals.assets) else null)
            put("lockedNonInvestmentShareOfTotalAssets", if (totals.assets > 0) Money.percent(liquidity.locked, totals.assets) else null)
            put("lastStocktakeAt", data.snapshots.maxOfOrNull { it.at }?.let { Instant.ofEpochMilli(it).toString() })
            listPage(offset, accounts.size, rows, maxRowCharacters = 7_500)
        }.toString()
    }

    private suspend fun readTodos(args: Map<String, String>): String {
        val offset = offset(args)
        val status = args["status"] ?: "open"
        require(status in setOf("open", "completed", "all")) { "status 仅支持 open、completed、all" }
        val date = args["date"]?.let(::strictDate)
        val data = todos.loadOnce()
        val rows = data.todos.filter { todo ->
            todo.deletedAt == null && when (status) {
                "open" -> TodoViews.isOpen(todo)
                "completed" -> TodoViews.isLogged(todo)
                else -> true
            } && (date == null || if (TodoViews.isLogged(todo)) {
                todo.completedAt?.let { TodoViews.localDate(it) == date } == true
            } else TodoViews.inToday(todo, date))
        }.sortedWith(compareBy({ !it.important }, { it.deadline ?: "9999" }, { it.planDate ?: "9999" }, { it.sortOrder }, { it.id }))
        val page = rows.drop(offset).take(LIST_PAGE).map { todo ->
            source("todo", todo.id, todo.title, todo.notes.take(EXCERPT))
            buildJsonObject {
                put("id", todo.id); put("title", todo.title.take(160)); put("important", todo.important)
                put("planDate", todo.planDate); put("deadline", todo.deadline)
                put("remindTime", todo.remindTime); put("remindBeforeMinutes", todo.remindBefore)
                put("status", if (TodoViews.isOpen(todo)) "open" else if (TodoViews.isLogged(todo)) "completed" else "ended")
                put("list", data.listById[todo.listId]?.name?.take(100))
                put("listArchived", data.listById[todo.listId]?.archivedAt != null)
                put("notes", todo.notes.take(NOTE_LIMIT)); put("notesTruncated", todo.notes.length > NOTE_LIMIT)
                put("completedAt", todo.completedAt?.let { Instant.ofEpochMilli(it).toString() })
                put("overdue", TodoViews.isOpen(todo) && TodoViews.isOverdue(todo, date ?: AppClock.today()))
                val checklist = data.checklistByTodo[todo.id].orEmpty().sortedBy { it.sortOrder }
                put("checklistCount", checklist.size)
                put("checklistTruncated", checklist.size > 5 || checklist.take(5).any { it.text.length > 80 })
                put("checklist", JsonArray(checklist.take(5).map {
                    buildJsonObject { put("text", it.text.take(80)); put("done", it.done) }
                }))
            }
        }
        return buildJsonObject {
            put("filter", "status=$status；date=${date ?: "不限"}；排序为重要标记、截止日、计划日，不自动修改优先级")
            put("hasStructuredDurationEstimates", false)
            put("durationBasis", "待办没有结构化预计耗时。不能从标题、重要标记或截止日推定耗时，也禁止替任务编造具体分钟数（包括“限时几分钟内完成”或猜测“是否只需几分钟搞定”）；用户未给估时时，先按记录给出优先顺序，再请用户补充耗时，或说明在可用时间内按优先级先推进第一项但不承诺能完成。只有备注明确记录的耗时可以引用。")
            put("planningBasis", if (status == "open") {
                "返回顺序是列表排序，不是必须照做的执行次序；说明依据时一律用中文“截止日期”“计划日期”“重要标记”，不得输出英文键名。无截止日表示时间约束未知，不能称为没有时间缓冲。" +
                    if (date != null) "本次仅筛选所选日期，可能遗漏未排期的重要事项；安排优先级或有限时段时应另查不带日期的全部未完成项。"
                    else "本次包含未排期的重要事项，规划时应综合比较；不要仅因用户说今天有空就缩成今日视图。"
            } else "已完成事项按实际完成记录判断；计划日期和标题本身不证明已经完成。")
            listPage(offset, rows.size, page)
        }.toString()
    }

    private suspend fun readDiary(args: Map<String, String>): String {
        val date = strictDate(required(args, "date", 10))
        val offset = offset(args, MAX_OFFSET)
        val entry = diary.entryOn(date)
        val pending = editors.filterIsInstance<DiarySession>().filter { it.date == date && it.dirty }
        require(pending.size <= 1) { "这一天有多处未保存的编辑，请先保存后重试" }
        val body = pending.firstOrNull()?.text?.value ?: entry?.body.orEmpty()
        require(offset <= body.length) { "offset 超出正文长度，请从 0 重新读取" }
        if (pending.isEmpty()) {
            val prior = diaryReads[date.toString()]
            val read = DiaryRead(entry, body, 0)
            val same = prior?.entry?.id == entry?.id && prior?.entry?.bodyRev == entry?.bodyRev && prior?.body == body
            val through = if (same) prior.through else 0
            diaryReads[date.toString()] = read.copy(through = if (offset <= through) maxOf(through, textPageEnd(body, offset)) else through)
        } else diaryReads.remove(date.toString())
        source("diary", date.toString(), "$date 日记", body.take(EXCERPT))
        return buildJsonObject {
            put("date", date.toString()); put("entryId", entry?.id)
            put("weekday", Recurrence.weekName(date.dayOfWeek)); put("weekdayIso", date.dayOfWeek.value)
            put("exists", entry != null || pending.isNotEmpty())
            put("unsavedEditor", pending.isNotEmpty())
            put("canPropose", pending.isEmpty() && body.length <= MAX_BODY && diaryReads[date.toString()]?.through == body.length)
            put("notice", if (pending.isNotEmpty()) "以下是尚未保存的编辑原文；请先保存并重新读取，再提出修改" else "修改前须读取全部分页；提出建议不会保存")
            textPage(body, offset)
        }.toString()
    }

    private suspend fun searchNotes(args: Map<String, String>): String {
        val query = args["query"].orEmpty().trim()
        require(query.length <= 100) { "query 不能超过 100 字符" }
        val offset = offset(args)
        val exact = if (query.isEmpty()) {
            notes.observeNotes().first().filter { it.deletedAt == null }
                .sortedWith(compareByDescending<Note> { it.updatedAt }.thenBy { it.id })
                .take(offset + SEARCH_PAGE + 1)
        } else notes.searchResults(query, null, null, offset + SEARCH_PAGE + 1).first().filter { it.deletedAt == null }
        val approximate = if (query.isNotEmpty() && exact.isEmpty()) approximateNotes(query) else null
        val matches = approximate?.notes ?: exact
        val page = matches.drop(offset).take(SEARCH_PAGE).map { note ->
            val matched = approximate?.terms?.filter { note.body.contains(it, ignoreCase = true) }.orEmpty()
            val anchor = matched.minByOrNull { note.body.indexOf(it, ignoreCase = true) } ?: query
            val snippet = excerpt(note.body, anchor)
            source("note", note.id, note.title, snippet)
            buildJsonObject {
                put("id", note.id); put("title", note.title.take(160)); put("excerpt", snippet)
                put("excerptOnly", snippet != note.body); put("bodyLength", note.body.length)
                put("updatedAt", Instant.ofEpochMilli(note.updatedAt).toString())
                if (approximate != null) put("matchedTerms", JsonArray(matched.map { JsonPrimitive(it) }))
            }
        }
        val base = Json.parseToJsonElement(searchPage(query, offset, matches.size, page)).jsonObject
        return buildJsonObject {
            base.forEach { (key, value) -> put(key, value) }
            put("searchMode", when { query.isEmpty() -> "recent"; approximate != null -> "approximate_keywords"; else -> "exact" })
            put("candidateLimited", approximate?.limited == true)
            if (approximate != null) {
                put("notice", "原查询没有连续匹配；以下仅为近似关键词候选，不保证表达同一意思，必须核对来源原文。" +
                    if (approximate.limited) "候选检索已达上限，不是全部笔记；hasMore 只表示本批候选是否还有下一页，请缩小或更换关键词继续查找。"
                    else "hasMore 只表示本批关键词候选是否还有下一页，不能据此断言不存在其他相关笔记。")
            }
        }.toString()
    }

    /** A bounded lexical fallback, not an embedding or a claim to understand the whole library. */
    private suspend fun approximateNotes(query: String): ApproximateNotes {
        val raw = NOTE_TOKENS.findAll(query).map { it.value }.toList()
        val identifiers = raw.filter { word -> word.any(Char::isDigit) }.distinct()
        val cores = raw.mapNotNull { token ->
            val word = if (token.any { it.code in 0x3400..0x9fff }) {
                NOTE_FILLERS.fold(token) { value, filler -> value.replace(filler, "") }.trim('的', '了', '我', '想', '请', '把', '是', '在')
            } else token.lowercase(java.util.Locale.ROOT)
            word.takeIf { it.length >= 2 && it !in NOTE_GENERIC }
        }.distinct()
        val pairs = cores.filter { it.all { char -> char.code in 0x3400..0x9fff } }.flatMap { word ->
            word.windowed(2).filter { it !in NOTE_GENERIC }
        }
        val terms = (identifiers + cores + pairs).distinct().take(MAX_NOTE_TERMS)
        val candidates = linkedMapOf<String, Note>()
        var limited = false
        for (term in terms) {
            val found = notes.searchResults(term, null, null, NOTE_CANDIDATES_PER_TERM + 1).first()
                .filter { it.deletedAt == null }
            if (found.size > NOTE_CANDIDATES_PER_TERM) limited = true
            found.take(NOTE_CANDIDATES_PER_TERM).forEach { note ->
                // Numbers and reference codes remain literal: a missing ID must not match a generic word.
                if (identifiers.all { note.body.contains(it, ignoreCase = true) }) candidates[note.id] = note
            }
        }
        fun score(note: Note): Int = terms.sumOf { term ->
            when {
                note.title.contains(term, ignoreCase = true) -> 8 + term.length.coerceAtMost(8)
                note.body.contains(term, ignoreCase = true) -> 3 + term.length.coerceAtMost(8)
                else -> 0
            }
        }
        val ranked = candidates.values.sortedWith(compareByDescending<Note> { score(it) }.thenByDescending { it.updatedAt }.thenBy { it.id })
        return ApproximateNotes(ranked.take(MAX_NOTE_CANDIDATES), terms, limited || ranked.size > MAX_NOTE_CANDIDATES)
    }

    private suspend fun readNote(args: Map<String, String>): String {
        val id = required(args, "id", 200)
        val offset = offset(args, MAX_OFFSET)
        val note = notes.note(id)?.takeIf { it.deletedAt == null } ?: throw IllegalArgumentException("笔记不存在或已删除")
        require(offset <= note.body.length) { "offset 超出正文长度，请从 0 重新读取" }
        source("note", note.id, note.title, note.body.drop(offset).take(EXCERPT))
        return buildJsonObject {
            put("id", note.id); put("title", note.title.take(160)); put("updatedAt", Instant.ofEpochMilli(note.updatedAt).toString())
            textPage(note.body, offset)
        }.toString()
    }

    private suspend fun searchDiaries(args: Map<String, String>): String {
        val query = query(args)
        val offset = offset(args)
        val from = args["from"]?.let(::strictDate)
        val to = args["to"]?.let(::strictDate)
        require(from == null || to == null || !from.isAfter(to)) { "from 不能晚于 to" }
        val matches = diary.searchResults(query, from, to, offset + SEARCH_PAGE + 1).first().filter { it.deletedAt == null }
        val page = matches.drop(offset).take(SEARCH_PAGE).map { entry ->
            val snippet = excerpt(entry.body, query)
            source("diary", entry.date, "${entry.date} 日记", snippet)
            buildJsonObject {
                put("date", entry.date); put("entryId", entry.id); put("excerpt", snippet)
                put("excerptOnly", true); put("bodyLength", entry.body.length)
            }
        }
        return searchPage(query, offset, matches.size, page)
    }

    private suspend fun proposeDiary(args: Map<String, String>): String {
        val date = strictDate(required(args, "date", 10))
        val after = required(args, "body", MAX_BODY)
        val read = diaryReads[date.toString()] ?: throw IllegalArgumentException("请先调用 read_diary 读取这一天的完整原文")
        require(read.body.length <= MAX_BODY && read.through == read.body.length) { "尚未读完原文，或原文超过 30000 字符，不能安全替换" }
        require(editors.none { it is DiarySession && it.date == date && it.dirty }) { "这一天有未保存的编辑，请先保存并重新读取" }
        val now = diary.entryOn(date)
        require(now?.id == read.entry?.id && now?.bodyRev == read.entry?.bodyRev && now?.body.orEmpty() == read.body) {
            "日记已发生变化，请重新读取后再提出修改"
        }
        val proposal = DiaryProposal(newId(), date.toString(), read.body, after, now?.id, now?.bodyRev)
        synchronized(proposalRecords) {
            require(proposalRecords.size < MAX_PROPOSALS) { "本轮建议已达到上限，请先处理已有建议" }
            proposalRecords[proposal.id] = proposal
        }
        return buildJsonObject {
            put("proposalId", proposal.id); put("date", proposal.date)
            put("status", "awaiting_user_confirmation"); put("saved", false)
            put("notice", "仅生成修改预览。用户点击确认前不会改变日记，不得声称已保存。")
        }.toString()
    }

    private fun requireScope(scope: String) { require(scope in allowed) { "未允许访问${scopeLabel(scope)}" } }
    private fun requireCurrentEpoch() {
        check(gate.epochNow() == epoch.value && !gate.frozen.value) { "数据已恢复或同步更新，请重新发起提问" }
    }

    private fun source(kind: String, id: String, title: String, excerpt: String) {
        stagedSources[kind to id] = AssistantSource(kind, id, title.take(160), excerpt.take(EXCERPT))
    }

    private fun JsonObjectBuilder.listPage(offset: Int, total: Int, rows: List<JsonObject>, maxRowCharacters: Int = 9_500) {
        val page = boundedRows(rows, maxRowCharacters)
        put("offset", offset); put("total", total); put("returned", page.size)
        put("hasMore", offset + page.size < total)
        put("nextOffset", if (offset + page.size < total) JsonPrimitive(offset + page.size) else JsonNull)
        put("items", JsonArray(page))
    }

    private fun searchPage(query: String, offset: Int, fetched: Int, rows: List<JsonObject>): String = buildJsonObject {
        val page = boundedRows(rows)
        put("query", query); put("offset", offset); put("returned", page.size)
        put("mode", if (query.isEmpty()) "recent" else "search")
        put("hasMore", fetched > offset + page.size)
        put("nextOffset", if (fetched > offset + page.size) JsonPrimitive(offset + page.size) else JsonNull)
        put("notice", "当 excerptOnly=false 时摘录已是全文；为 true 时如需更多上下文请读取原文，hasMore=true 时还有结果")
        put("items", JsonArray(page))
    }.toString()

    private fun JsonObjectBuilder.textPage(body: String, offset: Int) {
        val end = textPageEnd(body, offset)
        put("offset", offset); put("totalCharacters", body.length); put("body", body.substring(offset, end))
        put("truncated", offset > 0 || end < body.length)
        put("nextOffset", if (end < body.length) JsonPrimitive(end) else JsonNull)
    }

    /** Account for JSON escaping too: control-heavy text must not be truncated by the agent. */
    private fun textPageEnd(body: String, offset: Int): Int {
        var low = offset
        var high = minOf(body.length, offset + TEXT_PAGE)
        while (low < high) {
            val middle = low + (high - low + 1) / 2
            if (JsonPrimitive(body.substring(offset, middle)).toString().length <= 8_500) low = middle else high = middle - 1
        }
        if (low in (offset + 1) until body.length && Character.isHighSurrogate(body[low - 1]) && Character.isLowSurrogate(body[low])) low--
        return low
    }

    private fun boundedRows(rows: List<JsonObject>, maxCharacters: Int = 9_500): List<JsonObject> {
        var length = 0
        return rows.takeWhile { row ->
            length += row.toString().length + 1
            length <= maxCharacters
        }.also { require(rows.isEmpty() || it.isNotEmpty()) { "单条记录过长，请缩小查询范围" } }
    }

    private fun required(args: Map<String, String>, key: String, max: Int): String =
        args[key]?.takeIf { it.isNotBlank() && it.length <= max }
            ?: throw IllegalArgumentException("$key 必填且不能超过 $max 字符")

    private fun offset(args: Map<String, String>, max: Int = MAX_SEARCH_OFFSET): Int = args["offset"]?.let {
        it.toIntOrNull()?.takeIf { value -> value in 0..max }
            ?: throw IllegalArgumentException("offset 必须是 0 到 $max 的整数")
    } ?: 0

    private fun query(args: Map<String, String>) = required(args, "query", 100).trim()

    private fun strictDate(value: String): LocalDate {
        require(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) { "日期必须为 yyyy-MM-dd" }
        return try { LocalDate.parse(value) } catch (_: java.time.DateTimeException) { throw IllegalArgumentException("日期无效：$value") }
    }

    private fun excerpt(body: String, query: String): String {
        val match = body.indexOf(query, ignoreCase = true).coerceAtLeast(0)
        val start = (match - 60).coerceAtLeast(0)
        return (if (start > 0) "…" else "") + body.drop(start).take(EXCERPT - 2) + if (body.length > start + EXCERPT - 2) "…" else ""
    }

    private data class DiaryRead(val entry: DiaryEntry?, val body: String, val through: Int)
    private data class AccountRecordDates(val valuationAt: Long?, val flowAt: Long?, val hasRecordOnQueryDate: Boolean) {
        val lastAt: Long? get() = listOfNotNull(valuationAt, flowAt).maxOrNull()
    }
    private data class ApproximateNotes(val notes: List<Note>, val terms: List<String>, val limited: Boolean)

    companion object {
        val DEFAULT_SCOPES: Set<String> = setOf("assets", "todos", "diary", "notes")
        private const val LIST_PAGE = 20
        private const val SEARCH_PAGE = 10
        private const val MAX_NOTE_TERMS = 8
        private const val NOTE_CANDIDATES_PER_TERM = 32
        private const val MAX_NOTE_CANDIDATES = 80
        private val NOTE_TOKENS = Regex("[\\p{IsHan}]+|[A-Za-z0-9]+(?:[_-][A-Za-z0-9]+)*")
        private val NOTE_FILLERS = listOf("不存在", "有没有", "找一下", "记一下", "我的", "笔记", "记录", "一下", "关于", "有关", "查找", "搜索", "帮我", "帮忙", "请问", "那篇", "这篇", "内容")
        private val NOTE_GENERIC = NOTE_FILLERS.toSet() + setOf("下来", "这个", "那个", "什么", "怎么", "一些", "一篇", "相关", "my", "notes", "note", "record", "about", "find")
        private const val TEXT_PAGE = 6_000
        private const val MAX_BODY = 30_000
        private const val MAX_SEARCH_OFFSET = 10_000
        private const val MAX_OFFSET = 1_000_000
        private const val MAX_PROPOSALS = 4
        private const val EXCERPT = 220
        private const val NOTE_LIMIT = 500
        private const val DAY_MS = 86_400_000L
        private fun scopeLabel(scope: String) = when (scope) {
            "assets" -> "资产"; "todos" -> "待办"; "diary" -> "日记"; "notes" -> "笔记"; else -> scope
        }
    }
}
