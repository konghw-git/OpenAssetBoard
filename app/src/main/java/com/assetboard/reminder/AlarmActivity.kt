package com.assetboard.reminder

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.data.SettingsStore
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.domain.todo.Recurrence
import com.assetboard.domain.todo.TodoViews
import com.assetboard.ui.components.AmbientPage
import com.assetboard.ui.components.GlassMode
import com.assetboard.ui.components.LocalGlassMode
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassControlSurface
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.theme.NumberStyle
import java.lang.ref.WeakReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The full-screen alarm, shown over the lock screen. When it was opened from a boot-time
 * notification (no service ringing yet), it takes the ringing over from the notification channel.
 */
class AlarmActivity : ComponentActivity() {
    /** The alarm on screen; replaced when a second alarm reuses this single instance. */
    private var shown by mutableStateOf<Pair<ReminderToken, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        current = WeakReference(this)
        if (!show(intent, takeOverRinging = savedInstanceState == null)) return
        val container = ReminderScheduler.container(this)
        fun act(action: String) {
            // The token on screen at the moment of the tap, not the one the page opened with.
            val token = shown?.first ?: return
            container.appScope.launch { ReminderActionReceiver.handle(applicationContext, action, token) }
            finish()
        }
        setContent {
            val theme by container.settings.themeMode.collectAsState()
            val upIsRed by container.settings.upIsRed.collectAsState()
            val glassPref by container.settings.glass.collectAsState()
            val dark = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val barStyle = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            CompositionLocalProvider(
                LocalGlassMode provides if (glassPref == SettingsStore.GLASS_DEEP) GlassMode.DEEP else GlassMode.CLEAR,
            ) {
                AssetBoardTheme(theme, upIsRed = upIsRed) {
                    val testing = shown?.first?.id == ReminderScheduler.TEST_ID
                    val stop = { act(ReminderActionReceiver.STOP) }
                    BackHandler(enabled = testing, onBack = stop)
                    AlarmContent(
                        title = shown?.second.orEmpty(),
                        testing = testing,
                        onDone = { act(ReminderActionReceiver.COMPLETE) },
                        onSnooze = { act(ReminderActionReceiver.SNOOZE_10) },
                        onStop = stop,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A second alarm while this one is still up: the page now belongs to the new todo.
        if (ReminderToken.from(intent) == null) return
        setIntent(intent)
        show(intent, takeOverRinging = true)
    }

    /** Binds the page to [intent]'s todo; false (and finishing) when it carries none. */
    private fun show(intent: Intent, takeOverRinging: Boolean): Boolean {
        val token = ReminderToken.from(intent) ?: run { finish(); return false }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (intent.getBooleanExtra(EXTRA_FROM_BOOT, false) && takeOverRinging) {
            val container = ReminderScheduler.container(this)
            container.appScope.launch {
                // The todo may be done or edited by now; then neither the note nor the ring is due.
                if (container.reminders.stillLive(token)) {
                    container.reminders.cancelUnhandled(token)
                    getSystemService(NotificationManager::class.java).cancel(Notifier.notificationId(token.id))
                    RingService.start(this@AlarmActivity, token, title)
                } else {
                    getSystemService(NotificationManager::class.java).cancel(Notifier.notificationId(token.id))
                }
            }
        }
        shown = token to title
        return true
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_FROM_BOOT = "from_boot"
        private var current: WeakReference<AlarmActivity>? = null

        fun finishAll() {
            current?.get()?.runOnUiThread { current?.get()?.finish() }
        }
    }
}

@Composable
private fun AlarmContent(
    title: String,
    testing: Boolean,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    // A ring can last five minutes: the clock must not stand still meanwhile.
    val now by produceState(AppClock.millis()) {
        while (true) {
            delay(1_000)
            value = AppClock.millis()
        }
    }
    val day = remember(now / 60_000L) { TodoViews.localDate(now) }
    val dateText = remember(day) { "${day.monthValue}月${day.dayOfMonth}日 · ${Recurrence.weekName(day.dayOfWeek)}" }
    val accent = cs.primary
    val outerScroll = rememberScrollState()
    val cardScroll = rememberScrollState()
    val pillShape = RoundedCornerShape(50)
    val cardShape = RoundedCornerShape(24.dp)

    AmbientPage {
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .verticalScrollWithIndicator(outerScroll)
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AlarmPulseBadge(accent = accent, dark = dark, reducedMotion = reducedMotion)

                Spacer(Modifier.height(18.dp))

                // Current date & alarm mode capsule
                Row(
                    Modifier
                        .glassControlSurface(pillShape, glass)
                        .clip(pillShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(if (testing) cs.tertiary else accent),
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurfaceVariant,
                    )
                    Text(
                        text = if (testing) "测试响铃" else "强提醒",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (testing) cs.tertiary else accent,
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Bold tabular real-time clock with tight optical tracking
                Text(
                    text = Dates.time(now),
                    style = MaterialTheme.typography.displayLarge.merge(NumberStyle).copy(
                        fontSize = 76.sp,
                        lineHeight = 84.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-2.5).sp,
                    ),
                    color = cs.onSurface,
                    maxLines = 1,
                )

                Spacer(Modifier.height(22.dp))

                // Clean Liquid Glass task hero card with scroll protection for long titles
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glass(cardShape, glass, tint = accent.copy(alpha = if (dark) 0.06f else 0.03f))
                        .clip(cardShape)
                        .drawBehind {
                            if (size.width > 0f && size.height > 0f) {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to accent.copy(alpha = if (dark) 0.14f else 0.08f),
                                        0.45f to Color.Transparent,
                                    ),
                                )
                                drawCircle(
                                    Brush.radialGradient(
                                        listOf(accent.copy(alpha = if (dark) 0.16f else 0.09f), Color.Transparent),
                                        center = Offset(size.width * 0.85f, 0f),
                                        radius = size.width * 0.65f,
                                    ),
                                    radius = size.width * 0.65f,
                                    center = Offset(size.width * 0.85f, 0f),
                                )
                            }
                        }
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (testing) "强提醒预览" else "待办事项",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 168.dp)
                            .verticalScrollWithIndicator(cardScroll),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = title.ifBlank { if (testing) "测试强提醒" else "到点提醒" },
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 31.sp,
                                letterSpacing = (-0.2).sp,
                            ),
                            color = cs.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))

                if (testing) {
                    val stopTestSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = onStop,
                        interactionSource = stopTestSource,
                        shape = pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .pressScale(stopTestSource, 0.96f),
                    ) {
                        Icon(Icons.Outlined.NotificationsOff, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "停止测试响铃",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    val doneSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = onDone,
                        interactionSource = doneSource,
                        shape = pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .pressScale(doneSource, 0.96f),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "完成",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    val snoozeSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .pressScale(snoozeSource, 0.96f)
                            .glassControlSurface(pillShape, glass)
                            .clip(pillShape)
                            .clickable(
                                interactionSource = snoozeSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = onSnooze,
                            )
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Snooze,
                            contentDescription = null,
                            tint = cs.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "10 分钟后",
                            style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    val stopSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(stopSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                            .clickable(
                                interactionSource = stopSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = onStop,
                            )
                            .padding(horizontal = 22.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "停止响铃",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Dual-tone breathing alarm emblem; renders a calm static halo under Reduced Motion. */
@Composable
private fun AlarmPulseBadge(accent: Color, dark: Boolean, reducedMotion: Boolean) {
    val pulseState = if (!reducedMotion) {
        val transition = rememberInfiniteTransition(label = "alarmPulse")
        val wave = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "alarmWave",
        )
        val swing = transition.animateFloat(
            initialValue = -7f,
            targetValue = 7f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bellSwing",
        )
        wave to swing
    } else {
        null
    }

    val badgeShape = RoundedCornerShape(22.dp)
    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val c = center
                    val baseR = size.minDimension * 0.34f
                    if (pulseState != null) {
                        val p1 = pulseState.first.value
                        val p2 = (p1 + 0.5f) % 1f
                        drawCircle(
                            color = accent.copy(alpha = (1f - p1) * (if (dark) 0.28f else 0.20f)),
                            radius = baseR + (size.minDimension * 0.16f) * p1,
                            center = c,
                        )
                        drawCircle(
                            color = accent.copy(alpha = (1f - p2) * (if (dark) 0.24f else 0.17f)),
                            radius = baseR + (size.minDimension * 0.16f) * p2,
                            center = c,
                        )
                    } else {
                        drawCircle(
                            color = accent.copy(alpha = if (dark) 0.16f else 0.11f),
                            radius = size.minDimension * 0.46f,
                            center = c,
                        )
                    }
                },
        )
        Box(
            Modifier
                .size(62.dp)
                .clip(badgeShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = if (dark) 0.34f else 0.22f),
                            accent.copy(alpha = if (dark) 0.16f else 0.09f),
                        ),
                    ),
                )
                .border(0.85.dp, accent.copy(alpha = if (dark) 0.48f else 0.32f), badgeShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .size(30.dp)
                    .graphicsLayer {
                        rotationZ = pulseState?.second?.value ?: 0f
                    },
            )
        }
    }
}
