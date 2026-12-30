package com.assetboard.ui.stocktake

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.StocktakeEntry
import com.assetboard.domain.AppClock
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
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GroupAvatar
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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
    val note: String = "",
    val rows: List<StockRow> = emptyList(),
    val backfillable: List<Account> = emptyList(),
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
private data class StocktakeDraft(val epoch: Long, val at: Long, val edits: Map<String, String>, val note: String = "")

private val DraftJson = Json { ignoreUnknownKeys = true }

class StocktakeViewModel(private val container: AppContainer, private val snapshotId: String?) : ActionViewModel(container) {
    private val repo = container.repository
    private var formLedger: LedgerData? = null
    private val dateDrafts = mutableMapOf<String, String>()
    private val backfilledIds = mutableSetOf<String>()
    private val draftKey = "stocktake_draft_${container.profile.id}_${snapshotId ?: "new"}"
    private var originalAt = 0L
    private var originalNote = ""
    private val _ui = MutableStateFlow(StocktakeUi(editing = snapshotId != null))
    val ui = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val l = repo.loadOnce()
            formLedger = l
            val draft = container.settings.string(draftKey)?.let {
                runCatching { DraftJson.decodeFromString<StocktakeDraft>(it) }.getOrNull()
            }?.takeIf { container.gate.acceptsDraft(it.epoch, epoch.value) }
            val initial = if (snapshotId != null) loadExisting(l, snapshotId) else loadNew(l, draft?.at ?: AppClock.millis(), emptyMap())
            originalAt = initial.at
            originalNote = initial.note
            if (draft != null && (snapshotId == null || initial.rows.isNotEmpty())) {
                dateDrafts.putAll(draft.edits.filterKeys { it in l.accountById })
                persist(
                    initial.copy(
                        at = draft.at,
                        note = draft.note.ifEmpty { initial.note },
                        resumed = true,
                        rows = initial.rows.map { row -> dateDrafts[row.account.id]?.let { row.copy(input = it) } ?: row },
                    ),
                )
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
        val items = l.itemsOf(id)
        val includedIds = items.mapTo(HashSet()) { it.accountId }
        val rows = items.mapNotNull { item ->
            val a = l.accountById[item.accountId] ?: return@mapNotNull null
            val v = l.valuationById[item.valuationId] ?: return@mapNotNull null
            val display = l.toDisplay(a.id, v.value)
            StockRow(a, l.groupById[a.groupId], display, Money.toInput(display), item.included)
        }.sortedBy { sortKey(l, it.account) }
        val candidates = l.stocktakeAccounts(snap.at)
            .filter { it.id !in includedIds }
            .sortedBy { sortKey(l, it) }
        return StocktakeUi(loaded = true, editing = true, at = snap.at, note = snap.note.orEmpty(), rows = rows, backfillable = candidates)
    }

    fun backfillMissingAccounts() {
        val l = formLedger ?: return
        val s = _ui.value
        if (!s.editing || s.saving || s.backfillable.isEmpty()) return
        val added = s.backfillable.map { a ->
            backfilledIds += a.id
            val display = l.toDisplay(a.id, l.balanceAt(a.id, s.at) ?: 0L)
            StockRow(a, l.groupById[a.groupId], display, Money.toInput(display), a.includeInTotal && !a.isDisabled)
        }
        val merged = (s.rows + added).sortedBy { sortKey(l, it.account) }
        persist(s.copy(rows = merged, backfillable = emptyList()))
    }

    fun onInput(accountId: String, text: String) {
        val s = _ui.value
        if (s.saving) return
        persist(s.copy(rows = s.rows.map { if (it.account.id == accountId) it.copy(input = text) else it }))
    }

    fun onNote(text: String) {
        val s = _ui.value
        if (s.saving) return
        persist(s.copy(note = text.take(120)))
    }

    private fun persist(s: StocktakeUi) {
        for (row in s.rows) {
            if (row.parsed == row.original && row.account.id !in backfilledIds) dateDrafts.remove(row.account.id)
            else dateDrafts[row.account.id] = row.input
        }
        val noteChanged = s.note.trim() != originalNote.trim()
        val dirty = dateDrafts.isNotEmpty() || noteChanged || backfilledIds.isNotEmpty() || (s.editing && s.at != originalAt)
        _ui.value = s.copy(hasDraft = dirty, resumed = s.resumed && dirty)
        if (canWriteDraft()) {
            val draft = if (dirty) Json.encodeToString(StocktakeDraft(epoch.value, s.at, dateDrafts, s.note)) else null
            container.settings.putString(draftKey, draft)
        }
    }

    private fun clearDraft() {
        dateDrafts.clear()
        backfilledIds.clear()
        if (canWriteDraft()) container.settings.putString(draftKey, null)
    }

    private fun canWriteDraft() = !container.gate.frozen.value && container.gate.epochNow() == epoch.value

    fun discardDraft() {
        val l = formLedger ?: return
        if (_ui.value.saving) return
        clearDraft()
        _ui.value = if (snapshotId == null) loadNew(l, AppClock.millis(), emptyMap()) else loadExisting(l, snapshotId)
        originalAt = _ui.value.at
        originalNote = _ui.value.note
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
        persist(loadNew(l, at, dateDrafts).copy(note = s.note, resumed = s.resumed))
    }

    fun save(onDone: (String) -> Unit) {
        val s = _ui.value
        if (!s.valid || s.saving) return
        val entries = s.rows.map { StocktakeEntry(it.account.id, requireNotNull(it.parsed)) }
        val cleanNote = s.note.trim().ifEmpty { null }
        _ui.value = s.copy(saving = true)
        action(onFailure = { _ui.update { it.copy(saving = false) } }) {
            val savedId = if (snapshotId == null) repo.createSnapshot(s.at, entries, cleanNote) else {
                repo.updateSnapshot(snapshotId, s.at, entries, cleanNote)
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
        action(onSuccess = { clearDraft(); onDone() }) {
            val deleted = repo.deleteSnapshot(id)
            if (deleted != null) repo.offerSnapshotUndo(deleted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StocktakeScreen(snapshotId: String?, onBack: () -> Unit, onSaved: (String) -> Unit = { onBack() }) {
    val container = LocalContainer.current
    val vm: StocktakeViewModel = viewModel(key = "stocktake-$snapshotId") { StocktakeViewModel(container, snapshotId) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val groupIcons by container.settings.groupIcons.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val invalid = ui.rows.firstOrNull { it.parsed == null }
    val invalidField = remember { FocusRequester() }
    val invalidBounds = remember { BringIntoViewRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var editingNote by rememberSaveable { mutableStateOf(false) }
    var onlyChanged by rememberSaveable { mutableStateOf(false) }
    var foldUnchangedGroups by rememberSaveable { mutableStateOf(false) }
    var manuallyOpenedGroups by rememberSaveable { mutableStateOf(listOf<String>()) }
    ErrorDialog(error) { vm.error.value = null }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            if (ui.editing) "编辑盘点" else "盘点",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (ui.loaded && ui.rows.isNotEmpty()) {
                            Text(
                                "${ui.rows.size} 个账户",
                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.10f))
                                    .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.34f else 0.22f), RoundedCornerShape(50))
                                    .padding(horizontal = 8.5.dp, vertical = 2.5.dp),
                            )
                        }
                    }
                },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack) },
                actions = {
                    if (ui.loaded && ui.rows.isNotEmpty()) {
                        HeaderAction(
                            icon = Icons.Outlined.EditNote,
                            description = if (ui.note.isNotBlank()) "盘点备注：${ui.note.trim()}" else "盘点备注",
                            onClick = { editingNote = true },
                            tint = if (ui.note.isNotBlank()) cs.primary else cs.onSurface,
                        )
                    }
                    if (ui.editing) {
                        HeaderAction(
                            icon = Icons.Outlined.Delete,
                            description = "删除这次盘点",
                            onClick = { confirmDelete = true },
                            tint = cs.error,
                        )
                    }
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
                                0.35f to cs.background.copy(alpha = 0.80f),
                                1f to cs.background.copy(alpha = 0.95f),
                            ),
                        ),
                ) {
                    Button(
                        onClick = {
                            if (invalid == null) {
                                vm.save(onSaved)
                            } else {
                                invalidField.requestFocus()
                                keyboard?.show()
                                scope.launch { invalidBounds.bringIntoView() }
                            }
                        },
                        enabled = !ui.saving,
                        interactionSource = saveSource,
                        shape = RoundedCornerShape(50),
                        colors = if (invalid != null) {
                            ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                        } else {
                            ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .heightIn(min = 48.dp)
                            .pressScale(saveSource, 0.98f),
                    ) {
                        Icon(
                            if (invalid != null) Icons.Outlined.WarningAmber else Icons.Outlined.Check,
                            null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                ui.saving -> "正在保存…"
                                invalid != null -> "检查「${invalid.account.name}」的金额"
                                ui.changedCount == 0 -> "确认无变化，保存"
                                else -> "保存盘点 · 改了 ${ui.changedCount} 项"
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                SectionCard(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp)) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val badgeShape = RoundedCornerShape(18.dp)
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(badgeShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            cs.primary.copy(alpha = if (dark) 0.28f else 0.18f),
                                            cs.primary.copy(alpha = if (dark) 0.12f else 0.07f),
                                        ),
                                    ),
                                )
                                .border(0.75.dp, cs.primary.copy(alpha = 0.30f), badgeShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Checklist, null, tint = cs.primary, modifier = Modifier.size(28.dp))
                        }
                        Text("没有可盘点的账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (!ui.editing) {
                            Text(
                                "${Dates.date(ui.at)} 没有符合条件的账户。请选择账户期初之后的日期。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            PrimaryActionButton(Icons.Default.CalendarMonth, "更改盘点日期", { pickDate = true })
                            if (ui.hasDraft) {
                                val discardSource = remember { MutableInteractionSource() }
                                Box(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .pressScale(discardSource, 0.96f)
                                        .clip(RoundedCornerShape(50))
                                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50))
                                        .clickable(
                                            interactionSource = discardSource,
                                            indication = LocalIndication.current,
                                            role = Role.Button,
                                        ) { confirmDiscard = true }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("舍弃草稿", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            return@GlassScaffold
        }
        val grouped = remember(ui.rows, onlyChanged) {
            val base = if (onlyChanged) ui.rows.filter { it.changed || it.parsed == null } else ui.rows
            base.groupBy { it.group?.id }.values.toList()
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 4.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StocktakeHeroStrip(ui, onPickDate = { pickDate = true })
            val showGroupFold = ui.rows.map { it.group?.id }.distinct().size > 1
            if (ui.note.isNotBlank() || ui.rows.size > 4 || showGroupFold || ui.changedCount > 0 || onlyChanged || foldUnchangedGroups) {
                StocktakeControlChips(
                    note = ui.note,
                    onlyChanged = onlyChanged,
                    foldUnchanged = foldUnchangedGroups,
                    changedCount = ui.changedCount,
                    showGroupFold = showGroupFold,
                    onEditNote = { editingNote = true },
                    onToggleOnlyChanged = { onlyChanged = !onlyChanged },
                    onToggleFoldUnchanged = {
                        foldUnchangedGroups = !foldUnchangedGroups
                        if (!foldUnchangedGroups) manuallyOpenedGroups = emptyList()
                    },
                )
            }
            if (ui.editing && ui.backfillable.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.secondary.copy(alpha = if (dark) 0.14f else 0.08f))
                        .border(0.65.dp, cs.secondary.copy(alpha = if (dark) 0.28f else 0.18f), RoundedCornerShape(12.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "有 ${ui.backfillable.size} 个账户期初已早于本次盘点",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = vm::backfillMissingAccounts,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 32.dp),
                    ) {
                        Text("补入本次盘点", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            AnimatedVisibility(
                visible = ui.hasDraft,
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                DraftStrip(resumed = ui.resumed, saving = ui.saving, onDiscard = { confirmDiscard = true })
            }
            if (grouped.isEmpty() && onlyChanged) {
                SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp)) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("还没有修改任何账户金额", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        TextButton(onClick = { onlyChanged = false }) { Text("显示全部账户") }
                    }
                }
            } else {
                // Distinct card per account group, with spaced inset account rows inside each group.
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    grouped.forEach { rows ->
                        val gid = rows.first().group?.id ?: "__default__"
                        val hasGroupChanges = rows.any { it.changed || it.parsed == null }
                        val folded = foldUnchangedGroups && !onlyChanged && !hasGroupChanges && gid !in manuallyOpenedGroups
                        SectionCard(contentPadding = PaddingValues(0.dp)) {
                            GroupSection(
                                rows = rows,
                                groupIcons = groupIcons,
                                folded = folded,
                                canToggleFold = foldUnchangedGroups && !onlyChanged && !hasGroupChanges,
                                onToggleFold = {
                                    manuallyOpenedGroups =
                                        if (gid in manuallyOpenedGroups) manuallyOpenedGroups - gid else manuallyOpenedGroups + gid
                                },
                                onInput = vm::onInput,
                                fieldModifier = { row ->
                                    if (row.account.id == invalid?.account?.id) {
                                        Modifier.focusRequester(invalidField).bringIntoViewRequester(invalidBounds)
                                    } else {
                                        Modifier
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (editingNote) {
        var noteDraft by rememberSaveable(ui.note) { mutableStateOf(ui.note) }
        AlertDialog(
            onDismissRequest = { editingNote = false },
            title = { Text("盘点备注") },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(120) },
                    label = { Text("备注（可选）") },
                    placeholder = { Text("如 月末发薪盘点、年终奖落袋") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.onNote(noteDraft); editingNote = false }) { Text("确定") }
            },
            dismissButton = {
                Row {
                    if (noteDraft.isNotBlank()) {
                        TextButton(onClick = { vm.onNote(""); editingNote = false }) {
                            Text("清空", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { editingNote = false }) { Text("取消") }
                }
            },
        )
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
        ConfirmDialog(
            title = "舍弃这份草稿？",
            text = "这次尚未保存的输入会清除。",
            confirmLabel = "舍弃",
            destructive = true,
            onConfirm = { confirmDiscard = false; vm.discardDraft() },
            onDismiss = { confirmDiscard = false },
        )
    }
    if (confirmDelete) {
        DeleteStocktakeSheet(
            impact = remember(confirmDelete) { vm.deleteImpact() },
            onConfirm = {
                vm.delete {
                    confirmDelete = false
                    onBack()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/**
 * Structured Liquid Glass sheet for deleting a stocktake, aligning affected accounts' before/after
 * balances in a crisp tabular column rather than cramming `\n·` text into an AlertDialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteStocktakeSheet(
    impact: List<DeleteImpact>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val sym = if (hidden) "" else currency.symbol

    GlassSheet(onDismissRequest = onDismiss, accent = cs.error) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "删除这次盘点？",
                subtitle = "净值曲线会少一个点，这次盘点写入的记录一并删除",
                icon = Icons.Outlined.WarningAmber,
                accent = cs.error,
                onClose = dismiss,
            )

            if (impact.isEmpty()) {
                SheetGroupCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        "各账户之后已有更新记录，当前账面余额不受影响。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    "以下 ${impact.size} 个账户的当前余额会随之回退",
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
                SheetGroupCard(contentPadding = PaddingValues(0.dp)) {
                    impact.forEachIndexed { idx, row ->
                        if (idx > 0) RowDivider(startIndent = 14.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                row.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "$sym${amount(Money.format(row.before))} → $sym${amount(Money.format(row.after))}",
                                style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val cancelSource = remember { MutableInteractionSource() }
                val pillShape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                }
                val deleteSource = remember { MutableInteractionSource() }
                Button(
                    onClick = onConfirm,
                    shape = pillShape,
                    interactionSource = deleteSource,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(deleteSource, 0.96f),
                ) {
                    Text(
                        "删除",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Compact macOS frosted-glass hero card for Stocktake: net worth, live delta, before-baseline,
 * currency badge, and interactive date pill packed tightly so 10+ account rows fit right below.
 */
@Composable
private fun StocktakeHeroStrip(ui: StocktakeUi, onPickDate: () -> Unit) {
    val extra = AppTheme.extra
    val aurora = extra.aurora
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val diff = ui.netAfter - ui.netBefore
    val dateLabel = if (Dates.daysBetween(ui.at, AppClock.millis()) == 0L) "今天 ${Dates.time(ui.at)}" else Dates.date(ui.at)
    val shape = RoundedCornerShape(20.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .auroraSurface(shape, aurora, elevation = 8.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        OnAurora {
            val auroraExtra = AppTheme.extra
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "净资产",
                        style = MaterialTheme.typography.labelLarge,
                        color = auroraExtra.onHeroMuted,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        currency.code,
                        style = MaterialTheme.typography.labelSmall,
                        color = auroraExtra.onHeroMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(aurora.pane)
                            .border(0.5.dp, aurora.paneRim, RoundedCornerShape(50))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                    if (ui.valid && diff != 0L) {
                        val tone = when {
                            hidden -> auroraExtra.onHeroMuted
                            diff > 0 -> auroraExtra.onAuroraGain
                            else -> auroraExtra.onAuroraLoss
                        }
                        Text(
                            amount(Money.format(diff, signed = true)),
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = tone,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(tone.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 1.5.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    val dateSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = dateSource,
                                indication = null,
                                role = Role.Button,
                                onClick = onPickDate,
                            ),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Row(
                            Modifier
                                .pressScale(dateSource, 0.95f)
                                .clip(RoundedCornerShape(50))
                                .background(aurora.pane)
                                .border(0.65.dp, aurora.paneRim, RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.CalendarMonth, null, tint = auroraExtra.onHeroAccent, modifier = Modifier.size(14.dp))
                            Text(
                                dateLabel,
                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                fontWeight = FontWeight.Medium,
                                color = auroraExtra.onHero,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (ui.valid) {
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (!hidden) {
                                Text(
                                    currency.symbol,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = auroraExtra.onHeroMuted,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(end = 3.dp, bottom = 3.dp),
                                )
                            }
                            Text(
                                amount(Money.format(ui.netAfter)),
                                style = MaterialTheme.typography.headlineMedium.merge(NumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = auroraExtra.onHero,
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 28.sp),
                            )
                        }
                    } else {
                        Text(
                            "待核对",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = auroraExtra.onAuroraLoss,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        (if (ui.editing) "原 " else "盘点前 ") + amount(Money.format(ui.netBefore)),
                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                        color = auroraExtra.onHeroMuted,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                AnimatedVisibility(
                    visible = !ui.editing && Dates.daysBetween(ui.at, AppClock.millis()) > 0,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Text(
                        "正在补录历史盘点：预填的是当天的余额。",
                        style = MaterialTheme.typography.labelSmall,
                        color = auroraExtra.onHeroAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun StocktakeControlChips(
    note: String,
    onlyChanged: Boolean,
    foldUnchanged: Boolean,
    changedCount: Int,
    showGroupFold: Boolean,
    onEditNote: () -> Unit,
    onToggleOnlyChanged: () -> Unit,
    onToggleFoldUnchanged: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f

    @Composable
    fun ChipPill(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        label: String,
        active: Boolean,
        onClick: () -> Unit,
    ) {
        val shape = RoundedCornerShape(50)
        val bg = if (active) cs.primary.copy(alpha = if (dark) 0.20f else 0.11f) else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.045f)
        val rim = if (active) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.48f)
        val fg = if (active) cs.primary else cs.onSurfaceVariant
        Row(
            Modifier
                .clip(shape)
                .background(bg)
                .border(0.65.dp, rim, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 156.dp),
            )
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val hasNote = note.isNotBlank()
        ChipPill(
            icon = Icons.Outlined.EditNote,
            label = if (hasNote) "备注：${note.trim()}" else "盘点备注",
            active = hasNote,
            onClick = onEditNote,
        )
        ChipPill(
            icon = Icons.Outlined.FilterList,
            label = if (changedCount > 0) "仅看已改动 ($changedCount)" else "仅看已改动",
            active = onlyChanged,
            onClick = onToggleOnlyChanged,
        )
        if (showGroupFold) {
            ChipPill(
                icon = Icons.Outlined.UnfoldLess,
                label = "折叠未改分组",
                active = foldUnchanged,
                onClick = onToggleFoldUnchanged,
            )
        }
    }
}

@Composable
private fun DraftStrip(resumed: Boolean, saving: Boolean, onDiscard: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(cs.primary.copy(alpha = if (dark) 0.14f else 0.08f))
            .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.28f else 0.18f), RoundedCornerShape(13.dp))
            .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.EditNote, null, tint = cs.primary, modifier = Modifier.size(16.dp))
        Text(
            if (resumed) "已接续上次盘点草稿" else "草稿已留在本机",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurface,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .pressScale(source, 0.95f)
                .clip(RoundedCornerShape(50))
                .clickable(
                    enabled = !saving,
                    interactionSource = source,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onDiscard,
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "舍弃草稿",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (saving) cs.onSurfaceVariant.copy(alpha = 0.4f) else cs.primary,
            )
        }
    }
}

@Composable
private fun GroupSection(
    rows: List<StockRow>,
    groupIcons: Map<String, String>,
    folded: Boolean = false,
    canToggleFold: Boolean = false,
    onToggleFold: () -> Unit = {},
    onInput: (String, String) -> Unit,
    fieldModifier: (StockRow) -> Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val dark = cs.background.luminance() < 0.5f
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val group = rows.first().group
    val color = extra.group(group?.colorIndex ?: 0)
    val subtotal = rows.sumOf { it.parsed ?: it.original }
    val groupChangedCount = rows.count { it.changed }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = if (dark) 0.14f else 0.08f))
                .then(if (canToggleFold) Modifier.clickable(onClick = onToggleFold) else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (group != null) {
                GroupAvatar(group, groupIcons[group.id], color, size = 26.dp)
            } else {
                Dot(color, 8.dp)
            }
            Text(
                group?.name ?: "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${rows.size}",
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.065f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
            if (group?.isLiability == true) {
                Text(
                    "填欠款",
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(color.copy(alpha = if (dark) 0.22f else 0.13f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (groupChangedCount > 0) {
                Text(
                    "已改 $groupChangedCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.primary.copy(alpha = if (dark) 0.20f else 0.11f))
                        .padding(horizontal = 7.dp, vertical = 1.5.dp),
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                if (!hidden) {
                    Text(
                        currency.symbol,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.padding(end = 1.dp, bottom = 0.5.dp),
                    )
                }
                Text(
                    amount(Money.format(subtotal)),
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                )
            }
            if (canToggleFold) {
                Icon(
                    if (folded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    if (folded) "展开分组" else "收起分组",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (!folded) {
            HorizontalDivider(thickness = 0.75.dp, color = color.copy(alpha = if (dark) 0.22f else 0.14f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rows.forEach { r ->
                    StockRowItem(r, onInput, fieldModifier(r))
                }
            }
        }
    }
}

@Composable
private fun StockRowItem(r: StockRow, onInput: (String, String) -> Unit, fieldModifier: Modifier) {
    val extra = AppTheme.extra
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val invalid = r.parsed == null
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val rowFocus = remember(r.account.id) { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var lastValidParsed by remember(r.account.id) { mutableLongStateOf(r.parsed ?: r.original) }
    r.parsed?.let { lastValidParsed = it }

    val rowBg = when {
        invalid -> cs.error.copy(alpha = if (dark) 0.14f else 0.065f)
        r.changed -> cs.primary.copy(alpha = if (dark) 0.12f else 0.06f)
        focused -> cs.primary.copy(alpha = if (dark) 0.08f else 0.04f)
        else -> if (dark) cs.surfaceContainerHighest.copy(alpha = 0.42f) else cs.surfaceContainerLow.copy(alpha = 0.80f)
    }
    val rowBorder = when {
        invalid -> cs.error.copy(alpha = 0.58f)
        focused -> cs.primary.copy(alpha = 0.52f)
        r.changed -> cs.primary.copy(alpha = 0.36f)
        else -> cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.55f)
    }
    val rowShape = RoundedCornerShape(14.dp)
    val accentBarColor = when {
        invalid -> cs.error
        r.changed -> cs.primary
        focused -> cs.primary.copy(alpha = 0.65f)
        else -> extra.group(r.group?.colorIndex ?: 0).copy(alpha = if (r.included) 0.32f else 0.14f)
    }
    val tag = "不计入".takeIf { !r.included } ?: r.account.purpose?.takeIf { it.isNotBlank() }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg)
            .border(if (invalid || focused) 1.dp else 0.65.dp, rowBorder, rowShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                runCatching { rowFocus.requestFocus() }
                keyboard?.show()
            }
            .padding(start = 8.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val stacked = maxWidth < 210.dp || maxWidth / fontScale < 185.dp
        val compact = maxWidth < 300.dp || maxWidth / fontScale < 280.dp
        val fieldWidth = if (maxWidth < 300.dp) {
            (maxWidth * 0.39f).coerceIn(104.dp, 118.dp)
        } else {
            (maxWidth * 0.39f).coerceIn(104.dp, 134.dp)
        }

        val identity: @Composable (Modifier) -> Unit = { modifier ->
            Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(2.5.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accentBarColor),
                )
                Spacer(Modifier.width(4.dp))
                AccountAvatar(r.account, extra.group(r.group?.colorIndex ?: 0), muted = !r.included, size = 26.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            r.account.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (r.included) cs.onSurface else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!tag.isNullOrBlank() && !r.changed && !compact) {
                            Text(
                                tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 68.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(cs.onSurface.copy(alpha = 0.055f))
                                    .padding(horizontal = 5.dp, vertical = 0.5.dp),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = r.changed,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        val d = r.stored(lastValidParsed) - r.stored(r.original)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "原 " + amount(Money.format(r.original)),
                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                amount(Money.format(d, signed = true)),
                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = if (hidden) cs.onSurfaceVariant else extra.signed(d),
                                maxLines = 1,
                            )
                        }
                    }
                    if (!r.changed && !r.included && compact) {
                        Text(
                            "不计入",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        val fieldFill = when {
            invalid -> cs.error.copy(alpha = if (dark) 0.16f else 0.08f)
            focused -> cs.primary.copy(alpha = if (dark) 0.16f else 0.085f)
            r.changed -> cs.primary.copy(alpha = if (dark) 0.13f else 0.065f)
            else -> cs.onSurface.copy(alpha = if (dark) 0.08f else 0.04f)
        }
        val fieldBorder = when {
            invalid -> cs.error
            focused -> cs.primary
            r.changed -> cs.primary.copy(alpha = 0.55f)
            else -> cs.outlineVariant.copy(alpha = 0.45f)
        }
        val borderWidth = if (invalid || focused) 1.25.dp else if (r.changed) 0.9.dp else 0.6.dp
        val fieldShape = RoundedCornerShape(10.dp)

        val editor: @Composable (Modifier) -> Unit = { modifier ->
            var tfv by remember(r.account.id) {
                mutableStateOf(TextFieldValue(text = r.input, selection = TextRange(r.input.length)))
            }
            if (tfv.text != r.input) {
                tfv = TextFieldValue(text = r.input, selection = TextRange(r.input.length))
            }
            BasicTextField(
                value = tfv,
                onValueChange = { next ->
                    tfv = next
                    if (next.text != r.input) onInput(r.account.id, next.text)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.merge(NumberStyle).copy(
                    fontWeight = FontWeight.SemiBold,
                    color = if (invalid) cs.error else cs.onSurface,
                    textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                modifier = modifier
                    .focusRequester(rowFocus)
                    .then(fieldModifier)
                    .heightIn(min = 36.dp)
                    .semantics { contentDescription = "${r.account.name}金额" }
                    .onFocusChanged { state ->
                        val gained = !focused && state.isFocused
                        focused = state.isFocused
                        if (gained && tfv.text.isNotEmpty()) {
                            tfv = tfv.copy(selection = TextRange(0, tfv.text.length))
                        }
                    }
                    .clip(fieldShape)
                    .background(fieldFill)
                    .border(borderWidth, fieldBorder, fieldShape)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!hidden) {
                            Text(
                                currency.symbol,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant.copy(alpha = 0.62f),
                                maxLines = 1,
                                modifier = Modifier.padding(end = 2.dp),
                            )
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { inner() }
                        if (focused && r.input.isNotEmpty()) {
                            Box(
                                Modifier
                                    .padding(start = 4.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(cs.onSurface.copy(alpha = 0.12f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        tfv = TextFieldValue("")
                                        onInput(r.account.id, "")
                                        runCatching { rowFocus.requestFocus() }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "清空${r.account.name}金额",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }
                },
            )
        }

        Column(Modifier.fillMaxWidth()) {
            if (stacked) {
                identity(Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                editor(Modifier.fillMaxWidth().padding(start = 8.dp))
            } else {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    identity(Modifier.weight(1f))
                    editor(Modifier.width(fieldWidth))
                }
            }
            AnimatedVisibility(
                visible = focused,
                modifier = Modifier.align(Alignment.End),
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                CalcKeys(
                    r.input,
                    { onInput(r.account.id, it) },
                    Modifier.padding(top = 6.dp),
                )
            }
            AnimatedVisibility(
                visible = invalid && !(focused && Money.isExpression(r.input)),
                modifier = Modifier.align(Alignment.End),
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                Text(
                    "请输入有效金额或算式",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.error,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}
