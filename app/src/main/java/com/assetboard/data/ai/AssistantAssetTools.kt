package com.assetboard.data.ai

import com.assetboard.data.AccountDraft
import com.assetboard.data.AccountKind
import com.assetboard.data.FeeOn
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.StocktakeEntry
import com.assetboard.data.newId
import com.assetboard.domain.AiAgent
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantGenerativeCard
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.AssistantToolset
import com.assetboard.domain.Bills
import com.assetboard.domain.GenerativeCardItem
import com.assetboard.domain.GenerativeCardMetric
import com.assetboard.domain.Money
import com.assetboard.domain.ToolRiskTier
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal fun AssistantTools.buildAssetTools(): List<AiAgent.Tool> = listOf(
    tool(
        name = "read_assets",
        scope = "assets",
        description = "读取本地账本的资产负债汇总、分组列表、净资产目标、近期盘点趋势与各账户余额和累计盈亏",
        args = "offset: 账户序号（可省）",
        keys = setOf("offset"),
        run = ::readAssets,
        riskTier = ToolRiskTier.READ,
        toolset = AssistantToolset.ASSETS,
    ),
    jsonTool(
        name = "read_flows_and_bills",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.READ,
        description = "读取全部类型账单与资金流水（支出/收入/转账/还款/借款/申购/赎回/分红/外部转入转出）及精准分类汇总",
        argsDoc = "from/to: yyyy-MM-dd; kind: all/bills/expense/income/transfer/repay/borrow/buy/sell/dividend/external_in/external_out; accountId; query; offset",
        schema = objSchema(
            props = mapOf(
                "from" to dateProp("起始日期 yyyy-MM-dd，默认近 30 天"),
                "to" to dateProp("截止日期 yyyy-MM-dd，默认今天"),
                "kind" to enumProp(
                    listOf("all", "bills", "expense", "income", "transfer", "repay", "borrow", "buy", "sell", "dividend", "external_in", "external_out"),
                    "流水类型，默认 all",
                ),
                "accountId" to strProp("按账户 id 筛选（可省）", 200),
                "query" to strProp("按分类、备注或账户名筛选（可省）", 100),
                "offset" to intProp("结果序号，默认 0", 0, 10_000),
            ),
        ),
    ) { args -> readFlowsAndBills(args) },
    jsonTool(
        name = "read_snapshot_detail",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.READ,
        description = "查看指定盘点快照（或最近一次盘点）的各账户逐项估值明细",
        argsDoc = "snapshotId: 盘点 id（省略则读取最近一次盘点）",
        schema = objSchema(
            props = mapOf("snapshotId" to strProp("盘点 id（可省，省略返回最近一次盘点）", 200)),
        ),
    ) { args -> readSnapshotDetail(args) },
    jsonTool(
        name = "manage_bill",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "新增、修改或删除收支账单（支出/收入，支持退款/报销冲销对应支出分类）；智能模式下单笔新增直接落库并可一键撤回，修改/删除弹确认卡",
        argsDoc = "action: create/update/delete; id(修改/删除必填); kind: expense/income; amountYuan; category; offsetCategory(退款冲销支出分类，可省); accountId/accountName; date; note",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("create", "update", "delete"), "操作类型"),
                "id" to strProp("账单真实 id（update/delete 必填）", 200),
                "kind" to enumProp(listOf("expense", "income"), "expense 支出 或 income 收入"),
                "amountYuan" to strProp("正数金额（元），例如 45.5", 24),
                "category" to strProp("分类名或键，如 餐饮/交通/购物/日用/居住/娱乐/医疗/学习/人情/其他/工资/奖金/报销/退款", 40),
                "offsetCategory" to strProp("当 kind=income 为退款或报销时，要冲销的目标支出分类名或键（如 购物/餐饮，可省）", 40),
                "accountId" to strProp("账户 id（可省，默认推荐常用账户）", 200),
                "accountName" to strProp("账户名称（可替代 accountId 模糊匹配）", 120),
                "date" to dateProp("记账日期 yyyy-MM-dd，默认今天"),
                "note" to strProp("备注（可省）", 200),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageBill(args) },
    jsonTool(
        name = "manage_flow",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "新增、修改或删除非账单资金流水：转账(transfer)、还款(repay)、借款(borrow)、申购(buy)、赎回(sell)、分红(dividend)、外部转入(external_in)、外部转出(external_out)",
        argsDoc = "action: create/update/delete; id; kind; amountYuan; feeYuan; feeOn: from/to; fromAccountId/fromAccountName; toAccountId/toAccountName; date; note",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(listOf("create", "update", "delete"), "操作类型"),
                "id" to strProp("流水 id（update/delete 必填）", 200),
                "kind" to enumProp(listOf("transfer", "repay", "borrow", "buy", "sell", "dividend", "external_in", "external_out"), "流水类型"),
                "amountYuan" to strProp("金额（元）", 24),
                "feeYuan" to strProp("手续费（元，默认 0）", 24),
                "feeOn" to enumProp(listOf("from", "to"), "手续费扣减方（可省）"),
                "fromAccountId" to strProp("转出账户 id（可省）", 200),
                "fromAccountName" to strProp("转出账户名（可省）", 120),
                "toAccountId" to strProp("转入账户 id（可省）", 200),
                "toAccountName" to strProp("转入账户名（可省）", 120),
                "date" to dateProp("发生日期 yyyy-MM-dd，默认今天"),
                "note" to strProp("备注（可省）", 200),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageFlow(args) },
    jsonTool(
        name = "record_valuation_or_stocktake",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "更新单个账户估值、或一次提交多账户完整资产盘点快照，也支持删除单条估值或盘点快照",
        argsDoc = "mode: valuation/stocktake/delete_valuation/delete_snapshot; entries:[{accountId/accountName, balanceYuan}]; accountId/accountName; balanceYuan; date; note; id",
        schema = objSchema(
            props = mapOf(
                "mode" to enumProp(listOf("valuation", "stocktake", "delete_valuation", "delete_snapshot"), "操作模式"),
                "accountId" to strProp("单账户估值时的账户 id", 200),
                "accountName" to strProp("单账户估值时的账户名", 120),
                "balanceYuan" to strProp("单账户新余额/市值/欠款（正数元）", 24),
                "entries" to buildJsonObject {
                    put("type", "array")
                    put("description", "stocktake 模式的多账户估值列表")
                    put("items", objSchema(
                        props = mapOf(
                            "accountId" to strProp("账户 id", 200),
                            "accountName" to strProp("账户名称", 120),
                            "balanceYuan" to strProp("新余额/欠款（正数元）", 24),
                        ),
                        required = listOf("balanceYuan"),
                    ))
                },
                "date" to dateProp("估值或盘点日期 yyyy-MM-dd，默认今天"),
                "note" to strProp("盘点或估值备注（可省）", 200),
                "id" to strProp("删除模式时的估值 id 或盘点 snapshotId", 200),
            ),
            required = listOf("mode"),
        ),
    ) { args -> recordValuationOrStocktake(args) },
    jsonTool(
        name = "manage_account_and_group",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        description = "创建、编辑、停用/启用或删除资产账户及账户分组",
        argsDoc = "action: create_account/update_account/set_disabled/delete_account/create_group/update_group/delete_group; ...",
        schema = objSchema(
            props = mapOf(
                "action" to enumProp(
                    listOf("create_account", "update_account", "set_disabled", "delete_account", "create_group", "update_group", "delete_group"),
                    "账户或分组操作",
                ),
                "id" to strProp("目标账户 id 或分组 id", 200),
                "name" to strProp("账户或分组名称", 80),
                "groupId" to strProp("所属分组 id", 200),
                "groupName" to strProp("所属分组名称（可替代 groupId）", 80),
                "kind" to enumProp(listOf("normal", "investment"), "账户性质：普通(normal) 或 投资(investment)"),
                "isLiability" to boolProp("分组是否为负债类"),
                "balanceYuan" to strProp("建账期初余额/欠款（元），默认 0", 24),
                "baselineCostYuan" to strProp("投资账户期初成本（元，可省）", 24),
                "baselineDate" to dateProp("期初日期 yyyy-MM-dd，默认今天"),
                "includeInTotal" to boolProp("是否计入净资产汇总，默认 true"),
                "disabled" to boolProp("是否停用账户"),
                "purpose" to strProp("用途说明（可省）", 120),
                "institution" to strProp("机构/银行名称（可省）", 80),
                "note" to strProp("备注（可省）", 200),
                "cascade" to boolProp("删除含记录账户时是否级联清理（可随时撤回），默认 false"),
                "moveToGroupId" to strProp("删除非空分组时迁移目标分组 id（可省）", 200),
            ),
            required = listOf("action"),
        ),
    ) { args -> manageAccountAndGroup(args) },
    jsonTool(
        name = "set_net_worth_goal",
        scope = "assets",
        toolset = AssistantToolset.ASSETS,
        riskTier = ToolRiskTier.LOW_WRITE,
        description = "设置或清除净资产目标金额",
        argsDoc = "amountYuan: 正数金额元（传 0 或省略则清除目标）",
        schema = objSchema(
            props = mapOf("amountYuan" to strProp("净资产目标金额（元），传 0 或空串表示清除目标", 24)),
        ),
    ) { args -> setNetWorthGoal(args) },
    // Keep legacy read_bills & propose_bill callable for full backward compatibility
    tool("read_bills", "assets", "读取日期区间内的记账收支明细与分类汇总", "from/to; kind; query; offset", setOf("from", "to", "kind", "query", "offset"), ::readBills, ToolRiskTier.READ, AssistantToolset.ASSETS),
    tool("propose_bill", "assets", "生成等待用户确认的记账提案", "kind; amountYuan; category; accountId; date; note", setOf("kind", "amountYuan", "category", "accountId", "date", "note"), ::proposeBill, ToolRiskTier.MEDIUM_WRITE, AssistantToolset.ASSETS),
)

private suspend fun AssistantTools.readFlowsAndBills(args: JsonObject): String {
    val today = AppClock.today()
    val to = str(args, "to")?.let(::strictDate) ?: today
    val from = str(args, "from")?.let(::strictDate) ?: to.minusDays(29)
    require(!from.isAfter(to)) { "from 不能晚于 to" }
    require(ChronoUnit.DAYS.between(from, to) <= 366) { "流水查询范围最多 366 天" }
    val kindArg = (str(args, "kind") ?: "all").lowercase()
    val acctFilter = str(args, "accountId")
    val query = str(args, "query").orEmpty()
    val offset = intVal(args, "offset")?.coerceIn(0, 10_000) ?: 0
    val data = ledger.loadOnce()
    val customCats = customBillCategories()
    val sym = currencySymbol()
    val zone = AppClock.clock.zone

    val matched = data.flows.filter { f ->
        val kindOk = when (kindArg) {
            "all" -> true
            "bills" -> f.kind.isBill
            "expense" -> f.kind == FlowKind.EXPENSE
            "income" -> f.kind == FlowKind.INCOME
            "transfer" -> f.kind == FlowKind.TRANSFER
            "repay" -> f.kind == FlowKind.REPAY
            "borrow" -> f.kind == FlowKind.BORROW
            "buy" -> f.kind == FlowKind.BUY
            "sell" -> f.kind == FlowKind.SELL
            "dividend" -> f.kind == FlowKind.DIVIDEND
            "external_in" -> f.kind == FlowKind.EXTERNAL_IN
            "external_out" -> f.kind == FlowKind.EXTERNAL_OUT
            else -> throw IllegalArgumentException("不支持的流水类型：$kindArg")
        }
        if (!kindOk) return@filter false
        if (acctFilter != null && f.fromAccountId != acctFilter && f.toAccountId != acctFilter) return@filter false
        val d = Instant.ofEpochMilli(f.at).atZone(zone).toLocalDate()
        if (d.isBefore(from) || d.isAfter(to)) return@filter false
        if (query.isEmpty()) true else {
            f.note.orEmpty().contains(query, ignoreCase = true) ||
                f.kind.label.contains(query, ignoreCase = true) ||
                (f.kind.isBill && Bills.category(f, customCats).label.contains(query, ignoreCase = true)) ||
                (f.kind.isBill && Bills.offsetTargetCategory(f, customCats)?.label.orEmpty().contains(query, ignoreCase = true)) ||
                f.fromAccountId?.let { data.accountById[it]?.name.orEmpty() }.orEmpty().contains(query, ignoreCase = true) ||
                f.toAccountId?.let { data.accountById[it]?.name.orEmpty() }.orEmpty().contains(query, ignoreCase = true)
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
    source("assets", "bills", "账单与流水 ($from ~ $to)", "支出 $sym${Money.format(totalExpense)} · 收入 $sym${Money.format(totalIncome)}")

    val offsetByTarget = offsets.groupBy { Bills.category(Bills.offsetTargetKey(it), income = false, custom = customCats) }
        .mapValues { (_, fs) -> fs.sumOf { it.amount } }
    val expenseCats = expenses.groupBy { Bills.category(it, customCats) }
        .mapNotNull { (cat, list) ->
            val net = (list.sumOf { it.amount } - (offsetByTarget[cat] ?: 0L)).coerceAtLeast(0L)
            if (net > 0L) Triple(cat.label, net, list.size) else null
        }
        .sortedByDescending { it.second }
        .take(10)

    if (offset == 0 && (grossExpense > 0 || totalIncome > 0 || totalOffset > 0)) {
        emitCard(
            AssistantGenerativeCard(
                id = "card-bills",
                kind = "bill_summary",
                title = "收支汇总 ($from ~ $to)",
                subtitle = "共 ${matched.size} 条记录",
                metrics = listOf(
                    GenerativeCardMetric("支出", "-$sym${Money.format(totalExpense)}", tone = "loss"),
                    GenerativeCardMetric("收入", "+$sym${Money.format(totalIncome)}", tone = "gain"),
                    GenerativeCardMetric("结余", Money.format(totalIncome - totalExpense, signed = true)),
                ),
                items = matched.take(5).map { f ->
                    val d = Instant.ofEpochMilli(f.at).atZone(zone).toLocalDate()
                    val offsetLabel = if (f.kind.isBill) Bills.offsetTargetCategory(f, customCats)?.let { "（冲销${it.label}）" }.orEmpty() else ""
                    val cat = (if (f.kind.isBill) Bills.category(f, customCats).label else f.kind.label) + offsetLabel
                    val sign = when (f.kind) {
                        FlowKind.INCOME, FlowKind.DIVIDEND, FlowKind.EXTERNAL_IN -> "+"
                        FlowKind.EXPENSE, FlowKind.EXTERNAL_OUT -> "-"
                        else -> ""
                    }
                    GenerativeCardItem(
                        id = f.id,
                        title = "$cat" + (f.note?.takeIf(String::isNotBlank)?.let { " · $it" } ?: ""),
                        subtitle = "$d · ${f.fromAccountId?.let { data.accountById[it]?.name } ?: f.toAccountId?.let { data.accountById[it]?.name }.orEmpty()}",
                        trailing = "$sign$sym${Money.format(f.amount)}",
                        kind = "bill",
                        tone = if (sign == "+") "gain" else if (sign == "-") "loss" else "neutral",
                    )
                },
                source = AssistantSource("assets", "bills", "账单汇总"),
            ),
        )
    }

    val page = matched.drop(offset).take(AssistantTools.LIST_PAGE).map { flow ->
        val d = Instant.ofEpochMilli(flow.at).atZone(zone).toLocalDate()
        buildJsonObject {
            put("id", flow.id)
            put("date", d.toString())
            put("kind", flow.kind.name.lowercase())
            put("kindLabel", flow.kind.label)
            if (flow.kind.isBill) {
                put("category", Bills.category(flow, customCats).label)
                Bills.offsetTargetCategory(flow, customCats)?.let { put("offsetCategory", it.label) }
            }
            put("amountYuan", Money.format(flow.amount))
            if (flow.fee > 0) put("feeYuan", Money.format(flow.fee))
            flow.fromAccountId?.let { put("fromAccountId", it); put("fromAccount", data.accountById[it]?.name.orEmpty()) }
            flow.toAccountId?.let { put("toAccountId", it); put("toAccount", data.accountById[it]?.name.orEmpty()) }
            put("note", flow.note.orEmpty().take(160))
        }
    }
    return buildJsonObject {
        put("from", from.toString())
        put("to", to.toString())
        put("kind", kindArg)
        put("totalCount", matched.size)
        put("totalExpenseYuan", Money.format(totalExpense))
        put("totalIncomeYuan", Money.format(totalIncome))
        put("netBillBalanceYuan", Money.format(totalIncome - totalExpense, signed = true))
        put("expenseByCategory", JsonArray(expenseCats.map { (label, sum, count) ->
            buildJsonObject { put("category", label); put("totalYuan", Money.format(sum)); put("count", count) }
        }))
        listPage(offset, matched.size, page, maxRowCharacters = 6_500)
    }.toString()
}

private suspend fun AssistantTools.readSnapshotDetail(args: JsonObject): String {
    val data = ledger.loadOnce()
    val snapId = str(args, "snapshotId")
    val snap = if (snapId != null) {
        data.snapshots.firstOrNull { it.id == snapId }
            ?: return actionableError("SNAPSHOT_NOT_FOUND", "未找到指定盘点记录", data.snapshots.takeLast(5).map { "${it.id}(${Instant.ofEpochMilli(it.at).atZone(AppClock.clock.zone).toLocalDate()})" })
    } else {
        data.snapshots.maxByOrNull { it.at } ?: return actionableError("NO_SNAPSHOT", "账本中还没有盘点记录")
    }
    val items = data.snapshotItems.filter { it.snapshotId == snap.id }
    val valById = data.valuations.associateBy { it.id }
    val date = Instant.ofEpochMilli(snap.at).atZone(AppClock.clock.zone).toLocalDate()
    source("assets", "overview", "$date 盘点快照", "${items.size} 个账户")
    return buildJsonObject {
        put("snapshotId", snap.id)
        put("date", date.toString())
        put("note", snap.note.orEmpty())
        put("items", JsonArray(items.map { item ->
            val acc = data.accountById[item.accountId]
            val v = valById[item.valuationId]
            val disp = v?.let { data.toDisplay(item.accountId, it.value) }
            buildJsonObject {
                put("accountId", item.accountId)
                put("accountName", acc?.name.orEmpty())
                put("included", item.included)
                put("balanceYuan", disp?.let { Money.format(it) })
            }
        }))
    }.toString()
}

private suspend fun AssistantTools.manageBill(args: JsonObject): String {
    val action = (str(args, "action") ?: "create").lowercase()
    val data = ledger.loadOnce()
    val customCats = customBillCategories()
    val sym = currencySymbol()
    val usable = Bills.usableAccounts(data)

    fun resolveAccount(id: String?, name: String?) = when {
        id != null -> usable.firstOrNull { it.id == id }
        name != null -> usable.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: usable.firstOrNull { it.name.contains(name, ignoreCase = true) }
        else -> {
            val sug = Bills.suggestAccount(data, null)
            usable.firstOrNull { it.id == sug } ?: usable.firstOrNull()
        }
    }

    fun resolveExpenseOffsetTarget(raw: String?) = raw?.let { targetArg ->
        Bills.categories(income = false, custom = customCats)
            .firstOrNull { it.key.equals(targetArg, ignoreCase = true) || it.label == targetArg }
    }

    return when (action) {
        "create" -> {
            val kindStr = (str(args, "kind") ?: "expense").lowercase()
            require(kindStr in setOf("expense", "income")) { "kind 仅支持 expense 或 income" }
            val isIncome = kindStr == "income"
            val flowKind = if (isIncome) FlowKind.INCOME else FlowKind.EXPENSE
            val amountRaw = (str(args, "amountYuan") ?: throw IllegalArgumentException("amountYuan 必填")).removePrefix("¥").removePrefix("￥")
            val cents = Money.parse(amountRaw)?.takeIf { it > 0 } ?: throw IllegalArgumentException("金额必须大于 0")
            val date = str(args, "date")?.let(::strictDate) ?: AppClock.today()
            val note = str(args, "note")?.take(200)
            val account = resolveAccount(str(args, "accountId"), str(args, "accountName"))
                ?: return actionableError("ACCOUNT_NOT_FOUND", "未找到可用于记账的账户", usable.map { "${it.name}(id=${it.id})" }, "请从 candidates 中选择账户重试")
            val catArg = str(args, "category").orEmpty()
            val categories = Bills.categories(isIncome, customCats)
            val offsetTarget = if (isIncome) resolveExpenseOffsetTarget(str(args, "offsetCategory")) else null
            val category = categories.firstOrNull { it.key.equals(catArg, ignoreCase = true) || it.label == catArg }
                ?: if (offsetTarget != null) (categories.firstOrNull { it.key == "refund" } ?: categories.last()) else categories.last()
            val storedCategoryKey = if (isIncome && offsetTarget != null) {
                Bills.encodeOffsetCategory(category.key, offsetTarget.key)
            } else category.key
            val catLabel = category.label + (offsetTarget?.let { "（冲销${it.label}）" } ?: "")
            val signedAmount = "${if (isIncome) "+" else "-"}$sym${Money.format(cents)}"
            val fields = linkedMapOf(
                "类型" to flowKind.label,
                "金额" to signedAmount,
                "分类" to catLabel,
                "账户" to account.name,
                "日期" to date.toString(),
            )
            if (note != null) fields["备注"] = note
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.LOW_WRITE,
                kind = "record_bill",
                title = "记一笔${flowKind.label}",
                summary = "$catLabel $signedAmount · ${account.name}" + (note?.let { " · $it" } ?: ""),
                fields = fields,
            ) {
                val now = AppClock.millis()
                val at = Bills.at(date, now, now, AppClock.clock.zone)
                val flow = MoneyFlow(
                    id = newId(),
                    kind = flowKind,
                    fromAccountId = if (isIncome) null else account.id,
                    toAccountId = if (isIncome) account.id else null,
                    amount = cents,
                    at = at,
                    note = note,
                    createdAt = now,
                    category = storedCategoryKey,
                )
                ledger.saveBill(flow, before = null)
                ActionApplyResult.Applied(
                    "已记${flowKind.label}：$catLabel $signedAmount（${account.name}）",
                    AssistantSource("account", account.id, account.name, "$catLabel $signedAmount"),
                )
            }
        }
        "update" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("修改账单必须提供 id")
            val existing = data.flows.firstOrNull { it.id == id && it.kind.isBill }
                ?: return actionableError("BILL_NOT_FOUND", "未找到该账单记录（id=$id）", hint = "请先查询账单列表获取真实 id")
            val kindStr = str(args, "kind")?.lowercase()
            val isIncome = when (kindStr) {
                "income" -> true
                "expense" -> false
                else -> existing.kind == FlowKind.INCOME
            }
            val flowKind = if (isIncome) FlowKind.INCOME else FlowKind.EXPENSE
            val cents = str(args, "amountYuan")?.removePrefix("¥")?.removePrefix("￥")?.let {
                Money.parse(it)?.takeIf { v -> v > 0 } ?: throw IllegalArgumentException("金额必须大于 0")
            } ?: existing.amount
            val oldDate = Instant.ofEpochMilli(existing.at).atZone(AppClock.clock.zone).toLocalDate()
            val date = str(args, "date")?.let(::strictDate) ?: oldDate
            val note = if ("note" in args) str(args, "note")?.take(200) else existing.note
            val acct = if ("accountId" in args || "accountName" in args) {
                resolveAccount(str(args, "accountId"), str(args, "accountName"))
                    ?: return actionableError("ACCOUNT_NOT_FOUND", "目标账户不存在", usable.map { "${it.name}(id=${it.id})" })
            } else {
                usable.firstOrNull { it.id == Bills.accountOf(existing) }
                    ?: return actionableError("ACCOUNT_NOT_FOUND", "原账户不可用")
            }
            val catArg = str(args, "category")
            val categories = Bills.categories(isIncome, customCats)
            val category = if (catArg != null) {
                categories.firstOrNull { it.key.equals(catArg, ignoreCase = true) || it.label == catArg } ?: categories.last()
            } else {
                val baseExisting = Bills.baseCategoryKey(existing.category)
                categories.firstOrNull { it.key == baseExisting } ?: categories.last()
            }
            val offsetTarget = if (!isIncome) null else if ("offsetCategory" in args) {
                resolveExpenseOffsetTarget(str(args, "offsetCategory"))
            } else {
                Bills.offsetTargetCategory(existing, customCats)
            }
            val storedCategoryKey = if (isIncome && offsetTarget != null) {
                Bills.encodeOffsetCategory(category.key, offsetTarget.key)
            } else category.key
            val oldCatLabel = Bills.category(existing, customCats).label + (Bills.offsetTargetCategory(existing, customCats)?.let { "（冲销${it.label}）" } ?: "")
            val newCatLabel = category.label + (offsetTarget?.let { "（冲销${it.label}）" } ?: "")
            val oldSummary = "$oldCatLabel $sym${Money.format(existing.amount)} · $oldDate"
            val newSummary = "$newCatLabel $sym${Money.format(cents)} · $date · ${acct.name}"
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "update_bill",
                title = "修改账单",
                summary = "$oldSummary → $newSummary",
                fields = linkedMapOf("原记录" to oldSummary, "修改为" to newSummary, "备注" to note.orEmpty()),
                diffBefore = oldSummary,
                diffAfter = newSummary,
            ) {
                val now = AppClock.millis()
                val at = if (date == oldDate) existing.at else Bills.at(date, now, now, AppClock.clock.zone)
                val updated = existing.copy(
                    kind = flowKind,
                    fromAccountId = if (isIncome) null else acct.id,
                    toAccountId = if (isIncome) acct.id else null,
                    amount = cents,
                    at = at,
                    note = note,
                    category = storedCategoryKey,
                )
                ledger.saveBill(updated, before = existing)
                ActionApplyResult.Applied("已更新账单：$newSummary", AssistantSource("account", acct.id, acct.name, newSummary))
            }
        }
        "delete" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("删除账单必须提供 id")
            val existing = data.flows.firstOrNull { it.id == id && it.kind.isBill }
                ?: return actionableError("BILL_NOT_FOUND", "未找到要删除的账单（id=$id）")
            val d = Instant.ofEpochMilli(existing.at).atZone(AppClock.clock.zone).toLocalDate()
            val acctName = Bills.accountOf(existing)?.let { data.accountById[it]?.name }.orEmpty()
            val catLabel = Bills.category(existing, customCats).label + (Bills.offsetTargetCategory(existing, customCats)?.let { "（冲销${it.label}）" } ?: "")
            val desc = "${existing.kind.label} $catLabel $sym${Money.format(existing.amount)}（$d · $acctName）"
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_bill",
                title = "删除账单",
                summary = desc,
                fields = linkedMapOf("将删除" to desc, "备注" to existing.note.orEmpty()),
            ) {
                ledger.deleteFlow(id)
                ActionApplyResult.Applied("已删除账单：$desc")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的 action：$action")
    }
}

private suspend fun AssistantTools.manageFlow(args: JsonObject): String {
    val action = (str(args, "action") ?: "create").lowercase()
    val data = ledger.loadOnce()
    val activeAccounts = data.accounts.filterNot { it.isDisabled }

    fun findAccount(id: String?, name: String?) = when {
        id != null -> activeAccounts.firstOrNull { it.id == id }
        name != null -> activeAccounts.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: activeAccounts.firstOrNull { it.name.contains(name, ignoreCase = true) }
        else -> null
    }

    if (action == "delete") {
        val id = str(args, "id") ?: throw IllegalArgumentException("删除流水必须提供 id")
        val existing = data.flows.firstOrNull { it.id == id }
            ?: return actionableError("FLOW_NOT_FOUND", "未找到该资金流水")
        val desc = "${existing.kind.label} ¥${Money.format(existing.amount)}" + (existing.note?.let { " · $it" } ?: "")
        return dispatchWrite(
            scope = "assets",
            domain = UndoDomain.ASSETS,
            riskTier = ToolRiskTier.DESTRUCTIVE,
            kind = "delete_flow",
            title = "删除资金流水",
            summary = desc,
            fields = linkedMapOf("将删除" to desc),
        ) {
            ledger.deleteFlow(id)
            ActionApplyResult.Applied("已删除流水：$desc")
        }
    }

    val existing = if (action == "update") {
        val id = str(args, "id") ?: throw IllegalArgumentException("修改流水必须提供 id")
        data.flows.firstOrNull { it.id == id } ?: return actionableError("FLOW_NOT_FOUND", "未找到该资金流水")
    } else null

    val flowKind = if ("kind" in args || existing == null) {
        val kindStr = (str(args, "kind") ?: throw IllegalArgumentException("kind 必填")).uppercase()
        runCatching { FlowKind.valueOf(kindStr) }.getOrNull()
            ?.takeUnless { it.isBill }
            ?: throw IllegalArgumentException("无效的非账单流水类型：$kindStr")
    } else existing.kind
    val amountCents = if ("amountYuan" in args || existing == null) {
        val amountRaw = (str(args, "amountYuan") ?: throw IllegalArgumentException("amountYuan 必填")).removePrefix("¥").removePrefix("￥")
        Money.parse(amountRaw)?.takeIf { it > 0 } ?: throw IllegalArgumentException("金额必须大于 0")
    } else existing.amount
    val feeCents = if ("feeYuan" in args) {
        str(args, "feeYuan")?.removePrefix("¥")?.removePrefix("￥")?.let {
            Money.parse(it)?.takeIf { v -> v >= 0 } ?: throw IllegalArgumentException("手续费必须为非负数字")
        } ?: 0L
    } else existing?.fee ?: 0L
    val feeOn = when (str(args, "feeOn")?.lowercase()) {
        "from" -> FeeOn.FROM
        "to" -> FeeOn.TO
        else -> existing?.feeOn ?: flowKind.defaultFeeOn
    }
    val hasFrom = "fromAccountId" in args || "fromAccountName" in args
    val hasTo = "toAccountId" in args || "toAccountName" in args
    val fromAcc = if (hasFrom) findAccount(str(args, "fromAccountId"), str(args, "fromAccountName"))
    else existing?.fromAccountId?.let { id -> data.accountById[id] }
    val toAcc = if (hasTo) findAccount(str(args, "toAccountId"), str(args, "toAccountName"))
    else existing?.toAccountId?.let { id -> data.accountById[id] }
    if ((str(args, "fromAccountId") != null || str(args, "fromAccountName") != null) && fromAcc == null) {
        return actionableError("ACCOUNT_NOT_FOUND", "未找到转出账户", activeAccounts.map { "${it.name}(id=${it.id})" })
    }
    if ((str(args, "toAccountId") != null || str(args, "toAccountName") != null) && toAcc == null) {
        return actionableError("ACCOUNT_NOT_FOUND", "未找到转入账户", activeAccounts.map { "${it.name}(id=${it.id})" })
    }
    val oldDate = existing?.let { Instant.ofEpochMilli(it.at).atZone(AppClock.clock.zone).toLocalDate() }
    val date = str(args, "date")?.let(::strictDate) ?: oldDate ?: AppClock.today()
    val note = if ("note" in args) str(args, "note")?.take(200) else existing?.note

    val summary = buildString {
        append("${flowKind.label} ¥${Money.format(amountCents)}")
        if (fromAcc != null && toAcc != null) append(" · ${fromAcc.name} → ${toAcc.name}")
        else if (fromAcc != null) append(" · ${fromAcc.name}")
        else if (toAcc != null) append(" · ${toAcc.name}")
    }
    val fields = linkedMapOf(
        "类型" to flowKind.label,
        "金额" to "¥${Money.format(amountCents)}",
        "日期" to date.toString(),
    )
    fromAcc?.let { fields["转出账户"] = it.name }
    toAcc?.let { fields["转入账户"] = it.name }
    if (feeCents > 0) fields["手续费"] = "¥${Money.format(feeCents)}"
    if (note != null) fields["备注"] = note

    return dispatchWrite(
        scope = "assets",
        domain = UndoDomain.ASSETS,
        riskTier = ToolRiskTier.MEDIUM_WRITE,
        kind = if (existing == null) "create_flow" else "update_flow",
        title = if (existing == null) "记录${flowKind.label}" else "修改${flowKind.label}",
        summary = summary,
        fields = fields,
    ) {
        val now = AppClock.millis()
        val at = Bills.at(date, now, now, AppClock.clock.zone)
        val flow = MoneyFlow(
            id = existing?.id ?: newId(),
            kind = flowKind,
            fromAccountId = fromAcc?.id,
            toAccountId = toAcc?.id,
            amount = amountCents,
            fee = feeCents,
            feeOn = feeOn,
            at = at,
            note = note,
            createdAt = existing?.createdAt ?: now,
        )
        ledger.saveFlow(flow)
        val src = (toAcc ?: fromAcc)?.let { AssistantSource("account", it.id, it.name, summary) }
        ActionApplyResult.Applied("已保存$summary", src)
    }
}

private suspend fun AssistantTools.recordValuationOrStocktake(args: JsonObject): String {
    val mode = (str(args, "mode") ?: "valuation").lowercase()
    val data = ledger.loadOnce()
    val active = data.accounts.filterNot { it.isDisabled }

    fun findAcc(id: String?, name: String?) = when {
        id != null -> active.firstOrNull { it.id == id }
        name != null -> active.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: active.firstOrNull { it.name.contains(name, ignoreCase = true) }
        else -> null
    }

    return when (mode) {
        "valuation" -> {
            val acc = findAcc(str(args, "accountId"), str(args, "accountName"))
                ?: return actionableError("ACCOUNT_NOT_FOUND", "未找到目标账户", active.map { "${it.name}(id=${it.id})" })
            val rawVal = (str(args, "balanceYuan") ?: throw IllegalArgumentException("balanceYuan 必填")).removePrefix("¥").removePrefix("￥")
            val cents = Money.parse(rawVal)?.takeIf { it >= 0 } ?: throw IllegalArgumentException("余额必须为非负数字")
            val date = str(args, "date")?.let(::strictDate) ?: AppClock.today()
            val note = str(args, "note")?.take(200)
            val oldDisplay = data.toDisplay(acc.id, data.currentBalance(acc.id))
            val summary = "${acc.name}：¥${Money.format(oldDisplay)} → ¥${Money.format(cents)}"
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "add_valuation",
                title = "更新账户余额",
                summary = summary,
                fields = linkedMapOf(
                    "账户" to acc.name,
                    "原余额" to "¥${Money.format(oldDisplay)}",
                    "新余额" to "¥${Money.format(cents)}",
                    "日期" to date.toString(),
                ),
                diffBefore = "${acc.name} ¥${Money.format(oldDisplay)}",
                diffAfter = "${acc.name} ¥${Money.format(cents)}",
            ) {
                val now = AppClock.millis()
                val at = Bills.at(date, now, now, AppClock.clock.zone)
                ledger.addValuation(acc.id, at, cents, note)
                ActionApplyResult.Applied("已更新$summary", AssistantSource("account", acc.id, acc.name, "¥${Money.format(cents)}"))
            }
        }
        "stocktake" -> {
            val rawEntries = objList(args, "entries")
            require(rawEntries.isNotEmpty()) { "stocktake 必须提供至少一条 entries" }
            val resolved = mutableListOf<Pair<com.assetboard.data.Account, Long>>()
            val seenAccountIds = mutableSetOf<String>()
            for (e in rawEntries) {
                val acc = findAcc(str(e, "accountId"), str(e, "accountName"))
                    ?: return actionableError("ACCOUNT_NOT_FOUND", "盘点项中有未找到的账户：${str(e, "accountName") ?: str(e, "accountId")}", active.map { "${it.name}(id=${it.id})" })
                if (!seenAccountIds.add(acc.id)) {
                    throw IllegalArgumentException("盘点列表中存在重复账户：${acc.name}")
                }
                val rawVal = (str(e, "balanceYuan") ?: throw IllegalArgumentException("缺少 balanceYuan")).removePrefix("¥").removePrefix("￥")
                val cents = Money.parse(rawVal)?.takeIf { it >= 0 } ?: throw IllegalArgumentException("金额无效：$rawVal")
                resolved += acc to cents
            }
            val date = str(args, "date")?.let(::strictDate) ?: AppClock.today()
            val note = str(args, "note")?.take(200)
            val fields = linkedMapOf<String, String>()
            fields["盘点日期"] = date.toString()
            resolved.forEach { (acc, cents) ->
                val old = data.toDisplay(acc.id, data.currentBalance(acc.id))
                fields[acc.name] = "¥${Money.format(old)} → ¥${Money.format(cents)}"
            }
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "stocktake",
                title = "提交资产盘点（${resolved.size} 个账户）",
                summary = "$date 盘点 ${resolved.size} 个账户",
                fields = fields,
                itemCount = resolved.size,
            ) {
                val now = AppClock.millis()
                val at = Bills.at(date, now, now, AppClock.clock.zone)
                ledger.createSnapshot(at, resolved.map { StocktakeEntry(it.first.id, it.second) }, note)
                ActionApplyResult.Applied(
                    "已完成 $date 资产盘点（${resolved.size} 个账户）",
                    AssistantSource("assets", "overview", "资产总览"),
                )
            }
        }
        "delete_valuation" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("必须提供估值 id")
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_valuation",
                title = "删除账户估值",
                summary = "删除估值记录",
                fields = linkedMapOf("估值 ID" to id),
            ) {
                ledger.deleteValuation(id)
                ActionApplyResult.Applied("已删除该条估值记录")
            }
        }
        "delete_snapshot" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("必须提供盘点 snapshotId")
            val snap = data.snapshots.firstOrNull { it.id == id }
                ?: return actionableError("SNAPSHOT_NOT_FOUND", "未找到该盘点快照")
            val d = Instant.ofEpochMilli(snap.at).atZone(AppClock.clock.zone).toLocalDate()
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_snapshot",
                title = "删除盘点快照",
                summary = "删除 $d 盘点记录",
                fields = linkedMapOf("盘点日期" to d.toString(), "备注" to snap.note.orEmpty()),
            ) {
                ledger.deleteSnapshot(id)
                ActionApplyResult.Applied("已删除 $d 盘点记录")
            }
        }
        else -> actionableError("INVALID_MODE", "不支持的模式：$mode")
    }
}

private suspend fun AssistantTools.manageAccountAndGroup(args: JsonObject): String {
    val action = (str(args, "action") ?: throw IllegalArgumentException("action 必填")).lowercase()
    val data = ledger.loadOnce()

    fun findGroup(id: String?, name: String?) = when {
        id != null -> data.groups.firstOrNull { it.id == id }
        name != null -> data.groups.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: data.groups.firstOrNull { it.name.contains(name, ignoreCase = true) }
        else -> null
    }

    return when (action) {
        "create_group" -> {
            val name = str(args, "name") ?: throw IllegalArgumentException("分组名称必填")
            val isLiab = bool(args, "isLiability") ?: false
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "create_group",
                title = "新建账户分组",
                summary = "$name（${if (isLiab) "负债" else "资产"}）",
                fields = linkedMapOf("分组名称" to name, "属性" to if (isLiab) "负债" else "资产"),
            ) {
                ledger.createGroup(name, isLiab, colorIndex = data.groups.size % 8)
                ActionApplyResult.Applied("已新建账户分组「$name」")
            }
        }
        "update_group" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("分组 id 必填")
            val g = data.groups.firstOrNull { it.id == id } ?: return actionableError("GROUP_NOT_FOUND", "未找到该分组", data.groups.map { "${it.name}(id=${it.id})" })
            val name = str(args, "name") ?: g.name
            val isLiab = bool(args, "isLiability") ?: g.isLiability
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "update_group",
                title = "修改账户分组",
                summary = "${g.name} → $name",
                fields = linkedMapOf("原名称" to g.name, "新名称" to name),
            ) {
                ledger.updateGroup(id, name, isLiab, g.colorIndex)
                ActionApplyResult.Applied("已更新账户分组「$name」")
            }
        }
        "delete_group" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("分组 id 必填")
            val g = data.groups.firstOrNull { it.id == id } ?: return actionableError("GROUP_NOT_FOUND", "未找到该分组")
            val moveTo = str(args, "moveToGroupId")
            val count = data.accounts.count { it.groupId == id }
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_group",
                title = "删除账户分组",
                summary = "删除「${g.name}」" + if (count > 0) "（含 $count 个账户）" else "",
                fields = linkedMapOf("分组" to g.name, "关联账户数" to count.toString()),
            ) {
                if (count == 0) ledger.deleteGroup(id) else ledger.deleteGroupWithAccounts(id, moveTo)
                ActionApplyResult.Applied("已删除账户分组「${g.name}」")
            }
        }
        "create_account" -> {
            val name = str(args, "name") ?: throw IllegalArgumentException("账户名称必填")
            val group = findGroup(str(args, "groupId"), str(args, "groupName"))
                ?: data.groups.firstOrNull { !it.isLiability }
                ?: return actionableError("GROUP_NOT_FOUND", "未找到所属账户分组", data.groups.map { "${it.name}(id=${it.id})" })
            val kind = if (str(args, "kind")?.equals("investment", ignoreCase = true) == true) AccountKind.INVESTMENT else AccountKind.NORMAL
            val balance = str(args, "balanceYuan")?.removePrefix("¥")?.removePrefix("￥")?.let {
                Money.parse(it)?.takeIf { v -> v >= 0 } ?: throw IllegalArgumentException("期初余额必须为非负数字")
            } ?: 0L
            val cost = str(args, "baselineCostYuan")?.removePrefix("¥")?.removePrefix("￥")?.let {
                Money.parse(it)?.takeIf { v -> v >= 0 } ?: throw IllegalArgumentException("期初成本必须为非负数字")
            }
            val date = str(args, "baselineDate")?.let(::strictDate) ?: AppClock.today()
            val include = bool(args, "includeInTotal") ?: true
            val draft = AccountDraft(
                groupId = group.id,
                name = name,
                purpose = str(args, "purpose"),
                kind = kind,
                institution = str(args, "institution"),
                includeInTotal = include,
                note = str(args, "note"),
            )
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "create_account",
                title = "新建资产账户",
                summary = "$name · ${group.name} · ¥${Money.format(balance)}",
                fields = linkedMapOf(
                    "账户名称" to name,
                    "分组" to group.name,
                    "类型" to if (kind == AccountKind.INVESTMENT) "投资账户" else "普通账户",
                    "期初金额" to "¥${Money.format(balance)}",
                    "期初日期" to date.toString(),
                ),
            ) {
                val now = AppClock.millis()
                val at = Bills.at(date, now, now, AppClock.clock.zone)
                val newId = ledger.createAccount(draft, at, balance, cost)
                ActionApplyResult.Applied("已新建账户「$name」", AssistantSource("account", newId, name, "¥${Money.format(balance)}"))
            }
        }
        "update_account" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("账户 id 必填")
            val acc = data.accountById[id] ?: return actionableError("ACCOUNT_NOT_FOUND", "未找到该账户", data.accounts.map { "${it.name}(id=${it.id})" })
            val group = findGroup(str(args, "groupId"), str(args, "groupName"))
            val draft = AccountDraft(
                groupId = group?.id ?: acc.groupId,
                name = str(args, "name") ?: acc.name,
                purpose = if ("purpose" in args) str(args, "purpose") else acc.purpose,
                kind = when (str(args, "kind")?.lowercase()) {
                    "investment" -> AccountKind.INVESTMENT
                    "normal" -> AccountKind.NORMAL
                    else -> acc.kind
                },
                institution = if ("institution" in args) str(args, "institution") else acc.institution,
                cardTail = acc.cardTail,
                code = acc.code,
                lockedUntil = acc.lockedUntil,
                includeInTotal = bool(args, "includeInTotal") ?: acc.includeInTotal,
                icon = acc.icon,
                note = if ("note" in args) str(args, "note") else acc.note,
            )
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "update_account",
                title = "编辑账户信息",
                summary = "${acc.name} → ${draft.name}",
                fields = linkedMapOf("原名称" to acc.name, "新名称" to draft.name),
            ) {
                ledger.updateAccount(id, draft)
                ActionApplyResult.Applied("已更新账户「${draft.name}」", AssistantSource("account", id, draft.name))
            }
        }
        "set_disabled" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("账户 id 必填")
            val acc = data.accountById[id] ?: return actionableError("ACCOUNT_NOT_FOUND", "未找到该账户")
            val disabled = bool(args, "disabled") ?: !acc.isDisabled
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.MEDIUM_WRITE,
                kind = "toggle_account",
                title = if (disabled) "停用账户" else "启用账户",
                summary = "${if (disabled) "停用" else "启用"}「${acc.name}」",
                fields = linkedMapOf("账户" to acc.name, "状态" to if (disabled) "停用" else "启用"),
            ) {
                ledger.setDisabled(id, disabled)
                ActionApplyResult.Applied("已${if (disabled) "停用" else "启用"}账户「${acc.name}」", AssistantSource("account", id, acc.name))
            }
        }
        "delete_account" -> {
            val id = str(args, "id") ?: throw IllegalArgumentException("账户 id 必填")
            val acc = data.accountById[id] ?: return actionableError("ACCOUNT_NOT_FOUND", "未找到该账户")
            val cascade = bool(args, "cascade") ?: true
            val bal = data.toDisplay(id, data.currentBalance(id))
            dispatchWrite(
                scope = "assets",
                domain = UndoDomain.ASSETS,
                riskTier = ToolRiskTier.DESTRUCTIVE,
                kind = "delete_account",
                title = "删除资产账户",
                summary = "删除「${acc.name}」（当前 ¥${Money.format(bal)}）",
                fields = linkedMapOf(
                    "将删除账户" to acc.name,
                    "当前金额" to "¥${Money.format(bal)}",
                    "说明" to "将同步清理该账户关联估值，双方流水会转为外部转入/转出以保留对方余额；执行后仍可在时光机一键恢复",
                ),
            ) {
                if (cascade) ledger.deleteAccountCascade(id) else ledger.deleteAccount(id)
                ActionApplyResult.Applied("已删除账户「${acc.name}」")
            }
        }
        else -> actionableError("INVALID_ACTION", "不支持的账户操作：$action")
    }
}

private suspend fun AssistantTools.setNetWorthGoal(args: JsonObject): String {
    val repo = goal ?: return actionableError("UNAVAILABLE", "目标模块不可用")
    val raw = str(args, "amountYuan")?.removePrefix("¥")?.removePrefix("￥")
    val cents = if (raw.isNullOrBlank() || raw == "0") null else Money.parse(raw)?.takeIf { it > 0 }
        ?: throw IllegalArgumentException("目标金额必须为正数（或 0 表示清除）")
    val summary = if (cents == null) "清除净资产目标" else "设为 ¥${Money.format(cents)}"
    return dispatchWrite(
        scope = "assets",
        domain = UndoDomain.ASSETS,
        riskTier = ToolRiskTier.LOW_WRITE,
        kind = "set_goal",
        title = "净资产目标",
        summary = summary,
        fields = linkedMapOf("目标金额" to if (cents == null) "清除" else "¥${Money.format(cents)}"),
    ) {
        repo.set(cents)
        ActionApplyResult.Applied("已$summary", AssistantSource("assets", "overview", "资产总览"))
    }
}

// ------------------------------------------------------------ shared schema DSL builders

internal fun objSchema(
    props: Map<String, JsonObject>,
    required: List<String> = emptyList(),
): JsonObject = buildJsonObject {
    put("type", "object")
    put("additionalProperties", false)
    put("properties", buildJsonObject { props.forEach { (k, v) -> put(k, v) } })
    put("required", JsonArray(required.map(::JsonPrimitive)))
}

internal fun strProp(desc: String, max: Int = 500, min: Int = 0): JsonObject = buildJsonObject {
    put("type", "string")
    put("description", desc)
    put("minLength", min)
    put("maxLength", max)
}

internal fun dateProp(desc: String): JsonObject = buildJsonObject {
    put("type", "string")
    put("description", desc)
    put("pattern", "^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
}

internal fun boolProp(desc: String): JsonObject = buildJsonObject {
    put("type", "boolean")
    put("description", desc)
}

internal fun intProp(desc: String, min: Int = 0, max: Int = 100_000): JsonObject = buildJsonObject {
    put("type", "integer")
    put("description", desc)
    put("minimum", min)
    put("maximum", max)
}

internal fun numProp(desc: String, min: Double = 0.0, max: Double = 100_000.0): JsonObject = buildJsonObject {
    put("type", "number")
    put("description", desc)
    put("minimum", min)
    put("maximum", max)
}

internal fun enumProp(values: List<String>, desc: String): JsonObject = buildJsonObject {
    put("type", "string")
    put("enum", JsonArray(values.map(::JsonPrimitive)))
    put("description", desc)
}

internal fun strArrayProp(desc: String, itemMax: Int = 200): JsonObject = buildJsonObject {
    put("type", "array")
    put("description", desc)
    put("items", strProp("元素", itemMax))
}
