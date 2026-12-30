package com.assetboard.data.ai

import com.assetboard.data.TimeChange
import com.assetboard.data.TodoDraft
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolset
import com.assetboard.domain.ToolRiskTier
import com.assetboard.domain.todo.IntervalUnit
import com.assetboard.domain.todo.RepeatRule
import com.assetboard.domain.todo.RepeatType
import com.assetboard.domain.todo.TodoViews
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun AssistantTools.buildTodoTools(): List<AiAgent.Tool> = listOf(
    tool(
        name = "read_todos",
        scope = "todos",
        description = "读取待办事项（含 ID、标题、备注、计划日、提醒/强提醒、截止日、星标、重复规则、完成/修改时间、清单/分区与全部子清单项及完成时间）",
        args = "status: open/completed/all（默认 open）; date: yyyy-MM-dd（可省）; query: 关键词（可省）; offset",
        keys = setOf("status", "date", "query", "offset"),
        run = ::readTodos,
        riskTier = ToolRiskTier.READ,
        toolset = AssistantToolset.TODOS,
    ),
    jsonTool(
        name = "create_todos",
        scope = "todos",
        toolset = AssistantToolset.TODOS,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "新建一条或批量新建多条待办（支持计划日、提醒时间、提前提醒、强提醒、截止日、某天、星标、清单/分区、重复规则与子清单）",
        argsDoc = "items:[{title, notes, planDate, remindTime, remindBeforeMinutes, strongRemind, deadline, someday, important, listName, sectionName, repeatType, repeatInterval, checklist:[...]}]; 单条也可直接顶层传 title 等字段",
        schema = objSchema(
            props = mapOf(
                "title" to strProp("单条新建时的待办标题", 200),
                "notes" to strProp("备注", 2_000),
                "planDate" to dateProp("计划日期 yyyy-MM-dd"),
                "remindTime" to strProp("提醒时间 HH:mm（需有计划日期）", 8),
                "remindBeforeMinutes" to intProp("提前提醒分钟数", 0, 10_080),
                "strongRemind" to boolProp("是否开启强提醒闹钟"),
                "deadline" to dateProp("截止日期 yyyy-MM-dd"),
                "someday" to boolProp("是否放入以后再说"),
                "important" to boolProp("是否标星重要"),
                "listName" to strProp("所属清单名称（不存在时自动放收集箱或用已有清单）", 100),
                "sectionName" to strProp("所属分区名称（可省）", 100),
                "repeatType" to enumProp(listOf("DAILY", "WEEKLY", "MONTHLY_DAY", "MONTHLY_LAST", "YEARLY", "WORKDAY", "AFTER_COMPLETION", "LUNAR_YEARLY"), "重复类型（可省）"),
                "repeatInterval" to intProp("重复间隔（默认 1）", 1, 365),
                "repeatWeekdays" to strArrayProp("WEEKLY 时的星期 1..7（1=周一）", 4),
                "checklist" to strArrayProp("子清单项文本列表（可省）", 200),
                "items" to buildJsonObject {
                    put("type", "array")
                    put("description", "批量新建待办列表（每项支持 title/notes/planDate/remindTime/deadline/important/listName/checklist 等）")
                    put("items", objSchema(
                        props = mapOf(
                            "title" to strProp("待办标题", 200),
                            "notes" to strProp("备注", 2_000),
                            "planDate" to dateProp("计划日期"),
                            "remindTime" to strProp("提醒时间 HH:mm", 8),
                            "strongRemind" to boolProp("强提醒"),
                            "deadline" to dateProp("截止日期"),
                            "someday" to boolProp("以后再说"),
                            "important" to boolProp("标星重要"),
                            "listName" to strProp("清单名", 100),
                            "checklist" to strArrayProp("子清单项", 200),
                        ),
                        required = listOf("title"),
                    ))
                },
            ),
        ),
    ) { args -> createTodosTool(args) },
    jsonTool(
        name = "update_todos",
        scope = "todos",
        toolset = AssistantToolset.TODOS,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "编辑已有待办（改标题、改备注、改期/批量改期、设/清提醒与强提醒、设重复规则、星标、移动清单/分区、排序、聚合/合并/拆解）",
        argsDoc = "action: edit/reschedule/move/reorder/gather/merge_into/dissolve; id/ids; title; notes; planDate; clearPlan; remindTime; clearRemind; remindBeforeMinutes; strongRemind; deadline; clearDeadline; someday; important; listName; sectionName; repeatType; clearRepeat; targetId",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("edit", "reschedule", "move", "reorder", "gather", "merge_into", "dissolve"), "更新方式，默认 edit"),
                "id" to strProp("单个待办 id", 200),
                "ids" to strArrayProp("多个待办 id 列表（批量改期/移动/排序/聚合/合并/拆解）", 200),
                "targetId" to strProp("merge_into 时的目标待办 id", 200),
                "title" to strProp("新标题（edit 或 gather 必填）", 200),
                "notes" to strProp("新备注", 2_000),
                "planDate" to dateProp("新计划日期 yyyy-MM-dd"),
                "clearPlan" to boolProp("是否清空计划日期"),
                "remindTime" to strProp("新提醒时间 HH:mm", 8),
                "clearRemind" to boolProp("是否清空提醒时间"),
                "remindBeforeMinutes" to intProp("提前提醒分钟数", 0, 10_080),
                "strongRemind" to boolProp("强提醒开关"),
                "deadline" to dateProp("新截止日期 yyyy-MM-dd"),
                "clearDeadline" to boolProp("是否清空截止日期"),
                "someday" to boolProp("是否设为以后再说"),
                "important" to boolProp("星标重要开关"),
                "listName" to strProp("目标清单名称（传空串移回收件箱）", 100),
                "sectionName" to strProp("目标分区名称", 100),
                "repeatType" to enumProp(listOf("DAILY", "WEEKLY", "MONTHLY_DAY", "MONTHLY_LAST", "YEARLY", "WORKDAY", "AFTER_COMPLETION", "LUNAR_YEARLY"), "设置重复类型"),
                "repeatInterval" to intProp("重复间隔", 1, 365),
                "repeatWeekdays" to strArrayProp("WEEKLY 时的星期 1..7", 4),
                "clearRepeat" to boolProp("是否清除重复规则"),
            ),
        ),
    ) { args -> updateTodosTool(args) },
    jsonTool(
        name = "complete_or_reopen_todos",
        scope = "todos",
        toolset = AssistantToolset.TODOS,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "标记待办完成、反向取消完成（勾回未完成）、跳过本次重复、或稍后提醒（Snooze）",
        argsDoc = "action: complete/reopen/skip/snooze/snooze_tomorrow; id/ids; snoozeMinutes",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("complete", "reopen", "skip", "snooze", "snooze_tomorrow"), "动作类型"),
                "id" to strProp("单个待办 id", 200),
                "ids" to strArrayProp("多个待办 id（批量完成/重新打开）", 200),
                "snoozeMinutes" to intProp("snooze 延迟分钟数，默认 30", 1, 1_440),
            ),
            required = listOf("action"),
        ),
    ) { args -> completeOrReopenTodos(args) },
    jsonTool(
        name = "manage_todo_checklists",
        scope = "todos",
        toolset = AssistantToolset.TODOS,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "管理待办的子清单（新增一项或多项、改文字、勾选/取消勾选、删除子项、把子项提取成独立待办）",
        argsDoc = "action: add/edit/toggle/delete/extract; todoId; itemId; text; items:[...]",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("add", "edit", "toggle", "delete", "extract"), "子清单操作"),
                "todoId" to strProp("所属待办 id（add 必填）", 200),
                "itemId" to strProp("子清单项 id（edit/toggle/delete/extract 必填）", 200),
                "text" to strProp("单条子项文本", 200),
                "items" to strArrayProp("add 时批量添加的子项文本列表", 200),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageTodoChecklists(args) },
    jsonTool(
        name = "manage_todo_lists_and_sections",
        scope = "todos",
        toolset = AssistantToolset.TODOS,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "管理待办清单与分区（新建/重命名/归档/删除清单或分区）以及删除单条或批量删除待办（软删除，可回收站或时光机恢复）",
        argsDoc = "action: create_list/update_list/archive_list/delete_list/create_section/rename_section/delete_section/delete_todos; id/ids; listId; name; notes; deadline; archived",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(
                    listOf("create_list", "update_list", "archive_list", "delete_list", "create_section", "rename_section", "delete_section", "delete_todos"),
                    "操作类型",
                ),
                "id" to strProp("目标清单/分区/待办 id", 200),
                "ids" to strArrayProp("delete_todos 时批量删除的待办 id 列表", 200),
                "listId" to strProp("create_section 时的清单 id", 200),
                "name" to strProp("清单或分区名称", 100),
                "notes" to strProp("清单备注", 500),
                "deadline" to dateProp("清单截止日期"),
                "archived" to boolProp("是否归档清单"),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageTodoListsAndSections(args) },
    // Legacy proposal aliases kept for 100% compatibility
    tool("propose_todo", "todos", "生成等待用户确认的新建待办提案", "title; planDate; deadline; important; listName; notes", setOf("title", "planDate", "deadline", "important", "listName", "notes"), ::proposeTodo, ToolRiskTier.MEDIUM_WRITE, AssistantToolset.TODOS),
    tool("propose_complete_todo", "todos", "生成等待用户确认的标记完成待办提案", "id", setOf("id"), ::proposeCompleteTodo, ToolRiskTier.MEDIUM_WRITE, AssistantToolset.TODOS),
)

private suspend fun AssistantTools.createTodosTool(args: JsonObject): String {
    val batch = objList(args, "items").ifEmpty { listOf(args) }
    val data = todos.loadOnce()
    val specs = batch.map { item ->
        val title = str(item, "title") ?: throw IllegalArgumentException("每条待办都必须有 title")
        val listName = str(item, "listName")
        val list = listName?.let { n -> data.lists.firstOrNull { it.archivedAt == null && it.name.equals(n, ignoreCase = true) } }
        val sectionName = str(item, "sectionName")
        val section = if (list != null && sectionName != null) {
            data.sections.firstOrNull { it.listId == list.id && it.name.equals(sectionName, ignoreCase = true) }
        } else null
        val planDate = str(item, "planDate")?.let(::strictDate)
        val remindTime = str(item, "remindTime")?.let(::parseTime)
        val deadline = str(item, "deadline")?.let(::strictDate)
        val repeatRule = parseRepeatRule(item, planDate)
        TodoCreateSpec(
            draft = TodoDraft(
                title = title.take(200),
                notes = str(item, "notes").orEmpty().take(2_000),
                listId = list?.id,
                sectionId = section?.id,
                planDate = planDate,
                remindTime = remindTime,
                strongRemind = bool(item, "strongRemind") ?: false,
                someday = bool(item, "someday") ?: false,
                deadline = deadline,
                important = bool(item, "important") ?: false,
            ),
            remindBefore = intVal(item, "remindBeforeMinutes"),
            repeatRule = repeatRule,
            checklist = strList(item, "checklist"),
            listLabel = list?.name,
        )
    }
    val risk = if (specs.size <= 3) ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
    val fields = linkedMapOf<String, String>()
    specs.take(6).forEachIndexed { idx, spec ->
        val meta = listOfNotNull(
            spec.draft.planDate?.let { "计划 $it" },
            spec.draft.deadline?.let { "截止 $it" },
            if (spec.draft.important) "重要" else null,
            spec.listLabel,
            if (spec.checklist.isNotEmpty()) "${spec.checklist.size} 项子清单" else null,
        ).joinToString(" · ")
        fields[if (specs.size == 1) "标题" else "待办 ${idx + 1}"] = spec.draft.title + if (meta.isNotEmpty()) "（$meta）" else ""
    }
    val titleLabel = if (specs.size == 1) "新建待办" else "批量新建 ${specs.size} 条待办"
    val summary = if (specs.size == 1) specs.single().draft.title else specs.take(3).joinToString("、") { it.draft.title } + if (specs.size > 3) " 等 ${specs.size} 条" else ""

    return dispatchWrite(
        scope = "todos",
        domain = UndoDomain.TODOS,
        riskTier = risk,
        kind = "create_todos",
        title = titleLabel,
        summary = summary,
        fields = fields,
        itemCount = specs.size,
    ) {
        var firstSource: AssistantSource? = null
        for (spec in specs) {
            val id = todos.create(spec.draft)
            spec.remindBefore?.let { todos.setRemindBefore(id, it) }
            spec.repeatRule?.let { todos.setRepeat(id, it) }
            for (ci in spec.checklist) todos.addChecklistItem(id, ci)
            if (firstSource == null) firstSource = AssistantSource("todo", id, spec.draft.title, spec.draft.notes.take(AssistantTools.EXCERPT))
        }
        ActionApplyResult.Applied(
            if (specs.size == 1) "已新建待办「${specs.single().draft.title}」" else "已新建 ${specs.size} 条待办：$summary",
            firstSource,
        )
    }
}

private suspend fun AssistantTools.updateTodosTool(args: JsonObject): String {
    val action = (str(args, "action") ?: "edit").lowercase()
    val data = todos.loadOnce()
    val allIds = (strList(args, "ids") + listOfNotNull(str(args, "id"))).distinct()

    return when (action) {
        "edit" -> {
            val id = allIds.firstOrNull() ?: throw IllegalArgumentException("edit 必须提供待办 id")
            val existing = todos.todo(id)?.takeIf { it.deletedAt == null }
                ?: return actionableError("TODO_NOT_FOUND", "未找到该待办（id=$id）", data.todos.filter { TodoViews.isOpen(it) }.take(8).map { "${it.title}(id=${it.id})" })
            val newTitle = str(args, "title")
            val newNotes = if ("notes" in args) str(args, "notes").orEmpty() else null
            val newImportant = bool(args, "important")
            val newPlan = str(args, "planDate")?.let(::strictDate)
            val clearPlan = bool(args, "clearPlan") == true
            val newRemind = str(args, "remindTime")?.let(::parseTime)
            val clearRemind = bool(args, "clearRemind") == true
            val remindBefore = intVal(args, "remindBeforeMinutes")
            val strongRemind = bool(args, "strongRemind")
            val newDeadline = str(args, "deadline")?.let(::strictDate)
            val clearDeadline = bool(args, "clearDeadline") == true
            val newSomeday = bool(args, "someday")
            val hasList = "listName" in args
            val requestedListName = str(args, "listName")
            val wantsInbox = hasList && (requestedListName == null || requestedListName.equals("收集箱", ignoreCase = true) || requestedListName.equals("inbox", ignoreCase = true))
            val activeLists = data.lists.filter { it.archivedAt == null }
            val targetList = if (hasList && !wantsInbox) {
                activeLists.firstOrNull { it.name.equals(requestedListName, ignoreCase = true) }
                    ?: activeLists.firstOrNull { it.name.contains(requestedListName!!, ignoreCase = true) }
                    ?: return actionableError("LIST_NOT_FOUND", "未找到名为「$requestedListName」的待办清单", activeLists.map { it.name }, "请从 candidates 中选择清单名，或传空串移入收集箱")
            } else null
            val targetSection = if (targetList != null) str(args, "sectionName")?.let { sn -> data.sections.firstOrNull { it.listId == targetList.id && it.name.equals(sn, ignoreCase = true) } } else null
            val clearRepeat = bool(args, "clearRepeat") == true
            val repeatRule = if (!clearRepeat) parseRepeatRule(args, newPlan ?: existing.planDate?.let(java.time.LocalDate::parse)) else null

            val changesDesc = buildList {
                newTitle?.let { add("标题→$it") }
                if (newNotes != null) add("更新备注")
                newImportant?.let { add(if (it) "标星重要" else "取消星标") }
                if (clearPlan) add("清空计划日") else newPlan?.let { add("计划日→$it") }
                if (clearRemind) add("清空提醒") else newRemind?.let { add("提醒→$it") }
                remindBefore?.let { add("提前${it}分钟提醒") }
                strongRemind?.let { add(if (it) "开启强提醒" else "关闭强提醒") }
                if (clearDeadline) add("清空截止日") else newDeadline?.let { add("截止日→$it") }
                newSomeday?.let { add(if (it) "放入以后再说" else "移出以后再说") }
                if (hasList) add("清单→${targetList?.name ?: "收集箱"}")
                if (clearRepeat) add("清除重复") else repeatRule?.let { add("重复→${it.type.label}") }
            }
            require(changesDesc.isNotEmpty()) { "未指定任何要修改的字段" }
            val summary = "「${existing.title}」：${changesDesc.joinToString("、")}"
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "update_todo",
                title = "更新待办",
                summary = summary,
                fields = linkedMapOf("待办" to existing.title, "变更" to changesDesc.joinToString("、")),
            ) {
                newTitle?.let { todos.setTitle(id, it) }
                newNotes?.let { todos.setNotes(id, it) }
                newImportant?.let { todos.setImportant(id, it) }
                if (clearPlan || newPlan != null || clearRemind || newRemind != null) {
                    val effectiveDate = when {
                        clearPlan -> null
                        newPlan != null -> newPlan
                        else -> existing.planDate?.let(java.time.LocalDate::parse)
                    }
                    val effectiveTime = when {
                        clearPlan || clearRemind -> null
                        newRemind != null -> newRemind
                        else -> existing.remindTime?.let(java.time.LocalTime::parse)
                    }
                    todos.setPlan(id, effectiveDate, effectiveTime, expectedSeq = null)
                }
                remindBefore?.let { todos.setRemindBefore(id, it) }
                strongRemind?.let { todos.setStrongRemind(id, it) }
                if (clearDeadline) todos.setDeadline(id, null) else newDeadline?.let { todos.setDeadline(id, it) }
                newSomeday?.let { todos.setSomeday(id, it) }
                if (hasList) todos.move(id, targetList?.id, targetSection?.id)
                if (clearRepeat) todos.setRepeat(id, null) else repeatRule?.let { todos.setRepeat(id, it) }
                ActionApplyResult.Applied("已更新$summary", AssistantSource("todo", id, newTitle ?: existing.title))
            }
        }
        "reschedule" -> {
            require(allIds.isNotEmpty()) { "reschedule 必须提供 ids" }
            val date = str(args, "planDate")?.let(::strictDate)
            val someday = bool(args, "someday") ?: false
            val timeChange = when {
                bool(args, "clearRemind") == true -> TimeChange.Clear
                str(args, "remindTime") != null -> TimeChange.At(parseTime(str(args, "remindTime")!!))
                else -> TimeChange.Keep
            }
            val targetLabel = when {
                someday -> "以后再说"
                date != null -> date.toString()
                else -> "清空日期"
            }
            val risk = if (allIds.size <= 3) ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = risk,
                kind = "reschedule_todos",
                title = "调整 ${allIds.size} 条待办日期",
                summary = "调整 ${allIds.size} 条待办至 $targetLabel",
                fields = linkedMapOf("数量" to "${allIds.size} 条", "目标排期" to targetLabel),
                itemCount = allIds.size,
            ) {
                todos.reschedule(allIds, date, someday, timeChange)
                ActionApplyResult.Applied("已将 ${allIds.size} 条待办改期至 $targetLabel")
            }
        }
        "move" -> {
            require(allIds.isNotEmpty()) { "move 必须提供 ids" }
            val listName = str(args, "listName")
            val wantsInbox = listName == null || listName.equals("收集箱", ignoreCase = true) || listName.equals("inbox", ignoreCase = true)
            val activeLists = data.lists.filter { it.archivedAt == null }
            val list = if (!wantsInbox) {
                activeLists.firstOrNull { it.name.equals(listName, ignoreCase = true) }
                    ?: activeLists.firstOrNull { it.name.contains(listName!!, ignoreCase = true) }
                    ?: return actionableError("LIST_NOT_FOUND", "未找到名为「$listName」的待办清单", activeLists.map { it.name }, "请从 candidates 中选择清单名，或省略 listName 移入收集箱")
            } else null
            val risk = if (allIds.size <= 3) ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = risk,
                kind = "move_todos",
                title = "移动 ${allIds.size} 条待办",
                summary = "移至「${list?.name ?: "收集箱"}」",
                fields = linkedMapOf("数量" to "${allIds.size} 条", "目标清单" to (list?.name ?: "收集箱")),
                itemCount = allIds.size,
            ) {
                todos.moveMany(allIds, list?.id)
                ActionApplyResult.Applied("已移动 ${allIds.size} 条待办至「${list?.name ?: "收集箱"}」")
            }
        }
        "reorder" -> {
            require(allIds.size >= 2) { "reorder 至少需要 2 个待办 id" }
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "reorder_todos",
                title = "重排待办顺序",
                summary = "重排 ${allIds.size} 条待办顺序",
                itemCount = allIds.size,
            ) {
                todos.reorder(allIds)
                ActionApplyResult.Applied("已重排 ${allIds.size} 条待办顺序")
            }
        }
        "gather" -> {
            require(allIds.size >= 2) { "gather 至少需要 2 个待办 id" }
            val title = str(args, "title") ?: throw IllegalArgumentException("gather 必须提供聚合后的新标题 title")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "gather_todos",
                title = "聚合为一条带子清单的待办",
                summary = "将 ${allIds.size} 条待办聚合为「$title」",
                fields = linkedMapOf("新标题" to title, "原待办数" to "${allIds.size} 条"),
                itemCount = allIds.size,
            ) {
                val (newId, _) = todos.gather(allIds, title)
                ActionApplyResult.Applied("已将 ${allIds.size} 条待办聚合为「$title」", AssistantSource("todo", newId, title))
            }
        }
        "merge_into" -> {
            val targetId = str(args, "targetId") ?: throw IllegalArgumentException("merge_into 必须提供 targetId")
            val sourceIds = allIds.filter { it != targetId }
            require(sourceIds.isNotEmpty()) { "merge_into 必须提供要并入的待办 ids" }
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "merge_todos",
                title = "并入已有待办子清单",
                summary = "将 ${sourceIds.size} 条待办并入目标待办",
                itemCount = sourceIds.size,
            ) {
                todos.mergeInto(targetId, sourceIds)
                ActionApplyResult.Applied("已将 ${sourceIds.size} 条待办并入子清单")
            }
        }
        "dissolve" -> {
            require(allIds.isNotEmpty()) { "dissolve 必须提供 ids" }
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "dissolve_todos",
                title = "拆解待办子清单",
                summary = "将 ${allIds.size} 条待办的子项拆分为独立待办",
                itemCount = allIds.size,
            ) {
                val (made, _) = todos.dissolve(allIds)
                ActionApplyResult.Applied("已拆分为 ${made.size} 条独立待办")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的待办更新方式：$action")
    }
}

private suspend fun AssistantTools.completeOrReopenTodos(args: JsonObject): String {
    val action = (str(args, "action") ?: "complete").lowercase()
    val ids = (strList(args, "ids") + listOfNotNull(str(args, "id"))).distinct()
    require(ids.isNotEmpty()) { "必须提供至少一个待办 id" }
    val resolved = ids.map { id ->
        todos.todo(id)?.takeIf { it.deletedAt == null }
            ?: return actionableError("TODO_NOT_FOUND", "未找到待办（id=$id）", hint = "请先调用 read_todos 获取真实 id")
    }
    val risk = if (resolved.size <= 3) ToolRiskTier.LOW_WRITE else ToolRiskTier.MEDIUM_WRITE
    val names = resolved.take(3).joinToString("、") { it.title } + if (resolved.size > 3) " 等 ${resolved.size} 条" else ""

    return when (action) {
        "complete" -> dispatchWrite(
            scope = "todos",
            domain = UndoDomain.TODOS,
            riskTier = risk,
            kind = "complete_todos",
            title = if (resolved.size == 1) "完成待办" else "批量完成 ${resolved.size} 条待办",
            summary = names,
            fields = linkedMapOf("待办" to names),
            itemCount = resolved.size,
        ) {
            var count = 0
            for (t in resolved) {
                val latest = todos.todo(t.id)?.takeIf { it.deletedAt == null && TodoViews.isOpen(it) } ?: continue
                todos.complete(latest.id, latest.stateSeq)
                count++
            }
            ActionApplyResult.Applied(
                "已完成 $count 条待办：$names",
                resolved.firstOrNull()?.let { AssistantSource("todo", it.id, it.title) },
            )
        }
        "reopen" -> dispatchWrite(
            scope = "todos",
            domain = UndoDomain.TODOS,
            riskTier = risk,
            kind = "reopen_todos",
            title = "取消完成待办",
            summary = "将 $names 恢复为未完成",
            fields = linkedMapOf("待办" to names),
            itemCount = resolved.size,
        ) {
            for (t in resolved) todos.uncomplete(t.id)
            ActionApplyResult.Applied(
                "已将 $names 恢复为未完成",
                resolved.firstOrNull()?.let { AssistantSource("todo", it.id, it.title) },
            )
        }
        "skip" -> {
            val target = resolved.first()
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "skip_todo",
                title = "跳过本次重复待办",
                summary = target.title,
            ) {
                todos.skip(target.id, target.stateSeq)
                ActionApplyResult.Applied("已跳过「${target.title}」本次循环", AssistantSource("todo", target.id, target.title))
            }
        }
        "snooze" -> {
            val mins = (intVal(args, "snoozeMinutes") ?: 30).toLong()
            val target = resolved.first()
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "snooze_todo",
                title = "稍后提醒待办",
                summary = "「${target.title}」延后 $mins 分钟",
            ) {
                todos.snooze(target.id, target.stateSeq, mins)
                ActionApplyResult.Applied("已将「${target.title}」延后 $mins 分钟提醒")
            }
        }
        "snooze_tomorrow" -> {
            val target = resolved.first()
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "snooze_todo",
                title = "延后至明天提醒",
                summary = target.title,
            ) {
                todos.snoozeTomorrow(target.id, target.stateSeq)
                ActionApplyResult.Applied("已将「${target.title}」延后至明天提醒")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的操作：$action")
    }
}

private suspend fun AssistantTools.manageTodoChecklists(args: JsonObject): String {
    val action = (str(args, "action") ?: throw IllegalArgumentException("action 必填")).lowercase()
    return when (action) {
        "add" -> {
            val todoId = str(args, "todoId") ?: throw IllegalArgumentException("add 必须提供 todoId")
            val parent = todos.todo(todoId)?.takeIf { it.deletedAt == null } ?: return actionableError("TODO_NOT_FOUND", "所属待办不存在")
            val items = (strList(args, "items") + listOfNotNull(str(args, "text"))).filter(String::isNotBlank)
            require(items.isNotEmpty()) { "至少需要一条子清单文本" }
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "add_checklist",
                title = "添加子清单项",
                summary = "为「${parent.title}」添加 ${items.size} 项子清单",
                fields = linkedMapOf("待办" to parent.title, "子项" to items.take(5).joinToString("、")),
                itemCount = items.size,
            ) {
                items.forEach { todos.addChecklistItem(todoId, it) }
                ActionApplyResult.Applied("已为「${parent.title}」添加 ${items.size} 项子清单", AssistantSource("todo", todoId, parent.title))
            }
        }
        "edit" -> {
            val itemId = str(args, "itemId") ?: throw IllegalArgumentException("edit 必须提供 itemId")
            val text = str(args, "text") ?: throw IllegalArgumentException("edit 必须提供新 text")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "edit_checklist",
                title = "修改子清单项",
                summary = "修改为「$text」",
            ) {
                todos.setChecklistText(itemId, text)
                ActionApplyResult.Applied("已修改子清单项为「$text」")
            }
        }
        "toggle" -> {
            val itemId = str(args, "itemId") ?: throw IllegalArgumentException("toggle 必须提供 itemId")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "toggle_checklist",
                title = "切换子清单状态",
                summary = "切换子项勾选状态",
            ) {
                todos.toggleChecklist(itemId)
                ActionApplyResult.Applied("已切换子清单项勾选状态")
            }
        }
        "delete" -> {
            val itemId = str(args, "itemId") ?: throw IllegalArgumentException("delete 必须提供 itemId")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_checklist",
                title = "删除子清单项",
                summary = "删除指定子项",
            ) {
                todos.deleteChecklistItem(itemId)
                ActionApplyResult.Applied("已删除该子清单项")
            }
        }
        "extract" -> {
            val itemId = str(args, "itemId") ?: throw IllegalArgumentException("extract 必须提供 itemId")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "extract_checklist",
                title = "提取子项为独立待办",
                summary = "将子清单项转为独立待办",
            ) {
                val res = todos.extractChecklistItem(itemId)
                if (res == null) ActionApplyResult.Conflict("子清单项不存在")
                else ActionApplyResult.Applied("已将该子项提取为独立待办")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的子清单操作：$action")
    }
}

private suspend fun AssistantTools.manageTodoListsAndSections(args: JsonObject): String {
    val action = (str(args, "action") ?: throw IllegalArgumentException("action 必填")).lowercase()
    val data = todos.loadOnce()
    return when (action) {
        "create_list" -> {
            val name = str(args, "name") ?: throw IllegalArgumentException("清单名称必填")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "create_todo_list",
                title = "新建待办清单",
                summary = name,
            ) {
                todos.createList(name)
                ActionApplyResult.Applied("已新建待办清单「$name」")
            }
        }
        "update_list" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("清单 id 必填")
            val l = data.listById[id] ?: return actionableError("LIST_NOT_FOUND", "未找到该清单")
            val name = str(args, "name") ?: l.name
            val notes = if ("notes" in args) str(args, "notes").orEmpty() else l.notes
            val deadline = str(args, "deadline")?.let(::strictDate) ?: l.deadline?.let(java.time.LocalDate::parse)
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "update_todo_list",
                title = "更新待办清单",
                summary = "${l.name} → $name",
            ) {
                todos.updateList(id, name, notes, deadline)
                ActionApplyResult.Applied("已更新待办清单「$name」")
            }
        }
        "archive_list" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("清单 id 必填")
            val l = data.listById[id] ?: return actionableError("LIST_NOT_FOUND", "未找到该清单")
            val archived = bool(args, "archived") ?: (l.archivedAt == null)
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "archive_todo_list",
                title = if (archived) "归档清单" else "取消归档清单",
                summary = "${if (archived) "归档" else "恢复"}「${l.name}」",
            ) {
                todos.setArchived(id, archived)
                ActionApplyResult.Applied("已${if (archived) "归档" else "取消归档"}清单「${l.name}」")
            }
        }
        "delete_list" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("清单 id 必填")
            val l = data.listById[id] ?: return actionableError("LIST_NOT_FOUND", "未找到该清单")
            val todoCount = data.todos.count { it.listId == id && it.deletedAt == null }
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_todo_list",
                title = "删除待办清单",
                summary = "移入回收站：「${l.name}」（含 $todoCount 条待办）",
                fields = linkedMapOf("清单" to l.name, "关联待办" to "$todoCount 条"),
            ) {
                todos.deleteList(id)
                ActionApplyResult.Applied("已将清单「${l.name}」移入回收站")
            }
        }
        "create_section" -> {
            val listId = str(args, "listId") ?: str(args, "id") ?: throw IllegalArgumentException("必须提供 listId")
            val name = str(args, "name") ?: throw IllegalArgumentException("分区名称必填")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "create_todo_section",
                title = "新建清单分区",
                summary = name,
            ) {
                todos.createSection(listId, name)
                ActionApplyResult.Applied("已新建分区「$name」")
            }
        }
        "rename_section" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("分区 id 必填")
            val name = str(args, "name") ?: throw IllegalArgumentException("新分区名必填")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "rename_todo_section",
                title = "重命名分区",
                summary = name,
            ) {
                todos.renameSection(id, name)
                ActionApplyResult.Applied("已将分区重命名为「$name」")
            }
        }
        "delete_section" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("分区 id 必填")
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_todo_section",
                title = "删除清单分区",
                summary = "将分区及内部待办移入回收站",
            ) {
                todos.deleteSection(id)
                ActionApplyResult.Applied("已将分区移入回收站")
            }
        }
        "delete_todos" -> {
            val ids = (strList(args, "ids") + listOfNotNull(str(args, "id"))).distinct()
            require(ids.isNotEmpty()) { "delete_todos 必须提供至少一个待办 id" }
            val resolved = ids.mapNotNull { todos.todo(it)?.takeIf { t -> t.deletedAt == null } }
            if (resolved.isEmpty()) return actionableError("TODO_NOT_FOUND", "未找到可删除的待办")
            val names = resolved.take(4).joinToString("、") { it.title } + if (resolved.size > 4) " 等 ${resolved.size} 条" else ""
            dispatchWrite(
                scope = "todos",
                domain = UndoDomain.TODOS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_todos",
                title = if (resolved.size == 1) "删除待办" else "批量删除 ${resolved.size} 条待办",
                summary = "移入回收站：$names",
                fields = linkedMapOf("将删除" to names, "恢复说明" to "软删除，可在回收站或 AI 时光机随时恢复"),
                itemCount = resolved.size,
            ) {
                todos.deleteMany(resolved.map { it.id })
                ActionApplyResult.Applied("已将 ${resolved.size} 条待办移入回收站：$names")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的操作：$action")
    }
}

private fun AssistantTools.parseRepeatRule(obj: JsonObject, anchorDate: java.time.LocalDate?): RepeatRule? {
    val typeStr = str(obj, "repeatType")?.uppercase() ?: return null
    val type = runCatching { RepeatType.valueOf(typeStr) }.getOrNull()
        ?: throw IllegalArgumentException("不支持的重复类型：$typeStr")
    val interval = (intVal(obj, "repeatInterval") ?: 1).coerceIn(1, 365)
    val weekdays = strList(obj, "repeatWeekdays").mapNotNull { it.toIntOrNull() }.filter { it in 1..7 }
    val base = anchorDate ?: AppClock.today()
    return RepeatRule(
        type = type,
        interval = interval,
        unit = IntervalUnit.DAY,
        weekdays = if (type == RepeatType.WEEKLY && weekdays.isEmpty()) listOf(base.dayOfWeek.value) else weekdays,
        month = base.monthValue,
        day = base.dayOfMonth,
    )
}

private data class TodoCreateSpec(
    val draft: TodoDraft,
    val remindBefore: Int?,
    val repeatRule: RepeatRule?,
    val checklist: List<String>,
    val listLabel: String?,
)
