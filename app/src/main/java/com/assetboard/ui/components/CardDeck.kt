package com.assetboard.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.Flow

/**
 * One entry row in [CardDeckContent]: what it picks, what it says, its semantic accent color,
 * open item count, optional preview lines and completion progress. [manageable] marks an item
 * that can be renamed, deleted and dragged into order; fixed picks (全部, 未归类) only open.
 */
@Immutable
data class DeckCard(
    val key: String,
    val title: String,
    val count: Int? = null,
    val accent: Color,
    val footnote: String? = null,
    val countLabel: String? = null,
    val preview: List<String> = emptyList(),
    val previewEmpty: String? = null,
    val progress: Float? = null,
    val manageable: Boolean = true,
)

/**
 * Liquid Glass bottom sheet hosting a clean one-tap list of [DeckCard] entries: tapping a row opens
 * it immediately with a smooth sheet slide-down, right-swiping edits, left-swiping dissolves to an
 * undo bar, long-pressing drags into order, and the inline creation card rises cleanly above the IME.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDeckDialog(
    title: String,
    cards: List<DeckCard>,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") hint: String = "",
    listHint: String = "点一行打开 · 右滑重命名 · 左滑删除 · 长按拖动排序",
    @Suppress("UNUSED_PARAMETER") openVerb: String = "打开",
    createLabel: String? = null,
    onCreate: ((String) -> Unit)? = null,
    renameLabel: String = "重命名",
    onRename: ((String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onReorder: ((List<String>) -> Unit)? = null,
    undoEvents: Flow<UndoEvent>? = null,
    onUndo: ((UndoEvent) -> Unit)? = null,
    emptyText: String = "还没有内容",
    @Suppress("UNUSED_PARAMETER") listOnly: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        CardDeckContent(
            title = title,
            cards = cards,
            selected = selected,
            onPick = onPick,
            onDismiss = onDismiss,
            listHint = listHint,
            createLabel = createLabel,
            onCreate = onCreate,
            renameLabel = renameLabel,
            onRename = onRename,
            onDelete = onDelete,
            onReorder = onReorder,
            undoEvents = undoEvents,
            onUndo = onUndo,
            emptyText = emptyText,
        )
    }
}

@Composable
fun CardDeckContent(
    title: String,
    cards: List<DeckCard>,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hint: String = "",
    listHint: String = "点一行打开 · 右滑重命名 · 左滑删除 · 长按拖动排序",
    @Suppress("UNUSED_PARAMETER") openVerb: String = "打开",
    createLabel: String? = null,
    onCreate: ((String) -> Unit)? = null,
    renameLabel: String = "重命名",
    onRename: ((String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onReorder: ((List<String>) -> Unit)? = null,
    undoEvents: Flow<UndoEvent>? = null,
    onUndo: ((UndoEvent) -> Unit)? = null,
    emptyText: String = "还没有内容",
    @Suppress("UNUSED_PARAMETER") listOnly: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val inSheet = LocalGlassSheetDismiss.current != null
    val dismiss = rememberSheetDismiss(onDismiss)
    val runAfterHide = rememberSheetAction()

    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val createFocus = remember { FocusRequester() }
    val deckDust = remember { DustState() }
    val undoHost = remember { SnackbarHostState() }

    DelayedFocusEffect(focusRequester = createFocus, enabled = naming)

    fun createNow() {
        val n = name.trim()
        if (n.isNotEmpty()) {
            name = ""
            naming = false
            runAfterHide { onCreate?.invoke(n) }
        }
    }

    CompositionLocalProvider(LocalDust provides deckDust) {
        Box(
            modifier
                .fillMaxWidth()
                .then(if (inSheet) Modifier else Modifier.fillMaxHeight()),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (inSheet) Modifier else Modifier.fillMaxHeight())
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                DeckListHeader(
                    title = title,
                    count = cards.size,
                    subtitle = if (cards.isEmpty()) null else listHint,
                    dark = dark,
                    onDismiss = dismiss,
                )

                if (cards.isEmpty()) {
                    AnimatedVisibility(
                        visible = !inSheet || !naming,
                        enter = if (reducedMotion) EnterTransition.None else expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = if (reducedMotion) ExitTransition.None else shrinkVertically(Motion.soft()) + fadeOut(tween(Motion.SHORT)),
                        modifier = if (inSheet) Modifier else Modifier.weight(1f),
                    ) {
                        Box(
                            Modifier
                                .then(if (inSheet) Modifier.padding(vertical = 28.dp) else Modifier.fillMaxHeight())
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary.copy(alpha = if (dark) 0.14f else 0.08f))
                                        .border(0.75.dp, cs.primary.copy(alpha = if (dark) 0.28f else 0.18f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DeckFolderBadge(accent = cs.primary, selected = false, dark = dark, size = 40.dp)
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    emptyText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    DeckListPane(
                        cards = cards,
                        selected = selected,
                        onPick = { key -> runAfterHide { onPick(key) } },
                        renameLabel = renameLabel,
                        onRename = onRename,
                        onDelete = onDelete,
                        onReorder = onReorder,
                        modifier = Modifier
                            .weight(1f, fill = !inSheet)
                            .fillMaxWidth(),
                    )
                }

                if (onCreate != null && createLabel != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                        AnimatedContent(
                            targetState = naming,
                            transitionSpec = {
                                if (reducedMotion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    (fadeIn(tween(Motion.SHORT)) togetherWith fadeOut(tween(Motion.SHORT))) using
                                        SizeTransform(clip = false) { _, _ -> Motion.soft() }
                                }
                            },
                            label = "deckCreateSection",
                        ) { isNaming ->
                            if (isNaming) {
                                SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                                    OutlinedTextField(
                                        value = name,
                                        onValueChange = { name = it.take(40) },
                                        placeholder = { Text("名字", color = cs.onSurfaceVariant) },
                                        singleLine = true,
                                        shape = FieldShape,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { createNow() }),
                                        colors = glassFieldColors(),
                                        modifier = Modifier.fillMaxWidth().focusRequester(createFocus),
                                    )
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val cancelSource = remember { MutableInteractionSource() }
                                        val pillShape = RoundedCornerShape(50)
                                        Box(
                                            Modifier
                                                .heightIn(min = 48.dp)
                                                .pressScale(cancelSource, 0.95f)
                                                .clip(pillShape)
                                                .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                                                .clickable(
                                                    interactionSource = cancelSource,
                                                    indication = LocalIndication.current,
                                                    role = Role.Button,
                                                ) {
                                                    naming = false
                                                    name = ""
                                                }
                                                .padding(horizontal = 18.dp, vertical = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "取消",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.onSurface,
                                            )
                                        }

                                        val createSource = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = { createNow() },
                                            enabled = name.isNotBlank(),
                                            interactionSource = createSource,
                                            shape = pillShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = cs.primary,
                                                contentColor = cs.onPrimary,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .pressScale(createSource, 0.95f),
                                        ) {
                                            Text(
                                                "创建",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            } else {
                                val openCreateSource = remember { MutableInteractionSource() }
                                Button(
                                    onClick = { naming = true },
                                    interactionSource = openCreateSource,
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .pressScale(openCreateSource, 0.97f),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        createLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            DustHost(deckDust, Modifier.matchParentSize())
            if (undoEvents != null) {
                UndoMessages(undoEvents, undoHost, onUndo ?: {})
                GlassSnackbarHost(
                    undoHost,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(bottom = 74.dp),
                )
            }
        }
    }
}

/**
 * Editorial v1.6 Liquid Glass header for the list selector sheet: bespoke folder-sparkle doodle
 * emblem, serif gradient wordmark, emerald count pill, glass [SheetCloseButton], and gesture hint.
 */
@Composable
private fun DeckListHeader(
    title: String,
    count: Int,
    subtitle: String?,
    dark: Boolean,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val titleBrush = remember(dark) {
        if (dark) {
            Brush.verticalGradient(listOf(Color(0xFFF4FAF7), Color(0xFF9EE0CB)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFF0E2B24), Color(0xFF1B5E4E), Color(0xFF2D7A66)))
        }
    }
    val inkColor = cs.primary
    val sparkColor = if (dark) AppTheme.extra.gilded.spark else cs.secondary

    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 4.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DeckListEmblem(dark = dark)
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            brush = titleBrush,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .semantics { heading() }
                            .drawBehind {
                                val w = size.width
                                val h = size.height
                                val strokeH = 4.5.dp.toPx()
                                val baseY = h - 1.5.dp.toPx()
                                val path = Path().apply {
                                    moveTo(-1.dp.toPx(), baseY)
                                    quadraticTo(w * 0.45f, baseY - strokeH * 0.55f, w + 3.dp.toPx(), baseY - strokeH * 0.85f)
                                    quadraticTo(w * 0.48f, baseY + strokeH * 0.35f, -1.dp.toPx(), baseY + strokeH * 0.25f)
                                    close()
                                }
                                drawPath(
                                    path = path,
                                    brush = Brush.horizontalGradient(
                                        0f to inkColor.copy(alpha = if (dark) 0.25f else 0.20f),
                                        0.65f to inkColor.copy(alpha = if (dark) 0.13f else 0.10f),
                                        1f to Color.Transparent,
                                        startX = 0f,
                                        endX = w + 3.dp.toPx(),
                                    ),
                                )
                            },
                    )
                    Canvas(Modifier.padding(start = 2.dp, top = 3.dp).size(5.5.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = 2.dp.toPx()
                        val star = Path().apply {
                            moveTo(cx, cy - r)
                            quadraticTo(cx, cy, cx + r, cy)
                            quadraticTo(cx, cy, cx, cy + r)
                            quadraticTo(cx, cy, cx - r, cy)
                            quadraticTo(cx, cy, cx, cy - r)
                            close()
                        }
                        drawPath(star, sparkColor)
                    }
                }
                if (count > 0) {
                    Pill("共 $count 个", cs.primary)
                }
            }
            SheetCloseButton(onClick = onDismiss, description = "关闭")
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, end = 10.dp),
            )
        }
    }
}

/** 34dp hand-drawn emerald folder-sparkle emblem paired with the Lists header wordmark. */
@Composable
private fun DeckListEmblem(dark: Boolean) {
    val shape = RoundedCornerShape(11.dp)
    val bgColors = remember(dark) {
        if (dark) listOf(Color(0xFF1F4E42), Color(0xFF14352C))
        else listOf(Color(0xFF1B5E4E), Color(0xFF2D856F))
    }
    val gold = Color(0xFFE7C273)
    val ink = if (dark) Color(0xFFF2FAF7) else Color(0xFFFFFDF7)
    Box(
        Modifier
            .size(34.dp)
            .clip(shape)
            .background(Brush.linearGradient(bgColors))
            .border(0.75.dp, if (dark) Color(0xFF8BD7C0).copy(alpha = 0.42f) else Color(0x38FFFFFF), shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                Brush.verticalGradient(
                    listOf(if (dark) Color(0x1EFFFFFF) else Color(0x34FFFFFF), Color(0x00FFFFFF)),
                    startY = 0f,
                    endY = h * 0.48f,
                ),
            )
            val backTab = Path().apply {
                moveTo(w * 0.40f, h * 0.42f)
                lineTo(w * 0.46f, h * 0.27f)
                quadraticTo(w * 0.48f, h * 0.23f, w * 0.53f, h * 0.23f)
                lineTo(w * 0.72f, h * 0.23f)
                quadraticTo(w * 0.78f, h * 0.23f, w * 0.78f, h * 0.29f)
                lineTo(w * 0.78f, h * 0.42f)
                close()
            }
            drawPath(backTab, gold.copy(alpha = 0.92f))
            val l = w * 0.20f
            val r = w * 0.80f
            val tabT = h * 0.30f
            val bodyT = h * 0.41f
            val b = h * 0.78f
            val cr = 2.dp.toPx()
            val front = Path().apply {
                moveTo(l, tabT + cr)
                quadraticTo(l, tabT, l + cr, tabT)
                lineTo(w * 0.43f, tabT)
                quadraticTo(w * 0.48f, tabT, w * 0.52f, bodyT)
                lineTo(r - cr, bodyT)
                quadraticTo(r, bodyT, r, bodyT + cr)
                lineTo(r, b - cr)
                quadraticTo(r, b, r - cr, b)
                lineTo(l + cr, b)
                quadraticTo(l, b, l, b - cr)
                close()
            }
            drawPath(front, Color.White.copy(alpha = 0.14f))
            drawPath(front, ink, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(ink.copy(alpha = 0.88f), Offset(w * 0.34f, h * 0.56f), Offset(w * 0.66f, h * 0.56f), strokeWidth = 1.25.dp.toPx(), cap = StrokeCap.Round)
            drawLine(ink.copy(alpha = 0.65f), Offset(w * 0.34f, h * 0.67f), Offset(w * 0.55f, h * 0.67f), strokeWidth = 1.25.dp.toPx(), cap = StrokeCap.Round)
            val sx = w * 0.81f
            val sy = h * 0.20f
            val sr = 2.2.dp.toPx()
            val star = Path().apply {
                moveTo(sx, sy - sr)
                quadraticTo(sx, sy, sx + sr, sy)
                quadraticTo(sx, sy, sx, sy + sr)
                quadraticTo(sx, sy, sx - sr, sy)
                quadraticTo(sx, sy, sx, sy - sr)
                close()
            }
            drawPath(star, gold)
        }
    }
}

/** Tinted folder icon badge matching the todo tab's ListsFolderBadge visual identity. */
@Composable
private fun DeckFolderBadge(accent: Color, selected: Boolean, dark: Boolean, size: Dp = 36.dp) {
    val cs = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(if (size >= 38.dp) 12.dp else 11.dp)
    Box(
        Modifier
            .size(size)
            .clip(tileShape)
            .background(
                Brush.linearGradient(
                    if (selected) {
                        listOf(accent.copy(alpha = if (dark) 0.34f else 0.24f), accent.copy(alpha = if (dark) 0.18f else 0.12f))
                    } else {
                        listOf(accent.copy(alpha = if (dark) 0.22f else 0.14f), accent.copy(alpha = if (dark) 0.10f else 0.06f))
                    },
                ),
            )
            .border(0.75.dp, accent.copy(alpha = if (selected) 0.52f else if (dark) 0.32f else 0.24f), tileShape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val backTab = Path().apply {
                moveTo(w * 0.39f, h * 0.39f)
                lineTo(w * 0.45f, h * 0.23f)
                quadraticTo(w * 0.47f, h * 0.19f, w * 0.52f, h * 0.19f)
                lineTo(w * 0.73f, h * 0.19f)
                quadraticTo(w * 0.79f, h * 0.19f, w * 0.79f, h * 0.25f)
                lineTo(w * 0.79f, h * 0.40f)
                close()
            }
            drawPath(backTab, accent.copy(alpha = if (dark) 0.82f else 0.72f))
            val l = w * 0.19f
            val r = w * 0.81f
            val tabT = h * 0.26f
            val bodyT = h * 0.37f
            val b = h * 0.80f
            val cr = (w * 0.08f).coerceAtLeast(1.8.dp.toPx())
            val front = Path().apply {
                moveTo(l, tabT + cr)
                quadraticTo(l, tabT, l + cr, tabT)
                lineTo(w * 0.44f - cr * 0.45f, tabT)
                quadraticTo(w * 0.44f + cr * 0.35f, tabT, w * 0.50f, bodyT)
                lineTo(r - cr, bodyT)
                quadraticTo(r, bodyT, r, bodyT + cr)
                lineTo(r, b - cr)
                quadraticTo(r, b, r - cr, b)
                lineTo(l + cr, b)
                quadraticTo(l, b, l, b - cr)
                close()
            }
            drawPath(front, cs.surface.copy(alpha = if (dark) 0.78f else 0.92f))
            drawPath(front, accent, style = Stroke(1.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val lineStroke = 1.25.dp.toPx()
            drawLine(accent.copy(alpha = 0.88f), Offset(w * 0.33f, h * 0.54f), Offset(w * 0.67f, h * 0.54f), strokeWidth = lineStroke, cap = StrokeCap.Round)
            drawLine(accent.copy(alpha = 0.56f), Offset(w * 0.33f, h * 0.67f), Offset(w * 0.56f, h * 0.67f), strokeWidth = lineStroke, cap = StrokeCap.Round)
        }
    }
}

/**
 * Clean one-tap list of entry rows: tapping opens, right-swipe renames/edits, left-swipe deletes
 * to dust + undo, and long-pressing a [DeckCard.manageable] row drags it into order.
 */
@Composable
private fun DeckListPane(
    cards: List<DeckCard>,
    selected: String?,
    onPick: (String) -> Unit,
    renameLabel: String,
    onRename: ((String) -> Unit)?,
    onDelete: ((String) -> Unit)?,
    onReorder: ((List<String>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val swipe = rememberSwipeGroup()
    val shape = RoundedCornerShape(18.dp)

    // Close any revealed swipe row when the user scrolls the list.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) swipe.closeAll()
    }

    // Key the drag order only on the card key sequence so minute-boundary deadline countdown
    // refreshes update row footnotes live without resetting an in-flight drag order.
    val cardKeys = remember(cards) { cards.map { it.key } }
    val cardByKey = remember(cards) { cards.associateBy { it.key } }
    var orderedKeys by remember(cardKeys) { mutableStateOf(cardKeys) }
    val orderedCards = remember(orderedKeys, cardByKey) { orderedKeys.mapNotNull { cardByKey[it] } }

    val reorder = rememberReorderState(
        listState,
        onMove = { from, to ->
            val a = orderedKeys.indexOf(from)
            val b = orderedKeys.indexOf(to)
            val cardA = cardByKey[from]
            val cardB = cardByKey[to]
            if (a < 0 || b < 0 || cardA == null || cardB == null || !cardA.manageable || !cardB.manageable) {
                false
            } else {
                orderedKeys = orderedKeys.toMutableList().apply { add(b, removeAt(a)) }
                true
            }
        },
        onDrop = { _ ->
            onReorder?.invoke(orderedKeys.filter { cardByKey[it]?.manageable == true })
        },
    )

    LazyColumn(
        modifier = modifier.scrollIndicator(listState),
        state = listState,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(orderedCards, key = { it.key }) { card ->
            val key = card.key
            val dragged = reorder.dragging == key
            Box(
                Modifier
                    .zIndex(if (reorder.isLifted(key)) 1f else 0f)
                    .graphicsLayer { translationY = reorder.translationOf(key) }
                    .then(if (dragged) Modifier else Modifier.animateItem()),
            ) {
                SwipeActionsBox(
                    key = key,
                    group = swipe,
                    shape = shape,
                    actions = if (card.manageable && onRename != null) {
                        listOf(SwipeAction(renameLabel, Icons.Outlined.Edit, cs.tertiary) { onRename(key) })
                    } else {
                        emptyList()
                    },
                    onDelete = if (card.manageable && onDelete != null) ({ onDelete(key) }) else null,
                    enabled = reorder.dragging == null,
                ) {
                    DeckListRow(
                        card = card,
                        selected = key == selected,
                        onClick = { if (!reorder.ownsClick(key)) onPick(key) },
                        renameLabel = renameLabel,
                        onEdit = if (card.manageable && onRename != null) ({ onRename(key) }) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deck:$key")
                            .reorderable(reorder, key, enabled = card.manageable && onReorder != null),
                    )
                }
            }
        }
    }
}

/** One entry row: tinted folder badge, title, deadline/meta, preview, progress bar, count pill & 48dp edit button. */
@Composable
private fun DeckListRow(
    card: DeckCard,
    selected: Boolean,
    onClick: () -> Unit,
    renameLabel: String,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val outer = RoundedCornerShape(18.dp)
    val subtitle = card.footnote?.takeIf { it.isNotBlank() } ?: card.countLabel?.takeIf { it.isNotBlank() }
    val subtitleColor = when {
        subtitle == null -> cs.onSurfaceVariant
        "已超期" in subtitle -> cs.error
        "截止" in subtitle -> if (dark) Color(0xFFF0927D) else Color(0xFFC6563D)
        else -> cs.onSurfaceVariant
    }
    val progress = card.progress?.takeIf { it >= 0f }?.coerceIn(0f, 1f)
    val cardBg = when {
        selected -> cs.primary.copy(alpha = if (dark) 0.16f else 0.09f)
        dark -> cs.surfaceContainerHigh.copy(alpha = 0.78f)
        else -> cs.surfaceContainerLowest
    }
    val borderColor = if (selected) {
        cs.primary.copy(alpha = if (dark) 0.55f else 0.48f)
    } else {
        cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.55f)
    }

    Row(
        modifier
            .pressScale(source, 0.985f)
            .clip(outer)
            .background(cardBg)
            .border(if (selected) 1.2.dp else 0.65.dp, borderColor, outer)
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(start = 13.dp, end = if (onEdit != null) 4.dp else 13.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeckFolderBadge(accent = card.accent, selected = selected, dark = dark)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                card.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (card.preview.isNotEmpty()) {
                Text(
                    card.preview.take(2).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                val trackShape = RoundedCornerShape(99.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .clip(trackShape)
                        .background(cs.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    if (progress > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(trackShape)
                                .background(Brush.horizontalGradient(listOf(card.accent, card.accent.copy(alpha = 0.72f)))),
                        )
                    }
                }
            }
        }
        val count = card.count
        val hasCount = count != null && (count > 0 || (count == 0 && !selected))
        if (hasCount || selected || onEdit != null) {
            Spacer(Modifier.width(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (count != null && count > 0) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(card.accent.copy(alpha = if (dark) 0.22f else 0.12f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            count.toString(),
                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            color = card.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else if (count == 0 && !selected) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "已清",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        "已选",
                        tint = cs.primary,
                        modifier = Modifier.padding(horizontal = 4.dp).size(18.dp),
                    )
                }
                if (onEdit != null) {
                    val editSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = editSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = onEdit,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .pressScale(editSource, 0.92f)
                                .clip(CircleShape)
                                .background(cs.onSurface.copy(alpha = if (dark) 0.07f else 0.04f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "$renameLabel ${card.title}",
                                tint = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
