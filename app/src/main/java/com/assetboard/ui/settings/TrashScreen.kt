package com.assetboard.ui.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.dissolvable
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.scrollIndicator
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
            // Notes never collide with a live one; restoreBatch below knows only lists, sections and todos.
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
    val warnAmber = if (dark) Color(0xFFEBC06A) else Color(0xFFC27A2C)
    // A batch leaving the trash goes in dust: drifting left when purged, right when it comes back.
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
            items(list, key = { it.batch }) { b ->
                val left = (TodoRepository.TRASH_DAYS - Dates.daysBetween(b.deletedAt, AppClock.millis())).coerceAtLeast(0)
                val visual = batchTypeVisual(b)
                val expiryColor = when {
                    left <= 1 -> cs.error
                    left <= 3 -> warnAmber
                    else -> cs.onSurfaceVariant
                }
                val restoreInteraction = remember { MutableInteractionSource() }
                SectionCard(
                    Modifier.dissolvable(batchKey(b.batch)),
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
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { vm.askPurge(b) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("彻底删除", color = cs.error)
                        }
                        Spacer(Modifier.weight(1f))
                        val multi = b.todos.size + b.sections.size > 1 || (b.lists.isNotEmpty() && b.todos.isNotEmpty())
                        if (multi) {
                            TextButton(
                                onClick = { expanded = if (b.batch in expanded) expanded - b.batch else expanded + b.batch },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(if (b.batch in expanded) "收起" else "展开")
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
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .pressScale(restoreInteraction, 0.96f),
                        ) {
                            Text("恢复", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (b.batch in expanded) {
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

    conflict?.let { (_, current) ->
        AlertDialog(
            onDismissRequest = { vm.diaryConflict.value = null },
            title = { Text("${current.date} 已经有一篇日记") },
            text = { Text("保留现有的那篇，或者用回收站里的替换它（现有的那篇会进回收站）。两篇不会合并。") },
            confirmButton = { TextButton(onClick = { vm.resolveDiary(replace = true) }) { Text("用回收站里的替换") } },
            dismissButton = { TextButton(onClick = { vm.resolveDiary(replace = false) }) { Text("保留现有的") } },
        )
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
