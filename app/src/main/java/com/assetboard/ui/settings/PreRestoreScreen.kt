package com.assetboard.ui.settings

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.backup.BackupPreview
import com.assetboard.data.backup.PreRestoreCopy
import com.assetboard.domain.Dates
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Inspect, confirm, restore: shared by "restore from backup" and the pre-restore copies. */
open class RestoreViewModel(protected val container: AppContainer) : ActionViewModel(container) {
    val pending = MutableStateFlow<Pair<Uri, BackupPreview>?>(null)
    var onConfirmedHook: (() -> Unit)? = null

    fun inspect(uri: Uri, onConfirmed: (() -> Unit)? = null) {
        onConfirmedHook = onConfirmed
        action(onFailure = { onConfirmedHook = null }) {
            pending.value = uri to container.backup.inspect(uri)
        }
    }

    fun dismissPending() {
        pending.value = null
        onConfirmedHook = null
    }

    fun confirm() {
        val (uri, _) = pending.value ?: return
        val hook = onConfirmedHook
        pending.value = null
        onConfirmedHook = null
        action {
            hook?.invoke()
            val saved = container.backup.restore(uri)
            container.announce("已恢复。恢复前的数据另存为 ${saved.substringAfterLast('/')}")
        }
    }
}

class PreRestoreViewModel(container: AppContainer) : RestoreViewModel(container) {
    val copies = MutableStateFlow<List<PreRestoreCopy>?>(null)
    val sizes = MutableStateFlow<Map<Uri, Long>>(emptyMap())
    val loadFailed = MutableStateFlow(false)

    /** Non-rule IO reads surface inline via [loadFailed] rather than popping a duplicate ErrorDialog (P04). */
    fun load(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            loadFailed.value = false
            try {
                val loaded = container.backup.preRestoreCopies(includePreSync = true)
                val preloadedSizes = withContext(Dispatchers.IO) {
                    buildMap {
                        for (copy in loaded) {
                            queryUriSize(appContext, copy.uri)?.let { put(copy.uri, it) }
                        }
                    }
                }
                sizes.value = preloadedSizes
                copies.value = loaded
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                loadFailed.value = true
            }
        }
    }
}

private data class DiffRow(val label: String, val current: Int, val backup: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestoreConfirm(vm: RestoreViewModel) {
    val pending by vm.pending.collectAsStateWithLifecycle()
    val (_, p) = pending ?: return
    val account by LocalContainer.current.account.state.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val warnings = buildList {
        if (p.formatVersion < 2 && (p.currentTodos > 0 || p.currentDiaries > 0))
            add("本机的 ${p.currentTodos} 条待办和 ${p.currentDiaries} 篇日记会清空。")
        if (p.formatVersion < 3) add("每日打卡记录会清空。")
        if (p.formatVersion < 4 && p.currentHealthRecords > 0) add("本机的 ${p.currentHealthRecords} 条健康记录会清空。")
        if (p.formatVersion < 5 && p.currentNotes > 0) add("本机的 ${p.currentNotes} 篇笔记会清空。")
        if (p.formatVersion < 7) add("目标资产会清空。")
        if (p.habits == 0 && p.currentHabits > 0) add("打卡将恢复为内置五项，本机的 ${p.currentHabits} 项自定义打卡会清空。")
        if (p.formatVersion < 9 && p.currentFoodEntries > 0) add("本机的 ${p.currentFoodEntries} 条饮食记录会清空。")
        if (p.formatVersion < 12 && (p.currentDiaries > 0 || p.currentHabits > 0))
            add("日记心情、打卡休息日、打卡标准和提前提醒将恢复默认值。")
        if (p.formatVersion < 13 && p.currentBills > 0) add("本机的 ${p.currentBills} 条收支记录会清空。")
        if (p.formatVersion < 14 && p.currentCountdowns > 0) add("本机的 ${p.currentCountdowns} 个倒数日会清空。")
    }
    val diffs = listOf(
        DiffRow("账户", p.currentAccounts, p.accounts),
        DiffRow("收支", p.currentBills, p.bills),
        DiffRow("待办", p.currentTodos, p.todos),
        DiffRow("日记", p.currentDiaries, p.diaries),
        DiffRow("笔记", p.currentNotes, p.notes),
        DiffRow("健康", p.currentHealthRecords, p.healthRecords),
        DiffRow("饮食", p.currentFoodEntries, p.foodEntries),
        DiffRow("倒数日", p.currentCountdowns, p.countdowns),
    )
    GlassSheet(
        onDismissRequest = vm::dismissPending,
        accent = cs.error,
    ) {
        val dismiss = rememberSheetDismiss(vm::dismissPending)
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
                title = "用这份备份覆盖全部数据？",
                subtitle = "恢复前会自动另存当前数据，可在「恢复前副本」里一键找回",
                icon = Icons.Outlined.Restore,
                accent = cs.error,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        Text(
                            "备份于 " + Dates.dateTime(p.exportedAt),
                            style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Pill("格式 v${p.formatVersion}", cs.primary)
                    }
                    Text(
                        "本机现有 → 备份内容",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        diffs.forEach { row ->
                            val tint = when {
                                row.backup < row.current -> cs.error
                                row.backup > row.current -> cs.primary
                                else -> cs.onSurfaceVariant
                            }
                            val rowShape = RoundedCornerShape(10.dp)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(cs.onSurface.copy(alpha = if (dark) 0.06f else 0.035f))
                                    .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.4f), rowShape)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    row.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "本机现有 ${row.current} → 备份 ${row.backup}",
                                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                    fontWeight = if (row.current != row.backup) FontWeight.SemiBold else FontWeight.Normal,
                                    color = tint,
                                )
                            }
                        }
                    }
                }
            }

            if (warnings.isNotEmpty()) {
                val warnShape = RoundedCornerShape(16.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(warnShape)
                        .background(cs.errorContainer.copy(alpha = if (dark) 0.55f else 0.84f))
                        .border(0.65.dp, cs.error.copy(alpha = 0.30f), warnShape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = cs.error, modifier = Modifier.size(18.dp))
                        Text(
                            "备份缺少的数据",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onErrorContainer,
                        )
                    }
                    warnings.forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer)
                    }
                }
            }
            if (account.signedIn) {
                val syncWarnShape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(syncWarnShape)
                        .background(cs.errorContainer.copy(alpha = if (dark) 0.45f else 0.68f))
                        .border(0.6.dp, cs.error.copy(alpha = 0.25f), syncWarnShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = cs.error,
                        modifier = Modifier.size(17.dp).padding(top = 2.dp),
                    )
                    Text(
                        "下次同步会替换云端和其他设备的数据，备份中缺少的旧记录也会同步删除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer,
                    )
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
                        .heightIn(min = 50.dp)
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
                val confirmSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { vm.confirm() } },
                    shape = pillShape,
                    interactionSource = confirmSource,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 50.dp)
                        .pressScale(confirmSource, 0.96f),
                ) {
                    Text(
                        "覆盖恢复",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
fun PreRestoreScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: PreRestoreViewModel = viewModel { PreRestoreViewModel(container) }
    val copies by vm.copies.collectAsStateWithLifecycle()
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    val loadFailed by vm.loadFailed.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    ErrorDialog(error) { vm.error.value = null }
    LaunchedEffect(Unit) { vm.load(context) }
    RestoreConfirm(vm)
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f

    GlassScaffold(
        topBar = { SettingsSubHeader(title = "恢复前副本", onBack = onBack) },
    ) { padding ->
        val list = copies
        if (!loadFailed && list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@GlassScaffold
        }
        if (!loadFailed && list != null && list.isEmpty()) {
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
                            .background(cs.secondary.copy(alpha = if (dark) 0.20f else 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.History, null, tint = cs.secondary, modifier = Modifier.size(32.dp))
                    }
                    Text("还没有恢复前副本", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "恢复备份、初始化数据或云端同步合并前，日盈会先把当时的数据保存在这里，方便随时撤回。",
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
            if (loadFailed) {
                item(key = "failed") {
                    SectionCard(
                        Modifier.appear(0),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(cs.errorContainer.copy(alpha = if (dark) 0.45f else 0.72f)),
                        ) {
                            ListRow(
                                title = "读取副本失败",
                                subtitle = "未能读取本机副本列表，点击重新尝试",
                                leading = { SettingsIconTile(Icons.Outlined.WarningAmber, cs.error) },
                                trailing = { Pill("重试", cs.error) },
                                onClick = { vm.load(context) },
                                chevron = false,
                            )
                        }
                    }
                }
            } else if (list != null) {
                item(key = "copies") {
                    SectionCard(
                        Modifier.appear(0),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        SectionHeader(
                            title = "最近的副本",
                            modifier = Modifier.padding(top = 6.dp),
                            trailing = { Pill("${list.size} 份", cs.secondary) },
                        )
                        list.forEachIndexed { index, copy ->
                            if (index > 0) RowDivider(startIndent = SettingsRowIndent)
                            PreRestoreCopyRow(
                                copy = copy,
                                sizeBytes = sizes[copy.uri],
                                onClick = { vm.inspect(copy.uri) },
                            )
                        }
                    }
                }
                item(key = "note") {
                    Text(
                        "打开任意副本可先预览统计内容。确认恢复时，本机当前数据也会先另存为一份新的副本。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreRestoreCopyRow(
    copy: PreRestoreCopy,
    sizeBytes: Long?,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val kindLabel = if (copy.isPreSync) "同步合并前副本" else "恢复前副本"
    val kindTint = if (copy.isPreSync) cs.primary else cs.secondary
    val location = if (copy.inBackupFolder) "备份目录" else "应用专属目录 · 卸载时删除"
    ListRow(
        title = "保存于 " + Dates.dateTime(copy.savedAt),
        subtitle = "$kindLabel · $location",
        leading = { SettingsIconTile(Icons.Outlined.History, kindTint) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(if (copy.isPreSync) "同步合并前" else "恢复前", kindTint)
                sizeBytes?.let { bytes ->
                    Spacer(Modifier.width(6.dp))
                    Text(
                        formatCopySize(bytes),
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        },
        onClick = onClick,
    )
}

private fun queryUriSize(context: Context, uri: Uri): Long? = runCatching {
    if (uri.scheme == "file") {
        uri.path?.let { File(it).takeIf(File::exists)?.length() }
    } else {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
            afd.length.takeIf { it >= 0L }
        } ?: DocumentFile.fromSingleUri(context, uri)?.length()?.takeIf { it > 0L }
    }
}.getOrNull()

private fun formatCopySize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
