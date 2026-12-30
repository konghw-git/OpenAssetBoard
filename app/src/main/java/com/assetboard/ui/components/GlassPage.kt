package com.assetboard.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.assetboard.ui.theme.AppTheme
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** True inside a live app/activity shell so sheets animate their slide-out; false in isolated unit tests. */
val LocalHostShell = compositionLocalOf { false }

/** Smoothly hides the enclosing [GlassSheet] before invoking `onDismissRequest`. */
val LocalGlassSheetDismiss = compositionLocalOf<(() -> Unit)?> { null }

/** Smoothly hides the enclosing [GlassSheet] and then runs the supplied action block. */
val LocalGlassSheetRunAfterHide = compositionLocalOf<((() -> Unit) -> Unit)?> { null }

/** Returns the enclosing [GlassSheet]'s smooth dismiss handler, or [fallback] outside a sheet. */
@Composable
fun rememberSheetDismiss(fallback: () -> Unit): () -> Unit =
    LocalGlassSheetDismiss.current ?: fallback

/**
 * Returns an action runner that smoothly hides the enclosing [GlassSheet] before running its block;
 * outside a sheet it runs the block immediately and invokes [onDismissFallback].
 */
@Composable
fun rememberSheetAction(onDismissFallback: () -> Unit = {}): ((() -> Unit) -> Unit) {
    val runner = LocalGlassSheetRunAfterHide.current
    val fallback by rememberUpdatedState(onDismissFallback)
    return remember(runner) {
        runner ?: { block ->
            block()
            fallback()
        }
    }
}

/**
 * A page pushed over the tabs, on the same colour fields as they are, so its cards, chips and
 * header buttons are glass too (they turn glass by themselves through [LocalAmbient]). Exposes a
 * local [Backdrop] via [LocalBackdrop] so floating toolbars and FABs can frost over [content].
 */
@Composable
fun GlassScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val backdrop = rememberBackdrop()
    AmbientPage(modifier) {
        val ambient = LocalAmbient.current
        CompositionLocalProvider(LocalHostShell provides true, LocalBackdrop provides backdrop) {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = topBar,
                bottomBar = bottomBar,
                snackbarHost = snackbarHost,
                floatingActionButton = floatingActionButton,
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (ambient != null) Modifier.ambientSlice(ambient) else Modifier)
                        .backdropSource(backdrop),
                ) {
                    // Never expose [backdrop] inside its own [backdropSource] subtree (prevents RenderNode cycles).
                    CompositionLocalProvider(LocalBackdrop provides null) {
                        content(padding)
                    }
                }
            }
        }
    }
}

/** A top bar that lets a [GlassScaffold]'s colour show through, scrolled or not. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)

/**
 * A modal form sits on a solid elevated surface with a generous top radius and quiet grabber.
 * The underlying page recedes behind the scrim. Provides [LocalGlassSheetDismiss] and
 * [LocalGlassSheetRunAfterHide] so buttons inside close with a smooth slide-down instead of a hard cut.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val space = AppTheme.spacing
    val reducedMotion = rememberReducedMotion()
    val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            entrance.animateTo(1f, tween(Motion.MEDIUM, easing = Motion.Decelerate))
        } else {
            entrance.snapTo(1f)
        }
    }
    val scope = rememberCoroutineScope()
    val hasHostShell = LocalHostShell.current || LocalBackdrop.current != null
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val pendingAfterHide = remember { AtomicReference<(() -> Unit)?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            pendingAfterHide.getAndSet(null)?.invoke()
        }
    }
    val smoothDismiss: () -> Unit = remember(scope, sheetState, hasHostShell) {
        {
            if (hasHostShell) {
                scope.launch {
                    withTimeoutOrNull(450L) { runCatching { sheetState.hide() } }
                    pendingAfterHide.getAndSet(null)?.invoke()
                    latestDismiss()
                }
            } else {
                scope.launch { runCatching { sheetState.hide() } }
                pendingAfterHide.getAndSet(null)?.invoke()
                latestDismiss()
            }
        }
    }
    val runAfterHide: ((() -> Unit) -> Unit) = remember(scope, sheetState, hasHostShell) {
        { block ->
            if (pendingAfterHide.compareAndSet(null, block)) {
                if (hasHostShell) {
                    scope.launch {
                        withTimeoutOrNull(450L) { runCatching { sheetState.hide() } }
                        pendingAfterHide.getAndSet(null)?.invoke()
                    }
                } else {
                    scope.launch { runCatching { sheetState.hide() } }
                    pendingAfterHide.getAndSet(null)?.invoke()
                }
            }
        }
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val rimTop = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.85f)
    val rimBottom = if (dark) Color.White.copy(alpha = 0.02f) else cs.outlineVariant.copy(alpha = 0.18f)

    ModalBottomSheet(
        onDismissRequest = {
            pendingAfterHide.getAndSet(null)?.invoke()
            onDismissRequest()
        },
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = cs.surfaceContainer,
        contentColor = cs.onSurface,
        scrimColor = Color.Black.copy(alpha = if (dark) 0.52f else 0.34f),
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        CompositionLocalProvider(
            LocalAmbient provides null,
            LocalGlassSheetDismiss provides smoothDismiss,
            LocalGlassSheetRunAfterHide provides runAfterHide,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .drawBehind {
                        if (accent != null && size.width > 0f && size.height > 0f) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to accent.copy(alpha = if (dark) 0.14f else 0.085f),
                                    0.32f to Color.Transparent,
                                ),
                            )
                            val c = Offset(size.width * 0.86f, 0f)
                            val r = size.width * 0.65f
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(accent.copy(alpha = if (dark) 0.16f else 0.10f), Color.Transparent),
                                    center = c,
                                    radius = r,
                                ),
                                radius = r,
                                center = c,
                            )
                        }
                    }
                    .border(0.75.dp, Brush.verticalGradient(listOf(rimTop, rimBottom)), sheetShape),
            ) {
                Box(Modifier.fillMaxWidth().padding(top = space.md, bottom = 8.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background((accent ?: cs.onSurface).copy(alpha = if (accent != null) 0.32f else 0.20f)),
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = entrance.value
                            alpha = 0.25f + 0.75f * p
                            translationY = (1f - p) * 14.dp.toPx()
                            val s = 0.985f + 0.015f * p
                            scaleX = s
                            scaleY = s
                        },
                    content = content,
                )
            }
        }
    }
}

/**
 * Standard 48dp touch-target close button for [GlassSheet] headers (where [LocalAmbient] is null):
 * houses a 34dp micro-glass circular chip with a 0.75dp hairline border and immediate [pressScale].
 */
@Composable
fun SheetCloseButton(
    onClick: () -> Unit,
    description: String = "关闭",
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = if (dark) Color(0x1CFFFFFF) else cs.onSurface.copy(alpha = 0.055f)
    val border = if (dark) Color(0x26FFFFFF) else cs.outlineVariant.copy(alpha = 0.58f)
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .pressScale(source, 0.92f)
                .clip(CircleShape)
                .background(fill)
                .border(0.75.dp, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = description,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Unified [GlassSheet] header matching the HealthEditSheet benchmark: optional 40dp dual-tone
 * rounded icon badge, bold title with optional subtitle, custom [trailing] slot and [SheetCloseButton].
 */
@Composable
fun SheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    closeDescription: String = "关闭",
    onClose: (() -> Unit)? = LocalGlassSheetDismiss.current,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val badgeShape = RoundedCornerShape(13.dp)
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(badgeShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = if (dark) 0.30f else 0.20f),
                                accent.copy(alpha = if (dark) 0.14f else 0.08f),
                            ),
                        ),
                    )
                    .border(0.75.dp, accent.copy(alpha = if (dark) 0.42f else 0.28f), badgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
        if (onClose != null) {
            SheetCloseButton(onClick = onClose, description = closeDescription)
        }
    }
}

/**
 * Inset rounded-18dp form group card inside a [GlassSheet], separating controls cleanly from the
 * sheet background with a 0.65dp hairline border.
 */
@Composable
fun SheetGroupCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(18.dp)
    val cardBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.62f) else cs.surfaceContainerLowest
    val cardBorder = cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.52f)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBg)
            .border(0.65.dp, cardBorder, shape)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Waits for a sheet or page entrance transition to settle (~260ms, or 30ms under Reduced Motion)
 * before requesting focus, preventing 0ms IME animation collisions.
 */
@Composable
fun DelayedFocusEffect(
    focusRequester: FocusRequester,
    enabled: Boolean = true,
    delayMs: Long = 260L,
    onFocused: () -> Unit = {},
) {
    val reducedMotion = rememberReducedMotion()
    val latestOnFocused by rememberUpdatedState(onFocused)
    LaunchedEffect(enabled, focusRequester, reducedMotion) {
        if (enabled) {
            delay(if (reducedMotion) 30L else delayMs)
            runCatching { focusRequester.requestFocus() }
            latestOnFocused()
        }
    }
}

/**
 * Centered Liquid Glass modal dialog replacing plain Material3 `AlertDialog` for confirmations and
 * notices: 26dp rounded elevated surface, soft top radial [accent] glow, 0.75dp directional bevel
 * border, optional dual-tone icon badge, critically damped scale-fade entrance and >=48dp capsule buttons.
 */
@Composable
fun GlassDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    dismissLabel: String? = null,
    onDismissButton: (() -> Unit)? = null,
    icon: ImageVector? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val effectiveAccent = if (destructive) cs.error else accent
    val confirmInk = when (effectiveAccent) {
        cs.primary -> cs.onPrimary
        cs.error -> cs.onError
        cs.secondary -> cs.onSecondary
        cs.tertiary -> cs.onTertiary
        else -> contrastingInkOn(effectiveAccent)
    }
    val reducedMotion = rememberReducedMotion()
    val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            entrance.animateTo(1f, Motion.soft())
        } else {
            entrance.snapTo(1f)
        }
    }
    val dialogShape = RoundedCornerShape(26.dp)
    val surfaceColor = if (dark) cs.surfaceContainerHigh else cs.surfaceContainerLowest
    val rimTop = if (dark) Color(0x38FFFFFF) else Color(0xF0FFFFFF)
    val rimMid = effectiveAccent.copy(alpha = if (dark) 0.28f else 0.20f)
    val rimBottom = if (dark) Color(0x12FFFFFF) else cs.outlineVariant.copy(alpha = 0.45f)

    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        CompositionLocalProvider(LocalAmbient provides null) {
            Column(
                modifier
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .widthIn(min = 280.dp, max = 380.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = entrance.value
                        alpha = (0.35f + 0.65f * p).coerceIn(0f, 1f)
                        val s = 0.94f + 0.06f * p
                        scaleX = s
                        scaleY = s
                    }
                    .shadow(
                        elevation = 20.dp,
                        shape = dialogShape,
                        ambientColor = Color.Black.copy(alpha = if (dark) 0.55f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (dark) 0.65f else 0.22f),
                    )
                    .clip(dialogShape)
                    .background(surfaceColor)
                    .drawBehind {
                        if (size.width > 0f && size.height > 0f) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to effectiveAccent.copy(alpha = if (dark) 0.15f else 0.09f),
                                    0.38f to Color.Transparent,
                                ),
                            )
                            val center = Offset(size.width * 0.82f, 0f)
                            val radius = size.width * 0.72f
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(effectiveAccent.copy(alpha = if (dark) 0.18f else 0.11f), Color.Transparent),
                                    center = center,
                                    radius = radius,
                                ),
                                radius = radius,
                                center = center,
                            )
                        }
                    }
                    .border(
                        width = 0.75.dp,
                        brush = Brush.linearGradient(listOf(rimTop, rimMid, rimBottom)),
                        shape = dialogShape,
                    )
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (icon != null) {
                    val badgeShape = RoundedCornerShape(14.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(badgeShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            effectiveAccent.copy(alpha = if (dark) 0.28f else 0.18f),
                                            effectiveAccent.copy(alpha = if (dark) 0.12f else 0.07f),
                                        ),
                                    ),
                                )
                                .border(
                                    0.75.dp,
                                    effectiveAccent.copy(alpha = if (dark) 0.40f else 0.26f),
                                    badgeShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = effectiveAccent, modifier = Modifier.size(22.dp))
                        }
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                    }
                } else {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }

                if (!text.isNullOrBlank()) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScrollWithIndicator(rememberScrollState()),
                    )
                }

                if (content != null) {
                    content()
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dismissLabel != null) {
                        val dismissSource = remember { MutableInteractionSource() }
                        val pillShape = RoundedCornerShape(50)
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .pressScale(dismissSource, 0.96f)
                                .clip(pillShape)
                                .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                                .clickable(
                                    interactionSource = dismissSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = onDismissButton ?: onDismissRequest,
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                dismissLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                    val confirmSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        shape = RoundedCornerShape(50),
                        interactionSource = confirmSource,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = effectiveAccent,
                            contentColor = confirmInk,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(if (dismissLabel != null) 1.15f else 1f)
                            .heightIn(min = 48.dp)
                            .pressScale(confirmSource, 0.96f),
                    ) {
                        Text(
                            confirmLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The rounded corners of text fields on glass. */
val FieldShape
    @Composable @ReadOnlyComposable get() = MaterialTheme.shapes.small

/**
 * Text fields on glass: transparent container inside glass cards/sheets so floating Material3
 * labels cut cleanly into the border without leaving a two-tone rectangular box behind the label.
 */
@Composable
fun glassFieldColors(): TextFieldColors {
    val cs = MaterialTheme.colorScheme
    val body = if (LocalAmbient.current == null) cs.surfaceContainer else Color.Transparent
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = body,
        unfocusedContainerColor = body,
        disabledContainerColor = body,
        errorContainerColor = body,
        unfocusedBorderColor = cs.outline.copy(alpha = 0.45f),
        disabledBorderColor = cs.outlineVariant,
        focusedBorderColor = cs.primary,
    )
}
