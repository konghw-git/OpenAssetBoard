package com.assetboard.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.assetboard.ui.sync.syncStatus
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.BuildConfigInfo
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import com.assetboard.data.SettingsStore
import com.assetboard.data.ThemeMode
import com.assetboard.data.backup.BackupKind
import com.assetboard.data.backup.FixedBackupStorage
import com.assetboard.data.backup.OpenFixedDocument
import com.assetboard.data.backup.OpenFixedDocumentTree
import com.assetboard.domain.CurrencyUnit
import com.assetboard.domain.Dates
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AiConfigSheet
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.IconTile
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.heroSurface
import com.assetboard.ui.components.rememberBackupProblem
import com.assetboard.ui.components.tilt
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(container: AppContainer) : RestoreViewModel(container) {
    val message = MutableStateFlow<String?>(null)

    fun backupNow() = action {
        val name = container.backup.backupNow(BackupKind.MANUAL)
        message.value = "已备份至 ${FixedBackupStorage.displayLocation(container.settings)}/$name"
    }

    fun reset(scope: ResetScope) = action {
        val saved = when (scope) {
            ResetScope.LEDGER_HISTORY -> container.backup.resetLedgerHistory()
            ResetScope.EVERYTHING -> container.backup.reset()
        }
        container.announce("${scope.done}。原来的数据另存为 ${saved.substringAfterLast('/')}，可在「恢复前副本」里找回")
    }
}

enum class ResetScope(
    val title: String,
    val subtitle: String,
    val confirmTitle: String,
    val confirmText: String,
    val confirmLabel: String,
    val done: String,
) {
    LEDGER_HISTORY(
        "清空资产历史",
        "保留账户和当前余额，以今天为新的期初",
        "清空资产历史？",
        "分组、账户和每个账户现在的余额都保留，今天成为新的期初。此前的估值、盘点和转账买卖流水全部删除，趋势图从今天开始画，投资账户的收益从 0 重新计。待办、日记、笔记等其他数据不受影响。",
        "清空历史",
        "已清空资产历史",
    ),
    EVERYTHING(
        "彻底清空",
        "删除全部数据，回到刚安装时的样子",
        "清空全部数据？",
        "所有资产、待办、日记、笔记、周复盘、打卡和健康记录都会删除，包括回收站，app 回到刚安装时的样子。设置和备份目录保留。",
        "全部清空",
        "已彻底清空",
    ),
}

/** Align the dividers with the text after the leading icon. */
private val RowIndent = 60.dp

/**
 * Streamlined settings organized into four focused sections:
 * 1. Account & AI Assistant (persistent login + account-bound AI key)
 * 2. Data & Fixed-Directory Backup (fixed `Documents/日盈` real-time backup, restore, trash & reset)
 * 3. Appearance & Preferences (theme, up/down colors, glass depth, network & weather)
 * 4. Reminders, Widgets & System (alarm channel, diary reminder, widgets/countdowns, update & diagnostics)
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onGroups: () -> Unit = {},
    onTrash: () -> Unit = {},
    onPreRestore: () -> Unit = {},
    onGuide: () -> Unit = {},
    onSyncAccount: () -> Unit = {},
    startRestore: Boolean = false,
) {
    val container = LocalContainer.current
    val settings = container.settings
    val vm: SettingsViewModel = viewModel { SettingsViewModel(container) }
    val context = LocalContext.current
    val theme by settings.themeMode.collectAsStateWithLifecycle()
    val upIsRed by settings.upIsRed.collectAsStateWithLifecycle()
    val currency by settings.currency.collectAsStateWithLifecycle()
    val glassMode by settings.glass.collectAsStateWithLifecycle()
    val tree by settings.backupTreeUri.collectAsStateWithLifecycle()
    val fixedDisplay by settings.fixedBackupDisplay.collectAsStateWithLifecycle()
    val lastBackup by settings.lastBackupAt.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val account by container.account.state.collectAsStateWithLifecycle()
    val networkOn by settings.networkEnabled.collectAsStateWithLifecycle()
    val interval by settings.syncIntervalMinutes.collectAsStateWithLifecycle()
    val pendingSync by settings.pendingLedgerSync.collectAsStateWithLifecycle()
    val weatherOn by settings.weatherEnabled.collectAsStateWithLifecycle()
    val allAlarms by settings.allRemindersAsAlarms.collectAsStateWithLifecycle()
    val aiKey by settings.aiApiKey.collectAsStateWithLifecycle()
    val aiModel by settings.aiModel.collectAsStateWithLifecycle()
    val diaryOn by settings.diaryReminderEnabled.collectAsStateWithLifecycle()
    val diaryAt by settings.diaryReminderMinutes.collectAsStateWithLifecycle()
    val updater = container.updater
    val update by updater.state.collectAsStateWithLifecycle()

    var showAiSheet by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var pickDiaryTime by remember { mutableStateOf(false) }
    var editMirror by remember { mutableStateOf(false) }
    var showResetPicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf<ResetScope?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ErrorDialog(error) { vm.error.value = null }
    RestoreConfirm(vm)
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.message.value = null
        }
    }

    val pickTree = rememberLauncherForActivityResult(OpenFixedDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            val repairing = tree == null && fixedDisplay == FixedBackupStorage.PRIVATE_DISPLAY
            val existing = if (lastBackup == null || repairing) {
                FixedBackupStorage.findBackupInTree(context, uri, container.backup.activeBackupFileName())
            } else null
            if (repairing && existing != null) {
                // Do not write over an old backup while the user is deciding whether to restore it.
                vm.inspect(existing.uri)
                vm.message.value = "所选目录已有备份，已打开预览。保存本机数据请选择空文件夹。"
                return@rememberLauncherForActivityResult
            }
            settings.setBackupTreeUri(uri.toString())
            if (existing != null) vm.inspect(existing.uri) else if (repairing) vm.backupNow()
        }
    }
    val pickBackup = rememberLauncherForActivityResult(OpenFixedDocument()) { uri ->
        if (uri != null) vm.inspect(uri)
    }
    val openBackup = { pickBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    var requestedRestore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startRestore) {
        if (startRestore && !requestedRestore) {
            requestedRestore = true
            openBackup()
        }
    }

    val cs = MaterialTheme.colorScheme

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                colors = glassBarColors(),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 1. Account & AI assistant: persistent session + account-bound AI configuration.
            SectionCard(Modifier.appear(0)) {
                SectionHeader("账号与智能")
                if (account.signedIn) {
                    ListRow(
                        title = account.username ?: "已登录账号",
                        subtitle = syncStatus(account, networkOn, interval, pendingSync),
                        leading = { PreferenceIcon(Icons.Outlined.Person) },
                        trailing = {
                            if (account.busy) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else if (networkOn) {
                                CompactAction("同步") {
                                    container.appScope.launch { container.account.syncNow(fromUser = true) }
                                }
                            }
                        },
                        onClick = onSyncAccount,
                    )
                } else {
                    ListRow(
                        title = "登录账号",
                        subtitle = "跨设备同步数据与 AI 密钥",
                        leading = { PreferenceIcon(Icons.Outlined.Person) },
                        onClick = onSyncAccount,
                    )
                }
                account.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "AI 助手",
                    subtitle = aiSubtitle(aiKey, aiModel, account.signedIn),
                    leading = { PreferenceIcon(Icons.Outlined.AutoAwesome) },
                    onClick = { showAiSheet = true },
                )
            }

            // 2. Data & fixed-directory backup: works out of the box in Documents/日盈 and survives uninstall.
            SectionCard(Modifier.appear(1)) {
                SectionHeader("数据与备份")
                rememberBackupProblem()?.let { problem ->
                    val failure by settings.backupError.collectAsStateWithLifecycle()
                    Row(
                        Modifier
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(cs.errorContainer)
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(problem, style = MaterialTheme.typography.bodyMedium, color = cs.onErrorContainer)
                            failure?.let {
                                Text(
                                    Dates.dateTime(it.at),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onErrorContainer.copy(alpha = 0.75f),
                                )
                            }
                        }
                        val chooseFolder = problem.startsWith("备份目录的授权") ||
                            (tree == null && failure?.reason == FixedBackupStorage.PRIVATE_WARNING)
                        TextButton(onClick = { if (chooseFolder) pickTree.launch(null) else vm.backupNow() }) {
                            Text(if (chooseFolder) "选择目录" else "立即备份", color = cs.onErrorContainer)
                        }
                    }
                }
                val locationLabel = if (tree != null) FixedBackupStorage.displayLocation(settings) else fixedDisplay.removePrefix("内部存储/")
                ListRow(
                    title = "备份目录",
                    subtitle = when {
                        tree == null && fixedDisplay == FixedBackupStorage.PRIVATE_DISPLAY -> "$locationLabel · 卸载会删除"
                        tree == null -> "$locationLabel · 固定目录自动备份"
                        else -> "$locationLabel · 同名覆盖"
                    },
                    leading = { PreferenceIcon(Icons.Outlined.Folder) },
                    onClick = { pickTree.launch(null) },
                    subtitleMaxLines = Int.MAX_VALUE,
                )
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "立即备份",
                    subtitle = lastBackup?.let { "上次备份 " + Dates.dateTime(it) } ?: "改动后自动实时写入，点此立即备份",
                    leading = { PreferenceIcon(Icons.Outlined.Backup) },
                    onClick = vm::backupNow,
                )
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "从备份恢复",
                    subtitle = "先预览内容，确认后替换本机数据",
                    leading = { PreferenceIcon(Icons.Outlined.Restore) },
                    onClick = openBackup,
                )
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "恢复前副本",
                    leading = { PreferenceIcon(Icons.Outlined.History) },
                    onClick = onPreRestore,
                )
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "回收站",
                    subtitle = "已删待办与日记保留 30 天",
                    leading = { PreferenceIcon(Icons.Outlined.Delete) },
                    onClick = onTrash,
                )
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "初始化数据",
                    leading = { PreferenceIcon(Icons.Outlined.RestartAlt) },
                    onClick = { showResetPicker = true },
                )
            }

            // 3. Appearance & preferences.
            SectionCard(Modifier.appear(2), contentPadding = PaddingValues(vertical = 4.dp)) {
                SectionHeader("外观与偏好")
                ChoiceRow(Icons.Outlined.Palette, "主题", 204.dp) {
                    SegmentedControl(
                        ThemeMode.entries,
                        theme,
                        { it.label },
                        settings::setThemeMode,
                        height = 34.dp,
                        textStyle = MaterialTheme.typography.labelMedium,
                    )
                }
                RowDivider(startIndent = RowIndent)
                ChoiceRow(Icons.AutoMirrored.Outlined.TrendingUp, "涨跌颜色", 152.dp) {
                    SegmentedControl(
                        listOf(true, false),
                        upIsRed,
                        { if (it) "红涨绿跌" else "绿涨红跌" },
                        settings::setUpIsRed,
                        height = 34.dp,
                        textStyle = MaterialTheme.typography.labelMedium,
                    )
                }
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "货币单位",
                    subtitle = currency.displayName,
                    leading = { PreferenceIcon(Icons.Outlined.Payments) },
                    onClick = { pickCurrency = true },
                )
                RowDivider(startIndent = RowIndent)
                ChoiceRow(Icons.Outlined.BlurOn, "卡片玻璃", 112.dp) {
                    SegmentedControl(
                        listOf(SettingsStore.GLASS_CLEAR, SettingsStore.GLASS_DEEP),
                        glassMode,
                        { if (it == SettingsStore.GLASS_DEEP) "深色" else "清透" },
                        settings::setGlass,
                        height = 34.dp,
                        textStyle = MaterialTheme.typography.labelMedium,
                    )
                }
                RowDivider(startIndent = RowIndent)
                SwitchRow(
                    Icons.Outlined.Public,
                    "允许联网",
                    if (networkOn) "用于云同步、AI 助手与节假日更新" else "纯离线模式，不发起任何网络请求",
                    networkOn,
                ) {
                    settings.setBool(settings.networkEnabled, it)
                }
                if (networkOn) {
                    RowDivider(startIndent = RowIndent)
                    SwitchRow(Icons.Outlined.WbSunny, "日记自动带入天气", null, weatherOn) {
                        settings.setBool(settings.weatherEnabled, it)
                    }
                }
            }

            // 4. Reminders, widgets & updates.
            SectionCard(Modifier.appear(3)) {
                SectionHeader("提醒、小组件与更新")
                ListRow(
                    title = "提醒设置检查",
                    subtitle = "通知、精确闹钟与后台自启动自检",
                    leading = { PreferenceIcon(Icons.Outlined.NotificationsActive) },
                    onClick = onGuide,
                )
                RowDivider(startIndent = RowIndent)
                SwitchRow(Icons.Outlined.Alarm, "所有提醒走闹钟通道", "深度休眠时也准时响铃", allAlarms) {
                    settings.setBool(settings.allRemindersAsAlarms, it)
                    container.appScope.launch { runCatching { container.reminders.syncAll(fromBoot = false) } }
                }
                RowDivider(startIndent = RowIndent)
                SwitchRow(
                    Icons.Outlined.EditNote, "每晚提醒写日记",
                    if (diaryOn) "当天写过日记就跳过提醒" else "定时提醒记录当天日记", diaryOn,
                ) {
                    settings.setBool(settings.diaryReminderEnabled, it)
                    container.reminders.scheduleDiaryReminder()
                }
                if (diaryOn) {
                    ListRow(
                        title = "提醒时间",
                        modifier = Modifier.padding(start = RowIndent - 16.dp),
                        trailing = { Text("%02d:%02d".format(diaryAt / 60, diaryAt % 60), color = cs.primary) },
                        onClick = { pickDiaryTime = true },
                    )
                }
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "桌面小组件",
                    subtitle = "待办、笔记、资产看板与倒数日",
                    leading = { PreferenceIcon(Icons.Outlined.Widgets) },
                    trailing = {
                        CompactAction("倒数日") {
                            context.startActivity(WidgetSheetActivity.intent(context, WidgetSheetActivity.COUNTDOWN_LIST))
                        }
                    },
                    onClick = { context.startActivity(WidgetSheetActivity.intent(context, WidgetSheetActivity.WIDGET_GALLERY)) },
                )
                RowDivider(startIndent = RowIndent)
                ListRow(
                    title = "检查更新",
                    subtitle = updateSummary(update, updater.currentVersion),
                    leading = { PreferenceIcon(Icons.Outlined.SystemUpdate) },
                    onClick = updater::checkNow,
                )
                Row(Modifier.padding(start = RowIndent - 8.dp)) {
                    CompactAction("下载镜像") { editMirror = true }
                    CompactAction("导出诊断") {
                        scope.launch {
                            runCatching { shareDiagnostics(context, settings) }
                                .onFailure { snackbar.showSnackbar("无法生成诊断文件：${it.message ?: "写入失败"}") }
                        }
                    }
                }
            }

            AboutCard(BuildConfigInfo.versionName(context), Modifier.appear(4))
        }
    }

    if (showAiSheet) {
        AiConfigSheet(
            onDismiss = { showAiSheet = false },
            onSaved = { vm.message.value = "AI 助手配置已保存" },
        )
    }

    if (pickCurrency) {
        ListPickerDialog(
            title = "货币单位",
            items = CurrencyUnit.entries,
            label = { it.displayName },
            subtitle = { if (it == currency) "当前使用" else it.code },
            onPick = { settings.setCurrency(it); pickCurrency = false },
            onDismiss = { pickCurrency = false },
        )
    }

    if (showResetPicker) {
        AlertDialog(
            onDismissRequest = { showResetPicker = false },
            title = { Text("数据初始化") },
            text = {
                Column(Modifier.verticalScrollWithIndicator(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "执行前会自动另存一份当前数据，可在「恢复前副本」里一键找回。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    ResetScope.entries.forEach { resetScope ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceVariant.copy(alpha = 0.45f))
                                .clickable {
                                    showResetPicker = false
                                    confirmReset = resetScope
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconTile(
                                if (resetScope == ResetScope.EVERYTHING) Icons.Outlined.RestartAlt else Icons.Outlined.History,
                                cs.error,
                                size = 30.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(resetScope.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(resetScope.subtitle, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showResetPicker = false }) { Text("取消") }
            },
        )
    }

    confirmReset?.let { resetScope ->
        ConfirmDialog(
            title = resetScope.confirmTitle,
            text = resetScope.confirmText + "\n\n执行前会自动另存一份当前数据，可以在「恢复前副本」里一键还原。" +
                if (account.signedIn) "下次同步会把这次更改应用到云端和其他设备。" else "",
            confirmLabel = resetScope.confirmLabel,
            destructive = true,
            onConfirm = { confirmReset = null; vm.reset(resetScope) },
            onDismiss = { confirmReset = null },
        )
    }
    if (editMirror) {
        MirrorDialog(updater) { editMirror = false }
    }
    if (pickDiaryTime) {
        com.assetboard.ui.todo.TimePickDialog(
            initial = java.time.LocalTime.of(diaryAt / 60, diaryAt % 60),
            onDismiss = { pickDiaryTime = false },
            onPick = {
                pickDiaryTime = false
                settings.setDiaryReminderMinutes(it.hour * 60 + it.minute)
                container.reminders.scheduleDiaryReminder()
            },
        )
    }
}

private fun aiSubtitle(apiKey: String, model: String, signedIn: Boolean): String {
    val activeModel = model.ifBlank { SettingsStore.DEFAULT_AI_MODEL }
    if (apiKey.isBlank()) {
        return "未配置 API Key · 点击选择服务商并绑定"
    }
    return if (signedIn) "$activeModel · 已与账号绑定同步" else "$activeModel · 已配置本机密钥"
}

@Composable
private fun CompactAction(
    label: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

/** The diagnostics as a text file, to whatever the user shares it with. */
private suspend fun shareDiagnostics(context: android.content.Context, settings: SettingsStore) {
    val file = com.assetboard.data.CrashLog.diagnostics(context, settings)
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "日盈诊断信息")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "导出诊断"))
}

@Composable
private fun PreferenceIcon(icon: ImageVector) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (dark) Color.White.copy(alpha = 0.07f) else cs.onSurface.copy(alpha = 0.05f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListRow(
        title = title,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        subtitle = subtitle,
        leading = { PreferenceIcon(icon) },
        trailing = { Switch(checked, onCheckedChange = null) },
        chevron = false,
    )
}

/** Give the options their own line when the title and scaled labels cannot share a row. */
@Composable
private fun ChoiceRow(icon: ImageVector, title: String, controlWidth: Dp, control: @Composable () -> Unit) {
    val space = AppTheme.spacing
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = space.lg, vertical = space.sm)) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val targetWidth = controlWidth * scale
        val label: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.md)) {
                PreferenceIcon(icon)
                Text(title, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (maxWidth < targetWidth + 52.dp + 16.dp * title.length * scale) {
            Column(verticalArrangement = Arrangement.spacedBy(space.sm)) {
                label()
                control()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { label() }
                Box(Modifier.width(targetWidth)) { control() }
            }
        }
    }
}

/** Slim brand card at the bottom of Settings without duplicating backup actions. */
@Composable
private fun AboutCard(version: String, modifier: Modifier = Modifier) {
    val extra = AppTheme.extra
    Row(
        modifier
            .fillMaxWidth()
            .tilt()
            .heroSurface(MaterialTheme.shapes.extraLarge, extra)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .shadow(4.dp, RoundedCornerShape(13.dp))
                .clip(RoundedCornerShape(13.dp))
                .paint(painterResource(R.drawable.ic_launcher_background), contentScale = ContentScale.FillBounds),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, modifier = Modifier.requiredSize(44.dp * 108f / 66f))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("日盈", style = MaterialTheme.typography.titleMedium, color = extra.onHero)
                Text(" Gain · v$version", style = MaterialTheme.typography.labelMedium, color = extra.onHeroMuted, modifier = Modifier.padding(bottom = 1.dp))
            }
            Text("日日行动，日日有盈 · 本地优先，多端随行", style = MaterialTheme.typography.bodySmall, color = extra.onHero.copy(alpha = 0.85f))
        }
    }
}
