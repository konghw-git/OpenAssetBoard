package com.assetboard.ui.notes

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.backdropSource
import com.assetboard.ui.components.frosted
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberBackdrop
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** Read a hit in the original Markdown layout; checking a result never enters the editor. */
@Composable
internal fun SearchEntryReader(
    title: String,
    body: String,
    term: String,
    isNote: Boolean,
    onBack: () -> Unit,
    onOpen: () -> Unit,
    previewStart: Int = 0,
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val readerBackdrop = rememberBackdrop()
    val editor = remember(body) { NoteEditorState {}.apply { sync(body) } }
    val matches = remember(body, term) {
        val terms = queryTerms(term).sortedByDescending { it.length }
        val foundRanges = ArrayList<IntRange>()
        for (t in terms) {
            var offset = 0
            while (t.isNotEmpty() && offset <= body.length - t.length) {
                val found = body.indexOf(t, offset, ignoreCase = true)
                if (found < 0) break
                val candidate = found until (found + t.length)
                if (foundRanges.none { candidate.first <= it.last && candidate.last >= it.first }) {
                    foundRanges += candidate
                }
                offset = found + t.length
            }
        }
        foundRanges.sortedBy { it.first }
    }
    var index by rememberSaveable(body, term) {
        mutableIntStateOf(matches.indexOfFirst { it.first >= previewStart }.coerceAtLeast(0))
    }
    var pulseTrigger by remember { mutableIntStateOf(0) }
    val hitRange = matches.getOrNull(index)
    val offset = hitRange?.first
    val steadyHighlightAlpha = 0.42f
    var marked by remember(hitRange, term) { mutableStateOf(hitRange != null) }
    val highlightAlpha = remember(hitRange, term) {
        Animatable(if (hitRange != null) (if (reducedMotion) steadyHighlightAlpha else 1f) else 0f)
    }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val hasLocatorBar = matches.isNotEmpty()

    LaunchedEffect(editor, offset, pulseTrigger) {
        if (offset == null) {
            marked = false
            return@LaunchedEffect
        }
        marked = true
        highlightAlpha.snapTo(if (reducedMotion) steadyHighlightAlpha else 1f)
        val top = snapshotFlow {
            editor.resolveOffsetTop?.invoke(offset)
                ?: editor.layout?.takeIf { it.layoutInput.text.length == body.length && body.isNotEmpty() }?.let { lay ->
                    lay.getLineTop(lay.getLineForOffset(offset.coerceIn(0, body.length - 1)))
                }
        }.filterNotNull().first()
        val clearance = with(density) { (if (hasLocatorBar) 82.dp else 32.dp).toPx() }
        val targetScroll = (top - clearance).roundToInt().coerceAtLeast(0)
        if (reducedMotion) {
            scroll.scrollTo(targetScroll)
            delay(1_800)
            highlightAlpha.snapTo(0f)
            marked = false
        } else {
            scroll.animateScrollTo(targetScroll, tween(Motion.MEDIUM, easing = Motion.Emphasized))
            delay(1_550)
            highlightAlpha.animateTo(0f, tween(580, easing = Motion.Decelerate))
            marked = false
        }
    }

    GlassScaffold(topBar = {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回搜索结果", onBack)
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val openSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clickable(interactionSource = openSource, indication = null, role = Role.Button, onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .height(34.dp)
                        .pressScale(openSource, 0.95f)
                        .clip(RoundedCornerShape(50))
                        .background(cs.primaryContainer)
                        .border(0.75.dp, cs.primary.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (isNote) "打开笔记" else "打开日记",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .backdropSource(readerBackdrop)
                    .verticalScrollWithIndicator(scroll)
                    .padding(horizontal = 8.dp)
                    .padding(top = if (hasLocatorBar) 56.dp else 0.dp, bottom = 24.dp),
            ) {
                MarkdownBody(
                    state = editor,
                    promoteTitle = isNote,
                    readOnly = true,
                    onToggleTask = null,
                    highlightRange = hitRange?.let { TextRange(it.first, it.last + 1) },
                    highlightVisible = marked,
                    highlightAlpha = highlightAlpha.value,
                )
            }

            if (hasLocatorBar) {
                if (scroll.canScrollBackward) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(62.dp)
                            .background(
                                Brush.verticalGradient(
                                    0f to cs.background.copy(alpha = 0.56f),
                                    1f to Color.Transparent,
                                ),
                            ),
                    )
                }
                val locatorShape = RoundedCornerShape(16.dp)
                val barSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .then(if (matches.size == 1) Modifier.pressScale(barSource, 0.985f) else Modifier)
                        .frosted(readerBackdrop, locatorShape, glass, elevation = 8.dp)
                        .clip(locatorShape)
                        .then(
                            if (matches.size == 1) {
                                Modifier.clickable(
                                    interactionSource = barSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { pulseTrigger++ }
                            } else Modifier,
                        )
                        .heightIn(min = 48.dp)
                        .padding(start = 14.dp, end = if (matches.size > 1) 4.dp else 14.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (matches.size == 1) "共 1 处匹配 · 点击重新高亮" else "第 ${index + 1} / ${matches.size} 处 · 点此重亮",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        color = cs.primary,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (matches.size > 1) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { pulseTrigger++ }
                                } else Modifier,
                            ),
                    )
                    if (matches.size > 1) {
                        IconButton(onClick = { index-- }, enabled = index > 0, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, "上一处匹配", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { index++ }, enabled = index < matches.lastIndex, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, "下一处匹配", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
