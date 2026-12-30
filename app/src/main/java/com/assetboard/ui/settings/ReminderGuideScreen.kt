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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.assetboard.domain.AppClock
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
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay

private enum class Check { OK, MISSING, UNKNOWN }

private const val TEST_DELAY_MS = 15_000L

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
 * Walks through everything reliable reminders need on Android: semantic status-matched summary card,
 * compact single-line step rows that keep the test card reachable on first screen, and a live 15s
 * countdown readout with soft pulse feedback.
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
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()

    var testDeadlineMs by remember { mutableLongStateOf(0L) }
    var remainingMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(testScheduled, testRinging) {
        if (testScheduled && !testRinging) {
            if (testDeadlineMs <= AppClock.millis()) {
                testDeadlineMs = AppClock.millis() + TEST_DELAY_MS
            }
            while (true) {
                val left = (testDeadlineMs - AppClock.millis()).coerceIn(0L, TEST_DELAY_MS)
                remainingMs = left
                if (left <= 0L) break
                delay(200L)
            }
        } else {
            testDeadlineMs = 0L
            remainingMs = 0L
        }
    }
    val remainingSec = ((remainingMs + 999L) / 1000L).coerceIn(0L, 15L).toInt()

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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ReadinessSummaryCard(readyCount = readyCount, modifier = Modifier.appear(0))

            // 1. Core system permissions checked live.
            SectionCard(Modifier.appear(1), contentPadding = PaddingValues(vertical = 6.dp)) {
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
            SectionCard(Modifier.appear(2), contentPadding = PaddingValues(vertical = 6.dp)) {
                SectionHeader("后台保活建议")
                StepRow(
                    icon = Icons.Outlined.PowerSettingsNew,
                    title = "4. 允许自启动",
                    body = "在「应用管理 → 自启动」中允许日盈，避免重启或清理后台后漏发提醒。",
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
                    body = "在「省电管理」中设为无限制或允许后台高耗电，防止休眠中断响铃。",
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
                    body = "开启锁屏显示或后台弹出界面，确保强提醒能在锁屏上正常亮起。",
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

            // 3. Live test reminders card with 15s countdown readout & soft pulse.
            SectionCard(
                Modifier.appear(3).animateContentSize(Motion.soft()),
                contentPadding = PaddingValues(16.dp),
            ) {
                val activeTest = testScheduled || testRinging
                val pulseScale = if (activeTest && !reducedMotion) {
                    val inf = rememberInfiniteTransition(label = "testReminderPulse")
                    val s by inf.animateFloat(
                        initialValue = 1f,
                        targetValue = if (testRinging) 1.12f else 1.07f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(if (testRinging) 550 else 900, easing = Motion.Emphasized),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "pulseScale",
                    )
                    s
                } else {
                    1f
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(
                        icon = Icons.Outlined.NotificationsActive,
                        tint = if (testRinging) cs.secondary else cs.primary,
                        size = 36.dp,
                        modifier = Modifier.graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        },
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("测试提醒", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (testRinging) {
                                Pill("响铃中", cs.secondary)
                            } else if (testScheduled) {
                                Pill(
                                    text = if (remainingSec > 0) "倒计时 ${remainingSec}s" else "即将触发",
                                    color = cs.primary,
                                )
                            }
                        }
                        val hint = when {
                            testRinging -> "正在测试声音和振动，15 秒后自动停止。"
                            testScheduled -> if (remainingSec > 0) {
                                "已安排测试 · 约 $remainingSec 秒后触发，现在可锁屏等待。"
                            } else {
                                "已到触发时间，正在唤醒提醒通知…"
                            }
                            exact == Check.MISSING -> "选一种提醒测试。开启精确闹钟后可在 15 秒后准时触发。"
                            else -> "选择提醒后锁屏，15 秒后检查是否准时收到。"
                        }
                        Text(hint, style = MaterialTheme.typography.bodySmall.merge(NumberStyle), color = cs.onSurfaceVariant)
                    }
                }

                if (testScheduled && !testRinging) {
                    val fraction by animateFloatAsState(
                        targetValue = (1f - remainingMs.toFloat() / TEST_DELAY_MS).coerceIn(0.05f, 1f),
                        animationSpec = if (reducedMotion) snap() else Motion.soft(),
                        label = "testCountdownBar",
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.12f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(cs.primary),
                        )
                    }
                }

                if (activeTest) {
                    val cancelInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            testDeadlineMs = 0L
                            reminders.cancelTest()
                        },
                        shape = RoundedCornerShape(50),
                        interactionSource = cancelInteraction,
                        colors = if (testRinging) {
                            ButtonDefaults.buttonColors(containerColor = cs.secondary, contentColor = cs.onSecondary)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .heightIn(min = 48.dp)
                            .pressScale(cancelInteraction, 0.97f),
                    ) {
                        Text(if (testRinging) "停止测试响铃" else "取消测试", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        val columns = if (maxWidth >= 288.dp * LocalDensity.current.fontScale) 2 else 1
                        FlowRow(
                            maxItemsInEachRow = columns,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val normalInteraction = remember { MutableInteractionSource() }
                            val strongInteraction = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = {
                                    testDeadlineMs = AppClock.millis() + TEST_DELAY_MS
                                    reminders.scheduleTest(strong = false)
                                },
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
                                onClick = {
                                    testDeadlineMs = AppClock.millis() + TEST_DELAY_MS
                                    reminders.scheduleTest(strong = true)
                                },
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

/**
 * Semantic status-matched clear luminous summary card: warm amber prompt surface when core
 * permissions are missing, transitioning smoothly to emerald primary once all 3 are ready.
 */
@Composable
private fun ReadinessSummaryCard(readyCount: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val allReady = readyCount == 3
    val targetTone = if (allReady) cs.primary else cs.secondary
    val tone by animateColorAsState(
        targetValue = targetTone,
        animationSpec = if (reducedMotion) snap() else tween(Motion.MEDIUM),
        label = "readinessTone",
    )
    val progress by animateFloatAsState(
        targetValue = (readyCount / 3f).coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) snap() else Motion.soft(),
        label = "readinessProgress",
    )
    val shape = MaterialTheme.shapes.extraLarge
    val style = glass
    val rimTop = if (dark) Color(0x40FFFFFF) else Color(0xF5FFFFFF)
    val rimBottom = tone.copy(alpha = if (dark) 0.32f else 0.24f)

    Box(
        modifier
            .fillMaxWidth()
            .glass(shape, style, elevation = 4.dp)
            .clip(shape)
            .drawBehind {
                val glow = Offset(size.width * 0.88f, size.height * 0.14f)
                val r = size.width.coerceAtLeast(1f) * 0.78f
                drawCircle(
                    Brush.radialGradient(
                        listOf(tone.copy(alpha = if (dark) 0.24f else 0.14f), Color.Transparent),
                        glow,
                        r,
                    ),
                    r,
                    glow,
                )
            }
            .border(0.85.dp, Brush.linearGradient(listOf(rimTop, rimBottom)), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(tone.copy(alpha = if (dark) 0.22f else 0.13f))
                        .border(0.7.dp, tone.copy(alpha = if (dark) 0.38f else 0.26f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = tone,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "$readyCount / 3 项核心权限已开启",
                            style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Pill(
                            text = if (allReady) "已就绪" else "待完善",
                            color = tone,
                        )
                    }
                    Text(
                        if (allReady) "系统核心提醒权限均已开启，可顺手确认下方后台保活建议"
                        else "开启全部 3 项核心权限，确保定时与锁屏强提醒准时送达",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tone.copy(alpha = if (dark) 0.16f else 0.11f)),
            ) {
                if (progress > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    if (allReady) listOf(cs.primary, cs.tertiary)
                                    else listOf(cs.secondary, cs.primary),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

/** Compact single-line status header + full-row tap target so all 6 steps fit cleanly above the fold. */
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
        Check.UNKNOWN -> "需检查"
    }
    val actionInteraction = remember { MutableInteractionSource() }

    Row(
        Modifier
            .fillMaxWidth()
            .then(if (canConfigure) Modifier.clickable(onClick = onFix) else Modifier)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(icon, statusColor, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Pill(statusLabel, statusColor)
            }
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (check == Check.OK) "查看" else "去设置",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = actionFg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
