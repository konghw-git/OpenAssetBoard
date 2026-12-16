package com.assetboard.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.assetboard.ui.theme.AppTheme

/**
 * A page pushed over the tabs, on the same colour fields as they are, so its cards, chips and
 * header buttons are glass too (they turn glass by themselves through [LocalAmbient]). A Scaffold
 * with nothing of its own behind; pair it with [glassBarColors].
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
    AmbientPage(modifier) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            content = content,
        )
    }
}

/** A top bar that lets a [GlassScaffold]'s colour show through, scrolled or not. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)

/**
 * A modal form sits on a solid elevated surface with a generous top radius and quiet grabber.
 * The underlying page recedes behind the scrim.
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
        }
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val rimTop = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.85f)
    val rimBottom = if (dark) Color.White.copy(alpha = 0.02f) else cs.outlineVariant.copy(alpha = 0.18f)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = cs.surfaceContainer,
        contentColor = cs.onSurface,
        scrimColor = Color.Black.copy(alpha = if (dark) 0.52f else 0.34f),
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        CompositionLocalProvider(LocalAmbient provides null) {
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
