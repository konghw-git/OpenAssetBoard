package com.assetboard.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.DiaryEntry
import com.assetboard.data.NoteText
import com.assetboard.data.TodoKind
import com.assetboard.data.TodoRepository
import com.assetboard.data.TrashBatch
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.dissolvable
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrashViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val todos = container.todos
    private val diary = container.diary
    private val notes = container.notes
    val batches: StateFlow<List<TrashBatch>?> = todos.trash.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    /** A diary restore that would collide with an entry written since: (batch, the current entry). */
    val diaryConflict = MutableStateFlow<Pair<String, DiaryEntry>?>(null)
    /** Purging a list batch that takes earlier-deleted sections with it: (batch, how many). */
    val purgeConfirm = MutableStateFlow<Pair<String, Int>?>(null)
    /** Brief feedback message shown after a restore succeeds. */
    val restored = MutableStateFlow<String?>(null)

    fun restore(b: TrashBatch) = action {
        when {
            b.diary.isNotEmpty() -> {
                val conflict = diary.restoreConflict(b.batch)
                if (conflict != null) {
                    diaryConflict.value = b.batch to conflict
                } else {
                    diary.restore(b.batch, replace = false)
                    restored.value = "已恢复「${describe(b)}」"
                }
            }
            b.notes.isNotEmpty() -> {
                notes.restore(b.batch)
                restored.value = "已恢复「${describe(b)}」"
            }
            else -> {
                todos.restoreBatch(b.batch)
                restored.value = "已恢复「${describe(b)}」"
            }
        }
    }

    fun resolveDiary(replace: Boolean) {
        val (batch, entry) = diaryConflict.value ?: return
        diaryConflict.value = null
        if (replace) action {
            diary.restore(batch, replace = true)
            restored.value = "已恢复「日记 · ${entry.date}」"
        }
    }

    fun restoreTodo(id: String, label: String? = null) = action {
        todos.restoreTodo(id)
        restored.value = if (label.isNullOrBlank()) "已恢复待办" else "已恢复「$label」"
    }

    fun restoreSection(id: String, label: String? = null) = action {
        todos.restoreSection(id)
        restored.value = if (label.isNullOrBlank()) "已恢复分区" else "已恢复「分区 · $label」"
    }

    fun askPurge(b: TrashBatch) = action { purgeConfirm.value = b.batch to todos.sectionsPurgedAlongside(b.batch) }

    /** Purges [batch] (the one confirmed, by default); the dialog is taken down first. */
    fun purge(batch: String? = purgeConfirm.value?.first) {
        purgeConfirm.value = null
        val b = batch ?: return
        action { todos.purgeBatch(b) }
    }

    fun emptyTrash() = action { todos.emptyTrash() }
}

fun describe(b: TrashBatch): String {
    val open = b.todos.filter { it.kind != TodoKind.COMPLETION }
    return when {
        b.lists.isNotEmpty() -> "清单 · ${b.lists.first().name}" + if (open.isNotEmpty()) "（含 ${open.size} 条待办）" else ""
        b.sections.isNotEmpty() -> "分区 · ${b.sections.first().name}" + if (open.isNotEmpty()) "（含 ${open.size} 条待办）" else ""
        b.diary.isNotEmpty() -> "日记 · ${b.diary.first().date}"
        b.notes.isNotEmpty() -> "笔记 · ${b.notes.first().title}"
        b.todos.size == 1 -> "待办 · ${b.todos.first().title}"
        else -> "${b.todos.size} 条待办"
    }
}

private data class BatchTypeVisual(val label: String, val icon: ImageVector, val color: Color)

@Composable
private fun batchTypeVisual(b: TrashBatch): BatchTypeVisual {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val violet = if (dark) Color(0xFFB7A0E2) else Color(0xFF7B5FB8)
    val teal = if (dark) Color(0xFF74CBDA) else Color(0xFF287F8C)
    return when {
        b.lists.isNotEmpty() -> BatchTypeVisual("清单", Icons.AutoMirrored.Outlined.FormatListBulleted, cs.primary)
        b.sections.isNotEmpty() -> BatchTypeVisual("分区", Icons.Outlined.ViewAgenda, cs.tertiary)
        b.diary.isNotEmpty() -> BatchTypeVisual("日记", Icons.Outlined.EditNote, cs.secondary)
        b.notes.isNotEmpty() -> BatchTypeVisual("笔记", Icons.Outlined.AutoStories, violet)
        else -> BatchTypeVisual("待办", Icons.Outlined.CheckCircle, teal)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: TrashViewModel = viewModel { TrashViewModel(container) }
    val batches by vm.batches.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val conflict by vm.diaryConflict.collectAsStateWithLifecycle()
    val purge by vm.purgeConfirm.collectAsStateWithLifecycle()
    val restoredMsg by vm.restored.collectAsStateWithLifecycle()
    var emptyAsk by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    val snackbar = remember { SnackbarHostState() }

    ErrorDialog(error) { vm.error.value = null }
    LaunchedEffect(restoredMsg) {
        restoredMsg?.let {
            snackbar.showSnackbar(it)
            vm.restored.value = null
        }
    }

    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val warnAmber = if (dark) Color(0xFFEBC06A) else Color(0xFFC27A2C)
    val dust = LocalDust.current
    val scope = rememberCoroutineScope()
    fun batchKey(batch: String) = "trash:$batch"

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            SettingsSubHeader(
                title = "回收站",
                onBack = onBack,
                trailing = {
                    if (!batches.isNullOrEmpty()) {
                        val clearInteraction = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clickable(
                                    role = Role.Button,
                                    interactionSource = clearInteraction,
                                    indication = null,
                                    onClick = { emptyAsk = true },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .pressScale(clearInteraction, 0.95f)
                                    .clip(RoundedCornerShape(50))
                                    .background(cs.error.copy(alpha = if (dark) 0.18f else 0.10f))
                                    .border(0.5.dp, cs.error.copy(alpha = 0.28f), RoundedCornerShape(50))
                                    .heightIn(min = 34.dp)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("清空", style = MaterialTheme.typography.labelLarge, color = cs.error)
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val list = batches
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@GlassScaffold
        }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(horizontal = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, null, tint = cs.primary, modifier = Modifier.size(32.dp))
                    }
                    Text("回收站是空的", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "删除的待办、清单、日记和笔记会在这里保留 30 天",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@GlassScaffold
        }

        val barState = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(barState),
            state = barState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Text(
                    "按删除批次保留，满 30 天自动彻底清除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            itemsIndexed(list, key = { _, b -> b.batch }) { index, b ->
                val left = (TodoRepository.TRASH_DAYS - Dates.daysBetween(b.deletedAt, AppClock.millis())).coerceAtLeast(0)
                val visual = batchTypeVisual(b)
                val expiryColor = when {
                    left <= 1 -> cs.error
                    left <= 3 -> warnAmber
                    else -> cs.onSurfaceVariant
                }
                val isExpanded = b.batch in expanded
                val chevronTurn by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    animationSpec = if (reducedMotion) snap() else Motion.soft(),
                    label = "trashExpandChevron",
                )
                val restoreInteraction = remember { MutableInteractionSource() }
                val purgeInteraction = remember { MutableInteractionSource() }
                val expandInteraction = remember { MutableInteractionSource() }

                SectionCard(
                    Modifier
                        .animateItem(
                            fadeInSpec = null,
                            fadeOutSpec = null,
                            placementSpec = Motion.soft(),
                        )
                        .appear(index)
                        .dissolvable(batchKey(b.batch)),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsIconTile(visual.icon, visual.color, size = 36.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Pill(visual.label, visual.color)
                                Pill("剩余 $left 天", expiryColor)
                            }
                            Text(
                                describe(b),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "删除于 ${Dates.dateTime(b.deletedAt)}",
                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }

                    val preview = b.diary.firstOrNull()?.body?.lineSequence()?.firstOrNull()
                        ?: b.notes.firstOrNull()?.let { NoteText.preview(it.body) }
                    preview?.takeIf { it.isNotBlank() }?.let { snippet ->
                        Box(
                            Modifier
                                .padding(top = 10.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.surfaceVariant.copy(alpha = if (dark) 0.35f else 0.55f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                snippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .pressScale(purgeInteraction, 0.96f)
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = purgeInteraction,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = { vm.askPurge(b) },
                                )
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("彻底删除", style = MaterialTheme.typography.labelLarge, color = cs.error)
                        }
                        Spacer(Modifier.weight(1f))
                        val multi = b.todos.size + b.sections.size > 1 || (b.lists.isNotEmpty() && b.todos.isNotEmpty())
                        if (multi) {
                            Row(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .pressScale(expandInteraction, 0.96f)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(
                                        interactionSource = expandInteraction,
                                        indication = LocalIndication.current,
                                        role = Role.Button,
                                    ) {
                                        expanded = if (isExpanded) expanded - b.batch else expanded + b.batch
                                    }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    if (isExpanded) "收起" else "展开",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cs.primary,
                                )
                                Icon(
                                    Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp).rotate(chevronTurn),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    dust?.dissolve(listOf(batchKey(b.batch)), direction = 1f)
                                    vm.restore(b)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            interactionSource = restoreInteraction,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScale(restoreInteraction, 0.96f),
                        ) {
                            Text("恢复", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        Column(Modifier.padding(top = 4.dp)) {
                            b.sections.forEach { s ->
                                RowDivider(0.dp)
                                ItemLine("分区 · ${s.name}") { vm.restoreSection(s.id, s.name) }
                            }
                            b.todos.filter { it.kind != TodoKind.COMPLETION }.forEach { t ->
                                RowDivider(0.dp)
                                ItemLine(t.title) { vm.restoreTodo(t.id, t.title) }
                            }
                        }
                    }
                }
            }
        }
    }

    conflict?.let { (batchId, current) ->
        val trashDiary = batches?.firstOrNull { it.batch == batchId }?.diary?.firstOrNull()
        GlassSheet(
            onDismissRequest = { vm.diaryConflict.value = null },
            accent = cs.secondary,
        ) {
            val dismiss = rememberSheetDismiss { vm.diaryConflict.value = null }
            val runAfterHide = rememberSheetAction()
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScrollWithIndicator(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeader(
                    title = "${current.date} 已经有一篇日记",
                    subtitle = "两篇日记不会合并，替换时现有日记也会安全移入回收站",
                    icon = Icons.Outlined.EditNote,
                    accent = cs.secondary,
                    onClose = dismiss,
                )

                SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Pill("现有日记", cs.primary)
                            Text(
                                current.body.trim().ifBlank { "（正文为空）" },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (trashDiary != null) {
                            RowDivider(0.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Pill("回收站版本", cs.secondary)
                                Text(
                                    trashDiary.body.trim().ifBlank { "（正文为空）" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                val replaceSource = remember { MutableInteractionSource() }
                val keepSource = remember { MutableInteractionSource() }
                val cardShape = RoundedCornerShape(16.dp)

                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .pressScale(replaceSource, 0.98f)
                        .clip(cardShape)
                        .background(cs.secondary.copy(alpha = if (dark) 0.20f else 0.11f))
                        .border(0.7.dp, cs.secondary.copy(alpha = 0.36f), cardShape)
                        .clickable(
                            interactionSource = replaceSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) {
                            runAfterHide { vm.resolveDiary(replace = true) }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(Icons.Outlined.Restore, cs.secondary, size = 34.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "用回收站里的替换",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                        Text(
                            "现有的那篇会移进回收站，随时还能再换回来",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .pressScale(keepSource, 0.98f)
                        .clip(cardShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), cardShape)
                        .clickable(
                            interactionSource = keepSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) {
                            runAfterHide { vm.resolveDiary(replace = false) }
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(Icons.Outlined.CheckCircle, cs.primary, size = 34.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "保留现有的",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                        Text(
                            "不改动当前日记，回收站版本继续保留",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    purge?.let { (batch, sections) ->
        ConfirmDialog(
            title = "彻底删除？",
            text = "彻底删除后无法恢复。" + if (sections > 0) "\n另有 $sections 个之前删除的分区将一并永久删除，其中的待办保留。" else "",
            confirmLabel = "彻底删除",
            destructive = true,
            onConfirm = {
                vm.purgeConfirm.value = null
                scope.launch { dust?.dissolve(listOf(batchKey(batch))); vm.purge(batch) }
            },
            onDismiss = { vm.purgeConfirm.value = null },
        )
    }
    if (emptyAsk) {
        ConfirmDialog(
            title = "清空回收站？",
            text = "回收站里的所有内容都会被彻底删除，无法恢复。",
            confirmLabel = "清空",
            destructive = true,
            onConfirm = {
                emptyAsk = false
                val keys = batches.orEmpty().map { batchKey(it.batch) }
                scope.launch { dust?.dissolve(keys); vm.emptyTrash() }
            },
            onDismiss = { emptyAsk = false },
        )
    }
}

@Composable
private fun ItemLine(title: String, onRestore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRestore) { Text("单独恢复") }
    }
}
