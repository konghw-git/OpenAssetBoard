package com.assetboard.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.BuildConfig
import com.assetboard.BuildConfigInfo
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import com.assetboard.data.CrashLog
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
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberBackupProblem
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.sync.syncStatus
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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
        "所有资产、待办、日记、笔记、打卡和健康记录都会删除，包括回收站，app 回到刚安装时的样子。设置和备份目录保留。",
        "全部清空",
        "已彻底清空",
    ),
}

/** Align dividers with row titles after the 32dp squircle icon tile (16 + 32 + 12 = 60dp). */
internal val SettingsRowIndent = 60.dp

/**
 * Streamlined settings organized into four focused sections:
 * 1. Account & AI Assistant (persistent login + account-bound AI key)
 * 2. Data & Fixed-Directory Backup (fixed `Documents/日盈` real-time backup, restore, trash & reset)
 * 3. Appearance & Preferences (theme, up/down colors, account groups, currency, glass depth, network & weather)
 * 4. Reminders, Widgets & System (alarm channel, diary reminder, widgets, countdowns, update, mirror & diagnostics)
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
    val autoBackupOn by settings.autoBackupEnabled.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val account by container.account.state.collectAsStateWithLifecycle()
    val networkOn by settings.networkEnabled.collectAsStateWithLifecycle()
    val interval by settings.syncIntervalMinutes.collectAsStateWithLifecycle()
    val pendingSync by settings.pendingLedgerSync.collectAsStateWithLifecycle()
    val weatherOn by settings.weatherEnabled.collectAsStateWithLifecycle()
    val holidayUpdateOn by settings.holidayUpdateEnabled.collectAsStateWithLifecycle()
    val autoUpdateOn by settings.autoUpdateCheck.collectAsStateWithLifecycle()
    val allAlarms by settings.allRemindersAsAlarms.collectAsStateWithLifecycle()
    val aiKey by settings.aiApiKey.collectAsStateWithLifecycle()
    val aiModel by settings.aiModel.collectAsStateWithLifecycle()
    val autonomyMode by settings.assistantAutonomyMode.collectAsStateWithLifecycle()
    val diaryOn by settings.diaryReminderEnabled.collectAsStateWithLifecycle()
    val diaryAt by settings.diaryReminderMinutes.collectAsStateWithLifecycle()
    val updater = container.updater
    val update by updater.state.collectAsStateWithLifecycle()

    var showAiSheet by remember { mutableStateOf(false) }
    var pickAutonomy by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var pickDiaryTime by remember { mutableStateOf(false) }
    var editMirror by remember { mutableStateOf(false) }
    var showDiagnosticsPreview by remember { mutableStateOf(false) }
    var showResetPicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf<ResetScope?>(null) }
    var pendingTreeConflict by remember { mutableStateOf<Pair<Uri, Uri>?>(null) }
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
            val existing = FixedBackupStorage.findBackupInTree(context, uri, container.backup.activeBackupFileName())
            if (existing != null) {
                // Never bind backupTreeUri before the user decides: binding it now would let real-time
                // auto-backup overwrite a pre-reinstall or historical backup file before restore.
                pendingTreeConflict = uri to existing.uri
                return@rememberLauncherForActivityResult
            }
            settings.setBackupTreeUri(uri.toString())
            if (repairing) vm.backupNow()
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
    val dark = cs.background.luminance() < 0.5f

    // Domain-coded soft-tinted icon palette calibrated for both light mineral and dark obsidian themes.
    val aiTint = if (dark) Color(0xFF9AA8FF) else Color(0xFF5B6CE2)
    val trashTint = if (dark) Color(0xFFE89AA5) else Color(0xFFB55A67)
    val violetTint = if (dark) Color(0xFFB7A0E2) else Color(0xFF7B5FB8)
    val tealTint = if (dark) Color(0xFF74CBDA) else Color(0xFF287F8C)
    val oceanTint = if (dark) Color(0xFF7BC4FA) else Color(0xFF3376B8)
    val goldTint = if (dark) Color(0xFFEBC06A) else Color(0xFFC28725)
    val steelTint = if (dark) Color(0xFF9AC0E8) else Color(0xFF476999)

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = { SettingsArtHeader(onBack = onBack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Account & AI assistant: persistent session + account-bound AI configuration.
            SectionCard(Modifier.appear(0)) {
                SectionHeader("账号与智能")
                if (account.signedIn) {
                    ListRow(
                        title = account.username ?: "已登录账号",
                        subtitle = syncStatus(account, networkOn, interval, pendingSync),
                        leading = { SettingsIconTile(Icons.Outlined.Person, cs.primary) },
                        trailing = {
                            if (account.busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else if (networkOn) {
                                PillAction("同步", cs.primary) {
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
                        leading = { SettingsIconTile(Icons.Outlined.Person, cs.primary) },
                        onClick = onSyncAccount,
                    )
                }
                account.error?.let { err ->
                    Row(
                        Modifier
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(cs.errorContainer.copy(alpha = if (dark) 0.50f else 0.78f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = cs.error, modifier = Modifier.size(16.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer, modifier = Modifier.weight(1f))
                    }
                }
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "AI 助手",
                    subtitle = aiSubtitle(aiKey, aiModel, account.signedIn, autonomyMode),
                    leading = { SettingsIconTile(Icons.Outlined.AutoAwesome, aiTint) },
                    onClick = { showAiSheet = true },
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "AI 权限与本机记忆",
                    subtitle = "${autonomyLabel(autonomyMode)} · 核心记忆与对话记录仅保存在本机，可在 AI 页顶栏查看或清空",
                    leading = { SettingsIconTile(Icons.Outlined.Security, aiTint) },
                    onClick = { pickAutonomy = true },
                    subtitleMaxLines = 3,
                )
            }

            // 2. Data & fixed-directory backup: works out of the box in Documents/日盈 and survives uninstall.
            SectionCard(Modifier.appear(1)) {
                SectionHeader("数据与备份")
                rememberBackupProblem()?.let { problem ->
                    val failure by settings.backupError.collectAsStateWithLifecycle()
                    val chooseFolder = problem.startsWith("备份目录的授权") ||
                        (tree == null && (failure?.reason == FixedBackupStorage.PRIVATE_WARNING || failure?.reason == FixedBackupStorage.REINSTALL_CONFLICT_WARNING))
                    BackupProblemBanner(
                        problem = problem,
                        failedAt = failure?.at,
                        actionLabel = if (chooseFolder) "选择目录" else "立即备份",
                        onAction = { if (chooseFolder) pickTree.launch(null) else vm.backupNow() },
                    )
                }
                val locationLabel = (if (tree != null) FixedBackupStorage.displayLocation(settings) else fixedDisplay)
                    .removePrefix("内部存储/")
                ListRow(
                    title = "备份目录",
                    subtitle = when {
                        tree == null && fixedDisplay == FixedBackupStorage.PRIVATE_DISPLAY -> "$locationLabel · 卸载会删除"
                        tree == null -> "$locationLabel · 固定目录自动备份"
                        else -> "$locationLabel · 同名覆盖"
                    },
                    leading = { SettingsIconTile(Icons.Outlined.Folder, cs.secondary) },
                    onClick = { pickTree.launch(null) },
                    subtitleMaxLines = Int.MAX_VALUE,
                )
                RowDivider(startIndent = SettingsRowIndent)
                SwitchRow(
                    Icons.Outlined.Sync,
                    cs.secondary,
                    "实时自动备份",
                    if (autoBackupOn) "数据改动后自动静默更新本机备份" else "已暂停自动备份，仅在点击「立即备份」时写入",
                    autoBackupOn,
                ) {
                    settings.setBool(settings.autoBackupEnabled, it)
                    if (it) container.backup.noteLocalChange(container.appScope)
                }
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "立即备份",
                    subtitle = lastBackup?.let { "上次备份 " + Dates.dateTime(it) } ?: "改动后自动实时写入，点此立即备份",
                    leading = { SettingsIconTile(Icons.Outlined.Backup, cs.secondary) },
                    onClick = vm::backupNow,
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "从备份恢复",
                    subtitle = "先预览内容，确认后替换本机数据",
                    leading = { SettingsIconTile(Icons.Outlined.Restore, cs.secondary) },
                    onClick = openBackup,
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "恢复前副本",
                    subtitle = "每次恢复或初始化前自动留存本地快照",
                    leading = { SettingsIconTile(Icons.Outlined.History, cs.secondary) },
                    onClick = onPreRestore,
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "回收站",
                    subtitle = "已删待办、清单、日记和笔记保留 30 天",
                    leading = { SettingsIconTile(Icons.Outlined.Delete, trashTint) },
                    onClick = onTrash,
                )
                RowDivider(startIndent = SettingsRowIndent)
                CompositionLocalProvider(LocalContentColor provides cs.error) {
                    ListRow(
                        title = "初始化数据",
                        subtitle = "清空本地账本或重置全部数据",
                        leading = { SettingsIconTile(Icons.Outlined.RestartAlt, cs.error) },
                        onClick = { showResetPicker = true },
                    )
                }
            }

            // 3. Appearance & preferences.
            SectionCard(Modifier.appear(2)) {
                SectionHeader("外观与偏好")
                ChoiceRow(Icons.Outlined.Palette, violetTint, "主题", 228.dp) {
                    SegmentedControl(
                        ThemeMode.entries,
                        theme,
                        { it.label },
                        settings::setThemeMode,
                        height = 34.dp,
                        textStyle = MaterialTheme.typography.labelMedium,
                    )
                }
                RowDivider(startIndent = SettingsRowIndent)
                ChoiceRow(Icons.AutoMirrored.Outlined.TrendingUp, cs.tertiary, "涨跌颜色", 172.dp) {
                    SegmentedControl(
                        listOf(true, false),
                        upIsRed,
                        { if (it) "红涨绿跌" else "绿涨红跌" },
                        settings::setUpIsRed,
                        height = 34.dp,
                        textStyle = MaterialTheme.typography.labelMedium,
                    )
                }
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "账户分组管理",
                    subtitle = "调整资产与负债分组、图标与顺序",
                    leading = { SettingsIconTile(Icons.Outlined.Category, tealTint) },
                    onClick = onGroups,
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "货币单位",
                    subtitle = currency.displayName,
                    leading = { SettingsIconTile(Icons.Outlined.Payments, cs.secondary) },
                    onClick = { pickCurrency = true },
                )
                RowDivider(startIndent = SettingsRowIndent)
                ChoiceRow(Icons.Outlined.BlurOn, cs.tertiary, "卡片玻璃", 124.dp) {
                    SegmentedControl(
                        listOf(SettingsStore.GLASS_CLEAR, SettingsStore.GLASS_DEEP),
                        glassMode,
                        { if (it == SettingsStore.GLASS_DEEP) "深色" else "清透" },
                        settings::setGlass,
                        height = 34.dp,
                        textStyle = MaterialTheme.typography.labelMedium,
                    )
                }
                RowDivider(startIndent = SettingsRowIndent)
                SwitchRow(
                    Icons.Outlined.Public,
                    oceanTint,
                    "允许联网",
                    if (networkOn) "用于云同步、AI 助手与节假日更新" else "纯离线模式，不发起任何网络请求",
                    networkOn,
                ) {
                    settings.setBool(settings.networkEnabled, it)
                }
                if (networkOn) {
                    RowDivider(startIndent = SettingsRowIndent)
                    SwitchRow(
                        Icons.Outlined.WbSunny,
                        goldTint,
                        "日记自动带入天气",
                        "写日记时自动补充当天天气",
                        weatherOn,
                    ) {
                        settings.setBool(settings.weatherEnabled, it)
                    }
                    RowDivider(startIndent = SettingsRowIndent)
                    SwitchRow(
                        Icons.Outlined.Event,
                        tealTint,
                        "节假日在线更新",
                        "每年底自动更新下一年度法定节假日与调休安排",
                        holidayUpdateOn,
                    ) {
                        settings.setBool(settings.holidayUpdateEnabled, it)
                    }
                }
            }

            // 4. Reminders, widgets & system updates.
            SectionCard(Modifier.appear(3)) {
                SectionHeader("提醒、小组件与更新")
                ListRow(
                    title = "提醒设置检查",
                    subtitle = "通知、精确闹钟与后台自启动自检",
                    leading = { SettingsIconTile(Icons.Outlined.NotificationsActive, cs.primary) },
                    onClick = onGuide,
                )
                RowDivider(startIndent = SettingsRowIndent)
                SwitchRow(
                    Icons.Outlined.Alarm,
                    cs.secondary,
                    "所有提醒走闹钟通道",
                    "深度休眠时也准时响铃",
                    allAlarms,
                ) {
                    settings.setBool(settings.allRemindersAsAlarms, it)
                    container.appScope.launch { runCatching { container.reminders.syncAll(fromBoot = false) } }
                }
                RowDivider(startIndent = SettingsRowIndent)
                SwitchRow(
                    Icons.Outlined.EditNote,
                    violetTint,
                    "每晚提醒写日记",
                    if (diaryOn) "当天写过日记就跳过提醒" else "定时提醒记录当天日记",
                    diaryOn,
                ) {
                    settings.setBool(settings.diaryReminderEnabled, it)
                    container.reminders.scheduleDiaryReminder()
                }
                if (diaryOn) {
                    RowDivider(startIndent = SettingsRowIndent)
                    ListRow(
                        title = "提醒时间",
                        modifier = Modifier.padding(start = SettingsRowIndent - 16.dp),
                        trailing = {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cs.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    String.format(Locale.US, "%02d:%02d", diaryAt / 60, diaryAt % 60),
                                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.primary,
                                )
                            }
                        },
                        onClick = { pickDiaryTime = true },
                    )
                }
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "桌面小组件",
                    subtitle = "待办、笔记与资产看板桌面组件",
                    leading = { SettingsIconTile(Icons.Outlined.Widgets, goldTint) },
                    onClick = { context.startActivity(WidgetSheetActivity.intent(context, WidgetSheetActivity.WIDGET_GALLERY)) },
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "倒数日",
                    subtitle = "管理重要纪念日、目标日与桌面倒数日",
                    leading = { SettingsIconTile(Icons.Outlined.Event, goldTint) },
                    onClick = { context.startActivity(WidgetSheetActivity.intent(context, WidgetSheetActivity.COUNTDOWN_LIST)) },
                )
                RowDivider(startIndent = SettingsRowIndent)
                SwitchRow(
                    Icons.Outlined.SystemUpdate,
                    steelTint,
                    "启动自动检查更新",
                    if (networkOn) "每天首次启动时静默检查新版本" else "需先开启「允许联网」后生效",
                    autoUpdateOn,
                ) {
                    settings.setBool(settings.autoUpdateCheck, it)
                }
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "检查更新",
                    subtitle = updateSummary(update, updater.currentVersion),
                    leading = { SettingsIconTile(Icons.Outlined.SystemUpdate, steelTint) },
                    onClick = updater::checkNow,
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "下载镜像",
                    subtitle = "测速或切换安装包加速下载源",
                    leading = { SettingsIconTile(Icons.Outlined.Speed, steelTint) },
                    onClick = { editMirror = true },
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "诊断日志",
                    subtitle = "预览已脱敏的崩溃与异常记录，或一键清空旧日志",
                    leading = { SettingsIconTile(Icons.Outlined.Description, steelTint) },
                    onClick = { showDiagnosticsPreview = true },
                )
                RowDivider(startIndent = SettingsRowIndent)
                ListRow(
                    title = "导出诊断",
                    subtitle = "生成本机日志与配置摘要用于排查问题",
                    leading = { SettingsIconTile(Icons.Outlined.Description, steelTint) },
                    onClick = {
                        scope.launch {
                            runCatching { shareDiagnostics(context, settings) }
                                .onFailure { snackbar.showSnackbar("无法生成诊断文件：${it.message ?: "写入失败"}") }
                        }
                    },
                )
            }

            AboutCard(
                version = BuildConfigInfo.versionName(context).ifBlank { BuildConfig.VERSION_NAME },
                modifier = Modifier.appear(4),
            )
        }
    }

    if (showAiSheet) {
        AiConfigSheet(
            onDismiss = { showAiSheet = false },
            onSaved = { vm.message.value = "AI 助手配置已保存" },
        )
    }

    if (pickAutonomy) {
        val modes = listOf("smart", "confirm_all", "read_only")
        ListPickerDialog(
            title = "AI 自治权限模式",
            items = modes,
            label = ::autonomyLabel,
            subtitle = ::autonomyDescription,
            selected = { it == autonomyMode },
            onPick = {
                settings.setAssistantAutonomyMode(it)
                pickAutonomy = false
            },
            onDismiss = { pickAutonomy = false },
        )
    }

    pendingTreeConflict?.let { (treeUri, existingDocUri) ->
        AlertDialog(
            onDismissRequest = { pendingTreeConflict = null },
            title = { Text("所选目录已有备份文件", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "检测到所选文件夹中已存在同名备份「${container.backup.activeBackupFileName()}」。为保护重装前或历史备份数据，在你确认恢复或手动覆盖前，日盈不会自动覆写该文件。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "• 若你想找回旧备份：点击「预览并恢复」，确认恢复后会自动绑定该目录。\n• 若你想用当前本机数据覆盖旧文件：点击「立即备份覆盖」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            pendingTreeConflict = null
                            settings.setBackupTreeUri(treeUri.toString())
                            vm.backupNow()
                        },
                    ) {
                        Text("立即备份覆盖", color = cs.error)
                    }
                    TextButton(
                        onClick = {
                            pendingTreeConflict = null
                            vm.inspect(existingDocUri, onConfirmed = { settings.setBackupTreeUri(treeUri.toString()) })
                        },
                    ) {
                        Text("预览并恢复")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTreeConflict = null }) { Text("取消") }
            },
        )
    }

    if (showDiagnosticsPreview) {
        var logText by remember { mutableStateOf(CrashLog.read(context)) }
        AlertDialog(
            onDismissRequest = { showDiagnosticsPreview = false },
            title = { Text("本机诊断日志", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "仅保存在本机，已自动对本地路径、私有域名参数与凭据做脱敏处理。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 320.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(cs.surfaceContainerHigh.copy(alpha = if (dark) 0.72f else 0.85f))
                            .border(0.5.dp, cs.outlineVariant.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                            .verticalScrollWithIndicator(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            logText.ifBlank { "当前没有崩溃或异常退出记录。" },
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = if (logText.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (logText.isNotBlank()) {
                        TextButton(
                            onClick = {
                                CrashLog.clear(context)
                                logText = ""
                                vm.message.value = "已清空本机诊断日志"
                            },
                        ) {
                            Text("清空日志", color = cs.error)
                        }
                    }
                    TextButton(
                        onClick = {
                            showDiagnosticsPreview = false
                            scope.launch {
                                runCatching { shareDiagnostics(context, settings) }
                                    .onFailure { snackbar.showSnackbar("无法生成诊断文件：${it.message ?: "写入失败"}") }
                            }
                        },
                    ) {
                        Text("导出")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiagnosticsPreview = false }) { Text("关闭") }
            },
        )
    }

    if (pickCurrency) {
        ListPickerDialog(
            title = "货币单位",
            items = CurrencyUnit.entries,
            label = { it.displayName },
            subtitle = { if (it == currency) "当前使用" else it.code },
            selected = { it == currency },
            onPick = { settings.setCurrency(it); pickCurrency = false },
            onDismiss = { pickCurrency = false },
        )
    }

    if (showResetPicker) {
        AlertDialog(
            onDismissRequest = { showResetPicker = false },
            title = { Text("数据初始化", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(Modifier.verticalScrollWithIndicator(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "执行前会自动另存一份当前数据，可在「恢复前副本」里一键找回。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    ResetScope.entries.forEach { resetScope ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cs.error.copy(alpha = if (dark) 0.12f else 0.06f))
                                .border(0.5.dp, cs.error.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                                .clickable {
                                    showResetPicker = false
                                    confirmReset = resetScope
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SettingsIconTile(
                                icon = if (resetScope == ResetScope.EVERYTHING) Icons.Outlined.RestartAlt else Icons.Outlined.History,
                                tint = cs.error,
                                size = 32.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(resetScope.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                                Text(resetScope.subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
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

/**
 * Editorial art top bar for Settings: glass back chip beside a hand-drawn watercolor compass-gear
 * emblem and serif gradient "设置" wordmark with a curved brush flourish underline.
 */
@Composable
private fun SettingsArtHeader(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val wordBrush = if (dark) {
        Brush.linearGradient(listOf(Color(0xFFF6FBF9), Color(0xFFAEDDCE)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF0E1D19), Color(0xFF1E5649), Color(0xFF2B6978)))
    }
    val flourishColor = if (dark) Color(0xFF7BC4FA) else Color(0xFF2E7D6B)

    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 10.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Spacer(Modifier.width(4.dp))
        SettingsDoodleIcon(Modifier.size(32.dp))
        Spacer(Modifier.width(7.dp))
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                "设置",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black,
                    fontSize = 26.sp,
                    letterSpacing = 1.5.sp,
                    brush = wordBrush,
                ),
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
            )
            Canvas(Modifier.width(44.dp).height(4.dp).offset(y = (-2).dp)) {
                val p = Path().apply {
                    moveTo(1.dp.toPx(), size.height * 0.78f)
                    quadraticTo(size.width * 0.45f, 0f, size.width - 1.dp.toPx(), size.height * 0.52f)
                }
                drawPath(
                    p,
                    color = flourishColor.copy(alpha = 0.52f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

/** Hand-drawn editorial doodle emblem: watercolor emerald/sky/gold wash + sketched compass-gear + 4-point sparkle. */
@Composable
private fun SettingsDoodleIcon(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val ink = if (dark) Color(0xFFEAF6F2) else Color(0xFF152924)
    val mint = if (dark) Color(0xFF7ADDC0) else Color(0xFF28856E)
    val gold = if (dark) Color(0xFFF0CF85) else Color(0xFFD99A2E)
    val sky = if (dark) Color(0xFF7BC4FA) else Color(0xFF3E8EE0)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.47f
        val cy = h * 0.55f

        // Soft pastel watercolor washes behind the ink sketch.
        drawCircle(mint.copy(alpha = if (dark) 0.24f else 0.18f), w * 0.33f, Offset(w * 0.45f, h * 0.56f))
        drawCircle(gold.copy(alpha = if (dark) 0.22f else 0.20f), w * 0.20f, Offset(w * 0.73f, h * 0.28f))
        drawCircle(sky.copy(alpha = if (dark) 0.18f else 0.14f), w * 0.19f, Offset(w * 0.26f, h * 0.32f))

        val stroke = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outerR = w * 0.26f
        val toothOuter = w * 0.34f
        // Six subtle compass-gear notches around the dial.
        for (i in 0 until 6) {
            val angle = (i * 60.0 + 15.0) * PI / 180.0
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            drawLine(
                color = ink,
                start = Offset(cx + cosA * outerR, cy + sinA * outerR),
                end = Offset(cx + cosA * toothOuter, cy + sinA * toothOuter),
                strokeWidth = 1.75.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // Slightly organic sketched compass dial ring.
        val dial = Path().apply {
            moveTo(cx, cy - outerR)
            cubicTo(cx + outerR * 0.62f, cy - outerR * 1.02f, cx + outerR * 1.04f, cy - outerR * 0.54f, cx + outerR, cy + outerR * 0.04f)
            cubicTo(cx + outerR * 0.96f, cy + outerR * 0.64f, cx + outerR * 0.52f, cy + outerR * 1.04f, cx - outerR * 0.06f, cy + outerR)
            cubicTo(cx - outerR * 0.64f, cy + outerR * 0.96f, cx - outerR * 1.04f, cy + outerR * 0.50f, cx - outerR, cy - outerR * 0.06f)
            cubicTo(cx - outerR * 0.96f, cy - outerR * 0.62f, cx - outerR * 0.54f, cy - outerR, cx, cy - outerR)
        }
        drawPath(dial, color = ink, style = stroke)

        // Diagonal sketched compass needle inside the dial.
        val needle = Path().apply {
            moveTo(cx + w * 0.13f, cy - h * 0.13f)
            lineTo(cx + w * 0.04f, cy + h * 0.04f)
            lineTo(cx - w * 0.13f, cy + h * 0.13f)
            lineTo(cx - w * 0.04f, cy - h * 0.04f)
            close()
        }
        drawPath(needle, color = mint.copy(alpha = if (dark) 0.35f else 0.28f))
        drawPath(needle, color = mint, style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(gold, 1.7.dp.toPx(), Offset(cx, cy))

        // Hand-drawn 4-point star sparkle top-right.
        val sx = w * 0.80f
        val sy = h * 0.20f
        val sr = w * 0.11f
        val star = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(star, color = gold)
        // Companion ink dot sparkle top-left.
        drawCircle(ink.copy(alpha = 0.72f), 1.25.dp.toPx(), Offset(w * 0.19f, h * 0.22f))
    }
}

/** Shared Liquid Glass header for all Settings sub-screens. */
@Composable
internal fun SettingsSubHeader(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp)
                .semantics { heading() },
        )
        Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** Cohesive soft-tinted squircle icon tile with translucent wash, hairline rim, and crisp tinted icon. */
@Composable
internal fun SettingsIconTile(
    icon: ImageVector,
    tint: Color,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape((size.value * 0.3125f).dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = if (dark) 0.20f else 0.12f))
            .border(0.5.dp, tint.copy(alpha = if (dark) 0.34f else 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.56f))
    }
}

@Composable
private fun BackupProblemBanner(
    problem: String,
    failedAt: Long?,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(cs.errorContainer.copy(alpha = if (dark) 0.55f else 0.85f))
            .border(0.5.dp, cs.error.copy(alpha = 0.28f), MaterialTheme.shapes.medium)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(cs.error.copy(alpha = if (dark) 0.24f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.WarningAmber, null, tint = cs.error, modifier = Modifier.size(18.dp))
            }
            Text(
                problem,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (failedAt != null) {
                Text(
                    Dates.dateTime(failedAt),
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onErrorContainer.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        role = Role.Button,
                        interactionSource = interaction,
                        indication = null,
                        onClick = onAction,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .pressScale(interaction, 0.95f)
                        .clip(RoundedCornerShape(50))
                        .background(cs.error)
                        .heightIn(min = 34.dp)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = cs.onError)
                }
            }
        }
    }
}

@Composable
private fun PillAction(
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .pressScale(interaction, 0.95f)
                .clip(RoundedCornerShape(50))
                .background(tint.copy(alpha = 0.12f))
                .heightIn(min = 32.dp)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = tint)
        }
    }
}

private fun autonomyLabel(mode: String): String = when (mode) {
    "read_only" -> "仅只读问答"
    "confirm_all" -> "每次写入前确认"
    else -> "智能自治"
}

private fun autonomyDescription(mode: String): String = when (mode) {
    "read_only" -> "仅允许检索分析与回答，不执行任何数据写入"
    "confirm_all" -> "所有新增、修改或删除提案都必须手动确认后才落库"
    else -> "常规低风险记录可自动完成并支持一键回滚，高风险操作先确认"
}

private fun aiSubtitle(apiKey: String, model: String, signedIn: Boolean, autonomyMode: String): String {
    val activeModel = model.ifBlank { SettingsStore.DEFAULT_AI_MODEL }
    val modeText = autonomyLabel(autonomyMode)
    if (apiKey.isBlank()) {
        return "未配置 API Key · $modeText · 点击选择服务商并绑定"
    }
    val syncText = if (signedIn) "已与账号绑定同步" else "已配置本机密钥"
    return "$activeModel · $modeText · $syncText"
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
private fun SwitchRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListRow(
        title = title,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        subtitle = subtitle,
        leading = { SettingsIconTile(icon, tint) },
        trailing = { Switch(checked, onCheckedChange = null) },
        chevron = false,
    )
}

/** Give the options their own line when the title and scaled labels cannot comfortably share a row. */
@Composable
private fun ChoiceRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    controlWidth: Dp,
    control: @Composable () -> Unit,
) {
    val space = AppTheme.spacing
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = space.lg)) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val effectiveWidth = maxWidth / scale
        val labelNeeded = 44.dp + 17.dp * title.length + 12.dp
        val stack = effectiveWidth < controlWidth + labelNeeded
        val label: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.md)) {
                SettingsIconTile(icon, tint)
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (stack) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = space.sm),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                label()
                control()
            }
        } else {
            val targetWidth = (controlWidth * scale).coerceAtMost(maxWidth - labelNeeded * scale)
            Row(
                Modifier.fillMaxWidth().padding(vertical = space.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.sm),
            ) {
                Box(Modifier.weight(1f)) { label() }
                Box(Modifier.width(targetWidth)) { control() }
            }
        }
    }
}

/** Luminous frosted glass brand card at the bottom of Settings. */
@Composable
private fun AboutCard(version: String, modifier: Modifier = Modifier) {
    val extra = AppTheme.extra
    val a = extra.aurora
    val shape = MaterialTheme.shapes.extraLarge
    Box(
        modifier
            .fillMaxWidth()
            .auroraSurface(shape, a, elevation = 6.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        OnAurora {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .shadow(4.dp, RoundedCornerShape(14.dp), ambientColor = a.shadow, spotColor = a.shadow)
                        .clip(RoundedCornerShape(14.dp))
                        .paint(painterResource(R.drawable.ic_launcher_background), contentScale = ContentScale.FillBounds)
                        .border(0.75.dp, a.paneRim, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.requiredSize(46.dp * 108f / 66f),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "日盈 Gain",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = a.ink,
                            maxLines = 1,
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(a.pane)
                                .border(0.6.dp, a.paneRim, RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "v$version",
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = a.accent,
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        "本地优先 · 资产、待办、AI 与写作一体化",
                        style = MaterialTheme.typography.bodySmall,
                        color = a.inkMuted,
                    )
                }
            }
        }
    }
}
