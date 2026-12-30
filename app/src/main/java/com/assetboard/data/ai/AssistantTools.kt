package com.assetboard.data.ai

import com.assetboard.AppContainer
import com.assetboard.data.BillCategoryRow
import com.assetboard.data.BodySave
import com.assetboard.data.CountdownRepository
import com.assetboard.data.DiaryEntry
import com.assetboard.data.DiaryRepository
import com.assetboard.data.DiarySession
import com.assetboard.data.EditorRegistry
import com.assetboard.data.FlowKind
import com.assetboard.data.FoodRepository
import com.assetboard.data.GoalRepository
import com.assetboard.data.HabitRepository
import com.assetboard.data.HealthRepository
import com.assetboard.data.LedgerRepository
import com.assetboard.data.MoneyFlow
import com.assetboard.data.Note
import com.assetboard.data.NoteRepository
import com.assetboard.data.NoteSession
import com.assetboard.data.NoteText
import com.assetboard.data.SettingsStore
import com.assetboard.data.StaleAction
import com.assetboard.data.TodoDraft
import com.assetboard.data.TodoRepository
import com.assetboard.data.WriteGate
import com.assetboard.data.WriteRejected
import com.assetboard.data.net.WeatherService
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.AssistantContextPin
import com.assetboard.domain.AssistantExecutionReceipt
import com.assetboard.domain.AssistantGenerativeCard
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolset
import com.assetboard.domain.Bills
import com.assetboard.domain.Countdowns
import com.assetboard.domain.DiaryFormat
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.GenerativeCardItem
import com.assetboard.domain.GenerativeCardMetric
import com.assetboard.domain.Ledger
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Money
import com.assetboard.domain.Mood
import com.assetboard.domain.NetWorthTrend
import com.assetboard.domain.ToolRiskTier
import com.assetboard.domain.health.Energy
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.TodoViews
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Outcome of confirming a non-diary structured write action proposal. */
sealed interface ActionApplyResult {
    data class Applied(
        val summary: String,
        val source: AssistantSource? = null,
        val receipt: AssistantExecutionReceipt? = null,
    ) : ActionApplyResult
    data class Conflict(val reason: String) : ActionApplyResult
}

/** Outcome of confirming a diary edit proposal, carrying an optional sync-safe Undo receipt. */
data class DiaryApplyOutcome(
    val save: BodySave,
    val receipt: AssistantExecutionReceipt? = null,
)

/**
 * One run's scoped access to local records across all 28 Room tables.
 * Supports both legacy 14-tool proposal mode (default in internal test constructor)
 * and full Super Agent mode ([forSuperAgent]) with dynamic toolsets, 4-tier autonomy,
 * sync-safe RollbackEngine recording, Core Memory, optional Web Fetch, and Generative UI cards.
 */
class AssistantTools internal constructor(
    internal val ledger: LedgerRepository,
    internal val todos: TodoRepository,
    internal val diary: DiaryRepository,
    internal val notes: NoteRepository,
    internal val editors: EditorRegistry,
    internal val gate: WriteGate,
    scopes: Set<String> = DEFAULT_SCOPES,
    internal val habits: HabitRepository? = null,
    internal val health: HealthRepository? = null,
    internal val food: FoodRepository? = null,
    internal val countdowns: CountdownRepository? = null,
    internal val goal: GoalRepository? = null,
    internal val superAgent: Boolean = false,
    internal val autonomyMode: AssistantAutonomyMode = AssistantAutonomyMode.SMART,
    internal val webEnabled: Boolean = false,
    internal val networkEnabled: () -> Boolean = { true },
    internal val hideAmounts: () -> Boolean = { false },
    internal val memory: AssistantMemoryStore? = null,
    internal val rollback: RollbackEngine? = null,
    internal val turnId: String = newId(),
    internal val conversationId: String = "",
    internal val messageId: String = "",
    initialPrompt: String = "",
    private val contextPins: List<AssistantContextPin> = emptyList(),
    internal val settings: SettingsStore? = null,
    internal val customBillCategories: suspend () -> List<BillCategoryRow> = { emptyList() },
    priorToolsets: Set<AssistantToolset> = emptySet(),
) {
    constructor(container: AppContainer, scopes: Set<String> = DEFAULT_SCOPES) : this(
        container.repository, container.todos, container.diary, container.notes,
        container.editors, container.gate, scopes,
        container.habits, container.health, container.food,
        container.countdowns, container.goal,
        superAgent = false,
        memory = container.assistantMemory,
        rollback = container.rollbackEngine,
        settings = container.settings,
        customBillCategories = { runCatching { container.db.dao().billCategories() }.getOrDefault(emptyList()) },
    )

    internal fun currencySymbol(): String = settings?.currency?.value?.symbol ?: "¥"

    internal val allowed = scopes.toSet()
    internal val epoch = gate.bound()
    private val sourceRecords = linkedMapOf<Pair<String, String>, AssistantSource>()
    private val stagedSources = linkedMapOf<Pair<String, String>, AssistantSource>()
    private val proposalRecords = linkedMapOf<String, DiaryProposal>()
    private val actionRecords = linkedMapOf<String, PendingAction>()
    private val receiptRecords = mutableListOf<AssistantExecutionReceipt>()
    private val cardRecords = linkedMapOf<String, AssistantGenerativeCard>()
    private val consumed = mutableSetOf<String>()
    private val applyLock = Mutex()
    private val toolLock = Mutex()
    internal val diaryReads = mutableMapOf<String, DiaryRead>()
    private val activeToolsetsSet = linkedSetOf<AssistantToolset>()

    val sources: List<AssistantSource> get() = synchronized(sourceRecords) { sourceRecords.values.toList() }
    val proposals: List<DiaryProposal> get() = synchronized(proposalRecords) { proposalRecords.values.toList() }
    val actions: List<AssistantActionProposal> get() = synchronized(actionRecords) { actionRecords.values.map { it.proposal } }
    val receipts: List<AssistantExecutionReceipt> get() = synchronized(receiptRecords) { receiptRecords.toList() }
    val cards: List<AssistantGenerativeCard> get() = synchronized(cardRecords) { cardRecords.values.toList() }

    init {
        require(allowed.all { it in DEFAULT_SCOPES }) { "未知的数据范围" }
        if (superAgent) {
            activeToolsetsSet += AssistantToolset.CORE
            activeToolsetsSet += predictInitialToolsets(initialPrompt, allowed, contextPins, priorToolsets)
            if (webEnabled && networkEnabled()) activeToolsetsSet += AssistantToolset.WEB
        }
    }

    internal fun activateToolsets(requested: List<AssistantToolset>): List<AssistantToolset> {
        val added = mutableListOf<AssistantToolset>()
        synchronized(activeToolsetsSet) {
            for (ts in requested) {
                val allowedScope = ts.scope == null || ts.scope in allowed
                val webOk = ts != AssistantToolset.WEB || (webEnabled && networkEnabled())
                if (allowedScope && webOk && activeToolsetsSet.add(ts)) {
                    added += ts
                }
            }
        }
        return added
    }

    fun activeToolsets(): Set<AssistantToolset> = synchronized(activeToolsetsSet) { activeToolsetsSet.toSet() }

    fun unloadedToolsets(): List<AssistantToolset> {
        val active = activeToolsets()
        return AssistantToolset.entries.filter { ts ->
            ts !in active &&
                (ts.scope == null || ts.scope in allowed) &&
                (ts != AssistantToolset.WEB || (webEnabled && networkEnabled()))
        }
    }

    /** Zero-round live context header & `@` pin excerpt pre-injection into Super Agent system prompt. */
    suspend fun buildLiveContextHeader(hideAmounts: Boolean = false): String = buildDynamicContext(hideAmounts)

    suspend fun buildDynamicContext(hideAmounts: Boolean = false): String {
        val today = AppClock.today()
        val sym = currencySymbol()
        val lines = mutableListOf<String>()
        lines += "日期：$today（${Recurrence.weekName(today.dayOfWeek)}）"
        if ("todos" in allowed) {
            runCatching {
                val td = todos.loadOnce()
                val open = td.todos.filter { it.deletedAt == null && TodoViews.isOpen(it) }
                val todayCount = open.count { TodoViews.inToday(it, today) }
                val overdue = open.count { TodoViews.isOverdue(it, today) }
                lines += "待办：共 ${open.size} 条未完成（今日 $todayCount 条，逾期 $overdue 条）"
            }
        }
        if ("diary" in allowed) {
            runCatching {
                val h = habits?.observeDay(today)?.first()
                if (h != null && h.due > 0) lines += "今日打卡：${h.done}/${h.due}"
                val hasDiary = diary.entryOn(today)?.body?.isNotBlank() == true
                lines += if (hasDiary) "今日日记：已写" else "今日日记：空白"
            }
        }
        if ("assets" in allowed && !hideAmounts) {
            runCatching {
                val data = ledger.loadOnce()
                val totals = data.currentTotals()
                val lastSnap = data.snapshots.maxOfOrNull { it.at }
                val daysAgo = lastSnap?.let { ChronoUnit.DAYS.between(Instant.ofEpochMilli(it).atZone(AppClock.clock.zone).toLocalDate(), today) }
                lines += "资产：净资产 $sym${Money.format(totals.netWorth)}（${data.accounts.count { !it.isDisabled }} 个活跃账户" +
                    (daysAgo?.let { "，距上次盘点 ${it} 天" } ?: "") + "）"
            }
        }
        if (contextPins.isNotEmpty()) {
            val pinDetails = mutableListOf<String>()
            for (pin in contextPins) {
                when (pin.kind) {
                    "note" -> if ("notes" in allowed) {
                        runCatching {
                            val note = notes.note(pin.id)?.takeIf { it.deletedAt == null }
                            if (note != null) {
                                synchronized(sourceRecords) {
                                    sourceRecords["note" to note.id] = AssistantSource("note", note.id, note.title, note.body.take(EXCERPT))
                                }
                                val preview = note.body.take(300)
                                val tail = if (note.body.length > 300) "…（共 ${note.body.length} 字，需全文可调用 read_note）" else "（已是完整正文）"
                                pinDetails += "- [笔记 id=${note.id}] 《${note.title}》：$preview$tail"
                            }
                        }
                    }
                    "todo" -> if ("todos" in allowed) {
                        runCatching {
                            val t = todos.todo(pin.id)?.takeIf { it.deletedAt == null }
                            if (t != null) {
                                synchronized(sourceRecords) {
                                    sourceRecords["todo" to t.id] = AssistantSource("todo", t.id, t.title, t.notes.take(EXCERPT))
                                }
                                val meta = listOfNotNull(
                                    if (TodoViews.isOpen(t)) "未完成" else "已完成",
                                    t.planDate?.let { "计划 $it" },
                                    t.deadline?.let { "截止 $it" },
                                    if (t.important) "重要" else null,
                                ).joinToString("，")
                                val notePart = t.notes.take(300).ifBlank { "无备注" }
                                pinDetails += "- [待办 id=${t.id}] 「${t.title}」（$meta）：$notePart"
                            }
                        }
                    }
                    "diary" -> if ("diary" in allowed) {
                        runCatching {
                            val d = LocalDate.parse(pin.id)
                            val entry = diary.entryOn(d)
                            val body = entry?.body.orEmpty()
                            synchronized(sourceRecords) {
                                sourceRecords["diary" to pin.id] = AssistantSource("diary", pin.id, "${pin.id} 日记", body.take(EXCERPT))
                            }
                            val preview = if (body.isBlank()) {
                                "（当日日记空白）"
                            } else {
                                body.take(300) + if (body.length > 300) "…（共 ${body.length} 字，修改前仍须先调 read_diary 读取全文）" else "（共 ${body.length} 字；若需修改仍须先调 read_diary）"
                            }
                            pinDetails += "- [日记 date=${pin.id}]：$preview"
                        }
                    }
                    "account", "assets" -> if ("assets" in allowed && !hideAmounts) {
                        runCatching {
                            val data = ledger.loadOnce()
                            val acc = data.accountById[pin.id]
                            if (acc != null) {
                                val disp = data.toDisplay(acc.id, data.currentBalance(acc.id))
                                synchronized(sourceRecords) {
                                    sourceRecords["account" to acc.id] = AssistantSource("account", acc.id, acc.name, "$sym${Money.format(disp)}")
                                }
                                pinDetails += "- [账户 id=${acc.id}] 「${acc.name}」：当前${if (data.isLiability(acc.id)) "欠款" else "余额"} $sym${Money.format(disp)}"
                            }
                        }
                    }
                }
            }
            if (pinDetails.isNotEmpty()) {
                lines += "用户通过 @ 显式引用的记录摘要（若摘要已足以回答可直接作答，无需重复检索）：\n" + pinDetails.joinToString("\n")
            } else {
                val safePins = if (hideAmounts) contextPins.filterNot { it.kind == "account" || it.kind == "assets" } else contextPins
                if (safePins.isNotEmpty()) {
                    lines += "用户通过 @ 显式引用的记录：" + safePins.joinToString("；") { "${it.kind}:${it.title}(id=${it.id})" }
                }
            }
        }
        return lines.joinToString("\n")
    }

    fun tools(): List<AiAgent.Tool> {
        if (!superAgent) return legacyTools()
        val active = activeToolsets()
        val raw = buildList {
            // Core always-on tools
            addAll(buildCoreTools())
            // Primary read tools for every authorized scope are always ready on Round 1 (zero missed ambiguous reads!)
            if ("assets" in allowed && AssistantToolset.ASSETS !in active) {
                add(tool("read_assets", "assets", "读取本地账本的资产负债汇总、分组列表、净资产目标、近期盘点趋势与各账户余额和累计盈亏", "offset: 账户序号（可省）", setOf("offset"), ::readAssets, ToolRiskTier.READ, AssistantToolset.ASSETS))
            }
            if ("todos" in allowed && AssistantToolset.TODOS !in active) {
                add(tool("read_todos", "todos", "读取待办事项、日期、清单与子清单", "status; date; query; offset", setOf("status", "date", "query", "offset"), ::readTodos, ToolRiskTier.READ, AssistantToolset.TODOS))
            }
            if ("diary" in allowed && AssistantToolset.LIFE !in active) {
                add(tool("read_diary", "diary", "读取指定日期日记原文与当日心情/天气/打卡概览", "date; offset", setOf("date", "offset"), ::readDiary, ToolRiskTier.READ, AssistantToolset.LIFE))
            }
            if ("notes" in allowed && AssistantToolset.NOTES !in active) {
                add(tool("search_notes", "notes", "检索笔记并返回真实来源、主题与片段", "query; offset", setOf("query", "offset"), ::searchNotes, ToolRiskTier.READ, AssistantToolset.NOTES))
                add(tool("read_note", "notes", "读取真实笔记 id 的全文", "id; offset", setOf("id", "offset"), ::readNote, ToolRiskTier.READ, AssistantToolset.NOTES))
            }
            // Full domain toolsets (pre-activated heuristically or loaded on demand via load_toolset)
            if (AssistantToolset.ASSETS in active && "assets" in allowed) {
                addAll(buildAssetTools())
            }
            if (AssistantToolset.TODOS in active && "todos" in allowed) {
                addAll(buildTodoTools())
            }
            if (AssistantToolset.LIFE in active && "diary" in allowed) {
                addAll(buildLifeTools())
            }
            if (AssistantToolset.NOTES in active && "notes" in allowed) {
                addAll(buildNoteTools())
            }
            if (AssistantToolset.WEB in active && webEnabled && networkEnabled()) {
                add(buildWebFetchTool())
            }
        }
        return if (autonomyMode == AssistantAutonomyMode.READ_ONLY) {
            raw.filter { it.riskTier == ToolRiskTier.READ }
        } else {
            raw
        }
    }

    private fun legacyTools(): List<AiAgent.Tool> = buildList {
        if ("assets" in allowed) {
            add(tool("read_assets", "assets", "读取本地账本的资产负债汇总、净资产目标、近期盘点趋势与各账户余额和盈亏（非实时行情）", "offset: 从 0 开始的账户序号（可省）", setOf("offset"), ::readAssets))
            add(tool("read_bills", "assets", "读取日期区间内的记账收支明细与分类汇总（默认最近 30 天），支持按收支类型和关键词筛选", "from/to: yyyy-MM-dd（可省）；kind: expense/income/all；query: 关键词（可省）；offset: 序号（可省）", setOf("from", "to", "kind", "query", "offset"), ::readBills))
            add(tool("propose_bill", "assets", "生成等待用户确认的记账提案（支出或收入），用户确认前不会写库", "kind: expense/income（必填）；amountYuan: 金额元（必填）；category: 分类名或键（可省）；accountId: 账户id（可省）；date: yyyy-MM-dd（可省，默认今天）；note: 备注（可省）", setOf("kind", "amountYuan", "category", "accountId", "date", "note"), ::proposeBill))
        }
        if ("todos" in allowed) {
            add(tool("read_todos", "todos", "读取待办事项、日期、清单与备注；规划优先级时默认不传 date 读取全部未完成项", "status: open/completed/all（默认 open）；date: yyyy-MM-dd（可省）；query: 关键词（可省）；offset: 序号（可省）", setOf("status", "date", "query", "offset"), ::readTodos))
            add(tool("propose_todo", "todos", "生成等待用户确认的新建待办提案，用户确认前不会写库", "title: 标题（必填）；planDate/deadline: yyyy-MM-dd（可省）；important: true/false（可省）；listName: 清单名（可省）；notes: 备注（可省）", setOf("title", "planDate", "deadline", "important", "listName", "notes"), ::proposeTodo))
            add(tool("propose_complete_todo", "todos", "生成等待用户确认的“标记待办完成”提案（需先通过 read_todos 获取真实 id）", "id: 待办真实 id（必填）", setOf("id"), ::proposeCompleteTodo))
        }
        if ("diary" in allowed) {
            add(tool("read_diary", "diary", "读取指定日期日记原文（含当天心情、天气、打卡、体重饮食概览）；修改前必须读完目标日期原文", "date: yyyy-MM-dd（必填）；offset: 字符位置（可省）", setOf("date", "offset"), ::readDiary))
            add(tool("read_diaries_range", "diary", "一次读取一段日期（默认最近 7 天，最多 31 天）的日记摘录与每日心情/天气/打卡概览，适合周回顾与总结", "from/to: yyyy-MM-dd（可省，默认近 7 天）", setOf("from", "to"), ::readDiariesRange))
            add(tool("search_diaries", "diary", "按关键词检索日记原文（支持近似词兜底），返回真实日期与匹配片段", "query: 关键词（必填）；from/to: yyyy-MM-dd（可省）；offset: 结果序号（可省）", setOf("query", "from", "to", "offset"), ::searchDiaries))
            add(tool("read_life_summary", "diary", "读取一段时间内的每日指标打卡统计、体重体脂、饮食热量与倒数日清单", "from/to: yyyy-MM-dd（可省，默认近 7 天）", setOf("from", "to"), ::readLifeSummary))
            add(tool("propose_diary", "diary", "生成等待用户确认的日记修改预览，不保存、不删除；须先完整读取同一天日记", "date: yyyy-MM-dd（必填）；body: 建议替换后的完整正文（必填，最多 30000 字符）", setOf("date", "body"), ::proposeDiary))
        }
        if ("notes" in allowed) {
            add(tool("search_notes", "notes", "检索笔记并返回真实来源、主题与片段；支持近似关键词兜底，省略关键词浏览最近笔记", "query: 关键词（可省或空）；offset: 结果序号（可省）", setOf("query", "offset"), ::searchNotes))
            add(tool("read_note", "notes", "读取真实笔记 id 的全文；长文按字符分页", "id: 笔记 id（必填）；offset: 字符位置（可省）", setOf("id", "offset"), ::readNote))
            add(tool("propose_note", "notes", "生成等待用户确认的新建笔记或向已有笔记追加内容的提案，确认前不写库", "mode: create/append（必填）；content: 笔记正文或追加内容（必填）；noteId: append 时必填；topicName: 可选主题名", setOf("mode", "noteId", "content", "topicName"), ::proposeNote))
        }
    }

    internal fun tool(
        name: String,
        scope: String?,
        description: String,
        args: String,
        keys: Set<String>,
        run: suspend (Map<String, String>) -> String,
        riskTier: ToolRiskTier = ToolRiskTier.READ,
        toolset: AssistantToolset = AssistantToolset.CORE,
    ) = AiAgent.Tool(
        name = name,
        description = description,
        args = args,
        riskTier = riskTier,
        toolset = toolset,
        run = { values ->
            toolLock.withLock {
                if (scope != null) requireScope(scope)
                require(values.keys.all { it in keys }) { "参数不支持：${values.keys.minus(keys).joinToString().take(80)}" }
                require(values.values.all { it.length <= MAX_BODY }) { "工具参数过长" }
                requireCurrentEpoch()
                stagedSources.clear()
                val result = run(values)
                requireCurrentEpoch()
                commitStagedSources(result)
                result
            }
        },
    )

    internal fun jsonTool(
        name: String,
        scope: String?,
        toolset: AssistantToolset,
        riskTier: ToolRiskTier,
        description: String,
        argsDoc: String,
        schema: JsonObject,
        handler: suspend (JsonObject) -> String,
    ): AiAgent.Tool {
        suspend fun invokeObj(obj: JsonObject): String = toolLock.withLock {
            if (scope != null) requireScope(scope)
            requireCurrentEpoch()
            stagedSources.clear()
            val result = try {
                handler(obj)
            } catch (e: LedgerException) {
                actionableError("RULE_VIOLATION", e.message ?: "业务规则校验未通过")
            } catch (e: IllegalArgumentException) {
                actionableError("INVALID_ARGUMENT", e.message ?: "参数无效")
            }
            requireCurrentEpoch()
            commitStagedSources(result)
            result
        }
        return AiAgent.Tool(
            name = name,
            description = description,
            args = argsDoc,
            schema = schema,
            riskTier = riskTier,
            toolset = toolset,
            runJson = ::invokeObj,
            run = { flat ->
                val obj = buildJsonObject {
                    flat.forEach { (k, v) ->
                        val parsed = if (v.startsWith("[") || v.startsWith("{")) {
                            runCatching { Json.parseToJsonElement(v) }.getOrNull()
                        } else null
                        if (parsed != null) put(k, parsed)
                        else if (v == "true" || v == "false") put(k, JsonPrimitive(v == "true"))
                        else put(k, JsonPrimitive(v))
                    }
                }
                invokeObj(obj)
            },
        )
    }

    private fun commitStagedSources(result: String) {
        val parsed = runCatching { Json.parseToJsonElement(result) as? JsonObject }.getOrNull()
        val items = parsed?.get("items") as? JsonArray
        val returnedIds = items?.mapNotNull { item ->
            val row = item as? JsonObject ?: return@mapNotNull null
            ((row["id"] ?: row["date"]) as? JsonPrimitive)?.content
        }?.toSet()
        synchronized(sourceRecords) {
            stagedSources.forEach { (key, source) ->
                if (returnedIds == null || source.kind == "assets" || source.id in returnedIds) {
                    sourceRecords[key] = source
                }
            }
        }
    }

    /**
     * Unified 4-tier write dispatcher for all Super Agent write tools:
     * - READ_ONLY -> actionable error
     * - SMART + LOW_WRITE -> immediate execution inside RollbackEngine + ExecutionReceipt (undoable!)
     * - SMART + MEDIUM/DESTRUCTIVE or CONFIRM_ALL -> AssistantActionProposal whose confirm ALSO records RollbackEngine!
     */
    internal suspend fun dispatchWrite(
        scope: String?,
        domain: UndoDomain?,
        riskTier: ToolRiskTier,
        kind: String,
        title: String,
        summary: String,
        fields: Map<String, String> = emptyMap(),
        itemCount: Int = 1,
        diffBefore: String? = null,
        diffAfter: String? = null,
        directNotice: String? = null,
        confirmNotice: String? = null,
        execute: suspend () -> ActionApplyResult,
    ): String {
        if (autonomyMode == AssistantAutonomyMode.READ_ONLY) {
            return actionableError(
                code = "READ_ONLY_MODE",
                message = "当前处于「只读咨询」模式，未执行写入操作。",
                hint = "请告知用户在输入栏切换到「智能执行」或「步步确认」模式后再试。",
            )
        }
        val autoExecute = autonomyMode == AssistantAutonomyMode.SMART && riskTier == ToolRiskTier.LOW_WRITE
        if (autoExecute) {
            return try {
                val (outcome, cp) = withContext(epoch) {
                    val engine = if (domain != null) rollback else null
                    if (engine != null && domain != null) {
                        engine.record(turnId, conversationId, messageId, kind, title, summary, domain, itemCount) {
                            execute()
                        }
                    } else {
                        execute() to null
                    }
                }
                when (outcome) {
                    is ActionApplyResult.Applied -> {
                        outcome.source?.let {
                            synchronized(sourceRecords) { sourceRecords[it.kind to it.id] = it }
                        }
                        val receipt = cp?.let {
                            AssistantExecutionReceipt(
                                id = newId(),
                                checkpointId = it.id,
                                kind = kind,
                                title = title,
                                summary = outcome.summary,
                                riskTier = riskTier.key,
                                itemCount = itemCount,
                                sources = listOfNotNull(outcome.source),
                                reverted = false,
                            )
                        }
                        if (receipt != null) synchronized(receiptRecords) { receiptRecords += receipt }
                        buildJsonObject {
                            put("status", "executed")
                            put("saved", true)
                            put("undoable", cp != null)
                            cp?.let { put("checkpointId", it.id) }
                            put("summary", outcome.summary)
                            put(
                                "notice",
                                directNotice ?: if (cp != null) {
                                    "已直接落库执行，用户可随时点击底部「撤回」或在时光机中回退。"
                                } else {
                                    "已直接执行完成。"
                                },
                            )
                        }.toString()
                    }
                    is ActionApplyResult.Conflict -> actionableError("CONFLICT", outcome.reason)
                }
            } catch (e: StaleAction) {
                actionableError("STALE", e.message ?: "目标记录已变化，请重新读取")
            } catch (e: WriteRejected) {
                actionableError("WRITE_REJECTED", e.message ?: "数据已恢复或同步，请重试")
            } catch (e: LedgerException) {
                actionableError("RULE_VIOLATION", e.message ?: "业务规则校验失败")
            }
        } else {
            val proposal = AssistantActionProposal(
                id = newId(),
                kind = kind,
                title = title,
                summary = summary,
                fields = fields,
                riskTier = riskTier.key,
                diffBefore = diffBefore,
                diffAfter = diffAfter,
                itemCount = itemCount,
            )
            registerAction(proposal, scope = scope ?: "core", domain = domain, apply = execute)
            return proposalReply(
                proposal.id,
                confirmNotice ?: when {
                    domain == null -> "已生成确认卡，等待用户确认后执行。"
                    riskTier == ToolRiskTier.DESTRUCTIVE -> "涉及删除或高危变更，已生成影响预览卡，等待用户确认后执行（执行后仍可撤回）。"
                    riskTier == ToolRiskTier.MEDIUM_WRITE -> "已生成预览确认卡，等待用户确认后执行（执行后可随时撤回）。"
                    else -> "已生成操作确认卡，等待用户确认后写入。"
                },
            )
        }
    }

    /** Only previews minted by this instance can be applied; restored chat history is read-only. */
    suspend fun apply(proposal: DiaryProposal, editedAfter: String? = null): BodySave =
        applyWithReceipt(proposal, editedAfter).save

    suspend fun applyWithReceipt(proposal: DiaryProposal, editedAfter: String? = null): DiaryApplyOutcome = applyLock.withLock {
        requireScope("diary")
        if (synchronized(proposalRecords) { proposalRecords[proposal.id] } != proposal || proposal.id in consumed) {
            return@withLock DiaryApplyOutcome(BodySave.Conflict("这份建议已失效或已处理，请重新生成"))
        }
        val finalAfter = (editedAfter ?: proposal.after).trimEnd()
        if (finalAfter.isBlank() || finalAfter.length > MAX_BODY) {
            return@withLock DiaryApplyOutcome(BodySave.Conflict("日记正文不能为空且不能超过 $MAX_BODY 字符"))
        }
        if (gate.epochNow() != epoch.value || gate.frozen.value) {
            return@withLock DiaryApplyOutcome(BodySave.Conflict("数据已恢复或同步更新，请重新生成建议"))
        }
        val (result, cp) = withContext(epoch) {
            val engine = rollback
            if (engine != null) {
                engine.record(
                    turnId = turnId,
                    conversationId = conversationId,
                    messageId = messageId,
                    kind = "write_diary",
                    title = "修改日记",
                    summary = "${proposal.date} 日记",
                    domain = UndoDomain.LIFE,
                ) {
                    diary.applyAssistantProposal(
                        strictDate(proposal.date), proposal.entryId, proposal.expectedRev, proposal.before, finalAfter,
                    )
                }
            } else {
                diary.applyAssistantProposal(
                    strictDate(proposal.date), proposal.entryId, proposal.expectedRev, proposal.before, finalAfter,
                ) to null
            }
        }
        if (result is BodySave.Saved) {
            consumed += proposal.id
            val receipt = cp?.let {
                AssistantExecutionReceipt(
                    id = newId(),
                    checkpointId = it.id,
                    kind = "write_diary",
                    title = "保存日记",
                    summary = "已更新 ${proposal.date} 日记",
                    riskTier = ToolRiskTier.MEDIUM_WRITE.key,
                    sources = listOf(AssistantSource("diary", proposal.date, "${proposal.date} 日记", finalAfter.take(EXCERPT))),
                    proposalId = proposal.id,
                )
            }
            DiaryApplyOutcome(result, receipt)
        } else {
            DiaryApplyOutcome(result, null)
        }
    }

    /** Apply a confirmed non-diary write proposal minted by this instance, through repositories, WriteGate & RollbackEngine. */
    suspend fun applyAction(proposal: AssistantActionProposal): ActionApplyResult = applyLock.withLock {
        val pending = synchronized(actionRecords) { actionRecords[proposal.id] }
        if (pending == null || pending.proposal != proposal || proposal.id in consumed) {
            return@withLock ActionApplyResult.Conflict("这份操作建议已失效或已处理，请重新生成")
        }
        if (pending.scope != "core") requireScope(pending.scope)
        if (gate.epochNow() != epoch.value || gate.frozen.value) {
            return@withLock ActionApplyResult.Conflict("数据已恢复或同步更新，请重新生成建议")
        }
        val outcome = try {
            val (raw, cp) = withContext(epoch) {
                val engine = if (pending.domain != null) rollback else null
                if (engine != null && pending.domain != null) {
                    engine.record(
                        turnId = turnId,
                        conversationId = conversationId,
                        messageId = messageId,
                        kind = proposal.kind,
                        title = proposal.title,
                        summary = proposal.summary,
                        domain = pending.domain,
                        itemCount = proposal.itemCount,
                    ) {
                        pending.apply()
                    }
                } else {
                    pending.apply() to null
                }
            }
            if (raw is ActionApplyResult.Applied) {
                val receipt = cp?.let {
                    AssistantExecutionReceipt(
                        id = newId(),
                        checkpointId = it.id,
                        kind = proposal.kind,
                        title = proposal.title,
                        summary = raw.summary,
                        riskTier = proposal.riskTier,
                        itemCount = proposal.itemCount,
                        sources = listOfNotNull(raw.source),
                        proposalId = proposal.id,
                    )
                }
                raw.copy(receipt = receipt)
            } else raw
        } catch (e: StaleAction) {
            ActionApplyResult.Conflict(e.message ?: "记录已发生变化")
        } catch (e: WriteRejected) {
            ActionApplyResult.Conflict(e.message ?: "数据已恢复或同步更新")
        } catch (e: LedgerException) {
            ActionApplyResult.Conflict(e.message ?: "当前记录状态不允许执行此操作")
        }
        if (outcome is ActionApplyResult.Applied) consumed += proposal.id
        outcome
    }

    // ------------------------------------------------------------ legacy & shared read tools

    internal suspend fun readAssets(args: Map<String, String>): String {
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
                put("groupId", account.groupId)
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
        val netWorthGoal = goal?.observe()?.first()
        val series = data.netWorthSeries()
        val sym = currencySymbol()
        val recentPoints = series.takeLast(8).mapIndexed { i, p ->
            val prevIdx = series.size - minOf(series.size, 8) + i - 1
            val prev = series.getOrNull(prevIdx)
            val snapDate = localDate(p.snapshot.at)
            val priorDay = snapDate?.let { NetWorthTrend.priorDayBaseline(series.subList(0, prevIdx + 1), it) }
            buildJsonObject {
                put("snapshotId", p.snapshot.id)
                put("date", snapDate?.toString())
                put("netWorthYuan", Money.format(p.netWorth))
                if (prev != null) put("changeFromPrevYuan", Money.format(p.netWorth - prev.netWorth, signed = true))
                if (priorDay != null) put("changeFromPriorDayYuan", Money.format(p.netWorth - priorDay.netWorth, signed = true))
            }
        }
        val primaryCompare = NetWorthTrend.liveComparisons(data, now).firstOrNull()
        if (superAgent && offset == 0) {
            emitCard(
                AssistantGenerativeCard(
                    id = "card-assets",
                    kind = "asset_snapshot",
                    title = "净资产 $sym${Money.format(totals.netWorth)}",
                    subtitle = "${accounts.size} 个活跃账户 · 本地记录",
                    metrics = buildList {
                        add(GenerativeCardMetric("总资产", "$sym${Money.format(totals.assets)}"))
                        add(GenerativeCardMetric("总负债", "$sym${Money.format(-totals.liabilities)}"))
                        add(GenerativeCardMetric("可用现金", "$sym${Money.format(liquidity.cash)}"))
                        primaryCompare?.let { cmp ->
                            val d = cmp.effect
                            val label = if (cmp.exactAnchor) cmp.period.label else "较前日收盘"
                            add(
                                GenerativeCardMetric(
                                    label,
                                    Money.format(d, signed = true),
                                    tone = when { d > 0 -> "gain"; d < 0 -> "loss"; else -> "neutral" },
                                ),
                            )
                        }
                    },
                    items = accounts.take(4).map { acc ->
                        val disp = data.toDisplay(acc.id, data.currentBalance(acc.id))
                        GenerativeCardItem(
                            id = acc.id,
                            title = acc.name,
                            subtitle = data.groupById[acc.groupId]?.name.orEmpty(),
                            trailing = "$sym${Money.format(disp)}",
                            kind = "account",
                            tone = if (data.isLiability(acc.id)) "loss" else "neutral",
                        )
                    },
                    source = AssistantSource("assets", "overview", "资产总览"),
                ),
            )
        }
        return buildJsonObject {
            put("asOf", Instant.ofEpochMilli(now).toString())
            put("asOfLocalDate", localNow.toLocalDate().toString())
            put("timeZone", localNow.zone.id)
            put("currencySymbol", sym)
            put("currencyCode", settings?.currency?.value?.code ?: "CNY")
            put("recordFreshness", buildJsonObject {
                put("queryLocalDate", localNow.toLocalDate().toString())
                put("activeAccountCount", accounts.size)
                put("accountsWithRecordsOnQueryDate", accountsRecordedToday)
                put("accountsWithoutFlowRecords", recordDates.values.count { it.flowAt == null })
                put("oldestLatestRecordLocalDate", latestDates.minOrNull()?.toString())
                put("newestLatestRecordLocalDate", latestDates.maxOrNull()?.toString())
                put("basis", "本次查询日期不等于记录日期。汇总覆盖全部未停用账户，不限当前分页；每个账户的最近已记录日期见对应明细。")
                put("summary", "查询日期：${localNow.toLocalDate()}；该日期有估值或流水记录的账户为 $accountsRecordedToday/${accounts.size} 个。" +
                    if (accountsRecordedToday == 0) "没有当日记录，不能称为当日更新后的余额。" else "不能据此称所有账户均已在当日更新。")
            })
            put("basis", "本地已记录的余额，不是银行实时余额；盈亏基于已录入估值和流水，不代表全部资产变化")
            put("pnlBasis", "recordedCumulativePnlYuan 是余额减净投入 netInvestedYuan 的账本累计盈亏；净投入由期初成本加期初之后的净资金投入构成。期初成本可以来自建账前的真实持有成本，累计盈亏可能包含期初已带入的盈亏。baselineAt 只是账本起点，不是购入日期或收益产生期间；即便期初与最近估值在同一天，也不能据此断言首日、昨日或一天赚了这些金额。它不是单日收益，也不是实时收益。")
            put("recordTimeBasis", "lastRecordAt 是最近估值时间与最近流水时间的较晚者；它不证明存在流水。lastFlowAt 为 null 表示该账户没有已记录流水。时间戳带 Z 的为 UTC，请结合 timeZone 解读本地日期。")
            put("assetsYuan", Money.format(totals.assets))
            put("liabilitiesYuan", Money.format(-totals.liabilities))
            put("netWorthYuan", Money.format(totals.netWorth))
            put("availableCashYuan", Money.format(liquidity.cash))
            put("investmentAssetsYuan", Money.format(liquidity.invested))
            put("lockedNonInvestmentYuan", Money.format(liquidity.locked))
            if (netWorthGoal != null) {
                put("netWorthGoalYuan", Money.format(netWorthGoal))
                if (netWorthGoal > 0) put("goalProgressPercent", Money.percent(totals.netWorth, netWorthGoal))
            }
            if (recentPoints.isNotEmpty()) put("recentStocktakes", JsonArray(recentPoints))
            put("groups", JsonArray(data.groups.sortedBy { it.sortOrder }.map { g ->
                buildJsonObject { put("id", g.id); put("name", g.name); put("isLiability", g.isLiability) }
            }))
            put("liquidityBasis", "可用现金排除投资账户和未解锁账户；投资账户的锁定期另见 lockedUntil，不应当作现金")
            put("repaymentBasis", "用本账本内两个都计入净资产的账户偿还本金时，付款账户资产与负债同额减少，净资产不变；若从现金账户付款，付款账户的现金余额实际减少相同金额（从可用现金账户付款，可用现金同额减少）；这不是现金不变的账户重分类。利息与手续费另计。不能把负债余额凭空清零称为还款，也不能称为净资产增加。")
            put("allocationBasis", "资产配置占比的分母统一为总资产 assetsYuan，不是净资产 netWorthYuan。")
            put("availableCashShareOfTotalAssets", if (totals.assets > 0) Money.percent(liquidity.cash, totals.assets) else null)
            put("investmentShareOfTotalAssets", if (totals.assets > 0) Money.percent(liquidity.invested, totals.assets) else null)
            put("lockedNonInvestmentShareOfTotalAssets", if (totals.assets > 0) Money.percent(liquidity.locked, totals.assets) else null)
            put("lastStocktakeAt", data.snapshots.maxOfOrNull { it.at }?.let { Instant.ofEpochMilli(it).toString() })
            listPage(offset, accounts.size, rows, maxRowCharacters = 7_000)
        }.toString()
    }

    internal suspend fun readBills(args: Map<String, String>): String {
        val today = AppClock.today()
        val to = args["to"]?.let(::strictDate) ?: today
        val from = args["from"]?.let(::strictDate) ?: to.minusDays(29)
        require(!from.isAfter(to)) { "from 不能晚于 to" }
        require(ChronoUnit.DAYS.between(from, to) <= 366) { "账单查询范围最多 366 天" }
        val kind = args["kind"] ?: "all"
        require(kind in setOf("expense", "income", "all")) { "kind 仅支持 expense、income、all" }
        val query = args["query"].orEmpty().trim()
        require(query.length <= 100) { "query 不能超过 100 字符" }
        val offset = offset(args)
        val data = ledger.loadOnce()
        val customCats = customBillCategories()
        val zone = AppClock.clock.zone
        val matched = data.flows.filter { f ->
            if (!f.kind.isBill) return@filter false
            if (kind == "expense" && f.kind != FlowKind.EXPENSE) return@filter false
            if (kind == "income" && f.kind != FlowKind.INCOME) return@filter false
            val d = Instant.ofEpochMilli(f.at).atZone(zone).toLocalDate()
            if (d.isBefore(from) || d.isAfter(to)) return@filter false
            if (query.isEmpty()) true else {
                f.note.orEmpty().contains(query, ignoreCase = true) ||
                    Bills.category(f, customCats).label.contains(query, ignoreCase = true) ||
                    Bills.offsetTargetCategory(f, customCats)?.label.orEmpty().contains(query, ignoreCase = true) ||
                    data.accountById[Bills.accountOf(f)]?.name.orEmpty().contains(query, ignoreCase = true)
            }
        }.sortedWith(compareByDescending<MoneyFlow> { it.at }.thenByDescending { it.createdAt })

        val expenses = matched.filter { it.kind == FlowKind.EXPENSE }
        val normalIncomes = matched.filter { it.kind == FlowKind.INCOME && Bills.offsetTargetKey(it) == null }
        val offsets = matched.filter { it.kind == FlowKind.INCOME && Bills.offsetTargetKey(it) != null }
        val grossExpense = expenses.sumOf { it.amount }
        val totalOffset = offsets.sumOf { it.amount }
        val appliedOffset = minOf(grossExpense, totalOffset)
        val totalExpense = grossExpense - appliedOffset
        val totalIncome = normalIncomes.sumOf { it.amount } + (totalOffset - appliedOffset)
        val offsetByTarget = offsets.groupBy { Bills.category(Bills.offsetTargetKey(it), income = false, custom = customCats) }
            .mapValues { (_, fs) -> fs.sumOf { it.amount } }
        val expenseShares = expenses.groupBy { Bills.category(it, customCats) }
            .mapNotNull { (cat, list) ->
                val net = (list.sumOf { it.amount } - (offsetByTarget[cat] ?: 0L)).coerceAtLeast(0L)
                if (net > 0L) Triple(cat.label, net, list.size) else null
            }
            .sortedByDescending { it.second }
            .take(10)
            .map { (label, sum, count) ->
                buildJsonObject {
                    put("category", label)
                    put("totalYuan", Money.format(sum))
                    put("count", count)
                }
            }
        val incomeShares = normalIncomes.groupBy { Bills.category(it, customCats) }
            .map { (cat, list) -> Triple(cat.label, list.sumOf { it.amount }, list.size) }
            .sortedByDescending { it.second }
            .take(10)
            .map { (label, sum, count) ->
                buildJsonObject {
                    put("category", label)
                    put("totalYuan", Money.format(sum))
                    put("count", count)
                }
            }

        source("assets", "bills", "资产与账单 ($from ~ $to)", "支出 ${Money.format(totalExpense)} 元 · 收入 ${Money.format(totalIncome)} 元")
        val page = matched.drop(offset).take(LIST_PAGE).map { flow ->
            val d = Instant.ofEpochMilli(flow.at).atZone(zone).toLocalDate()
            val acctId = Bills.accountOf(flow)
            val acctName = acctId?.let { data.accountById[it]?.name }.orEmpty()
            val offsetTarget = Bills.offsetTargetCategory(flow, customCats)
            buildJsonObject {
                put("id", flow.id)
                put("date", d.toString())
                put("kind", if (flow.kind == FlowKind.INCOME) "income" else "expense")
                put("category", Bills.category(flow, customCats).label)
                offsetTarget?.let { put("offsetCategory", it.label) }
                put("amountYuan", Money.format(flow.amount))
                put("accountId", acctId)
                put("account", acctName)
                put("note", flow.note.orEmpty().take(160))
            }
        }
        return buildJsonObject {
            put("from", from.toString())
            put("to", to.toString())
            put("kind", kind)
            if (query.isNotEmpty()) put("query", query)
            put("billCount", matched.size)
            put("totalExpenseYuan", Money.format(totalExpense))
            put("totalIncomeYuan", Money.format(totalIncome))
            put("netBalanceYuan", Money.format(totalIncome - totalExpense, signed = true))
            put("expenseByCategory", JsonArray(expenseShares))
            put("incomeByCategory", JsonArray(incomeShares))
            listPage(offset, matched.size, page, maxRowCharacters = 6_500)
        }.toString()
    }

    internal suspend fun readTodos(args: Map<String, String>): String {
        val offset = offset(args)
        val status = args["status"] ?: "open"
        require(status in setOf("open", "completed", "all")) { "status 仅支持 open、completed、all" }
        val date = args["date"]?.let(::strictDate)
        val query = args["query"].orEmpty().trim()
        require(query.length <= 100) { "query 不能超过 100 字符" }
        val data = todos.loadOnce()
        val rows = data.todos.filter { todo ->
            todo.deletedAt == null && when (status) {
                "open" -> TodoViews.isOpen(todo)
                "completed" -> TodoViews.isLogged(todo)
                else -> true
            } && (date == null || if (TodoViews.isLogged(todo)) {
                todo.completedAt?.let { TodoViews.localDate(it) == date } == true
            } else TodoViews.inToday(todo, date)) && (query.isEmpty() ||
                todo.title.contains(query, ignoreCase = true) ||
                todo.notes.contains(query, ignoreCase = true) ||
                data.listById[todo.listId]?.name.orEmpty().contains(query, ignoreCase = true))
        }.sortedWith(compareBy({ !it.important }, { it.deadline ?: "9999" }, { it.planDate ?: "9999" }, { it.sortOrder }, { it.id }))
        val pageTodos = rows.drop(offset).take(LIST_PAGE)
        val page = pageTodos.map { todo ->
            source("todo", todo.id, todo.title, todo.notes.take(EXCERPT))
            buildJsonObject {
                put("id", todo.id); put("title", todo.title.take(160)); put("important", todo.important)
                put("planDate", todo.planDate); put("deadline", todo.deadline)
                put("someday", todo.someday)
                put("remindTime", todo.remindTime); put("remindBeforeMinutes", todo.remindBefore); put("strongRemind", todo.strongRemind)
                put("repeatRule", todo.repeatRule)
                put("status", if (TodoViews.isOpen(todo)) "open" else if (TodoViews.isLogged(todo)) "completed" else "ended")
                put("listId", todo.listId)
                put("list", data.listById[todo.listId]?.name?.take(100))
                put("sectionId", todo.sectionId)
                put("section", data.sections.firstOrNull { it.id == todo.sectionId }?.name?.take(80))
                put("listArchived", data.listById[todo.listId]?.archivedAt != null)
                put("notes", todo.notes.take(NOTE_LIMIT)); put("notesTruncated", todo.notes.length > NOTE_LIMIT)
                put("completedAt", todo.completedAt?.let { Instant.ofEpochMilli(it).toString() })
                put("updatedAt", todo.updatedAt?.let { Instant.ofEpochMilli(it).toString() })
                put("overdue", TodoViews.isOpen(todo) && TodoViews.isOverdue(todo, date ?: AppClock.today()))
                val checklist = data.checklistByTodo[todo.id].orEmpty().sortedBy { it.sortOrder }
                put("checklistCount", checklist.size)
                val maxCl = if (superAgent) 20 else 5
                put("checklistTruncated", checklist.size > maxCl || checklist.take(maxCl).any { it.text.length > 80 })
                put("checklist", JsonArray(checklist.take(maxCl).map {
                    buildJsonObject {
                        if (superAgent) put("id", it.id)
                        put("text", it.text.take(80)); put("done", it.done)
                        put("completedAt", it.completedAt?.let { ts -> Instant.ofEpochMilli(ts).toString() })
                        put("updatedAt", it.updatedAt?.let { ts -> Instant.ofEpochMilli(ts).toString() })
                    }
                }))
            }
        }
        if (superAgent && offset == 0 && pageTodos.isNotEmpty()) {
            emitCard(
                AssistantGenerativeCard(
                    id = "card-todos-$status",
                    kind = "todo_list",
                    title = when (status) { "completed" -> "已完成待办 (${rows.size})"; "all" -> "全部待办 (${rows.size})"; else -> "待办清单 (${rows.size})" },
                    subtitle = date?.toString() ?: if (query.isNotEmpty()) "筛选：$query" else "点击勾选可直接完成/取消",
                    items = pageTodos.take(6).map { t ->
                        val meta = listOfNotNull(
                            t.planDate?.let { "计划 $it" },
                            t.deadline?.let { "截止 $it" },
                            data.listById[t.listId]?.name,
                        ).joinToString(" · ")
                        GenerativeCardItem(
                            id = t.id,
                            title = t.title,
                            subtitle = meta,
                            checked = !TodoViews.isOpen(t),
                            important = t.important,
                            kind = "todo",
                            tone = if (TodoViews.isOpen(t) && TodoViews.isOverdue(t, AppClock.today())) "loss" else "neutral",
                        )
                    },
                ),
            )
        }
        val activeLists = data.lists.filter { it.archivedAt == null }.map { it.name.take(80) }
        return buildJsonObject {
            put("filter", "status=$status；date=${date ?: "不限"}；排序为重要标记、截止日、计划日")
            put("hasStructuredDurationEstimates", false)
            put("durationBasis", "待办没有结构化预计耗时。不能从标题、重要标记或截止日推定耗时，也禁止替任务编造具体分钟数；用户未给估时时先按记录给出优先顺序，再请用户补充耗时。")
            put("planningBasis", if (status == "open") {
                "返回顺序是列表排序，不是必须照做的执行次序；无截止日仅表示未设置。" +
                    if (date != null) "本次仅筛选所选日期，可能遗漏未排期的重要事项；安排优先级时应另查不带日期的全部未完成项。"
                    else "本次包含未排期的重要事项，规划时应综合比较。"
            } else "已完成事项按实际完成记录判断。")
            if (activeLists.isNotEmpty()) put("availableLists", JsonArray(activeLists.map(::JsonPrimitive)))
            if (superAgent) {
                put("lists", JsonArray(data.lists.filter { it.archivedAt == null }.map { l ->
                    buildJsonObject {
                        put("id", l.id); put("name", l.name)
                        put("sections", JsonArray(data.sections.filter { it.listId == l.id }.sortedBy { it.sortOrder }.map { s ->
                            buildJsonObject { put("id", s.id); put("name", s.name) }
                        }))
                    }
                }))
            }
            listPage(offset, rows.size, page)
        }.toString()
    }

    internal suspend fun readDiary(args: Map<String, String>): String {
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
        val dayContext = dayContextJson(date, entry)
        return buildJsonObject {
            put("date", date.toString()); put("entryId", entry?.id)
            put("weekday", Recurrence.weekName(date.dayOfWeek)); put("weekdayIso", date.dayOfWeek.value)
            put("exists", entry != null || pending.isNotEmpty())
            put("unsavedEditor", pending.isNotEmpty())
            put("canPropose", pending.isEmpty() && body.length <= MAX_BODY && diaryReads[date.toString()]?.through == body.length)
            put("notice", if (pending.isNotEmpty()) "以下是尚未保存的编辑原文；请先保存并重新读取，再提出修改" else "修改前须读取全部分页；提出建议不会保存")
            if (dayContext.isNotEmpty()) put("dayContext", dayContext)
            textPage(body, offset)
        }.toString()
    }

    internal suspend fun readDiariesRange(args: Map<String, String>): String {
        val today = AppClock.today()
        val to = args["to"]?.let(::strictDate) ?: today
        val from = args["from"]?.let(::strictDate) ?: to.minusDays(6)
        require(!from.isAfter(to)) { "from 不能晚于 to" }
        require(ChronoUnit.DAYS.between(from, to) <= 31) { "批量读取日记范围最多 31 天" }
        val entries = diary.observeBetween(from, to).first().filter { it.deletedAt == null }.sortedByDescending { it.date }
        val rows = entries.map { entry ->
            val d = LocalDate.parse(entry.date)
            val preview = entry.body.take(400)
            source("diary", entry.date, "${entry.date} 日记", entry.body.take(EXCERPT))
            val ctx = dayContextJson(d, entry)
            buildJsonObject {
                put("date", entry.date)
                put("weekday", Recurrence.weekName(d.dayOfWeek))
                put("excerpt", preview)
                put("excerptOnly", entry.body.length > 400)
                put("bodyLength", entry.body.length)
                if (ctx.isNotEmpty()) put("dayContext", ctx)
            }
        }
        val page = boundedRows(rows, maxCharacters = 8_500)
        return buildJsonObject {
            put("from", from.toString())
            put("to", to.toString())
            put("totalDays", ChronoUnit.DAYS.between(from, to) + 1)
            put("diaryCount", rows.size)
            put("returned", page.size)
            put("hasMore", page.size < rows.size)
            put("notice", if (page.size < rows.size) {
                "因长度限制仅返回最近 ${page.size}/${rows.size} 篇摘要，请缩小日期范围查看其余日记；修改某天日记前仍须用 read_diary 读完该日全文。"
            } else {
                "摘要仅用于回顾；修改某天日记前仍须用 read_diary 读完该日全文。"
            })
            put("items", JsonArray(page))
        }.toString()
    }

    internal suspend fun readLifeSummary(args: Map<String, String>): String {
        val today = AppClock.today()
        val to = args["to"]?.let(::strictDate) ?: today
        val from = args["from"]?.let(::strictDate) ?: to.minusDays(6)
        require(!from.isAfter(to)) { "from 不能晚于 to" }
        require(ChronoUnit.DAYS.between(from, to) <= 31) { "生活汇总范围最多 31 天" }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

        val habitItems = if (habits != null) {
            val doneByLabel = linkedMapOf<String, Int>()
            val dueByLabel = linkedMapOf<String, Int>()
            val keyByLabel = linkedMapOf<String, String>()
            for (d in days) {
                val h = habits.observeDay(d).first()
                for (item in h.shown) {
                    keyByLabel[item.label] = item.key
                    dueByLabel[item.label] = (dueByLabel[item.label] ?: 0) + 1
                    if (item.key in h.checked) doneByLabel[item.label] = (doneByLabel[item.label] ?: 0) + 1
                }
            }
            dueByLabel.map { (label, due) ->
                buildJsonObject {
                    if (superAgent) keyByLabel[label]?.let { put("key", it) }
                    put("habit", label)
                    put("done", doneByLabel[label] ?: 0)
                    put("due", due)
                }
            }
        } else emptyList()

        val healthItems = if (health != null) {
            days.mapNotNull { d ->
                health.onDate(d)?.let { m ->
                    buildJsonObject {
                        if (superAgent) put("id", m.id)
                        put("date", d.toString())
                        put("weightKg", "%.1f".format(m.weightG / 1000.0))
                        m.bodyFatBp?.let { put("bodyFatPercent", "%.1f".format(it / 100.0)) }
                        m.note?.takeIf { it.isNotBlank() }?.let { put("note", it.take(100)) }
                    }
                }
            }
        } else emptyList()

        val foodItems = if (food != null) {
            days.mapNotNull { d ->
                val list = food.onDate(d)
                if (list.isEmpty()) null else buildJsonObject {
                    val totals = Energy.totals(list)
                    put("date", d.toString())
                    put("totalKcal", if (!totals.hasRecordedEnergy) "未记热量" else "%.0f".format(totals.energyCal / 1000.0))
                    if (totals.unrecordedEnergyCount > 0) put("unrecordedCount", totals.unrecordedEnergyCount)
                    put("entries", list.take(6).mapNotNull { it.name?.takeIf(String::isNotBlank) }.joinToString("、").take(160))
                    if (superAgent) {
                        put("items", JsonArray(list.take(12).map { fe ->
                            buildJsonObject {
                                put("id", fe.id)
                                put("name", fe.name.orEmpty())
                                if (Energy.isUnrecordedEnergy(fe)) {
                                    put("kcal", "未记热量")
                                    put("energyUnrecorded", true)
                                } else {
                                    put("kcal", "%.0f".format(Energy.energyOf(fe) / 1000.0))
                                }
                                fe.proteinMg?.let { put("proteinG", "%.1f".format(it / 1000.0)) }
                                fe.fatMg?.let { put("fatG", "%.1f".format(it / 1000.0)) }
                                fe.carbMg?.let { put("carbG", "%.1f".format(it / 1000.0)) }
                            }
                        }))
                    }
                }
            }
        } else emptyList()

        val countdownItems = if (countdowns != null) {
            countdowns.all().take(20).mapNotNull { c ->
                val state = Countdowns.state(c, today) ?: return@mapNotNull null
                buildJsonObject {
                    if (superAgent) put("id", c.id)
                    put("title", c.title.take(100))
                    put("date", c.date)
                    put("targetDate", state.target.toString())
                    put("yearly", c.yearly)
                    if (c.yearly && c.lunar) put("lunar", true)
                    put("pinned", c.pinned)
                    put("daysRemaining", state.days)
                }
            }
        } else emptyList()

        if (superAgent) {
            val todayHabits = habits?.observeDay(today)?.first()
            val latestWeight = health?.onDate(today) ?: days.reversed().firstNotNullOfOrNull { health?.onDate(it) }
            val todayFood = food?.onDate(today).orEmpty()
            val todayTotals = Energy.totals(todayFood)
            emitCard(
                AssistantGenerativeCard(
                    id = "card-life-pulse",
                    kind = "life_pulse",
                    title = "生活与健康概览",
                    subtitle = "$from ~ $to",
                    metrics = buildList {
                        todayHabits?.takeIf { it.due > 0 }?.let {
                            add(GenerativeCardMetric("今日打卡", "${it.done}/${it.due}", tone = if (it.done == it.due) "gain" else "accent"))
                        }
                        latestWeight?.let {
                            add(GenerativeCardMetric("最近体重", "${"%.1f".format(it.weightG / 1000.0)} kg"))
                        }
                        if (todayFood.isNotEmpty()) {
                            val foodMetric = when {
                                !todayTotals.hasRecordedEnergy -> "已记 ${todayFood.size} 笔（未记热量）"
                                todayTotals.partialEnergy -> "${"%.0f".format(todayTotals.energyCal / 1000.0)} kcal（另 ${todayTotals.unrecordedEnergyCount} 笔未记热量）"
                                else -> "${"%.0f".format(todayTotals.energyCal / 1000.0)} kcal"
                            }
                            add(GenerativeCardMetric("今日饮食", foodMetric))
                        }
                    },
                    source = AssistantSource("diary", today.toString(), "$today 日记"),
                ),
            )
        }

        return buildJsonObject {
            put("from", from.toString())
            put("to", to.toString())
            put("habits", JsonArray(habitItems))
            put("health", JsonArray(healthItems))
            put("food", JsonArray(foodItems))
            put("countdowns", JsonArray(countdownItems))
        }.toString()
    }

    internal suspend fun dayContextJson(date: LocalDate, entry: DiaryEntry?): JsonObject = buildJsonObject {
        Mood.of(entry?.mood)?.label?.let { put("mood", it); put("moodValue", entry?.mood) }
        entry?.let { w ->
            val temps = when {
                w.tempMin != null && w.tempMax != null -> "${w.tempMin!!.toInt()}~${w.tempMax!!.toInt()}°C"
                w.tempMax != null -> "${w.tempMax!!.toInt()}°C"
                w.tempMin != null -> "${w.tempMin!!.toInt()}°C"
                else -> null
            }
            val desc = listOfNotNull(WeatherService.describe(w.weatherCode).ifBlank { null }, temps, w.city)
                .joinToString("，")
            if (desc.isNotBlank()) put("weather", desc)
        }
        habits?.observeDay(date)?.first()?.takeIf { it.shown.isNotEmpty() }?.let { h ->
            put("habits", "${h.done}/${h.due}：" + h.shown.joinToString("、") {
                it.label + if (it.key in h.checked) "✓" else if (it.key in h.skipped) "(休)" else "✗"
            })
        }
        health?.onDate(date)?.let { m ->
            put("health", listOfNotNull(
                "${"%.1f".format(m.weightG / 1000.0)}kg",
                m.bodyFatBp?.let { "体脂 ${"%.1f".format(it / 100.0)}%" },
            ).joinToString("，"))
        }
        food?.onDate(date)?.takeIf { it.isNotEmpty() }?.let { items ->
            val totals = Energy.totals(items)
            val foodDesc = when {
                !totals.hasRecordedEnergy -> "已记 ${items.size} 笔（未记热量）"
                totals.partialEnergy -> "${items.size} 笔，共 ${"%.0f".format(totals.energyCal / 1000.0)} kcal（另 ${totals.unrecordedEnergyCount} 笔未记热量）"
                else -> "${items.size} 笔，共 ${"%.0f".format(totals.energyCal / 1000.0)} kcal"
            }
            put("food", foodDesc)
        }
    }

    internal suspend fun searchNotes(args: Map<String, String>): String {
        val query = args["query"].orEmpty().trim()
        require(query.length <= 100) { "query 不能超过 100 字符" }
        val offset = offset(args)
        val topicsById = notes.observeTopics().first().associateBy { it.id }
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
                put("pinned", note.pinned)
                note.topicId?.let { topicsById[it]?.name }?.let { put("topic", it.take(80)) }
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
            if (topicsById.isNotEmpty()) put("availableTopics", JsonArray(topicsById.values.map { JsonPrimitive(it.name.take(80)) }))
            if (approximate != null) {
                put("notice", "原查询没有连续匹配；以下仅为近似关键词候选，必须核对来源原文。" +
                    if (approximate.limited) "候选检索已达上限，不是全部笔记；hasMore 只表示本批候选是否还有下一页，请缩小或更换关键词继续查找。"
                    else "hasMore 只表示本批关键词候选是否还有下一页，不能据此断言不存在其他相关笔记。")
            }
        }.toString()
    }

    private suspend fun approximateNotes(query: String): ApproximateNotes {
        val terms = extractTerms(query)
        val identifiers = NOTE_TOKENS.findAll(query).map { it.value }.filter { word -> word.any(Char::isDigit) }.distinct().toList()
        val candidates = linkedMapOf<String, Note>()
        var limited = false
        for (term in terms) {
            val found = notes.searchResults(term, null, null, NOTE_CANDIDATES_PER_TERM + 1).first()
                .filter { it.deletedAt == null }
            if (found.size > NOTE_CANDIDATES_PER_TERM) limited = true
            found.take(NOTE_CANDIDATES_PER_TERM).forEach { note ->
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

    internal fun extractTerms(query: String): List<String> {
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
        return (identifiers + cores + pairs).distinct().take(MAX_NOTE_TERMS)
    }

    internal suspend fun readNote(args: Map<String, String>): String {
        val id = required(args, "id", 200)
        val offset = offset(args, MAX_OFFSET)
        val note = notes.note(id)?.takeIf { it.deletedAt == null } ?: throw IllegalArgumentException("笔记不存在或已删除")
        require(offset <= note.body.length) { "offset 超出正文长度，请从 0 重新读取" }
        val topicName = note.topicId?.let { tid -> notes.observeTopics().first().firstOrNull { it.id == tid }?.name }
        source("note", note.id, note.title, note.body.drop(offset).take(EXCERPT))
        return buildJsonObject {
            put("id", note.id); put("title", note.title.take(160))
            put("pinned", note.pinned)
            topicName?.let { put("topic", it.take(80)) }
            put("updatedAt", Instant.ofEpochMilli(note.updatedAt).toString())
            textPage(note.body, offset)
        }.toString()
    }

    internal suspend fun searchDiaries(args: Map<String, String>): String {
        val query = query(args)
        val offset = offset(args)
        val from = args["from"]?.let(::strictDate)
        val to = args["to"]?.let(::strictDate)
        require(from == null || to == null || !from.isAfter(to)) { "from 不能晚于 to" }
        val exact = diary.searchResults(query, from, to, offset + SEARCH_PAGE + 1).first().filter { it.deletedAt == null }
        val (matches, approxTerms) = if (exact.isNotEmpty()) {
            exact to emptyList()
        } else {
            val terms = extractTerms(query)
            val candidates = linkedMapOf<String, DiaryEntry>()
            for (term in terms) {
                diary.searchResults(term, from, to, 16).first().filter { it.deletedAt == null }
                    .forEach { candidates[it.id] = it }
            }
            val ranked = candidates.values.sortedByDescending { entry ->
                terms.count { entry.body.contains(it, ignoreCase = true) }
            }
            ranked to terms
        }
        val page = matches.drop(offset).take(SEARCH_PAGE).map { entry ->
            val anchor = if (approxTerms.isEmpty()) query else {
                approxTerms.filter { entry.body.contains(it, ignoreCase = true) }
                    .minByOrNull { entry.body.indexOf(it, ignoreCase = true) }
                    ?: approxTerms.firstOrNull()
                    ?: query
            }
            val snippet = excerpt(entry.body, anchor)
            source("diary", entry.date, "${entry.date} 日记", snippet)
            buildJsonObject {
                put("date", entry.date); put("entryId", entry.id); put("excerpt", snippet)
                put("excerptOnly", true); put("bodyLength", entry.body.length)
            }
        }
        return searchPage(query, offset, matches.size, page)
    }

    // ------------------------------------------------------------ legacy write proposals (always confirmation required)

    internal suspend fun proposeDiary(args: Map<String, String>): String {
        val date = strictDate(required(args, "date", 10))
        val rawAfter = required(args, "body", MAX_BODY)
        val after = DiaryFormat.normalizeMissingFirstParagraphIndent(rawAfter)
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

    internal suspend fun proposeTodo(args: Map<String, String>): String {
        val title = required(args, "title", 200).trim()
        val planDate = args["planDate"]?.takeIf { it.isNotBlank() }?.let(::strictDate)
        val deadline = args["deadline"]?.takeIf { it.isNotBlank() }?.let(::strictDate)
        val important = args["important"]?.equals("true", ignoreCase = true) == true
        val notesText = args["notes"].orEmpty().trim().take(2_000)
        val listName = args["listName"]?.trim()?.takeIf { it.isNotEmpty() }
        val data = todos.loadOnce()
        val matchedList = listName?.let { name ->
            data.lists.firstOrNull { it.archivedAt == null && it.name.equals(name, ignoreCase = true) }
        }
        val fields = linkedMapOf<String, String>()
        fields["标题"] = title
        planDate?.let { fields["计划日期"] = it.toString() }
        deadline?.let { fields["截止日期"] = it.toString() }
        if (important) fields["重要"] = "标星重要"
        matchedList?.let { fields["清单"] = it.name }
        if (notesText.isNotEmpty()) fields["备注"] = notesText.take(120)
        val summary = buildString {
            append(title)
            val meta = listOfNotNull(
                planDate?.let { "计划 $it" },
                deadline?.let { "截止 $it" },
                if (important) "重要" else null,
                matchedList?.name,
            )
            if (meta.isNotEmpty()) append(" · ").append(meta.joinToString(" · "))
        }
        val proposal = AssistantActionProposal(
            id = newId(),
            kind = "create_todo",
            title = "新建待办",
            summary = summary,
            fields = fields,
        )
        registerAction(proposal, scope = "todos", domain = UndoDomain.TODOS) {
            val id = todos.create(
                TodoDraft(
                    title = title,
                    notes = notesText,
                    listId = matchedList?.id,
                    planDate = planDate,
                    deadline = deadline,
                    important = important,
                ),
            )
            ActionApplyResult.Applied("已新建待办「$title」", AssistantSource("todo", id, title, notesText.take(EXCERPT)))
        }
        return proposalReply(proposal.id, "仅生成新建待办预览，用户点击确认后才会写入。")
    }

    internal suspend fun proposeCompleteTodo(args: Map<String, String>): String {
        val id = required(args, "id", 200).trim()
        val todo = todos.todo(id)?.takeIf { it.deletedAt == null } ?: throw IllegalArgumentException("待办不存在或已删除")
        require(TodoViews.isOpen(todo)) { "这条待办已经完成或结束" }
        val expectedSeq = todo.stateSeq
        val proposal = AssistantActionProposal(
            id = newId(),
            kind = "complete_todo",
            title = "标记完成待办",
            summary = todo.title,
            fields = linkedMapOf("待办" to todo.title),
        )
        registerAction(proposal, scope = "todos", domain = UndoDomain.TODOS) {
            val latest = todos.todo(id)?.takeIf { it.deletedAt == null }
                ?: return@registerAction ActionApplyResult.Conflict("这条待办已被删除")
            if (!TodoViews.isOpen(latest)) {
                return@registerAction ActionApplyResult.Conflict("这条待办已经完成")
            }
            if (latest.stateSeq != expectedSeq) {
                return@registerAction ActionApplyResult.Conflict("这条待办在确认前已被修改")
            }
            todos.complete(id, expectedSeq)
            ActionApplyResult.Applied("已完成待办「${todo.title}」", AssistantSource("todo", id, todo.title))
        }
        return proposalReply(proposal.id, "仅生成完成待办预览，用户点击确认后才会标记完成。")
    }

    internal suspend fun proposeBill(args: Map<String, String>): String {
        val kindStr = required(args, "kind", 20).lowercase()
        require(kindStr in setOf("expense", "income")) { "kind 仅支持 expense 或 income" }
        val isIncome = kindStr == "income"
        val flowKind = if (isIncome) FlowKind.INCOME else FlowKind.EXPENSE
        val amountRaw = required(args, "amountYuan", 24).trim().removePrefix("¥").removePrefix("￥")
        val amountCents = Money.parse(amountRaw)?.takeIf { it > 0 } ?: throw IllegalArgumentException("金额必须是大于 0 的数字")
        val date = args["date"]?.takeIf { it.isNotBlank() }?.let(::strictDate) ?: AppClock.today()
        val note = args["note"]?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        val data = ledger.loadOnce()
        val usable = Bills.usableAccounts(data)
        val requestedAccountId = args["accountId"]?.trim()?.takeIf { it.isNotEmpty() }
        val account = if (requestedAccountId != null) {
            usable.firstOrNull { it.id == requestedAccountId }
                ?: throw IllegalArgumentException("指定的账户不可用于记账或不存在")
        } else {
            val suggestedId = Bills.suggestAccount(data, null)
            usable.firstOrNull { it.id == suggestedId }
                ?: throw IllegalArgumentException("当前没有可用于记账的非投资账户，请先在资产页添加账户")
        }
        val catArg = args["category"]?.trim().orEmpty()
        val categories = Bills.categories(isIncome)
        val category = categories.firstOrNull { it.key.equals(catArg, ignoreCase = true) || it.label == catArg }
            ?: categories.last()
        val signedYuan = "${if (isIncome) "+" else "-"}${Money.format(amountCents)} 元"
        val fields = linkedMapOf(
            "类型" to flowKind.label,
            "金额" to signedYuan,
            "分类" to category.label,
            "账户" to account.name,
            "日期" to date.toString(),
        )
        if (note != null) fields["备注"] = note
        val proposal = AssistantActionProposal(
            id = newId(),
            kind = "record_bill",
            title = "记一笔${flowKind.label}",
            summary = "${category.label} $signedYuan · ${account.name}" + (note?.let { " · $it" } ?: ""),
            fields = fields,
        )
        registerAction(proposal, scope = "assets", domain = UndoDomain.ASSETS) {
            val now = AppClock.millis()
            val at = Bills.at(date, now, now, AppClock.clock.zone)
            val flow = MoneyFlow(
                id = newId(),
                kind = flowKind,
                fromAccountId = if (isIncome) null else account.id,
                toAccountId = if (isIncome) account.id else null,
                amount = amountCents,
                at = at,
                note = note,
                createdAt = now,
                category = category.key,
            )
            ledger.saveBill(flow, before = null)
            ActionApplyResult.Applied(
                "已记一笔${flowKind.label}：${category.label} $signedYuan（${account.name}）",
                AssistantSource("account", account.id, account.name, "${category.label} $signedYuan"),
            )
        }
        return proposalReply(proposal.id, "仅生成记账预览，用户点击确认后才会写入账本。")
    }

    internal suspend fun proposeNote(args: Map<String, String>): String {
        val mode = required(args, "mode", 20).lowercase()
        require(mode in setOf("create", "append")) { "mode 仅支持 create 或 append" }
        val content = required(args, "content", MAX_BODY).trim()
        if (mode == "create") {
            val topicName = args["topicName"]?.trim()?.takeIf { it.isNotEmpty() }
            val matchedTopic = topicName?.let { name ->
                notes.observeTopics().first().firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
            val title = NoteText.title(content)
            val fields = linkedMapOf("标题" to title, "内容预览" to content.take(180))
            matchedTopic?.let { fields["主题"] = it.name }
            val proposal = AssistantActionProposal(
                id = newId(),
                kind = "create_note",
                title = "新建笔记",
                summary = title + (matchedTopic?.let { " · ${it.name}" } ?: ""),
                fields = fields,
                diffAfter = content,
            )
            registerAction(proposal, scope = "notes", domain = UndoDomain.NOTES) {
                val id = notes.create(content, source = null, topicId = matchedTopic?.id)
                ActionApplyResult.Applied("已新建笔记「$title」", AssistantSource("note", id, title, content.take(EXCERPT)))
            }
            return proposalReply(proposal.id, "仅生成新建笔记预览，用户点击确认后才会保存。")
        } else {
            val noteId = required(args, "noteId", 200).trim()
            val note = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: throw IllegalArgumentException("目标笔记不存在或已删除")
            require(editors.none { it is NoteSession && it.noteId == noteId && it.dirty }) { "这篇笔记有未保存的编辑，请先保存后再追加" }
            val expectedRev = note.bodyRev
            val fields = linkedMapOf("目标笔记" to note.title, "追加内容" to content.take(180))
            val proposal = AssistantActionProposal(
                id = newId(),
                kind = "append_note",
                title = "追加到笔记",
                summary = "追加到「${note.title}」",
                fields = fields,
                diffBefore = note.body,
                diffAfter = content,
            )
            registerAction(proposal, scope = "notes", domain = UndoDomain.NOTES) {
                val latest = notes.note(noteId)?.takeIf { it.deletedAt == null }
                    ?: return@registerAction ActionApplyResult.Conflict("这篇笔记已被删除")
                if (editors.any { it is NoteSession && it.noteId == noteId && it.dirty }) {
                    return@registerAction ActionApplyResult.Conflict("这篇笔记正在编辑中，请先保存后再操作")
                }
                when (val saved = notes.saveBody(noteId, expectedRev, NoteText.join(latest.body, content), emptyList(), latest.topicId)) {
                    is BodySave.Saved -> ActionApplyResult.Applied(
                        "已追加内容到笔记「${latest.title}」",
                        AssistantSource("note", noteId, latest.title, content.take(EXCERPT)),
                    )
                    is BodySave.Conflict -> ActionApplyResult.Conflict(saved.reason)
                }
            }
            return proposalReply(proposal.id, "仅生成追加笔记预览，用户点击确认后才会写入。")
        }
    }

    internal fun registerDiaryProposal(proposal: DiaryProposal) {
        synchronized(proposalRecords) {
            require(proposalRecords.size < MAX_PROPOSALS) { "本轮建议已达到上限，请先处理已有建议" }
            proposalRecords[proposal.id] = proposal
        }
    }

    internal fun registerAction(
        proposal: AssistantActionProposal,
        scope: String,
        domain: UndoDomain? = UndoDomain.ALL,
        apply: suspend () -> ActionApplyResult,
    ) {
        synchronized(actionRecords) {
            val cap = if (superAgent) MAX_SUPER_ACTIONS else MAX_ACTIONS
            require(actionRecords.size < cap) { "本轮操作建议已达到上限，请先处理已有建议" }
            actionRecords[proposal.id] = PendingAction(proposal, scope, domain, apply)
        }
    }

    internal fun proposalReply(id: String, notice: String): String = buildJsonObject {
        put("proposalId", id)
        put("status", "awaiting_user_confirmation")
        put("saved", false)
        put("notice", notice)
    }.toString()

    internal fun actionableError(
        code: String,
        message: String,
        candidates: List<String> = emptyList(),
        hint: String? = null,
    ): String = buildJsonObject {
        put("ok", false)
        put("error_code", code)
        put("message", message)
        if (candidates.isNotEmpty()) put("candidates", JsonArray(candidates.take(10).map(::JsonPrimitive)))
        hint?.let { put("recovery_hint", it) }
    }.toString()

    internal fun emitCard(card: AssistantGenerativeCard) {
        synchronized(cardRecords) {
            if (cardRecords.size < 4) cardRecords[card.id] = card
        }
    }

    // ------------------------------------------------------------ helpers

    internal fun requireScope(scope: String) { require(scope in allowed) { "未允许访问${scopeLabel(scope)}" } }
    private fun requireCurrentEpoch() {
        check(gate.epochNow() == epoch.value && !gate.frozen.value) { "数据已恢复或同步更新，请重新发起提问" }
    }

    internal fun source(kind: String, id: String, title: String, excerpt: String) {
        stagedSources[kind to id] = AssistantSource(kind, id, title.take(160), excerpt.take(EXCERPT))
    }

    internal fun JsonObjectBuilder.listPage(offset: Int, total: Int, rows: List<JsonObject>, maxRowCharacters: Int = 9_500) {
        val page = boundedRows(rows, maxRowCharacters)
        put("offset", offset); put("total", total); put("returned", page.size)
        put("hasMore", offset + page.size < total)
        put("nextOffset", if (offset + page.size < total) JsonPrimitive(offset + page.size) else JsonNull)
        put("items", JsonArray(page))
    }

    internal fun searchPage(query: String, offset: Int, fetched: Int, rows: List<JsonObject>): String = buildJsonObject {
        val page = boundedRows(rows)
        put("query", query); put("offset", offset); put("returned", page.size)
        put("mode", if (query.isEmpty()) "recent" else "search")
        put("hasMore", fetched > offset + page.size)
        put("nextOffset", if (fetched > offset + page.size) JsonPrimitive(offset + page.size) else JsonNull)
        put("notice", "当 excerptOnly=false 时摘录已是全文；为 true 时如需更多上下文请读取原文，hasMore=true 时还有结果")
        put("items", JsonArray(page))
    }.toString()

    internal fun JsonObjectBuilder.textPage(body: String, offset: Int) {
        val end = textPageEnd(body, offset)
        put("offset", offset); put("totalCharacters", body.length); put("body", body.substring(offset, end))
        put("truncated", offset > 0 || end < body.length)
        put("nextOffset", if (end < body.length) JsonPrimitive(end) else JsonNull)
    }

    internal fun textPageEnd(body: String, offset: Int): Int {
        var low = offset
        var high = minOf(body.length, offset + TEXT_PAGE)
        while (low < high) {
            val middle = low + (high - low + 1) / 2
            if (JsonPrimitive(body.substring(offset, middle)).toString().length <= 8_500) low = middle else high = middle - 1
        }
        if (low in (offset + 1) until body.length && Character.isHighSurrogate(body[low - 1]) && Character.isLowSurrogate(body[low])) low--
        return low
    }

    internal fun boundedRows(rows: List<JsonObject>, maxCharacters: Int = 9_500): List<JsonObject> {
        var length = 0
        return rows.takeWhile { row ->
            length += row.toString().length + 1
            length <= maxCharacters
        }.also { require(rows.isEmpty() || it.isNotEmpty()) { "单条记录过长，请缩小查询范围" } }
    }

    internal fun required(args: Map<String, String>, key: String, max: Int): String =
        args[key]?.takeIf { it.isNotBlank() && it.length <= max }
            ?: throw IllegalArgumentException("$key 必填且不能超过 $max 字符")

    internal fun offset(args: Map<String, String>, max: Int = MAX_SEARCH_OFFSET): Int = args["offset"]?.let {
        it.toIntOrNull()?.takeIf { value -> value in 0..max }
            ?: throw IllegalArgumentException("offset 必须是 0 到 $max 的整数")
    } ?: 0

    internal fun query(args: Map<String, String>) = required(args, "query", 100).trim()

    internal fun strictDate(value: String): LocalDate {
        require(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) { "日期必须为 yyyy-MM-dd" }
        return try { LocalDate.parse(value) } catch (_: java.time.DateTimeException) { throw IllegalArgumentException("日期无效：$value") }
    }

    internal fun parseTime(value: String): LocalTime {
        require(Regex("[0-9]{1,2}:[0-9]{2}").matches(value.trim())) { "时间必须为 HH:mm" }
        val parts = value.trim().split(":")
        return LocalTime.of(parts[0].toInt(), parts[1].toInt())
    }

    internal fun excerpt(body: String, query: String): String {
        val match = body.indexOf(query, ignoreCase = true).coerceAtLeast(0)
        val start = (match - 60).coerceAtLeast(0)
        return (if (start > 0) "…" else "") + body.drop(start).take(EXCERPT - 2) + if (body.length > start + EXCERPT - 2) "…" else ""
    }

    internal fun str(obj: JsonObject, key: String): String? =
        (obj[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    /** Non-trimming string reader for exact text patches and markdown bodies. */
    internal fun rawStr(obj: JsonObject, key: String): String? =
        (obj[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.takeIf { it.isNotEmpty() }

    internal fun bool(obj: JsonObject, key: String): Boolean? =
        (obj[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { it.booleanOrNull ?: it.contentOrNull?.equals("true", ignoreCase = true) }

    internal fun intVal(obj: JsonObject, key: String): Int? =
        (obj[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.toIntOrNull()

    internal fun doubleVal(obj: JsonObject, key: String): Double? =
        (obj[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.toDoubleOrNull()

    internal fun strList(obj: JsonObject, key: String): List<String> = when (val el = obj[key]) {
        is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
        is JsonPrimitive -> el.contentOrNull?.split(",", "、", ";")?.map { it.trim() }?.filter(String::isNotEmpty).orEmpty()
        else -> emptyList()
    }

    internal fun objList(obj: JsonObject, key: String): List<JsonObject> =
        (obj[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

    internal data class DiaryRead(val entry: DiaryEntry?, val body: String, val through: Int)
    internal data class PendingAction(
        val proposal: AssistantActionProposal,
        val scope: String,
        val domain: UndoDomain?,
        val apply: suspend () -> ActionApplyResult,
    )
    private data class AccountRecordDates(val valuationAt: Long?, val flowAt: Long?, val hasRecordOnQueryDate: Boolean) {
        val lastAt: Long? get() = listOfNotNull(valuationAt, flowAt).maxOrNull()
    }
    private data class ApproximateNotes(val notes: List<Note>, val terms: List<String>, val limited: Boolean)

    companion object {
        val DEFAULT_SCOPES: Set<String> = setOf("assets", "todos", "diary", "notes")
        internal const val LIST_PAGE = 20
        internal const val SEARCH_PAGE = 10
        private const val MAX_NOTE_TERMS = 8
        private const val NOTE_CANDIDATES_PER_TERM = 32
        private const val MAX_NOTE_CANDIDATES = 80
        private val NOTE_TOKENS = Regex("[\\p{IsHan}]+|[A-Za-z0-9]+(?:[_-][A-Za-z0-9]+)*")
        private val NOTE_FILLERS = listOf("不存在", "有没有", "找一下", "记一下", "我的", "笔记", "记录", "一下", "关于", "有关", "查找", "搜索", "帮我", "帮忙", "请问", "那篇", "这篇", "内容")
        private val NOTE_GENERIC = NOTE_FILLERS.toSet() + setOf("下来", "这个", "那个", "什么", "怎么", "一些", "一篇", "相关", "my", "notes", "note", "record", "about", "find")
        internal const val TEXT_PAGE = 6_000
        internal const val MAX_BODY = 30_000
        internal const val MAX_SEARCH_OFFSET = 10_000
        internal const val MAX_OFFSET = 1_000_000
        internal const val MAX_PROPOSALS = 6
        internal const val MAX_ACTIONS = 8
        internal const val MAX_SUPER_ACTIONS = 24
        internal const val EXCERPT = 220
        internal const val NOTE_LIMIT = 500
        internal const val DAY_MS = 86_400_000L

        /** Factory for the upgraded Super Agent with dynamic toolsets, 4-tier autonomy, memory & Time-Machine rollback. */
        fun forSuperAgent(
            container: AppContainer,
            scopes: Set<String> = DEFAULT_SCOPES,
            autonomyMode: AssistantAutonomyMode = AssistantAutonomyMode.fromKey(container.settings.assistantAutonomyMode.value),
            webEnabled: Boolean = container.settings.assistantWebEnabled.value,
            turnId: String = newId(),
            conversationId: String = "",
            messageId: String = "",
            initialPrompt: String = "",
            contextPins: List<AssistantContextPin> = emptyList(),
            priorToolsets: Set<AssistantToolset> = emptySet(),
        ): AssistantTools = AssistantTools(
            ledger = container.repository,
            todos = container.todos,
            diary = container.diary,
            notes = container.notes,
            editors = container.editors,
            gate = container.gate,
            scopes = scopes,
            habits = container.habits,
            health = container.health,
            food = container.food,
            countdowns = container.countdowns,
            goal = container.goal,
            superAgent = true,
            autonomyMode = autonomyMode,
            webEnabled = webEnabled,
            networkEnabled = { container.settings.networkEnabled.value },
            hideAmounts = { container.settings.hideAmounts.value },
            memory = container.assistantMemory,
            rollback = container.rollbackEngine,
            turnId = turnId,
            conversationId = conversationId,
            messageId = messageId,
            initialPrompt = initialPrompt,
            contextPins = contextPins,
            settings = container.settings,
            customBillCategories = { runCatching { container.db.dao().billCategories() }.getOrDefault(emptyList()) },
            priorToolsets = priorToolsets,
        )

        /** Heuristic zero-round toolset pre-activator inspired by Vercel AI SDK `prepareStep`. */
        internal fun predictInitialToolsets(
            prompt: String,
            allowed: Set<String>,
            pins: List<AssistantContextPin> = emptyList(),
            priorToolsets: Set<AssistantToolset> = emptySet(),
        ): Set<AssistantToolset> {
            val selected = linkedSetOf<AssistantToolset>()
            for (ts in priorToolsets) {
                if (ts.scope == null || ts.scope in allowed) selected += ts
            }
            for (pin in pins) {
                when (pin.kind) {
                    "account", "assets" -> if ("assets" in allowed) selected += AssistantToolset.ASSETS
                    "todo" -> if ("todos" in allowed) selected += AssistantToolset.TODOS
                    "diary" -> if ("diary" in allowed) selected += AssistantToolset.LIFE
                    "note" -> if ("notes" in allowed) selected += AssistantToolset.NOTES
                }
            }
            val q = prompt.lowercase()
            if ("assets" in allowed && Regex("资产|净资产|账单|记账|花销|花费|消费|支出|收入|刷了|付了|买了|付款|收款|退款|报销|充值|提现|盘点|余额|账户|存款|信用卡|花呗|白条|房贷|车贷|负债|还债|还款|借款|借了|转账|投资|定投|赎回|分红|基金|股票|收益|盈亏|净值|目标|元|块|工资|发薪|薪资|奖金|红包|小票|截图").containsMatchIn(q)) {
                selected += AssistantToolset.ASSETS
            }
            if ("todos" in allowed && Regex("待办|任务|清单|计划|日程|提醒|截止|逾期|优先级|完成|做完|勾掉|子项|子清单|重复|闹钟|todo|安排|要做|得做|别忘|记得").containsMatchIn(q)) {
                selected += AssistantToolset.TODOS
            }
            if ("diary" in allowed && Regex("日记|心情|天气|打卡|补卡|连签|习惯|运动|健身|喝水|早睡|补剂|称重|体重|体脂|身高|斤|公斤|kg|bmi|健康|饮食|热量|卡路里|大卡|千卡|kcal|吃了|喝了|咖啡|奶茶|美式|拿铁|早餐|午餐|晚餐|午饭|晚饭|早饭|夜宵|宵夜|加餐|零食|牛奶|鸡蛋|倒数日|纪念日|生日|农历|复盘|总结").containsMatchIn(q)) {
                selected += AssistantToolset.LIFE
            }
            if ("notes" in allowed && Regex("笔记|摘录|摘抄|提炼|主题|文章|文档|收藏|灵感|资料|备忘|读书笔记|会议纪要|记下来|存成笔记|写一篇|整理|note").containsMatchIn(q)) {
                selected += AssistantToolset.NOTES
            }
            // If prompt is generic/open-ended (e.g. "你能帮我做什么" or multi-module without exact keyword),
            // pre-activate all allowed toolsets so first-round recall never misses; otherwise stay laser-focused!
            if (selected.isEmpty()) {
                if ("assets" in allowed) selected += AssistantToolset.ASSETS
                if ("todos" in allowed) selected += AssistantToolset.TODOS
                if ("diary" in allowed) selected += AssistantToolset.LIFE
                if ("notes" in allowed) selected += AssistantToolset.NOTES
            }
            return selected
        }

        private fun scopeLabel(scope: String) = when (scope) {
            "assets" -> "资产"; "todos" -> "待办"; "diary" -> "日记"; "notes" -> "笔记"; else -> scope
        }
    }
}
