package com.assetboard.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.zIndex
import com.assetboard.data.DeckMode
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.Gilded
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Where the endless carousel parks: halfway through the page indices, so it can turn both ways. */
private const val LOOP_START = Int.MAX_VALUE / 2

private fun Int.floorMod(other: Int): Int {
    val r = this % other
    return if (r < 0) r + other else r
}

/**
 * One card in a [CardDeckContent]: what it picks, what it says and the colour its art wears.
 * [countLabel] says what the count badge counts; [preview] is a few lines from inside the
 * card, so the deck can say what a card holds without being opened; [previewEmpty] is said
 * instead when there is nothing to list; [progress] is the finished share of what is inside,
 * worn as a ring around the card's seal. [manageable] marks a card that stands for something
 * that can be renamed, deleted and dragged into order; the deck's fixed picks (全部, 未归类)
 * are not, and the list mode leaves them out of its gestures.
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
 * A deck of glass cards standing in for a long row of lists: a short carousel shows the card in
 * front and its neighbours leaning away in 3D like a turned drum — swiping past either end wraps
 * to the other — and the one-tap mode lays every card out as a row of entry cards that open on a
 * tap and manage in place: a swipe right renames, a swipe left deletes (to an undo), and a long
 * press drags the row into order. Used by the todo tab for its lists and by the notes tab for
 * its topics.
 *
 * The look is the app's own: the page's ambient colour fields seen through translucent glass,
 * with a brass hairline and the card's colour as a soft wash — a thin keepsake of the gilded deck
 * this replaces, in the same glass language as the rest of the app.
 */
@Composable
fun CardDeckDialog(
    title: String,
    cards: List<DeckCard>,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    hint: String = "左右滑动浏览，点中间那张打开",
    listHint: String = "点一行打开 · 右滑重命名 · 左滑删除 · 长按拖动排序",
    openVerb: String = "打开",
    createLabel: String? = null,
    onCreate: ((String) -> Unit)? = null,
    renameLabel: String = "重命名",
    onRename: ((String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onReorder: ((List<String>) -> Unit)? = null,
    undoEvents: Flow<UndoEvent>? = null,
    onUndo: ((UndoEvent) -> Unit)? = null,
    emptyText: String = "还没有内容",
    rememberedMode: DeckMode? = null,
    onModeChange: ((DeckMode) -> Unit)? = null,
    listOnly: Boolean = false,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                w.setDimAmount(0f)
                w.isNavigationBarContrastEnforced = false
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        CardDeckContent(
            title = title, cards = cards, selected = selected, onPick = onPick, onDismiss = onDismiss,
            hint = hint, listHint = listHint, openVerb = openVerb, createLabel = createLabel, onCreate = onCreate,
            renameLabel = renameLabel, onRename = onRename, onDelete = onDelete, onReorder = onReorder,
            undoEvents = undoEvents, onUndo = onUndo, emptyText = emptyText,
            rememberedMode = rememberedMode, onModeChange = onModeChange, listOnly = listOnly,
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
    hint: String = "左右滑动浏览，点中间那张打开",
    listHint: String = "点一行打开 · 右滑重命名 · 左滑删除 · 长按拖动排序",
    openVerb: String = "打开",
    createLabel: String? = null,
    onCreate: ((String) -> Unit)? = null,
    renameLabel: String = "重命名",
    onRename: ((String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onReorder: ((List<String>) -> Unit)? = null,
    undoEvents: Flow<UndoEvent>? = null,
    onUndo: ((UndoEvent) -> Unit)? = null,
    emptyText: String = "还没有内容",
    rememberedMode: DeckMode? = null,
    onModeChange: ((DeckMode) -> Unit)? = null,
    listOnly: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val g = AppTheme.extra.gilded
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    // Many cards are quicker to pick from a page of the whole deck than from a carousel; the
    // toggle in the header swaps between the two. A remembered choice wins; without one the deck
    // falls back to the threshold, keyed on it so a deck whose data arrives after it opened still
    // starts on the page when it turns out to be long. A remembered seed is steady, so a toggle
    // on a deck is kept, and [onModeChange] carries the choice out to be remembered. When
    // [listOnly] is set, the carousel is retired and the deck always stays on the row list.
    val seed = if (listOnly) DeckMode.LIST else (rememberedMode ?: if (cards.size > 6) DeckMode.LIST else DeckMode.CAROUSEL)
    var listMode by rememberSaveable(seed) { mutableStateOf(seed == DeckMode.LIST) }
    val effectiveListMode = listOnly || listMode
    val scope = rememberCoroutineScope()
    val createFocus = remember { FocusRequester() }
    val ambient = rememberAmbient()
    // The deck is its own dialog window: the app's dust and undo bar live behind it, so the rows'
    // dissolves and undo messages are hosted in here, over the deck's own glass.
    val deckDust = remember { DustState() }
    val undoHost = remember { SnackbarHostState() }
    // One burst as the deck is laid out; it is a reveal, not a loop, so the page stays quiet.
    val burst = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { burst.animateTo(1f, tween(1_250, easing = FastOutSlowInEasing)) }
        reveal.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(naming) { if (naming) runCatching { createFocus.requestFocus() } }
    fun createNow() {
        val n = name.trim()
        if (n.isNotEmpty()) {
            name = ""
            naming = false
            onCreate?.invoke(n)
        }
    }
    CompositionLocalProvider(LocalAmbient provides ambient, LocalDust provides deckDust) {
        Box(
            modifier
                .fillMaxSize()
                .ambient(ambient)
                .then(
                    if (effectiveListMode) {
                        Modifier
                    } else {
                        Modifier.drawBehind {
                            // Carousel mode keeps its subtle vignette and gilded rim keepsake.
                            val w = size.width
                            val h = size.height
                            drawRect(
                                Brush.radialGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = if (ambient.dark) 0.40f else 0.10f)),
                                    center = Offset(w * 0.5f, h * 0.5f), radius = maxOf(w, h) * 0.75f,
                                ),
                            )
                            val inset = 9.dp.toPx()
                            val radius = CornerRadius(20.dp.toPx())
                            drawRoundRect(
                                g.rim[1].copy(alpha = 0.30f),
                                topLeft = Offset(inset, inset),
                                size = Size(w - inset * 2, h - inset * 2),
                                cornerRadius = radius,
                                style = Stroke(1.dp.toPx()),
                            )
                            listOf(
                                Offset(inset + 1.dp.toPx(), inset + 1.dp.toPx()),
                                Offset(w - inset - 1.dp.toPx(), inset + 1.dp.toPx()),
                                Offset(inset + 1.dp.toPx(), h - inset - 1.dp.toPx()),
                                Offset(w - inset - 1.dp.toPx(), h - inset - 1.dp.toPx()),
                            ).forEach { drawDiamond(it, 2.4.dp.toPx(), g.spark.copy(alpha = 0.6f)) }
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .widthIn(max = 640.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                if (effectiveListMode) {
                    DeckListHeader(
                        title = title,
                        count = cards.size,
                        listOnly = listOnly,
                        subtitle = if (cards.isEmpty()) emptyText else listHint,
                        dark = ambient.dark,
                        onSwitchCarousel = if (cards.isNotEmpty() && !listOnly) {
                            {
                                listMode = false
                                onModeChange?.invoke(DeckMode.CAROUSEL)
                            }
                        } else null,
                        onDismiss = onDismiss,
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, style = MaterialTheme.typography.headlineSmall, color = cs.onSurface, letterSpacing = 2.sp)
                                Spacer(Modifier.width(10.dp))
                                OrnamentRule(g)
                                if (cards.isNotEmpty()) {
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "共 ${cards.size} 张",
                                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                if (cards.isEmpty()) emptyText else hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (cards.isNotEmpty() && !listOnly) {
                            IconButton(onClick = {
                                listMode = !listMode
                                onModeChange?.invoke(if (listMode) DeckMode.LIST else DeckMode.CAROUSEL)
                            }) {
                                Icon(
                                    if (listMode) Icons.Outlined.ViewCarousel else Icons.Outlined.GridView,
                                    if (listMode) "环绕展示" else "列表展示", tint = cs.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "关闭", tint = cs.onSurfaceVariant) }
                    }
                }
                if (cards.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary.copy(alpha = 0.08f))
                                    .border(0.75.dp, cs.primary.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                DeckFolderBadge(accent = cs.primary, selected = false, dark = ambient.dark, size = 40.dp)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(emptyText, style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
                        }
                    }
                } else if (effectiveListMode) {
                    DeckListPane(
                        cards = cards,
                        selected = selected,
                        onPick = onPick,
                        renameLabel = renameLabel,
                        onRename = onRename,
                        onDelete = onDelete,
                        onReorder = onReorder,
                        reveal = reveal,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    CarouselPane(
                        cards = cards,
                        selected = selected,
                        onPick = onPick,
                        openVerb = openVerb,
                        burst = burst,
                        reveal = reveal,
                        g = g,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onCreate != null && createLabel != null) {
                        if (naming) {
                            OutlinedTextField(
                                name, { name = it.take(40) },
                                placeholder = { Text("名字", color = cs.onSurfaceVariant) },
                                singleLine = true,
                                shape = FieldShape,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { createNow() }),
                                colors = if (effectiveListMode) {
                                    glassFieldColors()
                                } else {
                                    OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = cs.onSurface, unfocusedTextColor = cs.onSurface, cursorColor = cs.primary,
                                        focusedBorderColor = g.rim[2], unfocusedBorderColor = g.rim[1].copy(alpha = 0.45f),
                                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                    )
                                },
                                modifier = Modifier.weight(1f).focusRequester(createFocus),
                            )
                            if (effectiveListMode) {
                                Button(
                                    onClick = { createNow() },
                                    enabled = name.isNotBlank(),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.heightIn(min = 44.dp),
                                ) { Text("创建") }
                                TextButton(onClick = { naming = false; name = "" }) { Text("取消") }
                            } else {
                                TextButton(
                                    onClick = { createNow() }, enabled = name.isNotBlank(),
                                    colors = ButtonDefaults.textButtonColors(contentColor = cs.onSurface, disabledContentColor = cs.onSurfaceVariant.copy(alpha = 0.45f)),
                                ) { Text("创建") }
                                TextButton(onClick = { naming = false; name = "" }, colors = ButtonDefaults.textButtonColors(contentColor = cs.onSurfaceVariant)) { Text("取消") }
                            }
                        } else if (effectiveListMode) {
                            Button(
                                onClick = { naming = true },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(createLabel, style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { naming = true }, modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, g.rim[1].copy(alpha = 0.75f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.onSurface),
                            ) { Text(createLabel) }
                        }
                    }
                }
            }
            DustHost(deckDust, Modifier.matchParentSize())
            if (undoEvents != null) {
                UndoMessages(undoEvents, undoHost, onUndo ?: {})
                GlassSnackbarHost(
                    undoHost,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 78.dp),
                )
            }
        }
    }
}

/**
 * Editorial v1.6 Liquid Glass header for list mode: bespoke folder-sparkle doodle emblem,
 * serif gradient wordmark with subtle brush flourish, emerald count pill, glass HeaderActions,
 * and clean gesture guidance caption.
 */
@Composable
private fun DeckListHeader(
    title: String,
    count: Int,
    listOnly: Boolean,
    subtitle: String,
    dark: Boolean,
    onSwitchCarousel: (() -> Unit)?,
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
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 4.dp)) {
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
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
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
                    Pill(if (listOnly) "共 $count 个" else "共 $count 张", cs.primary)
                }
            }
            if (onSwitchCarousel != null) {
                HeaderAction(Icons.Outlined.ViewCarousel, "环绕展示", onSwitchCarousel)
            }
            HeaderAction(Icons.Default.Close, "关闭", onDismiss)
        }
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, end = 10.dp),
        )
    }
}

/** 32dp hand-drawn emerald folder-sparkle emblem paired with the Lists header wordmark. */
@Composable
private fun DeckListEmblem(dark: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    val bgColors = remember(dark) {
        if (dark) listOf(Color(0xFF1F4E42), Color(0xFF14352C))
        else listOf(Color(0xFF1B5E4E), Color(0xFF2D856F))
    }
    val gold = Color(0xFFE7C273)
    val ink = if (dark) Color(0xFFF2FAF7) else Color(0xFFFFFDF7)
    Box(
        Modifier
            .size(32.dp)
            .clip(shape)
            .background(Brush.linearGradient(bgColors))
            .border(0.7.dp, if (dark) Color(0xFF8BD7C0).copy(alpha = 0.42f) else Color(0x38FFFFFF), shape),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(if (dark) 0x1EFFFFFF else 0x34FFFFFF), Color(0x00FFFFFF)),
                    startY = 0f,
                    endY = h * 0.48f,
                ),
            )
            // Back slanted gold index tab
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
            // Front folder card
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
            // Small gold 4-point star at upper-right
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

/** A straw of brass with a lit diamond in the middle, under the deck's title. */
@Composable
private fun OrnamentRule(g: Gilded) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(26.dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, g.rim[1].copy(alpha = 0.8f)))))
        Canvas(Modifier.size(9.dp)) { drawDiamond(center, size.minDimension * 0.27f, g.rim[2]) }
        Box(Modifier.width(26.dp).height(1.dp).background(Brush.horizontalGradient(listOf(g.rim[1].copy(alpha = 0.8f), Color.Transparent))))
    }
}

/**
 * The carousel and what the card in front holds. The cards are wide enough to read and still show
 * their neighbours, and the pager snaps one card to the middle while the whole deck turns like a
 * drum: every card leans away about the cylinder's central axis, so the row wraps around out of
 * sight at the edges instead of standing in a flat line; three cards or more wrap past either end
 * to the other, while a deck of two stops at its ends. [reveal] fades the pane in; [burst] is the
 * one puff of light as the deck opens.
 *
 * A [HorizontalPager] whose page indices map back to cards with floorMod (the looping pager
 * pattern from compose-playtime): with three cards or more the page count is endless and the
 * pager parks halfway through it. The 3D transforms are read in `graphicsLayer` from the page's
 * offset fraction, so scrolling invalidates a layer instead of recomposing each card.
 */
@Composable
private fun CarouselPane(
    cards: List<DeckCard>,
    selected: String?,
    onPick: (String) -> Unit,
    openVerb: String,
    burst: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    reveal: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    g: Gilded,
    modifier: Modifier = Modifier,
) {
    val initial = remember(cards, selected) { cards.indexOfFirst { it.key == selected }.coerceAtLeast(0) }
    // Two cards in an endless pager would show the same card on both sides; they stop at their
    // ends like any short row instead.
    val looping = cards.size >= 3
    // Which card sits in front, for the dots and the spotlight under the pager.
    val centered = remember { mutableIntStateOf(initial) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val byWidth = maxWidth * 0.44f
        // The spotlight is part of the same block, so leave it room before growing the cards; the
        // block is centred as a whole, instead of the cards floating in all the spare height.
        val byHeight = (maxHeight - 180.dp) / 1.62f
        val cardWidth = minOf(byWidth, byHeight).coerceIn(136.dp, 236.dp)
        val cardHeight = cardWidth * 1.62f
        val edge = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)
        val cardPx = with(LocalDensity.current) { cardWidth.toPx() }
        Column(
            Modifier.fillMaxWidth().graphicsLayer {
                alpha = reveal.value
                translationY = (1f - reveal.value) * 24.dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val current = cards.getOrNull(centered.intValue.coerceIn(0, cards.lastIndex))
            Box(Modifier.fillMaxWidth().height(cardHeight + 30.dp)) {
                DeckAura(burst.value, current?.accent ?: g.rim[1], g, Modifier.matchParentSize())
                if (cards.size == 1) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        DeckCardView(
                            cards[0],
                            current = true,
                            selected = cards[0].key == selected,
                            cardWidth = cardWidth,
                            modifier = Modifier.requiredWidth(cardWidth).requiredHeight(cardHeight),
                            onClick = { onPick(cards[0].key) },
                        )
                    }
                } else {
                    // Remounted when a deck crosses the two-card line, so the pager is always
                    // created in the mode its page count belongs to.
                    key(looping) {
                        val pagerState = rememberPagerState(
                            initialPage = if (looping) LOOP_START + initial else initial,
                            pageCount = { if (looping) Int.MAX_VALUE else cards.size },
                        )
                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.currentPage }.collect { page ->
                                centered.intValue = if (looping) (page - LOOP_START).floorMod(cards.size) else page
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            contentPadding = PaddingValues(horizontal = edge),
                            pageSize = PageSize.Fixed(cardWidth),
                        ) { page ->
                            val card = cards[if (looping) (page - LOOP_START).floorMod(cards.size) else page]
                            val isFront = page == pagerState.currentPage
                            Box(
                                Modifier
                                    .width(cardWidth)
                                    .fillMaxHeight()
                                    // Nearer the middle, nearer the top of the drum: cards pulled
                                    // in along the arc would otherwise overlap the wrong way.
                                    .zIndex(-abs(page - pagerState.currentPage).toFloat()),
                                contentAlignment = Alignment.Center,
                            ) {
                                DeckCardView(
                                    card,
                                    current = isFront,
                                    selected = card.key == selected,
                                    cardWidth = cardWidth,
                                    modifier = Modifier
                                        .requiredWidth(cardWidth)
                                        .requiredHeight(cardHeight)
                                        .graphicsLayer {
                                            // The offset in page units, positive to the right of
                                            // the centre. Every card rides the drum's circle: sin
                                            // pulls its place in along the arc and the turn lays
                                            // it tangent to the circle, so the row curves away and
                                            // wraps out of sight past the edges. Read in the
                                            // layer, so scrolling only invalidates it.
                                            val e = -((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                            val turn = e.coerceIn(-2.15f, 2.15f)
                                            val away = abs(turn)
                                            val step = 52f
                                            val th = turn * step
                                            val thRad = Math.toRadians(th.toDouble()).toFloat()
                                            val stepRad = Math.toRadians(step.toDouble()).toFloat()
                                            cameraDistance = 12f * density
                                            // The pivot slides toward the drum's axis as the card
                                            // swings out, so the card's inner edge keeps its place
                                            // beside its neighbour and the outer edge wraps away —
                                            // cards hinged on the cylinder, not shrunk in a row.
                                            transformOrigin = TransformOrigin(
                                                0.5f - turn.coerceIn(-1f, 1f) * 0.45f, 0.5f,
                                            )
                                            rotationY = -th.coerceIn(-94f, 94f)
                                            rotationZ = -turn * 1.1f
                                            // The circle through the page positions at rest: the
                                            // pager walks a straight row, the drum curves it.
                                            val radius = cardPx / sin(stepRad)
                                            translationX = sin(thRad) * radius - turn * cardPx
                                            translationY = away * 13.dp.toPx()
                                            val s = 1f - 0.18f * away
                                            scaleX = s
                                            scaleY = s
                                            alpha = (1f - 0.22f * away * away).coerceIn(0f, 1f)
                                        },
                                    onClick = {
                                        if (isFront) onPick(card.key) else scope.launch { pagerState.animateScrollToPage(page) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            DeckDots(cards.size, centered.intValue, current?.accent ?: g.rim[1], g)
            current?.let {
                DeckSpotlight(
                    card = it,
                    selected = it.key == selected,
                    openVerb = openVerb,
                    g = g,
                    onOpen = { onPick(it.key) },
                )
            }
        }
    }
}

/** The light the deck sheds: a pool under the cards, the drum's two rims, and one short burst as it opens. */
@Composable
private fun DeckAura(progress: Float, accent: Color, g: Gilded, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val center = Offset(w * 0.5f, h * 0.5f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.16f), accent.copy(alpha = 0.12f), Color.Transparent),
                center = center, radius = w * 0.68f,
            ),
            w * 0.68f, center,
        )
        // The drum's rims: two shallow arcs of brass light crossing the deck — the near rim just
        // under the cards, the far one behind their tops — so the cards read as standing on a
        // turning cylinder rather than floating in a row. A soft floor shadow gathers where the
        // card in front rests.
        val rimStroke = 1.dp.toPx()
        drawArc(
            g.rim[1].copy(alpha = 0.30f),
            startAngle = 12f, sweepAngle = 156f, useCenter = false,
            topLeft = Offset(-w * 0.30f, h * 0.62f), size = Size(w * 1.60f, h * 0.85f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(rimStroke),
        )
        drawArc(
            g.rim[1].copy(alpha = 0.16f),
            startAngle = 196f, sweepAngle = 148f, useCenter = false,
            topLeft = Offset(-w * 0.30f, -h * 0.55f), size = Size(w * 1.60f, h * 0.85f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(rimStroke),
        )
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent)),
            topLeft = Offset(w * 0.5f - w * 0.26f, h * 0.82f), size = Size(w * 0.52f, h * 0.16f),
        )
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f || p >= 1f) return@Canvas
        val fade = 1f - p
        val ring = w * (0.18f + 0.55f * p)
        drawCircle(accent.copy(alpha = 0.32f * fade), ring, center, style = androidx.compose.ui.graphics.drawscope.Stroke((0.6f + 2.2f * fade).dp.toPx()))
        repeat(14) { i ->
            val angle = (i / 14f) * 2f * PI.toFloat() + 0.18f
            val inner = w * 0.14f
            val outer = w * (0.32f + 0.34f * p)
            drawLine(
                Color.White.copy(alpha = 0.22f * fade),
                center + Offset(cos(angle) * inner, sin(angle) * inner),
                center + Offset(cos(angle) * outer, sin(angle) * outer),
                strokeWidth = (1.1f * fade + 0.3f).dp.toPx(), cap = StrokeCap.Round,
            )
        }
        var seed = 7
        fun nextFloat(): Float {
            seed = seed * 1_103_515_245 + 12_345
            return ((seed ushr 16) and 0x7fff) / 32768f
        }
        repeat(20) {
            val angle = nextFloat() * 2f * PI.toFloat()
            val r = w * (0.08f + 0.45f * p) * (0.4f + nextFloat() * 0.8f)
            drawCircle(
                Color.White.copy(alpha = 0.55f * fade),
                (0.8f + 1.4f * fade).dp.toPx(),
                center + Offset(cos(angle) * r, sin(angle) * r * 0.8f),
            )
        }
    }
}

/** A count of the deck in dots, until there are too many for dots to read. */
@Composable
private fun DeckDots(count: Int, current: Int, accent: Color, g: Gilded) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (count <= 10) {
            repeat(count) { i ->
                val on = i == current
                Box(
                    Modifier.padding(horizontal = 3.dp)
                        .size(width = if (on) 16.dp else 5.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(if (on) accent else cs.onSurfaceVariant.copy(alpha = 0.35f)),
                )
            }
        } else {
            Text("${current + 1} / $count", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        }
    }
}

/**
 * The way into the card in front: what it is being counted as, and a button that opens it wearing
 * the card's own colour. The card itself shows what is inside; this is where you act on it.
 */
@Composable
private fun DeckSpotlight(card: DeckCard, selected: Boolean, openVerb: String, g: Gilded, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
            .glass(shape, glass, elevation = 12.dp)
            .clip(shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(7.dp)) { drawDiamond(center, size.minDimension * 0.5f, g.rim[2]) }
            Spacer(Modifier.width(7.dp))
            Text(
                if (selected) "当前使用" else "当前选中",
                style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, letterSpacing = 1.sp,
            )
            Spacer(Modifier.weight(1f))
            if (card.count != null) {
                Text(
                    card.countLabel ?: "共 ${card.count} 项", style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        val source = remember { MutableInteractionSource() }
        val onAccent = if (card.accent.luminance() > 0.55f) Color(0xFF1A1A1A) else Color.White
        Box(
            Modifier.fillMaxWidth().height(44.dp)
                .pressScale(source, 0.98f)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.horizontalGradient(listOf(card.accent, card.accent.copy(alpha = 0.82f))))
                .clickable(interactionSource = source, indication = null, onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$openVerb「${card.title}」", style = MaterialTheme.typography.titleMedium,
                    color = onAccent, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.KeyboardArrowRight, null, tint = onAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * The one-tap mode: every card as its own entry row in a column, one per line. Tapping a row
 * picks it; a swipe right renames (or edits) it, a swipe left deletes it the way a todo entry
 * does — the row turns to dust, and an undo waits at the foot of the deck; a long press on a
 * [DeckCard.manageable] row drags it into order. The fixed picks (全部, 未归类) only open.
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
    reveal: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val swipe = rememberSwipeGroup()
    val shape = RoundedCornerShape(18.dp)
    // The order on screen; a drag rearranges it here and [onReorder] saves it on release.
    var order by remember(cards) { mutableStateOf(cards) }
    val reorder = rememberReorderState(
        listState,
        onMove = { from, to ->
            val a = order.indexOfFirst { it.key == from }
            val b = order.indexOfFirst { it.key == to }
            if (a < 0 || b < 0 || !order[a].manageable || !order[b].manageable) {
                false
            } else {
                order = order.toMutableList().apply { add(b, removeAt(a)) }
                true
            }
        },
        onDrop = { _ -> onReorder?.invoke(order.filter { it.manageable }.map { it.key }) },
    )
    LazyColumn(
        modifier.graphicsLayer {
            alpha = reveal.value
            translationY = (1f - reveal.value) * 24.dp.toPx()
        },
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(order, key = { it.key }) { card ->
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

/** One entry row of the one-tap mode: tinted folder badge, title, deadline/meta, preview, progress, count pill & optional edit action. */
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
    Row(
        modifier
            .pressScale(source, 0.98f)
            .glass(
                outer, glass,
                tint = if (selected) cs.primary.copy(alpha = if (dark) 0.14f else 0.08f) else Color.Unspecified,
                elevation = if (selected) 12.dp else 6.dp,
            )
            .clip(outer)
            .then(
                if (selected) Modifier.border(1.25.dp, cs.primary.copy(alpha = 0.50f), outer) else Modifier,
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(start = 13.dp, end = if (onEdit != null) 6.dp else 13.dp, top = 11.dp, bottom = 11.dp),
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
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                    Icon(Icons.Filled.Check, "已选", tint = cs.primary, modifier = Modifier.size(18.dp))
                }
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "$renameLabel ${card.title}",
                            tint = cs.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One glass card in the carousel: its seal and count on a wash of the card's own colour, then the
 * name and a look at what is inside — the card reads as the list or topic it stands for without
 * being opened. The front card catches a light sweep as it comes forward.
 */
@Composable
private fun DeckCardView(
    card: DeckCard,
    current: Boolean,
    selected: Boolean,
    cardWidth: Dp,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val g = AppTheme.extra.gilded
    val source = remember { MutableInteractionSource() }
    val outer = RoundedCornerShape(21.dp)
    val foil = remember { Animatable(0f) }
    LaunchedEffect(card.key, current) {
        if (current) {
            foil.snapTo(0f)
            foil.animateTo(1f, tween(1_050, delayMillis = 160, easing = FastOutSlowInEasing))
        }
    }
    Box(
        modifier
            .testTag("deck:${card.key}")
            .pressScale(source, 0.975f)
            .glass(
                outer, glass,
                tint = if (selected) cs.primary.copy(alpha = 0.10f) else Color.Unspecified,
                elevation = if (current) 20.dp else 8.dp,
            )
            .clip(outer)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxSize().padding(11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CardHead(
                card, selected,
                seal = cardWidth * 0.34f, gem = 30.dp,
                modifier = Modifier.fillMaxWidth().height(cardWidth * 0.55f),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                card.title, style = MaterialTheme.typography.titleLarge, color = cs.onSurface,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (card.footnote != null) {
                // The parts of a footnote take a line each — a wrap where the reader put the " · "
                // — and any part too long for its line ellipsizes whole, instead of breaking in
                // the middle of a word.
                Column(Modifier.fillMaxWidth().padding(top = 3.dp, start = 2.dp, end = 2.dp)) {
                    card.footnote.split(" · ").take(2).forEach { part ->
                        Text(
                            part, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth().height(1.dp).background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, g.rim[1].copy(alpha = 0.55f), Color.Transparent),
                    ),
                ),
            )
            // What is inside, set on the card itself: this is what tells two similar cards apart
            // at a glance, and it is where the card used to leave a field of empty wash.
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 7.dp)) {
                if (card.preview.isEmpty()) {
                    Text(
                        card.previewEmpty ?: "里面还没有内容",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                    )
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        card.preview.take(3).forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(card.accent))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    line, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
        Canvas(Modifier.matchParentSize()) { drawFoilSweep(foil.value) }
    }
}

/**
 * The head of a card: a wash of the card's own colour, lit from above, with its seal at the
 * centre, its count in a glass gem and, on the card in use, a small check.
 */
@Composable
private fun CardHead(
    card: DeckCard,
    selected: Boolean,
    seal: Dp,
    gem: Dp,
    modifier: Modifier = Modifier,
) {
    val g = AppTheme.extra.gilded
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(card.accent.copy(alpha = 0.30f), card.accent.copy(alpha = 0.10f), card.accent.copy(alpha = 0.18f))))
            .border(1.dp, g.rim[1].copy(alpha = 0.35f), shape),
    ) {
        // Light from above, so the seal sits in a lit window rather than on a flat wash.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.06f))),
            ),
        )
        // A struck diamond in each lower corner: the deck's gilded keepsake, small enough to stay quiet.
        Canvas(Modifier.matchParentSize()) {
            val inset = 10.dp.toPx()
            drawDiamond(Offset(inset, size.height - inset), 2.dp.toPx(), g.spark.copy(alpha = 0.5f))
            drawDiamond(Offset(size.width - inset, size.height - inset), 2.dp.toPx(), g.spark.copy(alpha = 0.5f))
        }
        ArtSeal(card, seal, Modifier.align(Alignment.Center))
        if (selected) {
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(20.dp)
                    .clip(CircleShape).background(cs.primary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Check, "正在使用", tint = cs.onPrimary, modifier = Modifier.size(13.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(7.dp)) {
            Spacer(Modifier.weight(1f))
            if (card.count != null) {
                CountGem(card.count, g, size = gem, textStyle = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * The card's emblem: its first character on a medallion of its own colour, with a brass hairline
 * and a halo — and, when the card knows how much of what is inside is done, that share as a ring
 * of light around the medallion. A seal that names the card and says how far along it is, where
 * every card used to wear the same pictogram and say nothing.
 */
@Composable
private fun ArtSeal(card: DeckCard, diameter: Dp, modifier: Modifier = Modifier) {
    val g = AppTheme.extra.gilded
    val on = if (card.accent.luminance() > 0.55f) Color(0xFF1A1A1A) else Color.White
    val glyph = card.title.trim().firstOrNull()?.toString() ?: "·"
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(card.accent.copy(alpha = 0.32f), Color.Transparent))))
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.2.dp.toPx()
            val inset = 3.5.dp.toPx()
            val d = size.minDimension - inset * 2
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            val p = card.progress
            if (p != null) {
                drawArc(
                    on.copy(alpha = 0.25f), -90f, 360f, useCenter = false,
                    topLeft = topLeft, size = Size(d, d),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
                drawArc(
                    on, -90f, 360f * p.coerceIn(0f, 1f), useCenter = false,
                    topLeft = topLeft, size = Size(d, d),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round),
                )
            } else {
                drawCircle(
                    g.rim[1].copy(alpha = 0.55f), radius = d / 2, center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                )
            }
        }
        Box(
            Modifier.size(diameter * 0.70f).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(card.accent, card.accent.copy(alpha = 0.72f))))
                .border(1.dp, g.rim[1].copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                glyph, color = on, fontWeight = FontWeight.Bold,
                fontSize = (diameter.value * 0.30f).sp,
            )
        }
    }
}

/** The count in a small glass badge with a brass hairline. */
@Composable
private fun CountGem(
    count: Int,
    g: Gilded,
    size: Dp = 34.dp,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.size(size)
            .clip(CircleShape)
            .background(cs.surface.copy(alpha = 0.88f))
            .border(1.dp, g.rim[1].copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            count.toString(),
            style = textStyle.merge(com.assetboard.ui.theme.NumberStyle),
            color = cs.onSurface, fontWeight = FontWeight.Bold,
        )
    }
}

/** A band of light travelling across the glass; [progress] runs zero to one. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFoilSweep(progress: Float) {
    if (progress <= 0f || progress >= 1f) return
    val w = size.width
    val band = w * 0.55f
    val x = -band + (w + band * 2f) * progress
    drawRect(
        Brush.linearGradient(
            0f to Color.Transparent,
            0.44f to Color.White.copy(alpha = 0.14f),
            0.52f to Color.White.copy(alpha = 0.03f),
            1f to Color.Transparent,
            start = Offset(x - band, 0f), end = Offset(x + band, size.height),
        ),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDiamond(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius, center.y)
        close()
    }
    drawPath(path, color)
}

/**
 * The compact way into a deck: a small glass bar with a fan of cards, the deck's name, how many
 * there are and what is showing now. It takes one row where the cards took one row each, and is
 * as wide as the notes or todos under it.
 */
@Composable
fun DeckButton(
    label: String,
    current: String?,
    count: Int,
    accents: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val g = AppTheme.extra.gilded
    val source = remember { MutableInteractionSource() }
    val outer = RoundedCornerShape(17.dp)
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(1_150, delayMillis = 220, easing = FastOutSlowInEasing)) }
    Box(
        modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .glass(outer, glass, elevation = 10.dp)
            .clip(outer)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .height(58.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeckStack(accents, g)
            Spacer(Modifier.width(11.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, color = cs.onSurface, letterSpacing = 0.8.sp)
            Spacer(Modifier.width(8.dp))
            CountGemSmall(count, g)
            Spacer(Modifier.weight(1f))
            if (current != null) {
                Text(
                    current, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Icon(Icons.Default.KeyboardArrowRight, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Canvas(Modifier.matchParentSize()) { drawFoilSweep(sweep.value) }
    }
}

/** The count in a small glass badge on the bar. */
@Composable
private fun CountGemSmall(count: Int, g: Gilded) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(23.dp)
            .clip(CircleShape)
            .background(cs.surface.copy(alpha = 0.88f))
            .border(1.dp, g.rim[1].copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall.merge(com.assetboard.ui.theme.NumberStyle),
            color = cs.onSurface, fontWeight = FontWeight.Bold,
        )
    }
}

/** Three little glass cards fanned out: the deck seen edge-on. */
@Composable
private fun DeckStack(accents: List<Color>, g: Gilded) {
    val colors = accents.takeLast(3).ifEmpty { listOf(g.rim[1]) }
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        colors.forEachIndexed { i, color ->
            val back = colors.lastIndex - i
            Box(
                Modifier
                    .size(18.dp, 25.dp)
                    .graphicsLayer {
                        translationX = (back - (colors.size - 1) / 2f) * 7.5.dp.toPx()
                        translationY = back * 1.5.dp.toPx()
                        rotationZ = (back - (colors.size - 1) / 2f) * -9f
                    }
                    .clip(RoundedCornerShape(5.dp))
                    .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.18f))))
                    .border(0.8.dp, g.rim[1].copy(alpha = 0.55f), RoundedCornerShape(5.dp)),
            ) {
                // A struck diamond makes even one card read as a card, not a chip.
                Canvas(Modifier.fillMaxSize()) {
                    drawDiamond(Offset(size.width / 2f, size.height * 0.70f), 1.6.dp.toPx(), Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}
