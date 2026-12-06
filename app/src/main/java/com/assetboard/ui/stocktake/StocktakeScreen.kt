package com.assetboard.ui.stocktake

import com.assetboard.domain.AppClock
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.pressScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.assetboard.ui.components.LocalHideAmounts
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.glassBarColors
import com.assetboard.AppContainer
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.StocktakeEntry
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.CalcKeys
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.MoneyText
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.amount
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import com.assetboard.ui.components.verticalScrollWithIndicator

data class StockRow(
    val account: Account,
    val group: AccountGroup?,
    /** Value the form started from, debts positive. */
    val original: Long,
    val input: String,
    val included: Boolean,
) {
    val parsed: Long? get() = Money.parse(input)
    val changed: Boolean get() = parsed != null && parsed != original
    val isLiability: Boolean get() = group?.isLiability == true
    fun stored(display: Long) = if (isLiability) -display else display
}

data class StocktakeUi(
    val loaded: Boolean = false,
    val editing: Boolean = false,
    val at: Long = AppClock.millis(),
    val rows: List<StockRow> = emptyList(),
    val hasDraft: Boolean = false,
    val resumed: Boolean = false,
    val saving: Boolean = false,
) {
    val changedCount: Int get() = rows.count { it.changed }
    val invalidCount: Int get() = rows.count { it.parsed == null }
    val valid: Boolean get() = rows.isNotEmpty() && invalidCount == 0
    val netBefore: Long get() = rows.filter { it.included }.sumOf { it.stored(it.original) }
    val netAfter: Long get() = rows.filter { it.included }.sumOf { it.stored(it.parsed ?: it.original) }
}

data class DeleteImpact(val name: String, val before: Long, val after: Long)

@Serializable
private data class StocktakeDraft(val epoch: Long, val at: Long, val edits: Map<String, String>)

class StocktakeViewModel(private val container: AppContainer, private val snapshotId: String?) : ActionViewModel(container) {
    private val repo = container.repository
    private var formLedger: LedgerData? = null
    private val dateDrafts = mutableMapOf<String, String>()
    private val draftKey = "stocktake_draft_${container.profile.id}_${snapshotId ?: "new"}"
    private var originalAt = 0L
    private val _ui = MutableStateFlow(StocktakeUi(editing = snapshotId != null))
    val ui = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val l = repo.loadOnce()
            formLedger = l
            val draft = container.settings.string(draftKey)?.let {
                runCatching { Json.decodeFromString<StocktakeDraft>(it) }.getOrNull()
            }?.takeIf { container.gate.acceptsDraft(it.epoch, epoch.value) }
            val initial = if (snapshotId != null) loadExisting(l, snapshotId) else loadNew(l, draft?.at ?: AppClock.millis(), emptyMap())
            originalAt = initial.at
            if (draft != null && (snapshotId == null || initial.rows.isNotEmpty())) {
                dateDrafts.putAll(draft.edits.filterKeys { it in l.accountById })
                persist(initial.copy(
                    at = draft.at, resumed = true,
                    rows = initial.rows.map { row -> dateDrafts[row.account.id]?.let { row.copy(input = it) } ?: row },
                ))
            } else {
                _ui.value = initial
                clearDraft()
            }
        }
    }

    private fun sortKey(l: LedgerData, a: Account) = (l.groupById[a.groupId]?.sortOrder ?: 0) * 100_000 + a.sortOrder

    private fun loadNew(l: LedgerData, at: Long, keep: Map<String, String>): StocktakeUi {
        val rows = l.stocktakeAccounts(at).sortedBy { sortKey(l, it) }.map { a ->
            val display = l.toDisplay(a.id, l.balanceAt(a.id, at) ?: 0L)
            StockRow(a, l.groupById[a.groupId], display, keep[a.id] ?: Money.toInput(display), a.includeInTotal)
        }
        return StocktakeUi(loaded = true, editing = false, at = at, rows = rows)
    }

    private fun loadExisting(l: LedgerData, id: String): StocktakeUi {
        val snap = l.snapshots.firstOrNull { it.id == id } ?: return StocktakeUi(loaded = true, editing = true)
        val rows = l.itemsOf(id).mapNotNull { item ->
            val a = l.accountById[item.accountId] ?: return@mapNotNull null
            val v = l.valuationById[item.valuationId] ?: return@mapNotNull null
            val display = l.toDisplay(a.id, v.value)
            StockRow(a, l.groupById[a.groupId], display, Money.toInput(display), item.included)
        }.sortedBy { sortKey(l, it.account) }
        return StocktakeUi(loaded = true, editing = true, at = snap.at, rows = rows)
    }

    fun onInput(accountId: String, text: String) {
        val s = _ui.value
        if (s.saving) return
        persist(s.copy(rows = s.rows.map { if (it.account.id == accountId) it.copy(input = text) else it }))
    }

    private fun persist(s: StocktakeUi) {
        for (row in s.rows) {
            if (row.parsed == row.original) dateDrafts.remove(row.account.id)
            else dateDrafts[row.account.id] = row.input
        }
        val dirty = dateDrafts.isNotEmpty() || (s.editing && s.at != originalAt)
        _ui.value = s.copy(hasDraft = dirty, resumed = s.resumed && dirty)
        if (canWriteDraft()) {
            val draft = if (dirty) Json.encodeToString(StocktakeDraft(epoch.value, s.at, dateDrafts)) else null
            container.settings.putString(draftKey, draft)
        }
    }

    private fun clearDraft() {
        dateDrafts.clear()
        if (canWriteDraft()) container.settings.putString(draftKey, null)
    }

    private fun canWriteDraft() = !container.gate.frozen.value && container.gate.epochNow() == epoch.value

    fun discardDraft() {
        val l = formLedger ?: return
        if (_ui.value.saving) return
        clearDraft()
        _ui.value = if (snapshotId == null) loadNew(l, AppClock.millis(), emptyMap()) else loadExisting(l, snapshotId)
        originalAt = _ui.value.at
    }

    /** A new stocktake re-reads balances at the chosen moment; rows the user already edited keep their input. */
    fun setDate(at: Long) {
        val s = _ui.value
        if (s.saving) return
        if (s.editing) {
            persist(s.copy(at = at))
            return
        }
        val l = formLedger ?: return
        persist(loadNew(l, at, dateDrafts).copy(resumed = s.resumed))
    }

    fun save(onDone: (String) -> Unit) {
        val s = _ui.value
        if (!s.valid || s.saving) return
        val entries = s.rows.map { StocktakeEntry(it.account.id, requireNotNull(it.parsed)) }
        _ui.value = s.copy(saving = true)
        action(onFailure = { _ui.update { it.copy(saving = false) } }) {
            val savedId = if (snapshotId == null) repo.createSnapshot(s.at, entries) else {
                repo.updateSnapshot(snapshotId, s.at, entries)
                snapshotId
            }
            clearDraft()
            _ui.update { it.copy(hasDraft = false, resumed = false, saving = false) }
            onDone(savedId)
        }
    }

    fun deleteImpact(): List<DeleteImpact> {
        val id = snapshotId ?: return emptyList()
        val l = repo.ledger.value ?: return emptyList()
        val after = l.withoutSnapshot(id)
        return l.itemsOf(id).mapNotNull { item ->
            val a = l.accountById[item.accountId] ?: return@mapNotNull null
            val b = l.toDisplay(a.id, l.currentBalance(a.id))
            val c = l.toDisplay(a.id, after.currentBalance(a.id))
            if (b != c) DeleteImpact(a.name, b, c) else null
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = snapshotId ?: return
        action(onSuccess = { clearDraft(); onDone() }) { repo.deleteSnapshot(id) }
    }
}

@Composable
fun StocktakeScreen(snapshotId: String?, onBack: () -> Unit, onSaved: (String) -> Unit = { onBack() }) {
    val container = LocalContainer.current
    val vm: StocktakeViewModel = viewModel(key = "stocktake-$snapshotId") { StocktakeViewModel(container, snapshotId) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val invalid = ui.rows.firstOrNull { it.parsed == null }
    val invalidField = remember { FocusRequester() }
    val invalidBounds = remember { BringIntoViewRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    ErrorDialog(error) { vm.error.value = null }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (ui.editing) "编辑盘点" else "盘点") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                actions = {
                    if (ui.editing) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "删除这次盘点") }
                },
                colors = glassBarColors(),
            )
        },
        bottomBar = {
            if (ui.loaded && ui.rows.isNotEmpty()) {
                val saveSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.35f to MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                1f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                            ),
                        ),
                ) {
                    Button(
                        onClick = {
                            if (invalid == null) vm.save(onSaved) else {
                                invalidField.requestFocus()
                                keyboard?.show()
                                scope.launch { invalidBounds.bringIntoView() }
                            }
                        },
                        enabled = !ui.saving,
                        interactionSource = saveSource,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .heightIn(min = 48.dp)
                            .pressScale(saveSource, 0.98f),
                    ) {
                        Text(
                            when {
                                ui.saving -> "正在保存…"
                                invalid != null -> "检查「${invalid.account.name}」的金额"
                                ui.changedCount == 0 -> "确认无变化，保存"
                                else -> "保存盘点 · 改了 ${ui.changedCount} 项"
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        if (!ui.loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@GlassScaffold
        }
        if (ui.rows.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("没有可盘点的账户", style = MaterialTheme.typography.titleMedium)
                    if (!ui.editing) {
                        Text("${Dates.date(ui.at)} 没有符合条件的账户。请选择账户期初之后的日期。",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        TextButton(onClick = { pickDate = true }) { Text("更改盘点日期") }
                        if (ui.hasDraft) TextButton(onClick = { confirmDiscard = true }) { Text("舍弃草稿") }
                    }
                }
            }
            return@GlassScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SummaryCard(ui, onPickDate = { pickDate = true })
            if (ui.hasDraft) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (ui.resumed) "已接续上次盘点草稿" else "草稿已留在本机",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { confirmDiscard = true }, enabled = !ui.saving) { Text("舍弃草稿") }
            }
            ui.rows.groupBy { it.group?.id }.forEach { (_, rows) ->
                GroupBlock(rows, onInput = vm::onInput, fieldModifier = { row ->
                    if (row.account.id == invalid?.account?.id) Modifier.focusRequester(invalidField).bringIntoViewRequester(invalidBounds)
                    else Modifier
                })
            }
        }
    }

    if (pickDate) {
        DatePickDialog(
            initial = Dates.localDate(ui.at),
            onDismiss = { pickDate = false },
            onPick = { d ->
                pickDate = false
                vm.setDate(Dates.pickedAt(d))
            },
            maxDate = AppClock.today(),
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(title = "舍弃这份草稿？", text = "这次尚未保存的输入会清除。", confirmLabel = "舍弃",
            onConfirm = { confirmDiscard = false; vm.discardDraft() }, onDismiss = { confirmDiscard = false })
    }
    if (confirmDelete) {
        val impact = vm.deleteImpact()
        val text = buildString {
            append("净值曲线会少一个点，这次盘点写入的记录一并删除。")
            if (impact.isEmpty()) append("\n\n各账户当前余额不受影响。")
            else {
                append("\n\n以下账户的当前余额会变化：")
                impact.forEach { append("\n· ${it.name}：${amount(Money.format(it.before))} → ${amount(Money.format(it.after))}") }
            }
        }
        ConfirmDialog(
            title = "删除这次盘点？",
            text = text,
            confirmLabel = "删除",
            destructive = true,
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun SummaryCard(ui: StocktakeUi, onPickDate: () -> Unit) {
    val extra = AppTheme.extra
    val diff = ui.netAfter - ui.netBefore
    SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("盘点时间", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            AssistChip(
                onClick = onPickDate,
                label = { Text(if (Dates.daysBetween(ui.at, AppClock.millis()) == 0L) "今天 ${Dates.time(ui.at)}" else Dates.date(ui.at)) },
                leadingIcon = { Icon(Icons.Default.CalendarMonth, null, Modifier.padding(start = 2.dp)) },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("净资产", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ui.valid) {
            MoneyText(ui.netAfter, style = MaterialTheme.typography.headlineMedium)
        } else {
            Text("待核对", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs), modifier = Modifier.padding(top = AppTheme.spacing.xs)) {
            Text(
                if (ui.editing) "原 " + amount(Money.format(ui.netBefore)) else "盘点前 " + amount(Money.format(ui.netBefore)),
                style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (ui.valid && diff != 0L) {
                Pill(amount(Money.format(diff, signed = true)), extra.signed(diff))
            }
        }
        if (!ui.editing && Dates.daysBetween(ui.at, AppClock.millis()) > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "正在补录历史盘点：预填的是当天的余额。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun GroupBlock(rows: List<StockRow>, onInput: (String, String) -> Unit, fieldModifier: (StockRow) -> Modifier) {
    val extra = AppTheme.extra
    val group = rows.first().group
    SectionCard {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(extra.group(group?.colorIndex ?: 0), 8.dp)
            Spacer(Modifier.width(8.dp))
            Text(group?.name ?: "", style = MaterialTheme.typography.titleSmall)
            if (group?.isLiability == true) {
                Spacer(Modifier.width(6.dp))
                Text("填欠款金额", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        rows.forEachIndexed { i, r ->
            if (i > 0) RowDivider(startIndent = 62.dp)
            StockRowItem(r, onInput, fieldModifier(r))
        }
    }
}

@Composable
private fun StockRowItem(r: StockRow, onInput: (String, String) -> Unit, fieldModifier: Modifier) {
    val extra = AppTheme.extra
    val focus = LocalFocusManager.current
    val cs = MaterialTheme.colorScheme
    val invalid = r.parsed == null
    val hidden = LocalHideAmounts.current
    // The + − × ÷ keys show under the field being typed in.
    var focused by remember { mutableStateOf(false) }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(if (r.changed) cs.primary.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val stacked = maxWidth / LocalDensity.current.fontScale < 310.dp
        val identity: @Composable (Modifier) -> Unit = { modifier ->
            Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
                AccountAvatar(r.account, extra.group(r.group?.colorIndex ?: 0), muted = !r.included, size = 34.dp)
                Column(Modifier.weight(1f)) {
                    Text(r.account.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = if (r.changed) "原 " + amount(Money.format(r.original)) else r.account.purpose.orEmpty()
                    if (sub.isNotEmpty() || !r.included) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            sub,
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!r.included) Pill("不计入", cs.onSurfaceVariant)
                    }
                }
            }
        }
        val editor: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, horizontalAlignment = Alignment.End) {
                BasicTextField(
                    value = r.input,
                    onValueChange = { onInput(r.account.id, it) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.merge(NumberStyle).copy(color = cs.onSurface, textAlign = TextAlign.End),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                    modifier = fieldModifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "${r.account.name}金额" }
                        .onFocusChanged { focused = it.isFocused }
                        .clip(MaterialTheme.shapes.small)
                        .background(if (focused || r.changed) cs.primary.copy(alpha = 0.08f) else cs.onSurface.copy(alpha = 0.06f))
                        .border(1.dp, if (invalid) cs.error else if (r.changed || focused) cs.primary else cs.outlineVariant.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                        .padding(horizontal = AppTheme.spacing.md),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { inner() }
                    },
                )
                if (r.changed) {
                    val d = r.stored(r.parsed!!) - r.stored(r.original)
                    Text(
                        amount(Money.format(d, signed = true)),
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = extra.signed(d),
                        modifier = Modifier.padding(top = 3.dp, end = 4.dp),
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            if (stacked) {
                identity(Modifier.fillMaxWidth())
                Spacer(Modifier.height(AppTheme.spacing.sm))
                editor(Modifier.fillMaxWidth())
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
                    identity(Modifier.weight(1f))
                    editor(Modifier.width(144.dp))
                }
            }
            if (focused) CalcKeys(r.input, { onInput(r.account.id, it) }, Modifier.align(Alignment.End).padding(top = 6.dp))
            if (invalid && !(focused && Money.isExpression(r.input))) {
                Text("请输入有效金额或算式", style = MaterialTheme.typography.labelMedium, color = cs.error,
                    modifier = Modifier.align(Alignment.End).padding(top = 4.dp))
            }
        }
    }
}
