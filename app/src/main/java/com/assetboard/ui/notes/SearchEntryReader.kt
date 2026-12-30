package com.assetboard.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** Read a hit in the original Markdown layout; checking a result never enters the editor. */
@Composable
internal fun SearchEntryReader(
    title: String, body: String, term: String, isNote: Boolean, onBack: () -> Unit, onOpen: () -> Unit,
    previewStart: Int = 0,
) {
    val cs = MaterialTheme.colorScheme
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
    val hitRange = matches.getOrNull(index)
    val offset = hitRange?.first
    var marked by remember(hitRange, term) { mutableStateOf(hitRange != null) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(editor, offset) {
        if (offset == null) return@LaunchedEffect
        val top = snapshotFlow {
            editor.resolveOffsetTop?.invoke(offset)
                ?: editor.layout?.takeIf { it.layoutInput.text.length == body.length && body.isNotEmpty() }?.let { lay ->
                    lay.getLineTop(lay.getLineForOffset(offset.coerceIn(0, body.length - 1)))
                }
        }.filterNotNull().first()
        scroll.scrollTo((top - with(density) { 32.dp.toPx() }).roundToInt().coerceAtLeast(0))
        delay(2400)
        marked = false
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
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (matches.size > 1) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .glass(RoundedCornerShape(14.dp), glass, elevation = 4.dp)
                        .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "第 ${index + 1} / ${matches.size} 处",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        color = cs.primary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { index-- }, enabled = index > 0, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.KeyboardArrowUp, "上一处匹配", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { index++ }, enabled = index < matches.lastIndex, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.KeyboardArrowDown, "下一处匹配", modifier = Modifier.size(20.dp))
                    }
                }
            }
            Column(Modifier.fillMaxSize().verticalScrollWithIndicator(scroll).padding(horizontal = 8.dp)) {
                MarkdownBody(
                    editor, promoteTitle = isNote, readOnly = true, onToggleTask = null,
                    highlightRange = hitRange?.let { TextRange(it.first, it.last + 1) }, highlightVisible = marked,
                )
            }
        }
    }
}
