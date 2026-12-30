package com.assetboard.ui.settings

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.assetboard.reminder.ReminderScheduler
import com.assetboard.reminder.RingService
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora

private enum class Check { OK, MISSING, UNKNOWN }

/** Opens the first of [intents] that resolves, else the app's own settings page. */
private fun Context.openFirst(vararg intents: Intent) {
    for (i in intents) {
        val ok = runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (ok) return
    }
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Walks through everything reliable reminders need on Android. System permissions are checked
 * live on every resume; OEM background keep-alive items link to the closest settings page.
 */
@Composable
fun ReminderGuideScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val reminders = container.reminders
    val testScheduled by reminders.testScheduled.collectAsStateWithLifecycle()
    val ringing by RingService.ringing.collectAsStateWithLifecycle()
    val testRinging = ringing?.id == ReminderScheduler.TEST_ID && ringing?.profile == container.profile.id
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        container.settings.setBool(container.settings.reminderGuideSeen, true)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { tick++ }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val pkg = context.packageName
    val cs = MaterialTheme.colorScheme

    // Re-read every time the screen resumes (returning from a system settings page).
    val (notif, exact, fullScreen, battery) = remember(tick) {
        listOf(
            if (ReminderScheduler.hasNotificationPermission(context) && reminders.notificationsEnabled()) Check.OK else Check.MISSING,
            if (reminders.exactAllowed()) Check.OK else Check.MISSING,
            if (reminders.fullScreenAllowed()) Check.OK else Check.MISSING,
            if (context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(pkg)) Check.OK else Check.UNKNOWN,
        )
    }
    val readyCount = listOf(notif, exact, fullScreen).count { it == Check.OK }

    GlassScaffold(
        topBar = { SettingsSubHeader(title = "提醒设置检查", onBack = onBack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ReadinessSummaryCard(readyCount = readyCount, modifier = Modifier.appear(0))

            // 1. Core system permissions checked live.
            SectionCard(Modifier.appear(1)) {
                SectionHeader("系统核心权限")
                StepRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "1. 通知权限",
                    body = "没有它，任何待办或日记提醒都无法弹出显示。",
                    check = notif,
                ) {
                    if (Build.VERSION.SDK_INT >= 33 && !ReminderScheduler.hasNotificationPermission(context)) {
                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.openFirst(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg))
                    }
                }
                RowDivider(startIndent = SettingsRowIndent)
                StepRow(
                    icon = Icons.Outlined.Alarm,
                    title = "2. 精确闹钟",
                    body = "确保提醒在设定的那一分钟准时触发，不被系统延迟。",
                    check = exact,
                    canConfigure = Build.VERSION.SDK_INT >= 31,
                ) {
                    if (Build.VERSION.SDK_INT >= 31) {
                        context.openFirst(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$pkg".toUri()))
                    }
                }
                RowDivider(startIndent = SettingsRowIndent)
                StepRow(
                    icon = Icons.Outlined.Fullscreen,
                    title = "3. 全屏通知",
                    body = "允许强提醒在锁屏状态下直接亮屏并全屏显示。",
                    check = fullScreen,
                    canConfigure = Build.VERSION.SDK_INT >= 34,
                ) {
                    if (Build.VERSION.SDK_INT >= 34) {
                        context.openFirst(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, "package:$pkg".toUri()))
                    }
                }
            }

            // 2. Universal Android OEM keep-alive guidance.
            SectionCard(Modifier.appear(2)) {
                SectionHeader("后台保活建议")
                StepRow(
                    icon = Icons.Outlined.PowerSettingsNew,
                    title = "4. 允许自启动",
                    body = "在系统「应用管理 / 权限管理 → 自启动」中允许「日盈」，避免重启或清理后台后漏发提醒。",
                    check = Check.UNKNOWN,
                ) {
                    context.openFirst(
                        // vivo / OriginOS / iQOO
                        Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
                        Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
                        Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")),
                        // Xiaomi MIUI / HyperOS
                        Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
                        Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
                        // OPPO / OnePlus / Realme ColorOS
                        Intent().setComponent(ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity")),
                        Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
                        Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")),
                        Intent().setComponent(ComponentName("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity")),
                        // Huawei EMUI / HarmonyOS & Honor MagicOS
                        Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
                        Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity")),
                        Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
                        Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity")),
                    )
                }
                RowDivider(startIndent = SettingsRowIndent)
                StepRow(
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = "5. 电池优化无限制",
                    body = "在系统「电池 / 省电管理」中将「日盈」设为无限制或允许后台高耗电，防止休眠中断响铃。",
                    check = battery,
                ) {
                    context.openFirst(
                        // vivo / iQOO
                        Intent().setComponent(ComponentName("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity")),
                        // Xiaomi MIUI / HyperOS
                        Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                            .putExtra("package_name", pkg)
                            .putExtra("package_label", "日盈"),
                        Intent("miui.intent.action.POWER_HIDE_MODE_ACTIVITY_LIST").addCategory(Intent.CATEGORY_DEFAULT),
                        // OPPO / OnePlus ColorOS
                        Intent().setComponent(ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerConsumptionActivity")),
                        Intent().setComponent(ComponentName("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerConsumptionActivity")),
                        // Huawei & Honor
                        Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")),
                        Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.optimize.process.ProtectActivity")),
                        // Standard Android
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    )
                }
                RowDivider(startIndent = SettingsRowIndent)
                StepRow(
                    icon = Icons.Outlined.LockOpen,
                    title = "6. 锁屏显示权限",
                    body = "在「应用详情 → 权限管理」中开启锁屏显示或后台弹出界面，确保强提醒能在锁屏上正常亮起。",
                    check = Check.UNKNOWN,
                ) {
                    context.openFirst(
                        // vivo / iQOO
                        Intent("permission.intent.action.softPermissionDetail").putExtra("packagename", pkg),
                        // Xiaomi MIUI / HyperOS
                        Intent("miui.intent.action.APP_PERM_EDITOR")
                            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                            .putExtra("extra_pkgname", pkg),
                        // OPPO / OnePlus ColorOS
                        Intent().setComponent(ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.PermissionManagerActivity")),
                        Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.PermissionManagerActivity")),
                        // Huawei & Honor
                        Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.permissionmanager.ui.MainActivity")),
                        Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.permissionmanager.ui.MainActivity")),
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri()),
                    )
                }
            }

            // 3. Test reminders once permissions above are verified.
            SectionCard(
                Modifier.appear(3),
                contentPadding = PaddingValues(18.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(Icons.Outlined.NotificationsActive, cs.primary, size = 34.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("测试提醒", style = MaterialTheme.typography.titleSmall)
                        val hint = when {
                            testRinging -> "正在测试声音和振动，15 秒后自动停止。"
                            testScheduled -> "已安排测试，可以锁屏等待提醒。"
                            exact == Check.MISSING -> "选一种提醒测试。开启精确闹钟后可在 15 秒后准时触发。"
                            else -> "选择提醒后锁屏，15 秒后检查是否准时收到。"
                        }
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                if (testScheduled || testRinging) {
                    val cancelInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = reminders::cancelTest,
                        shape = RoundedCornerShape(50),
                        interactionSource = cancelInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                            .heightIn(min = 48.dp)
                            .pressScale(cancelInteraction, 0.97f),
                    ) {
                        Text(if (testRinging) "停止测试响铃" else "取消测试", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                        val columns = if (maxWidth >= 288.dp * LocalDensity.current.fontScale) 2 else 1
                        FlowRow(
                            maxItemsInEachRow = columns,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val normalInteraction = remember { MutableInteractionSource() }
                            val strongInteraction = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = { reminders.scheduleTest(strong = false) },
                                shape = RoundedCornerShape(50),
                                interactionSource = normalInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale(normalInteraction, 0.97f),
                            ) {
                                Text("测试普通提醒", style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = { reminders.scheduleTest(strong = true) },
                                shape = RoundedCornerShape(50),
                                interactionSource = strongInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressScale(strongInteraction, 0.97f),
                            ) {
                                Text("测试强提醒", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessSummaryCard(readyCount: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val a = AppTheme.extra.aurora
    val progress by animateFloatAsState(
        targetValue = (readyCount / 3f).coerceIn(0f, 1f),
        animationSpec = Motion.soft(),
        label = "readiness",
    )
    val allReady = readyCount == 3
    Box(
        modifier
            .fillMaxWidth()
            .auroraSurface(MaterialTheme.shapes.extraLarge, a, elevation = 6.dp)
            .padding(18.dp),
    ) {
        OnAurora {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(a.pane)
                            .border(0.75.dp, a.paneRim, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = if (allReady) cs.primary else a.accent,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "$readyCount / 3 项核心权限已开启",
                                style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                                fontWeight = FontWeight.Bold,
                                color = a.ink,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Pill(
                                text = if (allReady) "已就绪" else "待完善",
                                color = if (allReady) cs.primary else cs.error,
                            )
                        }
                        Text(
                            if (allReady) "系统核心提醒权限均已开启，可顺手确认下方后台保活建议"
                            else "开启全部 3 项核心权限，确保定时与锁屏强提醒准时送达",
                            style = MaterialTheme.typography.bodySmall,
                            color = a.inkMuted,
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(a.pane)
                        .border(0.5.dp, a.paneRim, RoundedCornerShape(50)),
                ) {
                    if (progress > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(a.flame)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepRow(
    icon: ImageVector,
    title: String,
    body: String,
    check: Check,
    canConfigure: Boolean = true,
    onFix: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val statusColor = when (check) {
        Check.OK -> cs.primary
        Check.MISSING -> cs.error
        Check.UNKNOWN -> cs.secondary
    }
    val statusLabel = when (check) {
        Check.OK -> "已开启"
        Check.MISSING -> "待开启"
        Check.UNKNOWN -> "需手动检查"
    }
    val actionInteraction = remember { MutableInteractionSource() }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIconTile(icon, statusColor)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Pill(statusLabel, statusColor)
            }
            if (canConfigure) {
                Spacer(Modifier.width(8.dp))
                val actionBg = when (check) {
                    Check.MISSING -> cs.primary
                    Check.UNKNOWN -> cs.primary.copy(alpha = if (dark) 0.20f else 0.12f)
                    Check.OK -> cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f)
                }
                val actionFg = when (check) {
                    Check.MISSING -> cs.onPrimary
                    Check.UNKNOWN -> cs.primary
                    Check.OK -> cs.onSurfaceVariant
                }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            role = Role.Button,
                            interactionSource = actionInteraction,
                            indication = null,
                            onClick = onFix,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .pressScale(actionInteraction, 0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(actionBg)
                            .heightIn(min = 34.dp)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (check == Check.OK) "查看" else "去设置",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = actionFg,
                        )
                    }
                }
            }
        }
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(start = 44.dp),
        )
    }
}
