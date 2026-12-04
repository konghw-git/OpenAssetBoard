package com.assetboard.ui.settings

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.glassBarColors
import com.assetboard.AppContainer
import com.assetboard.data.backup.BackupPreview
import com.assetboard.data.backup.PreRestoreCopy
import com.assetboard.domain.Dates
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import com.assetboard.ui.components.scrollIndicator
import androidx.compose.foundation.lazy.rememberLazyListState

/** Inspect, confirm, restore: shared by "restore from backup" and the pre-restore copies. */
open class RestoreViewModel(protected val container: AppContainer) : ActionViewModel(container) {
    val pending = MutableStateFlow<Pair<Uri, BackupPreview>?>(null)

    fun inspect(uri: Uri) = action { pending.value = uri to container.backup.inspect(uri) }

    fun confirm() {
        val (uri, _) = pending.value ?: return
        pending.value = null
        action {
            val saved = container.backup.restore(uri)
            container.announce("已恢复。恢复前的数据另存为 ${saved.substringAfterLast('/')}")
        }
    }
}

class PreRestoreViewModel(container: AppContainer) : RestoreViewModel(container) {
    val copies = MutableStateFlow<List<PreRestoreCopy>?>(null)
    val loadFailed = MutableStateFlow(false)

    fun load() = action(onFailure = { loadFailed.value = true }) {
        loadFailed.value = false
        copies.value = container.backup.preRestoreCopies()
    }
}

@Composable
fun RestoreConfirm(vm: RestoreViewModel) {
    val pending by vm.pending.collectAsStateWithLifecycle()
    val (_, p) = pending ?: return
    val account by LocalContainer.current.account.state.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val warnings = buildList {
        if (p.formatVersion < 2 && (p.currentTodos > 0 || p.currentDiaries > 0))
            add("本机的 ${p.currentTodos} 条待办和 ${p.currentDiaries} 篇日记会清空。")
        if (p.formatVersion < 3) add("每日打卡记录会清空。")
        if (p.formatVersion < 4 && p.currentHealthRecords > 0) add("本机的 ${p.currentHealthRecords} 条健康记录会清空。")
        if (p.formatVersion < 5 && p.currentNotes > 0) add("本机的 ${p.currentNotes} 篇笔记会清空。")
        if (p.formatVersion < 6 && p.currentWeeks > 0) add("本机的 ${p.currentWeeks} 篇周复盘会清空。")
        if (p.formatVersion < 7) add("目标资产会清空。")
        if (p.habits == 0 && p.currentHabits > 0) add("打卡将恢复为内置五项，本机的 ${p.currentHabits} 项自定义打卡会清空。")
        if (p.formatVersion < 9 && p.currentFoodEntries > 0) add("本机的 ${p.currentFoodEntries} 条饮食记录会清空。")
        if (p.formatVersion < 12 && (p.currentDiaries > 0 || p.currentHabits > 0))
            add("日记心情、打卡休息日、打卡标准和提前提醒将恢复默认值。")
        if (p.formatVersion < 13 && p.currentBills > 0) add("本机的 ${p.currentBills} 条收支记录会清空。")
        if (p.formatVersion < 14 && p.currentCountdowns > 0) add("本机的 ${p.currentCountdowns} 个倒数日会清空。")
    }
    val space = AppTheme.spacing
    AlertDialog(
        onDismissRequest = { vm.pending.value = null },
        title = { Text("用这份备份覆盖全部数据？") },
        text = {
            Column(Modifier.verticalScrollWithIndicator(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(space.md)) {
                Text("恢复前会另存当前数据，可在「恢复前副本」里找回。", style = MaterialTheme.typography.bodyMedium)
                Column(
                    Modifier.fillMaxWidth().background(cs.surfaceContainerHigh, MaterialTheme.shapes.medium).padding(space.md),
                    verticalArrangement = Arrangement.spacedBy(space.xs),
                ) {
                    Text("备份于 " + Dates.dateTime(p.exportedAt), style = MaterialTheme.typography.titleSmall)
                    Text("${p.accounts} 个账户 · ${p.bills} 条收支 · ${p.todos} 条待办", style = MaterialTheme.typography.bodySmall)
                    Text("${p.diaries} 篇日记 · ${p.notes} 篇笔记 · ${p.weeks} 篇周复盘", style = MaterialTheme.typography.bodySmall)
                    Text("${p.healthRecords} 条健康记录 · ${p.foodEntries} 条饮食记录 · ${p.countdowns} 个倒数日", style = MaterialTheme.typography.bodySmall)
                }
                if (warnings.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.xs)) {
                        Text("备份缺少的数据", style = MaterialTheme.typography.titleSmall, color = cs.error)
                        warnings.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                if (account.signedIn) Text("下次同步会替换云端和其他设备的数据。备份中缺少的旧记录也会删除。", color = cs.error)
            }
        },
        confirmButton = { TextButton(onClick = vm::confirm) { Text("覆盖恢复", color = cs.error) } },
        dismissButton = { TextButton(onClick = { vm.pending.value = null }) { Text("取消") } },
    )
}

@Composable
fun PreRestoreScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: PreRestoreViewModel = viewModel { PreRestoreViewModel(container) }
    val copies by vm.copies.collectAsStateWithLifecycle()
    val loadFailed by vm.loadFailed.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    LaunchedEffect(Unit) { vm.load() }
    RestoreConfirm(vm)
    val cs = MaterialTheme.colorScheme
    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text("恢复前副本") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                colors = glassBarColors(),
            )
        },
    ) { padding ->
        val barState = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(barState), state = barState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val list = copies
            if (loadFailed) {
                item { ListRow(title = "读取副本失败", subtitle = "点按重新读取", onClick = vm::load) }
            } else if (list == null) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else {
                item {
                    SectionCard(contentPadding = PaddingValues(AppTheme.spacing.lg)) {
                        Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                            Text(if (list.isEmpty()) "还没有恢复前副本" else "最近的副本", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (list.isEmpty()) "第一次恢复备份或初始化数据时，日盈会先把当时的数据保存在这里。"
                                else "打开副本可预览内容。确认恢复时，本机现有数据会成为下一份副本。",
                                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(list.orEmpty(), key = { it.uri.toString() }) { c ->
                SectionCard {
                    ListRow(
                        title = "保存于 " + Dates.dateTime(c.savedAt),
                        subtitle = if (c.inBackupFolder) "备份目录" else "应用专属目录 · 卸载时删除",
                        leading = { Icon(Icons.Outlined.History, null, tint = cs.primary) },
                        onClick = { vm.inspect(c.uri) },
                    )
                }
            }
        }
    }
}
