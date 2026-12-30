package com.assetboard.ui.components

import com.assetboard.domain.AppClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import com.assetboard.ui.theme.ExtraColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.Aurora
import androidx.compose.ui.draw.drawWithCache

/**
 * The top of each tab: a large title, one line of context under it, and round
 * action buttons on the right. [statusBar] adds the status bar inset when the header is not
 * inside something that already did.
 */
@Composable
fun TabHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    statusBar: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    TabHeader(
        titleContent = {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        },
        subtitle = subtitle,
        modifier = modifier,
        statusBar = statusBar,
        actions = actions,
    )
}

/** Overload allowing a custom artistic title composable while sharing the exact same responsive layout. */
@Composable
fun TabHeader(
    titleContent: @Composable () -> Unit,
    subtitle: String?,
    modifier: Modifier = Modifier,
    statusBar: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Layout(
        modifier = modifier.fillMaxWidth()
            .then(if (statusBar) Modifier.statusBarsPadding() else Modifier)
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        content = {
            titleContent()
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp))
            }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titleBox = children[0].measure(loose)
        val buttons = children[1].measure(loose)
        val context = children.getOrNull(2)?.measure(loose)
        val width = constraints.maxWidth
        val gutter = if (buttons.width > 0) 8.dp.roundToPx() else 0
        val available = width - buttons.width - gutter
        val stackActions = titleBox.width > available
        val contextBelow = stackActions || (context?.width ?: 0) > available
        val textHeight = titleBox.height + if (contextBelow) 0 else context?.height ?: 0
        val topHeight = if (stackActions) titleBox.height else maxOf(textHeight, buttons.height)
        val contextHeight = if (contextBelow) context?.height ?: 0 else 0
        val height = topHeight + contextHeight + if (stackActions) buttons.height else 0
        layout(width, height) {
            val titleY = (topHeight - textHeight) / 2
            titleBox.placeRelative(0, titleY)
            context?.placeRelative(0, if (contextBelow) topHeight else titleY + titleBox.height)
            buttons.placeRelative(width - buttons.width, if (stackActions) topHeight + contextHeight else (topHeight - buttons.height) / 2)
        }
    }
}

/**
 * Liquid Glass surface for compact header chips and action buttons: a translucent float fill,
 * soft ambient shadow, and a directional bevel rim that separates controls from the ambient ground.
 */
fun Modifier.glassControlSurface(shape: Shape, style: GlassStyle): Modifier =
    drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val shadowPaint = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            setShadowLayer(6.dp.toPx(), 0f, 2.dp.toPx(), style.shadow.copy(alpha = style.shadow.alpha * 0.72f).toArgb())
        }
        val edgeStroke = Stroke(0.65.dp.toPx())
        val bevelStroke = Stroke(0.9.dp.toPx())
        val bevelBrush = Brush.linearGradient(
            0f to style.rimLight,
            0.46f to style.rimLight.copy(alpha = style.rimLight.alpha * 0.14f),
            1f to style.rimShade.copy(alpha = style.rimShade.alpha * 0.75f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.clipPath(path, ClipOp.Difference)
                canvas.nativeCanvas.drawPath(path.asAndroidPath(), shadowPaint)
                canvas.restore()
            }
            drawPath(path, style.floatFill)
            drawPath(path, style.edge, style = edgeStroke)
            clipPath(path) {
                drawPath(path, bevelBrush, style = bevelStroke)
            }
        }
    }

/** A round icon button on a Liquid Glass chip surface, the header's action style. [badge] adds a red dot. */
@Composable
fun HeaderAction(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, badge: Boolean = false, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val style = glass
    Box(
        modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .pressScale(source, 0.94f)
                .glassControlSurface(CircleShape, style),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.38f), modifier = Modifier.size(20.dp))
        }
        if (badge) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(10.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface).padding(1.5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error),
            )
        }
    }
}

/** What the backup needs looking at ([BackupHealth]), checked again each time the app comes back. */
@Composable
fun rememberBackupProblem(): String? {
    val settings = com.assetboard.ui.LocalContainer.current.settings
    val context = androidx.compose.ui.platform.LocalContext.current
    val tree by settings.backupTreeUri.collectAsStateWithLifecycle()
    val last by settings.lastBackupAt.collectAsStateWithLifecycle()
    val failure by settings.backupError.collectAsStateWithLifecycle()
    // Bumped on every resume: a folder's permission can go while the app is away.
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumed++
        onPauseOrDispose {}
    }
    return remember(tree, last, failure, resumed) {
        com.assetboard.data.BackupHealth.problem(context, tree, last, failure, AppClock.millis())
    }
}

/** The tabs' settings button, with a red dot while the backup needs looking at. */
@Composable
fun SettingsAction(onClick: () -> Unit) {
    val problem = rememberBackupProblem()
    HeaderAction(Icons.Outlined.Settings, if (problem != null) "设置（备份需要处理）" else "设置", onClick, badge = problem != null)
}

/** A single prominent action on a page, styled as a capsule with immediate press feedback. */
@Composable
fun PrimaryActionButton(
    icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
) {
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.Button(
        onClick = onClick,
        colors = colors,
        modifier = modifier.pressScale(interaction, 0.97f),
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(AppTheme.spacing.sm))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** A quiet tonal background for a page summary. Reserve the warm wash for net worth. */
fun Modifier.heroSurface(shape: Shape, extra: ExtraColors, elevation: Dp = 4.dp): Modifier =
    shadow(elevation, shape, ambientColor = extra.heroStart, spotColor = extra.heroStart)
        .clip(shape)
        .drawWithCache {
            val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            val fill = Brush.linearGradient(listOf(extra.heroStart, extra.heroMid), Offset.Zero, Offset(size.width, size.height))
            val rim = Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.28f),
                0.45f to Color.White.copy(alpha = 0.04f),
                1f to Color.White.copy(alpha = 0.14f),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            val rimStroke = Stroke(0.85.dp.toPx())
            onDrawBehind {
                drawRect(fill)
                drawPath(path, rim, style = rimStroke)
            }
        }

/**
 * macOS Liquid Glass clear frosted surface: translucent frosty vibrancy fill, top specular
 * reflection sheen, whisper-soft prismatic corner refraction, outer hairline definition and crisp
 * directional bevel rim.
 */
fun Modifier.auroraSurface(shape: Shape, a: Aurora, elevation: Dp = 10.dp): Modifier =
    drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val lightSurface = a.ink.luminance() < 0.5f
        val wash = Brush.linearGradient(a.wash, Offset.Zero, Offset(size.width, size.height))
        val topSheen = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (lightSurface) 0.44f else 0.11f),
            0.34f to Color.Transparent,
            startY = 0f,
            endY = size.height,
        )
        val topLight = Offset(size.width * 0.90f, size.height * 0.08f)
        val topRadius = size.width.coerceAtLeast(1f) * 0.85f
        val skyGlow = Brush.radialGradient(listOf(a.flame.first().copy(alpha = a.fieldAlpha), Color.Transparent), topLight, topRadius)
        val lowLight = Offset(size.width * 0.12f, size.height * 0.96f)
        val lowRadius = size.width.coerceAtLeast(1f) * 0.70f
        val mintGlow = Brush.radialGradient(listOf(a.flame.last().copy(alpha = a.fieldAlpha * 0.70f), Color.Transparent), lowLight, lowRadius)
        val outerEdge = if (lightSurface) Color(0x1A101917) else Color(0x40000000)
        val outerStroke = Stroke(0.65.dp.toPx())
        val rimBrush = Brush.linearGradient(
            0f to a.rim,
            0.40f to a.rim.copy(alpha = a.rim.alpha * 0.22f),
            0.78f to a.rim.copy(alpha = a.rim.alpha * 0.42f),
            1f to a.rim.copy(alpha = a.rim.alpha * 0.72f),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val rimStroke = Stroke(1.1.dp.toPx())
        onDrawBehind {
            softShadow(path, a.shadow, elevation)
            drawPath(path, wash)
            drawPath(path, skyGlow)
            drawPath(path, mintGlow)
            clipPath(path) {
                drawRect(topSheen)
                drawPath(path, rimBrush, style = rimStroke)
            }
            drawPath(path, outerEdge, style = outerStroke)
        }
    }

/** A tinted rounded square holding a row's icon, so each settings row has its own color. */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 32.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(Brush.linearGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.75f)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = contrastingInkOn(color), modifier = Modifier.size(size * 0.56f))
    }
}
