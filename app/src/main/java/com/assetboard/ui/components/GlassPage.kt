package com.assetboard.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val space = AppTheme.spacing
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.surfaceContainer,
        contentColor = cs.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.36f),
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        CompositionLocalProvider(LocalAmbient provides null) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(top = space.md, bottom = space.md), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(50)).background(cs.onSurface.copy(alpha = 0.20f)))
                }
                content()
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
