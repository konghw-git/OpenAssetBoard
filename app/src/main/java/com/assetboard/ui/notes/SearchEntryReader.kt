package com.assetboard.ui.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.verticalScrollWithIndicator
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
    val editor = remember(body) { NoteEditorState {}.apply { sync(body) } }
    val matches = remember(body, term) {
        buildList {
            var offset = 0
            while (term.isNotEmpty() && offset < body.length) {
                val found = body.indexOf(term, offset, ignoreCase = true)
                if (found < 0) break
                add(found)
                offset = found + term.length
            }
        }
    }
    var index by rememberSaveable(body, term) {
        mutableIntStateOf(matches.indexOfFirst { it >= previewStart }.coerceAtLeast(0))
    }
    val offset = matches.getOrNull(index)
    var marked by remember(offset, term) { mutableStateOf(offset != null) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(editor, offset) {
        if (offset == null) return@LaunchedEffect
        val layout = snapshotFlow { editor.layout }.filterNotNull().first()
        val top = layout.getLineTop(layout.getLineForOffset(offset))
        scroll.scrollTo((top - with(density) { 32.dp.toPx() }).roundToInt().coerceAtLeast(0))
        delay(2400)
        marked = false
    }
    GlassScaffold(topBar = {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回搜索结果") } },
            actions = { TextButton(onClick = onOpen) { Text(if (isNote) "打开笔记" else "打开日记") } },
            colors = glassBarColors(),
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (matches.size > 1) Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("第 ${index + 1} / ${matches.size} 处", Modifier.weight(1f))
                IconButton(onClick = { index-- }, enabled = index > 0) { Icon(Icons.Default.KeyboardArrowUp, "上一处匹配") }
                IconButton(onClick = { index++ }, enabled = index < matches.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, "下一处匹配") }
            }
            Column(Modifier.fillMaxSize().verticalScrollWithIndicator(scroll).padding(horizontal = 8.dp)) {
                MarkdownBody(editor, promoteTitle = isNote, readOnly = true, onToggleTask = null,
                    highlightRange = offset?.let { TextRange(it, it + term.length) }, highlightVisible = marked)
            }
        }
    }
}
