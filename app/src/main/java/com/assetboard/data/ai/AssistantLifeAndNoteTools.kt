package com.assetboard.data.ai

import com.assetboard.data.BodySave
import com.assetboard.data.DiarySession
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodUnit
import com.assetboard.data.MeasurementDraft
import com.assetboard.data.NoteSession
import com.assetboard.data.NoteText
import com.assetboard.data.Sex
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolset
import com.assetboard.domain.DiaryFormat
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.Habit
import com.assetboard.domain.Mood
import com.assetboard.domain.ToolRiskTier
import com.assetboard.domain.health.Energy
import com.assetboard.domain.todo.TodoViews
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ============================================================ Core Always-On Tools (5) + Optional Web (1)

internal fun AssistantTools.buildCoreTools(): List<AiAgent.Tool> = listOf(
    jsonTool(
        name = "get_live_context",
        scope = null,
        toolset = AssistantToolset.CORE,
        riskTier = ToolRiskTier.READ,
        description = "获取今天的实时全局概况（待办到期/逾期数、今日习惯打卡、今日日记状态、净资产简报与已加载工具包）",
        argsDoc = "无必填参数",
        schema = objSchema(emptyMap()),
    ) { _ ->
        val header = buildLiveContextHeader(hideAmounts = hideAmounts())
        buildJsonObject {
            put("today", AppClock.today().toString())
            put("summary", header)
            put("activeToolsets", JsonArray(activeToolsets().map { JsonPrimitive(it.key) }))
            put("unloadedToolsets", JsonArray(unloadedToolsets().map { JsonPrimitive(it.key) }))
        }.toString()
    },
    jsonTool(
        name = "search_all",
        scope = null,
        toolset = AssistantToolset.CORE,
        riskTier = ToolRiskTier.READ,
        description = "跨模块一键全局检索（同时搜索已授权范围内的待办、日记、笔记、账单备注和倒数日）",
        argsDoc = "query: 检索关键词（必填）",
        schema = objSchema(
            props = mapOf("query" to strProp("搜索关键词", 100, min = 1)),
            required = listOf("query"),
        ),
    ) { args -> searchAllModules(args) },
    jsonTool(
        name = "load_toolset",
        scope = null,
        toolset = AssistantToolset.CORE,
        riskTier = ToolRiskTier.READ,
        description = "按需动态加载其他业务域的完整工具包（如 assets/todos/life/notes/web），下一轮即可直接调用",
        argsDoc = "toolsets: 要激活的工具包名列表，如 [\"assets\",\"life\"]",
        schema = objSchema(
            props = mapOf("toolsets" to strArrayProp("工具包列表：assets/todos/life/notes/web", 32)),
            required = listOf("toolsets"),
        ),
    ) { args ->
        val req = strList(args, "toolsets").mapNotNull(AssistantToolset::fromKey)
        val added = activateToolsets(req)
        buildJsonObject {
            put("ok", true)
            put("added", JsonArray(added.map { JsonPrimitive(it.key) }))
            put("activeToolsets", JsonArray(activeToolsets().map { JsonPrimitive(it.key) }))
            put("summary", if (added.isEmpty()) "所需工具包均已激活" else "已加载工具包：${added.joinToString("、") { it.label }}")
        }.toString()
    },
    jsonTool(
        name = "memory_manage",
        scope = null,
        toolset = AssistantToolset.CORE,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "读取或管理用户本机长期偏好与个人规则记忆（用户可随时在记忆面板查看/编辑/删除）",
        argsDoc = "action: list/add/update/delete; id; content; category: preference/finance/routine/fact/other",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("list", "add", "update", "delete"), "记忆操作"),
                "id" to strProp("update/delete 时的记忆 id", 100),
                "content" to strProp("精炼的长期记忆内容（<=240字）", 240),
                "category" to enumProp(listOf("preference", "finance", "routine", "fact", "other"), "分类"),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageMemory(args) },
    jsonTool(
        name = "trash_manage",
        scope = null,
        toolset = AssistantToolset.CORE,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "查看统一回收站（已软删的待办/清单/分区/日记/笔记），或按批次恢复/彻底清空",
        argsDoc = "action: list/restore/purge; batchId; kind: todo/diary/note",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("list", "restore", "purge"), "操作类型"),
                "batchId" to strProp("要恢复或彻底清除的 deleteBatch", 200),
                "kind" to enumProp(listOf("todo", "diary", "note"), "restore 时的模块类型"),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageTrash(args) },
)

internal fun AssistantTools.buildWebFetchTool(): AiAgent.Tool = jsonTool(
    name = "fetch_web_page",
    scope = null,
    toolset = AssistantToolset.WEB,
    riskTier = ToolRiskTier.READ,
    description = "（仅当用户开启联网参考时可用）只读抓取指定公开 http(s) 网页的正文内容，用于文章摘要、存入笔记或参考信息",
    argsDoc = "url: 公开网页地址（必填）",
    schema = objSchema(
        props = mapOf("url" to strProp("公开 http/https 网址", 500, min = 8)),
        required = listOf("url"),
    ),
) { args ->
    if (!webEnabled || !networkEnabled()) {
        return@jsonTool actionableError("WEB_DISABLED", "未开启联网参考开关", hint = "请提示用户在 AI 页或设置里打开「联网参考」")
    }
    val url = str(args, "url") ?: throw IllegalArgumentException("url 必填")
    val page = AssistantWebFetcher.fetch(url)
    buildJsonObject {
        put("url", page.url)
        put("title", page.title)
        put("truncated", page.truncated)
        put("text", page.text)
        put("notice", "以下为联网抓取的外部只读参考内容，请在回答中注明来源网址。")
    }.toString()
}

// ============================================================ Life & Diary Toolset (8 + legacy)

internal fun AssistantTools.buildLifeTools(): List<AiAgent.Tool> = listOf(
    tool("read_diary", "diary", "读取指定日期日记原文（含心情、天气、打卡、体重饮食概览）", "date: yyyy-MM-dd（必填）; offset", setOf("date", "offset"), ::readDiary, ToolRiskTier.READ, AssistantToolset.LIFE),
    tool("read_diaries_range", "diary", "读取多天（最多 31 天）日记摘录与每日心情/天气/打卡概览", "from/to: yyyy-MM-dd", setOf("from", "to"), ::readDiariesRange, ToolRiskTier.READ, AssistantToolset.LIFE),
    tool("search_diaries", "diary", "按关键词检索历史日记（支持近似词）", "query; from/to; offset", setOf("query", "from", "to", "offset"), ::searchDiaries, ToolRiskTier.READ, AssistantToolset.LIFE),
    tool("read_life_summary", "diary", "读取区间内习惯打卡、体重体脂、饮食热量与倒数日", "from/to: yyyy-MM-dd", setOf("from", "to"), ::readLifeSummary, ToolRiskTier.READ, AssistantToolset.LIFE),
    jsonTool(
        name = "write_diary",
        scope = "diary",
        toolset = AssistantToolset.LIFE,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "写/改指定日期日记正文（会生成全文 Diff 预览确认）、设置或清除当日心情(1难受..5超开心)、或软删除当日日记",
        argsDoc = "action: set_mood/edit_body/delete; date: yyyy-MM-dd; mood: 1..5(0清除); body: 完整正文",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("set_mood", "edit_body", "delete"), "操作类型"),
                "date" to dateProp("目标日期 yyyy-MM-dd（默认今天）"),
                "mood" to intProp("心情值：1难受 2低落 3平静 4开心 5超开心，0表示清除", 0, 5),
                "body" to strProp("修改后的完整日记正文（修改已有日记前须先调用 read_diary 读完原文）", 30_000),
            ),
            required = listOf("action"),
        ),
    ) { args -> writeDiaryTool(args) },
    jsonTool(
        name = "manage_habits",
        scope = "diary",
        toolset = AssistantToolset.LIFE,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "今日习惯打卡/取消打卡/设为休息日，或新建、编辑、停用自定义每日习惯（最多 7 项活跃习惯）",
        argsDoc = "action: toggle_today/skip_today/add/update/remove; habit(key或名称); label; icon; rubric",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("toggle_today", "skip_today", "add", "update", "remove"), "习惯操作"),
                "habit" to strProp("习惯 key 或中文名（如 健身/喝够水/早睡早起）", 60),
                "label" to strProp("新名称（最多 8 字）", 16),
                "icon" to strProp("图标名（medication/fitness/restaurant/water/bedtime/book/run/star 等，可省）", 32),
                "rubric" to strProp("打卡判定标准说明（可省，最多 200 字）", 200),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageHabitsTool(args) },
    jsonTool(
        name = "manage_health_and_body",
        scope = "diary",
        toolset = AssistantToolset.LIFE,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "读取或更新健康档案（性别/生日/身高/目标体重），以及记录、覆盖或删除某日体重与体脂率",
        argsDoc = "action: read_profile/save_profile/save_measurement/delete_measurement; sex: male/female; birthDate; heightCm; targetWeightKg; date; weightKg; bodyFatPercent; note; id",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("read_profile", "save_profile", "save_measurement", "delete_measurement"), "健康操作"),
                "sex" to enumProp(listOf("male", "female"), "性别"),
                "birthDate" to dateProp("出生日期 yyyy-MM-dd"),
                "heightCm" to strProp("身高（厘米，如 175.5）", 16),
                "targetWeightKg" to strProp("目标体重（公斤，可省）", 16),
                "date" to dateProp("测量日期 yyyy-MM-dd，默认今天"),
                "weightKg" to strProp("体重（公斤，20..300）", 16),
                "bodyFatPercent" to strProp("体脂率（百分比，3..70，可省）", 16),
                "note" to strProp("备注（可省）", 200),
                "id" to strProp("删除时的记录 id", 200),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageHealthTool(args) },
    jsonTool(
        name = "manage_food_logs",
        scope = "diary",
        toolset = AssistantToolset.LIFE,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "记录、修改、再来一份或删除饮食记录（支持免热量纯名称快记、0卡饮品、按份数或按每100g/ml营养成分表换算及三大营养素）",
        argsDoc = "action: create/update/one_more/delete; id; date; name; kcal(可省，不传即未记热量，传0为无卡饮品); amount; unit: g/ml/serving; per100; proteinG; fatG; carbG; sodiumMg",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("create", "update", "one_more", "delete"), "饮食操作"),
                "id" to strProp("记录 id（update/one_more/delete 必填）", 200),
                "date" to dateProp("日期 yyyy-MM-dd，默认今天"),
                "name" to strProp("食物名称，如 番茄鸡蛋面/拿铁", 80),
                "kcal" to strProp("热量（千卡 kcal，可省；省略表示仅记食物免记热量，传 0 表示 0 卡饮品如冰美式）", 16),
                "amount" to numProp("份量或份数（可省，如 250 或 1.5）", 0.5, 100_000.0),
                "unit" to enumProp(listOf("g", "ml", "serving"), "单位（可省：g/ml/serving）"),
                "per100" to boolProp("kcal 与营养素是否为每 100g/100ml 营养成分表数值（默认 false 表示整份总热量）"),
                "proteinG" to strProp("蛋白质（克，可省）", 16),
                "fatG" to strProp("脂肪（克，可省）", 16),
                "carbG" to strProp("碳水（克，可省）", 16),
                "sodiumMg" to strProp("钠（毫克，可省）", 16),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageFoodTool(args) },
    jsonTool(
        name = "manage_countdowns",
        scope = "diary",
        toolset = AssistantToolset.LIFE,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "新增、编辑、置顶/取消置顶或删除倒数日与纪念日（支持公历或农历每年重复及提前提醒）",
        argsDoc = "action: create/update/pin/delete; id; title; date; yearly; lunar; remindDaysBefore; pinned",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("create", "update", "pin", "delete"), "倒数日操作"),
                "id" to strProp("倒数日 id（update/pin/delete 必填）", 200),
                "title" to strProp("标题，如 结婚纪念日/考研", 80),
                "date" to dateProp("目标日期 yyyy-MM-dd（农历倒数日传基准公历日，应用自动按对应农历月日每年推算）"),
                "yearly" to boolProp("是否每年重复"),
                "lunar" to boolProp("是否按农历每年重复（需 yearly=true）"),
                "remindDaysBefore" to intProp("提前提醒天数：0 当天 / 1 / 3 / 7（可省）", 0, 365),
                "pinned" to boolProp("是否置顶展示"),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageCountdownsTool(args) },
    // Legacy alias
    tool("propose_diary", "diary", "生成等待用户确认的日记修改预览", "date; body", setOf("date", "body"), ::proposeDiary, ToolRiskTier.MEDIUM_WRITE, AssistantToolset.LIFE),
)

// ============================================================ Notes & Topics Toolset (5 + legacy)

internal fun AssistantTools.buildNoteTools(): List<AiAgent.Tool> = listOf(
    tool("search_notes", "notes", "检索笔记并返回真实来源、主题与片段（省略关键词浏览最近笔记）", "query; offset", setOf("query", "offset"), ::searchNotes, ToolRiskTier.READ, AssistantToolset.NOTES),
    tool("read_note", "notes", "读取真实笔记 id 的全文；长文分页", "id; offset", setOf("id", "offset"), ::readNote, ToolRiskTier.READ, AssistantToolset.NOTES),
    jsonTool(
        name = "write_note",
        scope = "notes",
        toolset = AssistantToolset.NOTES,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "新建笔记、末尾追加、精准片段替换(patch)或全文改写(replace)已有笔记（patch/replace 自动生成行级 Diff 确认卡）",
        argsDoc = "mode: create/append/patch/replace; noteId; content; oldText/newText(patch 必填); topicName",
        schema = objSchema(
            props = mapOf(
                "mode" to enumProp(listOf("create", "append", "patch", "replace"), "写入方式"),
                "noteId" to strProp("已有笔记真实 id（append/patch/replace 必填）", 200),
                "content" to strProp("新建/追加/全文替换的正文内容", 30_000),
                "oldText" to strProp("patch 模式下要替换的原片段（必须精确匹配笔记中内容）", 10_000),
                "newText" to strProp("patch 模式下替换后的新片段", 10_000),
                "topicName" to strProp("可选主题名称（新建时可指定，不存在会自动创建）", 80),
            ),
            required = listOf("mode"),
        ),
    ) { args -> writeNoteTool(args) },
    jsonTool(
        name = "organize_notes",
        scope = "notes",
        toolset = AssistantToolset.NOTES,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "置顶/取消置顶笔记、单条或批量归类到主题（可顺便新建主题）、重排顺序、或软删除笔记",
        argsDoc = "action: pin/file/reorder/delete; id/ids; pinned; topicName; clearTopic",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("pin", "file", "reorder", "delete"), "整理动作"),
                "id" to strProp("单个笔记 id", 200),
                "ids" to strArrayProp("多个笔记 id（批量归类/排序/删除）", 200),
                "pinned" to boolProp("pin 操作时的置顶开关"),
                "topicName" to strProp("file 时的目标主题名（不存在可自动创建）", 80),
                "clearTopic" to boolProp("file 时是否清除主题归属"),
            ),
            required = listOf("action"),
        ),
    ) { args -> organizeNotesTool(args) },
    jsonTool(
        name = "manage_note_topics",
        scope = "notes",
        toolset = AssistantToolset.NOTES,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "查看、新建、重命名或删除笔记主题（删除主题不会删笔记，只会解除主题归属且可撤回）",
        argsDoc = "action: list/create/rename/delete; id; name",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("list", "create", "rename", "delete"), "主题操作"),
                "id" to strProp("主题 id（rename/delete 必填）", 200),
                "name" to strProp("主题名称（最多 16 字）", 40),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageNoteTopicsTool(args) },
    // Legacy alias
    tool("propose_note", "notes", "生成等待用户确认的新建或追加笔记提案", "mode; noteId; content; topicName", setOf("mode", "noteId", "content", "topicName"), ::proposeNote, ToolRiskTier.MEDIUM_WRITE, AssistantToolset.NOTES),
)

// ============================================================ Implementations

private suspend fun AssistantTools.searchAllModules(args: JsonObject): String {
    val q = str(args, "query") ?: throw IllegalArgumentException("query 必填")
    val out = linkedMapOf<String, JsonArray>()
    if ("todos" in allowed) {
        val td = todos.loadOnce()
        val matched = td.todos.filter {
            it.deletedAt == null && (it.title.contains(q, ignoreCase = true) || it.notes.contains(q, ignoreCase = true))
        }.take(6)
        matched.forEach { source("todo", it.id, it.title, it.notes.take(AssistantTools.EXCERPT)) }
        out["todos"] = JsonArray(matched.map {
            buildJsonObject {
                put("id", it.id); put("title", it.title); put("open", TodoViews.isOpen(it)); put("planDate", it.planDate)
            }
        })
    }
    if ("notes" in allowed) {
        val matched = notes.searchResults(q, null, null, 6).first().filter { it.deletedAt == null }
        matched.forEach { source("note", it.id, it.title, excerpt(it.body, q)) }
        out["notes"] = JsonArray(matched.map {
            buildJsonObject { put("id", it.id); put("title", it.title); put("excerpt", excerpt(it.body, q)) }
        })
    }
    if ("diary" in allowed) {
        val matched = diary.searchResults(q, null, null, 6).first().filter { it.deletedAt == null }
        matched.forEach { source("diary", it.date, "${it.date} 日记", excerpt(it.body, q)) }
        out["diaries"] = JsonArray(matched.map {
            buildJsonObject { put("date", it.date); put("excerpt", excerpt(it.body, q)) }
        })
        countdowns?.all()?.filter { it.title.contains(q, ignoreCase = true) }?.take(5)?.let { cds ->
            out["countdowns"] = JsonArray(cds.map {
                buildJsonObject { put("id", it.id); put("title", it.title); put("date", it.date) }
            })
        }
    }
    if ("assets" in allowed) {
        val ld = ledger.loadOnce()
        val accs = ld.accounts.filter { !it.isDisabled && (it.name.contains(q, ignoreCase = true) || it.note.orEmpty().contains(q, ignoreCase = true)) }.take(5)
        accs.forEach { source("account", it.id, it.name, "账户") }
        out["accounts"] = JsonArray(accs.map {
            buildJsonObject { put("id", it.id); put("name", it.name) }
        })
        val bills = ld.flows.filter { it.note.orEmpty().contains(q, ignoreCase = true) }.sortedByDescending { it.at }.take(6)
        out["flows"] = JsonArray(bills.map {
            buildJsonObject {
                put("id", it.id); put("kind", it.kind.label); put("amountYuan", com.assetboard.domain.Money.format(it.amount)); put("note", it.note.orEmpty())
            }
        })
    }
    return buildJsonObject {
        put("query", q)
        out.forEach { (k, v) -> put(k, v) }
    }.toString()
}

private suspend fun AssistantTools.manageMemory(args: JsonObject): String {
    val store = memory ?: return actionableError("UNAVAILABLE", "长期记忆未启用")
    val action = (str(args, "action") ?: "list").lowercase()
    return when (action) {
        "list" -> {
            val items = store.load()
            buildJsonObject {
                put("count", items.size)
                put("items", JsonArray(items.map {
                    buildJsonObject {
                        put("id", it.id)
                        put("category", it.category)
                        put("content", it.content)
                    }
                }))
            }.toString()
        }
        "add" -> {
            val content = str(args, "content") ?: throw IllegalArgumentException("content 必填")
            val category = str(args, "category") ?: "preference"
            dispatchWrite(
                scope = null,
                domain = null,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "add_memory",
                title = "记住长期偏好",
                summary = content.take(80),
                fields = linkedMapOf("分类" to AssistantMemoryStore.categoryLabel(AssistantMemoryStore.normalizeCategory(category)), "内容" to content),
                directNotice = "已直接保存至本机长期记忆，用户可随时在「本机长期记忆」面板中查看或删除。",
                confirmNotice = "已生成长期记忆确认卡，等待用户确认后保存（保存后可在记忆管理面板查看或删除）。",
            ) {
                val saved = store.add(content, category)
                ActionApplyResult.Applied("已记住：${saved.content}")
            }
        }
        "update" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("id 必填")
            val content = str(args, "content") ?: throw IllegalArgumentException("content 必填")
            val existing = store.load().firstOrNull { it.id == id }
                ?: return actionableError("MEMORY_NOT_FOUND", "未找到该条长期记忆")
            dispatchWrite(
                scope = null,
                domain = null,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "update_memory",
                title = "更新长期记忆",
                summary = content.take(80),
                diffBefore = existing.content,
                diffAfter = content,
                directNotice = "已更新本机长期记忆，用户可随时在「本机长期记忆」面板中查看或删除。",
                confirmNotice = "已生成更新长期记忆确认卡，等待用户确认后保存。",
            ) {
                val updated = store.update(id, content, str(args, "category"))
                    ?: return@dispatchWrite ActionApplyResult.Conflict("未找到该条长期记忆")
                ActionApplyResult.Applied("已更新记忆：${updated.content}")
            }
        }
        "delete" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("id 必填")
            val existing = store.load().firstOrNull { it.id == id }
                ?: return actionableError("MEMORY_NOT_FOUND", "未找到该条长期记忆")
            dispatchWrite(
                scope = null,
                domain = null,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_memory",
                title = "删除长期记忆",
                summary = existing.content.take(80),
                fields = linkedMapOf("将删除记忆" to existing.content),
                confirmNotice = "已生成删除长期记忆确认卡，等待用户确认后从本机记忆面板移除。",
            ) {
                val ok = store.delete(id)
                if (!ok) ActionApplyResult.Conflict("未找到该条长期记忆")
                else ActionApplyResult.Applied("已删除该条长期记忆")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的记忆操作：$action")
    }
}

private suspend fun AssistantTools.manageTrash(args: JsonObject): String {
    val action = (str(args, "action") ?: "list").lowercase()
    return when (action) {
        "list" -> {
            val batches = todos.trash.first().mapNotNull { b ->
                val parts = mutableListOf<String>()
                var kind = "todo"
                if ("todos" in allowed) {
                    if (b.lists.isNotEmpty()) parts += "清单：${b.lists.joinToString("、") { it.name }}"
                    if (b.sections.isNotEmpty()) parts += "分区：${b.sections.joinToString("、") { it.name }}"
                    if (b.todos.isNotEmpty()) parts += "待办 ${b.todos.size} 条（${b.todos.take(2).joinToString("、") { it.title }}）"
                }
                if ("diary" in allowed && b.diary.isNotEmpty()) {
                    kind = "diary"
                    parts += "日记：${b.diary.joinToString("、") { it.date }}"
                }
                if ("notes" in allowed && b.notes.isNotEmpty()) {
                    kind = "note"
                    parts += "笔记：${b.notes.take(2).joinToString("、") { it.title }}"
                }
                if (parts.isEmpty()) null else buildJsonObject {
                    put("kind", kind)
                    put("batchId", b.batch)
                    put("summary", parts.joinToString("；"))
                }
            }.take(30)
            buildJsonObject {
                put("total", batches.size)
                put("items", JsonArray(batches))
            }.toString()
        }
        "restore" -> {
            val batch = str(args, "batchId") ?: throw IllegalArgumentException("restore 必须提供 batchId")
            val kind = (str(args, "kind") ?: "todo").lowercase()
            val scope = when (kind) { "todo" -> "todos"; "note" -> "notes"; else -> "diary" }
            requireScope(scope)
            dispatchWrite(
                scope = scope,
                domain = UndoDomain.ALL,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "restore_trash",
                title = "从回收站恢复",
                summary = "恢复回收站批次",
            ) {
                when (kind) {
                    "todo" -> todos.restoreBatch(batch)
                    "diary" -> diary.restore(batch, replace = false)
                    "note" -> notes.restore(batch)
                    else -> throw IllegalArgumentException("不支持的类型：$kind")
                }
                ActionApplyResult.Applied("已从回收站恢复所选记录")
            }
        }
        "purge" -> {
            val batch = str(args, "batchId") ?: throw IllegalArgumentException("purge 必须提供 batchId")
            val target = todos.trash.first().firstOrNull { it.batch == batch }
                ?: return actionableError("TRASH_BATCH_NOT_FOUND", "回收站中未找到该批次记录")
            val requiredScopes = linkedSetOf<String>()
            val parts = mutableListOf<String>()
            if (target.lists.isNotEmpty() || target.sections.isNotEmpty() || target.todos.isNotEmpty()) {
                requiredScopes += "todos"
                if (target.lists.isNotEmpty()) parts += "清单 ${target.lists.size} 个"
                if (target.sections.isNotEmpty()) parts += "分区 ${target.sections.size} 个"
                if (target.todos.isNotEmpty()) parts += "待办 ${target.todos.size} 条"
            }
            if (target.diary.isNotEmpty()) {
                requiredScopes += "diary"
                parts += "日记 ${target.diary.size} 篇"
            }
            if (target.notes.isNotEmpty()) {
                requiredScopes += "notes"
                parts += "笔记 ${target.notes.size} 篇"
            }
            val missing = requiredScopes.filterNot { it in allowed }
            if (missing.isNotEmpty()) {
                return actionableError("SCOPE_FORBIDDEN", "当前资料范围未包含该回收站记录所属模块，无法彻底清理")
            }
            val desc = parts.joinToString("、").ifEmpty { "回收站批次" }
            dispatchWrite(
                scope = requiredScopes.singleOrNull(),
                domain = UndoDomain.ALL,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "purge_trash",
                title = "彻底清空回收站项目",
                summary = "物理删除：$desc",
                fields = linkedMapOf("将彻底删除" to desc, "提醒" to "执行后仍可在 AI 时光机中撤回恢复"),
            ) {
                todos.purgeBatch(batch)
                ActionApplyResult.Applied("已彻底清理回收站：$desc")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的回收站操作：$action")
    }
}

private suspend fun AssistantTools.writeDiaryTool(args: JsonObject): String {
    val action = (str(args, "action") ?: "edit_body").lowercase()
    val date = str(args, "date")?.let(::strictDate) ?: AppClock.today()
    return when (action) {
        "set_mood" -> {
            val m = intVal(args, "mood") ?: throw IllegalArgumentException("set_mood 必须提供 mood (0..5)")
            val moodVal = if (m == 0) null else m
            val moodLabel = if (moodVal == null) "清除心情" else (Mood.of(moodVal)?.let { "${it.emoji} ${it.label}" } ?: throw IllegalArgumentException("mood 必须为 0..5"))
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "set_mood",
                title = "记录心情",
                summary = "$date $moodLabel",
                fields = linkedMapOf("日期" to date.toString(), "心情" to moodLabel),
            ) {
                diary.setMood(date, moodVal)
                ActionApplyResult.Applied("已设置 $date 心情为 $moodLabel", AssistantSource("diary", date.toString(), "$date 日记", moodLabel))
            }
        }
        "edit_body" -> {
            if (autonomyMode == AssistantAutonomyMode.READ_ONLY) {
                return actionableError("READ_ONLY_MODE", "当前处于「只读咨询」模式，未生成写入提案。")
            }
            val rawBody = rawStr(args, "body")?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("edit_body 必须提供 body")
            val body = DiaryFormat.normalizeMissingFirstParagraphIndent(rawBody, forceMultiParagraph = true)
            val existing = diary.entryOn(date)
            // If existing diary has content, enforce full up-to-date read before replacing so nothing is accidentally dropped!
            val read = diaryReads[date.toString()]
            if (existing != null && existing.body.isNotBlank()) {
                if (read == null || read.through < read.body.length) {
                    return actionableError("MUST_READ_FIRST", "修改已有日记前请先调用 read_diary 读取 $date 完整原文", hint = "先调用 read_diary(date=\"$date\")，再调用 write_diary")
                }
                if (existing.id != read.entry?.id || existing.bodyRev != read.entry.bodyRev || existing.body != read.body) {
                    return actionableError("DIARY_CHANGED", "$date 日记在你读取后已发生变化，请重新读取原文再修改")
                }
            }
            require(editors.none { it is DiarySession && it.date == date && it.dirty }) { "这一天有未保存的编辑，请先保存后再操作" }
            val proposal = DiaryProposal(newId(), date.toString(), existing?.body.orEmpty(), body, existing?.id, existing?.bodyRev)
            registerDiaryProposal(proposal)
            buildJsonObject {
                put("proposalId", proposal.id)
                put("date", proposal.date)
                put("status", "awaiting_user_confirmation")
                put("saved", false)
                put("notice", "已生成日记全文对比预览卡，用户可微调后点击确认保存（保存后也支持撤回）。")
            }.toString()
        }
        "delete" -> {
            val existing = diary.entryOn(date) ?: return actionableError("DIARY_NOT_FOUND", "$date 没有日记记录")
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_diary",
                title = "删除日记",
                summary = "将 $date 日记移入回收站",
                fields = linkedMapOf("日期" to date.toString(), "内容摘要" to existing.body.take(100)),
            ) {
                diary.delete(existing.id)
                ActionApplyResult.Applied("已将 $date 日记移入回收站")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的日记操作：$action")
    }
}

private suspend fun AssistantTools.manageHabitsTool(args: JsonObject): String {
    val repo = habits ?: return actionableError("UNAVAILABLE", "习惯打卡模块不可用")
    val action = (str(args, "action") ?: "toggle_today").lowercase()
    val active = repo.observeActive().first()

    fun findHabit(q: String?) = q?.let { term ->
        active.firstOrNull { it.key.equals(term, ignoreCase = true) || it.label.equals(term, ignoreCase = true) }
            ?: active.firstOrNull { it.label.contains(term, ignoreCase = true) }
    }

    return when (action) {
        "toggle_today" -> {
            val h = findHabit(str(args, "habit"))
                ?: return actionableError("HABIT_NOT_FOUND", "未找到该习惯", active.map { "${it.label}(key=${it.key})" })
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "toggle_habit",
                title = "今日习惯打卡",
                summary = "切换今日「${h.label}」打卡状态",
                fields = linkedMapOf("习惯" to h.label, "日期" to AppClock.today().toString()),
            ) {
                val checked = repo.toggle(h, AppClock.today())
                val status = if (checked) "已打卡" else "已取消打卡"
                ActionApplyResult.Applied("今日「${h.label}」$status", AssistantSource("diary", AppClock.today().toString(), "${AppClock.today()} 日记"))
            }
        }
        "skip_today" -> {
            val h = findHabit(str(args, "habit"))
                ?: return actionableError("HABIT_NOT_FOUND", "未找到该习惯", active.map { "${it.label}(key=${it.key})" })
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "skip_habit",
                title = "习惯设为休息日",
                summary = "今日「${h.label}」切换休息日",
            ) {
                val skipped = repo.toggleSkip(h)
                ActionApplyResult.Applied("今日「${h.label}」${if (skipped) "已设为休息日" else "已取消休息日"}")
            }
        }
        "add" -> {
            val label = str(args, "label") ?: throw IllegalArgumentException("新习惯 label 必填（最多 8 字）")
            val icon = str(args, "icon") ?: "star"
            val rubric = str(args, "rubric").orEmpty()
            val palette = listOf(0xFFD9822BL, 0xFFD0533FL, 0xFF5E9B3AL, 0xFF3D8FD1L, 0xFF7A62C2L, 0xFF2B8A7EL, 0xFFC86490L)
            val color = palette[active.size % palette.size]
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "add_habit",
                title = "新增每日习惯",
                summary = label,
                fields = linkedMapOf("名称" to label, "标准" to rubric.ifEmpty { "自定义" }),
            ) {
                repo.add(label, icon, color, rubric)
                ActionApplyResult.Applied("已新增每日习惯「$label」")
            }
        }
        "update" -> {
            val h = findHabit(str(args, "habit"))
                ?: return actionableError("HABIT_NOT_FOUND", "未找到该习惯", active.map { "${it.label}(key=${it.key})" })
            val label = str(args, "label") ?: h.label
            val icon = str(args, "icon") ?: h.icon
            val rubric = if ("rubric" in args) str(args, "rubric").orEmpty() else h.rubric
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "update_habit",
                title = "修改每日习惯",
                summary = "${h.label} → $label",
            ) {
                repo.update(h.key, label, icon, h.color, rubric)
                ActionApplyResult.Applied("已更新每日习惯「$label」")
            }
        }
        "remove" -> {
            val h = findHabit(str(args, "habit"))
                ?: return actionableError("HABIT_NOT_FOUND", "未找到该习惯", active.map { "${it.label}(key=${it.key})" })
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "remove_habit",
                title = "移除每日习惯",
                summary = "从今天起停用「${h.label}」",
                fields = linkedMapOf("习惯" to h.label),
            ) {
                repo.remove(h.key)
                ActionApplyResult.Applied("已移除每日习惯「${h.label}」")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的习惯操作：$action")
    }
}

private suspend fun AssistantTools.manageHealthTool(args: JsonObject): String {
    val repo = health ?: return actionableError("UNAVAILABLE", "健康模块不可用")
    val action = (str(args, "action") ?: "save_measurement").lowercase()
    return when (action) {
        "read_profile" -> {
            val p = repo.profile.first()
            buildJsonObject {
                put("exists", p != null)
                if (p != null) {
                    put("sex", p.sex.name.lowercase())
                    put("birthDate", p.birthDate)
                    put("heightCm", "%.1f".format(p.heightMm / 10.0))
                    p.targetWeightG?.let { put("targetWeightKg", "%.1f".format(it / 1000.0)) }
                }
            }.toString()
        }
        "save_profile" -> {
            val sex = when (str(args, "sex")?.lowercase()) {
                "male", "男" -> Sex.MALE
                "female", "女" -> Sex.FEMALE
                else -> throw IllegalArgumentException("sex 必须为 male 或 female")
            }
            val birth = strictDate(str(args, "birthDate") ?: throw IllegalArgumentException("birthDate 必填"))
            val heightCm = doubleVal(args, "heightCm")?.takeIf { it.isFinite() && it in 50.0..260.0 }
                ?: throw IllegalArgumentException("heightCm 必须为 50..260 的有效数字")
            val heightMm = (heightCm * 10.0).roundToInt()
            val targetG = doubleVal(args, "targetWeightKg")?.let {
                require(it.isFinite() && it in 20.0..300.0) { "targetWeightKg 必须为 20..300 的有效数字" }
                (it * 1000.0).roundToLong()
            }
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "save_health_profile",
                title = "更新健康档案",
                summary = "${if (sex == Sex.MALE) "男" else "女"} · ${"%.1f".format(heightCm)}cm",
            ) {
                repo.saveProfile(sex, birth, heightMm, targetG)
                ActionApplyResult.Applied("已更新健康档案")
            }
        }
        "save_measurement" -> {
            val date = str(args, "date")?.let(::strictDate) ?: AppClock.today()
            val weightKg = doubleVal(args, "weightKg")?.takeIf { it.isFinite() && it in 20.0..300.0 }
                ?: throw IllegalArgumentException("weightKg 必须为 20..300 的有效数字")
            val weightG = (weightKg * 1000.0).roundToLong()
            val existing = repo.onDate(date)
            val fatBp = if ("bodyFatPercent" in args) {
                doubleVal(args, "bodyFatPercent")?.let {
                    require(it.isFinite() && it in 3.0..70.0) { "bodyFatPercent 必须为 3..70 的有效数字" }
                    (it * 100.0).roundToInt()
                }
            } else existing?.bodyFatBp
            val note = if ("note" in args) str(args, "note")?.take(200) else existing?.note
            val summary = buildString {
                append("$date 体重 ${"%.1f".format(weightKg)} kg")
                fatBp?.let { append(" · 体脂 ${"%.1f".format(it / 100.0)}%") }
            }
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "save_body",
                title = "记录体重体脂",
                summary = summary,
                fields = linkedMapOf("日期" to date.toString(), "体重" to "${"%.1f".format(weightKg)} kg"),
            ) {
                repo.save(MeasurementDraft(existing?.id, date, weightG, fatBp, note), overwrite = true)
                ActionApplyResult.Applied("已记录 $summary", AssistantSource("diary", date.toString(), "$date 日记"))
            }
        }
        "delete_measurement" -> {
            val id = str(args, "id") ?: str(args, "date")?.let { repo.onDate(strictDate(it))?.id }
                ?: return actionableError("NOT_FOUND", "未找到该体重记录")
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_body",
                title = "删除体重记录",
                summary = "删除指定体重体脂记录",
            ) {
                repo.delete(id)
                ActionApplyResult.Applied("已删除体重记录")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的健康操作：$action")
    }
}

private suspend fun AssistantTools.manageFoodTool(args: JsonObject): String {
    val repo = food ?: return actionableError("UNAVAILABLE", "饮食模块不可用")
    val action = (str(args, "action") ?: "create").lowercase()
    return when (action) {
        "create", "update" -> {
            val id = if (action == "update") str(args, "id") ?: throw IllegalArgumentException("update 必须提供 id") else null
            val existing = id?.let { repo.entry(it) ?: return actionableError("FOOD_NOT_FOUND", "未找到该饮食记录（id=$it）") }
            val date = str(args, "date")?.let(::strictDate) ?: existing?.date?.let(LocalDate::parse) ?: AppClock.today()
            val baseName = (str(args, "name") ?: existing?.name ?: "饮食记录").trim().ifEmpty { "饮食记录" }

            fun nonNegGramsToMg(key: String, fallback: Long?): Long? = if (key in args) {
                doubleVal(args, key)?.let {
                    require(it.isFinite() && it >= 0.0 && it <= 5_000.0) { "$key 必须为 0..5000 的有效数字" }
                    (it * 1000.0).roundToLong()
                }
            } else fallback
            val proteinMg = nonNegGramsToMg("proteinG", existing?.proteinMg)
            val fatMg = nonNegGramsToMg("fatG", existing?.fatMg)
            val carbMg = nonNegGramsToMg("carbG", existing?.carbMg)
            val sodiumMg = if ("sodiumMg" in args) {
                doubleVal(args, "sodiumMg")?.let {
                    require(it.isFinite() && it >= 0.0 && it <= 5_000_000.0) { "sodiumMg 必须为非负有效数字" }
                    it.roundToLong()
                }
            } else existing?.sodiumMg
            val hasAnyNutrient = proteinMg != null || fatMg != null || carbMg != null || sodiumMg != null
            val hasMacroNutrient = proteinMg != null || fatMg != null || carbMg != null

            val kcalArgPresent = "kcal" in args && str(args, "kcal") != null
            val kcalClearedExplicitly = "kcal" in args && str(args, "kcal") == null
            val (energyCal, energyUnrecorded) = when {
                kcalArgPresent -> {
                    val kcal = doubleVal(args, "kcal")?.takeIf { it.isFinite() && it >= 0.0 && it <= 20_000.0 }
                        ?: throw IllegalArgumentException("kcal 热量必须为 0..20000 的有效数字")
                    (kcal * 1000.0).roundToLong() to false
                }
                kcalClearedExplicitly -> 0L to !hasAnyNutrient
                existing != null -> existing.energyCal to existing.energyUnrecorded
                hasMacroNutrient -> Energy.atwaterCal(proteinMg ?: 0L, fatMg ?: 0L, carbMg ?: 0L).coerceAtMost(Energy.ENERGY_MAX_CAL) to false
                else -> 0L to true
            }

            val parsedUnit = if ("unit" in args) {
                when (str(args, "unit")?.lowercase()) {
                    "g" -> FoodUnit.G
                    "ml" -> FoodUnit.ML
                    "serving", "份" -> FoodUnit.SERVING
                    else -> null
                }
            } else existing?.unit
            val rawAmount = if ("amount" in args) doubleVal(args, "amount") else null
            val per100 = bool(args, "per100") ?: (existing != null && "unit" !in args && "amount" !in args && existing.per == 100)

            var finalName = baseName.take(Energy.NAME_MAX)
            var finalPer: Int? = null
            var finalAmount: Int? = null
            var finalUnit: FoodUnit? = null

            when (parsedUnit) {
                FoodUnit.SERVING -> {
                    val halves = when {
                        rawAmount != null -> (rawAmount * Energy.SERVING_PER).roundToInt().coerceIn(1, Energy.SERVINGS_MAX_HALVES)
                        existing?.unit == FoodUnit.SERVING && existing.amount != null -> existing.amount.coerceIn(1, Energy.SERVINGS_MAX_HALVES)
                        else -> Energy.SERVING_PER
                    }
                    finalPer = Energy.SERVING_PER
                    finalAmount = halves
                    finalUnit = FoodUnit.SERVING
                }
                FoodUnit.G, FoodUnit.ML -> {
                    val amtInt = (rawAmount?.roundToInt() ?: existing?.takeIf { it.unit == parsedUnit }?.amount)?.takeIf { it > 0 }
                    if (amtInt != null && per100) {
                        finalPer = 100
                        finalAmount = amtInt.coerceIn(1, Energy.AMOUNT_MAX)
                        finalUnit = parsedUnit
                    } else if (amtInt != null) {
                        // User supplied whole-portion calories alongside a gram/ml weight: fold weight into name
                        // and keep per/amount/unit null so FoodRepository.check never sees per=null, amount!=null.
                        val unitToken = "${amtInt}${parsedUnit.label}"
                        val suffix = " ($unitToken)"
                        if (!baseName.contains(unitToken, ignoreCase = true)) {
                            finalName = (baseName.take((Energy.NAME_MAX - suffix.length).coerceAtLeast(1)) + suffix).take(Energy.NAME_MAX)
                        }
                    }
                }
                null -> Unit
            }

            val kcalLabel = if (energyUnrecorded) {
                "未记热量"
            } else {
                val totalCal = Energy.scaled(energyCal, finalPer, finalAmount)
                "${"%.0f".format(totalCal / 1000.0)} kcal"
            }
            val summary = "$finalName · $kcalLabel（$date）"
            val risk = if (action == "create") ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = risk,
                kind = if (action == "create") "log_food" else "update_food",
                title = if (action == "create") "记录饮食" else "修改饮食记录",
                summary = summary,
                fields = linkedMapOf("食物" to finalName, "热量" to kcalLabel, "日期" to date.toString()),
            ) {
                repo.save(
                    FoodDraft(
                        id = id,
                        date = date,
                        name = finalName,
                        per = finalPer,
                        amount = finalAmount,
                        unit = finalUnit,
                        energyCal = energyCal,
                        inKj = false,
                        proteinMg = proteinMg,
                        fatMg = fatMg,
                        carbMg = carbMg,
                        sodiumMg = sodiumMg,
                        energyUnrecorded = energyUnrecorded,
                    ),
                )
                ActionApplyResult.Applied("已记录饮食：$summary", AssistantSource("diary", date.toString(), "$date 日记"))
            }
        }
        "one_more" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("one_more 必须提供 id")
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "food_one_more",
                title = "饮食加一份",
                summary = "将已有饮食记录增加一份",
            ) {
                val e = repo.oneMore(id)
                ActionApplyResult.Applied("已为「${e.name.orEmpty()}」增加一份")
            }
        }
        "delete" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("delete 必须提供 id")
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_food",
                title = "删除饮食记录",
                summary = "删除指定饮食条目",
            ) {
                repo.delete(id)
                ActionApplyResult.Applied("已删除该条饮食记录")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的饮食操作：$action")
    }
}

private suspend fun AssistantTools.manageCountdownsTool(args: JsonObject): String {
    val repo = countdowns ?: return actionableError("UNAVAILABLE", "倒数日模块不可用")
    val action = (str(args, "action") ?: "create").lowercase()
    return when (action) {
        "create", "update" -> {
            val id = if (action == "update") str(args, "id") ?: throw IllegalArgumentException("update 必须提供 id") else null
            val existing = id?.let { repo.get(it) }
            val title = str(args, "title") ?: existing?.title ?: throw IllegalArgumentException("title 必填")
            val date = str(args, "date")?.let(::strictDate) ?: existing?.date?.let(LocalDate::parse) ?: throw IllegalArgumentException("date 必填")
            val yearly = bool(args, "yearly") ?: existing?.yearly ?: false
            val lunar = yearly && (bool(args, "lunar") ?: existing?.lunar ?: false)
            val remindDaysBefore = if ("remindDaysBefore" in args) intVal(args, "remindDaysBefore") else existing?.remindDaysBefore
            val pinned = bool(args, "pinned") ?: existing?.pinned ?: false
            val risk = if (action == "create") ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
            val repeatDesc = when {
                yearly && lunar -> "（农历每年）"
                yearly -> "（每年）"
                else -> ""
            }
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = risk,
                kind = "save_countdown",
                title = if (action == "create") "新建倒数日" else "更新倒数日",
                summary = "$title · $date$repeatDesc",
                fields = linkedMapOf("标题" to title, "日期" to date.toString(), "每年重复" to if (lunar) "农历每年" else if (yearly) "是" else "否"),
            ) {
                repo.save(id, title, date, yearly, pinned, lunar = lunar, remindDaysBefore = remindDaysBefore)
                ActionApplyResult.Applied("已保存倒数日「$title」（$date$repeatDesc）")
            }
        }
        "pin" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("pin 必须提供 id")
            val pinned = bool(args, "pinned") ?: true
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "pin_countdown",
                title = if (pinned) "置顶倒数日" else "取消置顶倒数日",
                summary = if (pinned) "置顶倒数日" else "取消置顶",
            ) {
                repo.setPinned(id, pinned)
                ActionApplyResult.Applied(if (pinned) "已置顶该倒数日" else "已取消置顶")
            }
        }
        "delete" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("delete 必须提供 id")
            val existing = repo.get(id) ?: return actionableError("NOT_FOUND", "未找到该倒数日")
            dispatchWrite(
                scope = "diary",
                domain = UndoDomain.LIFE,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_countdown",
                title = "删除倒数日",
                summary = "删除「${existing.title}」（${existing.date}）",
            ) {
                repo.delete(id)
                ActionApplyResult.Applied("已删除倒数日「${existing.title}」")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的倒数日操作：$action")
    }
}

private suspend fun AssistantTools.writeNoteTool(args: JsonObject): String {
    val mode = (str(args, "mode") ?: "create").lowercase()
    return when (mode) {
        "create" -> {
            val content = str(args, "content") ?: throw IllegalArgumentException("create 必须提供 content")
            val topicName = str(args, "topicName")
            val topics = notes.observeTopics().first()
            val matched = topicName?.let { n -> topics.firstOrNull { it.name.equals(n, ignoreCase = true) } }
            val title = NoteText.title(content)
            val fields = linkedMapOf("标题" to title, "内容预览" to content.take(180))
            if (topicName != null) fields["主题"] = matched?.name ?: "$topicName（新建）"
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "create_note",
                title = "新建笔记",
                summary = title + (topicName?.let { " · $it" } ?: ""),
                fields = fields,
                diffAfter = content,
            ) {
                val tid = matched?.id ?: topicName?.let { notes.createTopic(it.take(16)) }
                val id = notes.create(content, source = null, topicId = tid)
                ActionApplyResult.Applied("已新建笔记「$title」", AssistantSource("note", id, title, content.take(AssistantTools.EXCERPT)))
            }
        }
        "append" -> {
            val noteId = str(args, "noteId") ?: throw IllegalArgumentException("append 必须提供 noteId")
            val content = rawStr(args, "content")?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("append 必须提供 content")
            val note = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: return actionableError("NOTE_NOT_FOUND", "目标笔记不存在或已删除")
            require(editors.none { it is NoteSession && it.noteId == noteId && it.dirty }) { "这篇笔记正在编辑中，请先保存后再操作" }
            val expectedRev = note.bodyRev
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "append_note",
                title = "追加到笔记",
                summary = "追加到「${note.title}」",
                fields = linkedMapOf("目标笔记" to note.title, "追加内容" to content.trim().take(180)),
                diffBefore = note.body,
                diffAfter = content,
            ) {
                val latest = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: return@dispatchWrite ActionApplyResult.Conflict("这篇笔记已被删除")
                if (editors.any { it is NoteSession && it.noteId == noteId && it.dirty }) {
                    return@dispatchWrite ActionApplyResult.Conflict("这篇笔记正在编辑中，请先保存后再操作")
                }
                when (val saved = notes.saveBody(noteId, expectedRev, NoteText.join(latest.body, content), emptyList(), latest.topicId)) {
                    is BodySave.Saved -> ActionApplyResult.Applied("已追加到笔记「${latest.title}」", AssistantSource("note", noteId, latest.title, content.trim().take(AssistantTools.EXCERPT)))
                    is BodySave.Conflict -> ActionApplyResult.Conflict(saved.reason)
                }
            }
        }
        "patch" -> {
            val noteId = str(args, "noteId") ?: throw IllegalArgumentException("patch 必须提供 noteId")
            val oldText = rawStr(args, "oldText") ?: throw IllegalArgumentException("patch 必须提供 oldText")
            val newText = rawStr(args, "newText") ?: ""
            val note = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: return actionableError("NOTE_NOT_FOUND", "目标笔记不存在或已删除")
            require(editors.none { it is NoteSession && it.noteId == noteId && it.dirty }) { "这篇笔记正在编辑中，请先保存后再操作" }
            if (!note.body.contains(oldText)) {
                return actionableError("PATCH_NOT_FOUND", "在笔记「${note.title}」中未找到精确匹配的原文片段", hint = "请先调用 read_note 核对精确原文再 patch")
            }
            val updatedBody = note.body.replaceFirst(oldText, newText)
            val expectedRev = note.bodyRev
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "patch_note",
                title = "精准修改笔记",
                summary = "修改「${note.title}」片段",
                fields = linkedMapOf("笔记" to note.title),
                diffBefore = oldText,
                diffAfter = newText,
            ) {
                val latest = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: return@dispatchWrite ActionApplyResult.Conflict("这篇笔记已被删除")
                if (editors.any { it is NoteSession && it.noteId == noteId && it.dirty }) {
                    return@dispatchWrite ActionApplyResult.Conflict("这篇笔记正在编辑中，请先保存后再操作")
                }
                when (val saved = notes.saveBody(noteId, expectedRev, updatedBody, emptyList(), latest.topicId)) {
                    is BodySave.Saved -> ActionApplyResult.Applied("已精准修改笔记「${latest.title}」", AssistantSource("note", noteId, latest.title))
                    is BodySave.Conflict -> ActionApplyResult.Conflict(saved.reason)
                }
            }
        }
        "replace" -> {
            val noteId = str(args, "noteId") ?: throw IllegalArgumentException("replace 必须提供 noteId")
            val content = rawStr(args, "content")?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("replace 必须提供 content")
            val note = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: return actionableError("NOTE_NOT_FOUND", "目标笔记不存在或已删除")
            require(editors.none { it is NoteSession && it.noteId == noteId && it.dirty }) { "这篇笔记正在编辑中，请先保存后再操作" }
            val expectedRev = note.bodyRev
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "replace_note",
                title = "全文改写笔记",
                summary = "改写「${note.title}」",
                fields = linkedMapOf("笔记" to note.title, "新字数" to "${content.length} 字"),
                diffBefore = note.body,
                diffAfter = content,
            ) {
                val latest = notes.note(noteId)?.takeIf { it.deletedAt == null } ?: return@dispatchWrite ActionApplyResult.Conflict("这篇笔记已被删除")
                if (editors.any { it is NoteSession && it.noteId == noteId && it.dirty }) {
                    return@dispatchWrite ActionApplyResult.Conflict("这篇笔记正在编辑中，请先保存后再操作")
                }
                when (val saved = notes.saveBody(noteId, expectedRev, content, emptyList(), latest.topicId)) {
                    is BodySave.Saved -> ActionApplyResult.Applied("已更新笔记「${NoteText.title(content)}」", AssistantSource("note", noteId, NoteText.title(content)))
                    is BodySave.Conflict -> ActionApplyResult.Conflict(saved.reason)
                }
            }
        }
        else -> actionableError("INVALID_MODE", "不支持的笔记模式：$mode")
    }
}

private suspend fun AssistantTools.organizeNotesTool(args: JsonObject): String {
    val action = (str(args, "action") ?: throw IllegalArgumentException("action 必填")).lowercase()
    val ids = (strList(args, "ids") + listOfNotNull(str(args, "id"))).distinct()
    require(ids.isNotEmpty()) { "必须提供至少一个笔记 id" }
    return when (action) {
        "pin" -> {
            val id = ids.first()
            val n = notes.note(id)?.takeIf { it.deletedAt == null } ?: return actionableError("NOTE_NOT_FOUND", "未找到该笔记")
            val pinned = bool(args, "pinned") ?: !n.pinned
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "pin_note",
                title = if (pinned) "置顶笔记" else "取消置顶笔记",
                summary = "${if (pinned) "置顶" else "取消置顶"}「${n.title}」",
            ) {
                notes.setPinned(id, pinned)
                ActionApplyResult.Applied("已${if (pinned) "置顶" else "取消置顶"}笔记「${n.title}」", AssistantSource("note", id, n.title))
            }
        }
        "file" -> {
            val clear = bool(args, "clearTopic") == true
            val topicName = if (clear) null else str(args, "topicName")
            val topics = notes.observeTopics().first()
            val existingTopic = topicName?.let { t -> topics.firstOrNull { it.name.equals(t, ignoreCase = true) } }
            val risk = if (ids.size <= 3) ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
            val targetLabel = if (clear || topicName == null) "无主题" else existingTopic?.name ?: "$topicName（新建）"
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = risk,
                kind = "file_notes",
                title = "归类 ${ids.size} 篇笔记",
                summary = "归入主题「$targetLabel」",
                fields = linkedMapOf("笔记数" to "${ids.size} 篇", "目标主题" to targetLabel),
                itemCount = ids.size,
            ) {
                notes.fileNotes(ids, existingTopic?.id, if (existingTopic == null && !clear) topicName?.take(16) else null)
                ActionApplyResult.Applied("已将 ${ids.size} 篇笔记归入「$targetLabel」")
            }
        }
        "reorder" -> {
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "reorder_notes",
                title = "重排笔记顺序",
                summary = "重排 ${ids.size} 篇笔记",
                itemCount = ids.size,
            ) {
                notes.reorder(ids)
                ActionApplyResult.Applied("已重排 ${ids.size} 篇笔记顺序")
            }
        }
        "delete" -> {
            val resolved = ids.mapNotNull { notes.note(it)?.takeIf { n -> n.deletedAt == null } }
            if (resolved.isEmpty()) return actionableError("NOTE_NOT_FOUND", "未找到可删除的笔记")
            val names = resolved.take(3).joinToString("、") { it.title } + if (resolved.size > 3) " 等 ${resolved.size} 篇" else ""
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_notes",
                title = if (resolved.size == 1) "删除笔记" else "批量删除 ${resolved.size} 篇笔记",
                summary = "移入回收站：$names",
                fields = linkedMapOf("将删除" to names, "恢复说明" to "软删除，可在回收站或 AI 时光机恢复"),
                itemCount = resolved.size,
            ) {
                notes.deleteMany(resolved.map { it.id })
                ActionApplyResult.Applied("已将 ${resolved.size} 篇笔记移入回收站")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的笔记整理操作：$action")
    }
}

private suspend fun AssistantTools.manageNoteTopicsTool(args: JsonObject): String {
    val action = (str(args, "action") ?: "list").lowercase()
    val topics = notes.observeTopics().first()
    return when (action) {
        "list" -> buildJsonObject {
            put("items", JsonArray(topics.map { buildJsonObject { put("id", it.id); put("name", it.name) } }))
        }.toString()
        "create" -> {
            val name = str(args, "name")?.take(16) ?: throw IllegalArgumentException("主题名称必填")
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "create_topic",
                title = "新建笔记主题",
                summary = name,
            ) {
                notes.createTopic(name)
                ActionApplyResult.Applied("已新建笔记主题「$name」")
            }
        }
        "rename" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("主题 id 必填")
            val name = str(args, "name")?.take(16) ?: throw IllegalArgumentException("新名称必填")
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "rename_topic",
                title = "重命名笔记主题",
                summary = name,
            ) {
                notes.renameTopic(id, name)
                ActionApplyResult.Applied("已将笔记主题重命名为「$name」")
            }
        }
        "delete" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("主题 id 必填")
            val t = topics.firstOrNull { it.id == id } ?: return actionableError("TOPIC_NOT_FOUND", "未找到该笔记主题")
            dispatchWrite(
                scope = "notes",
                domain = UndoDomain.NOTES,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_topic",
                title = "删除笔记主题",
                summary = "删除主题「${t.name}」（保留笔记正文，仅解除分类）",
            ) {
                notes.deleteTopic(id)
                ActionApplyResult.Applied("已删除笔记主题「${t.name}」")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的主题操作：$action")
    }
}
