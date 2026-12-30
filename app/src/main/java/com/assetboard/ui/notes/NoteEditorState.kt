package com.assetboard.ui.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.assetboard.domain.notes.EditHistory
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteMarkdownEdit
import com.assetboard.domain.notes.NoteTags
import kotlin.math.abs

/**
 * What the note editor and its toolbar share: one [TextFieldValue] (text plus cursor), the last
 * text layout (for the checkboxes and the outline's jumps), the edits the toolbar makes and the
 * undo history behind the back button. Everything goes through [onInput], so the session,
 * autosave, drafts and sync keep seeing the body as plain text.
 */
@Stable
class NoteEditorState(private val onInput: (String) -> Unit) {
    var value by mutableStateOf(TextFieldValue(""))
        private set
    var focused by mutableStateOf(false)
    var layout by mutableStateOf<TextLayoutResult?>(null)

    /** Set by the editor; the outline sheet calls it to bring a heading into view. */
    var jumpTo: ((Int) -> Unit)? = null
    /** Optional y-coordinate resolver for segmented reading mode (when Markdown tables are present). */
    var resolveOffsetTop: ((Int) -> Float?)? = null

    private val history = EditHistory()
    private var compositionBase: TextFieldValue? = null
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private var cachedDoc: NoteMarkdown.Doc? = null

    /** The current text parsed once, shared by the styling, the toolbar and the outline. */
    fun document(): NoteMarkdown.Doc = documentFor(value.text)

    private fun documentFor(text: String): NoteMarkdown.Doc {
        cachedDoc?.takeIf { it.text == text }?.let { return it }
        return NoteMarkdown.parse(text).also { cachedDoc = it }
    }

    /**
     * The session's text, which is also what an append or a restore can change under us. An
     * external change invalidates every offset the history holds, so the history goes with it.
     */
    fun sync(text: String) {
        if (value.text == text) return
        compositionBase = null
        history.clear()
        canUndo = false
        canRedo = false
        value = TextFieldValue(text, TextRange(text.length))
    }

    /** Positions the cursor at [offset] when entering edit mode from a tap in reading mode. */
    fun placeCursor(offset: Int) {
        val clamped = offset.coerceIn(0, value.text.length)
        val snapped = NoteMarkdownEdit.snapCursor(documentFor(value.text), clamped)
        value = value.copy(selection = TextRange(snapped))
    }

    fun edit(next: TextFieldValue) {
        val before = value
        var v = next
        // While the IME is composing (pinyin, say) leave its text alone and defer recording in
        // EditHistory until composition settles so undo steps revert whole words rather than syllables.
        val wasComposing = compositionBase != null
        if (v.composition != null) {
            if (compositionBase == null) compositionBase = before
            val changed = v.text != value.text
            value = v
            if (changed) onInput(v.text)
            return
        }
        val base = compositionBase ?: before
        compositionBase = null
        if (!wasComposing && v.text != value.text) {
            NoteMarkdownEdit.backspaceAtMarker(
                value.text, value.selection.start, value.selection.end,
                v.text, v.selection.start, v.selection.end,
            )?.let { v = TextFieldValue(it.text, TextRange(it.start, it.end)) }
                ?: NoteMarkdownEdit.continueList(
                    value.text, value.selection.start, value.selection.end,
                    v.text, v.selection.start, v.selection.end,
                )?.let { v = TextFieldValue(it.text, TextRange(it.start, it.end)) }
        }
        if (v.selection.collapsed) {
            val snapped = NoteMarkdownEdit.snapCursor(documentFor(v.text), v.selection.start)
            if (snapped != v.selection.start) v = v.copy(selection = TextRange(snapped))
        }
        val changed = v.text != value.text
        value = v
        if (changed) onInput(v.text)
        if (v.text != base.text) {
            record(base, v, kindOf(base, v))
        }
    }

    fun apply(result: NoteMarkdownEdit.Result) {
        val before = compositionBase ?: value
        compositionBase = null
        value = TextFieldValue(result.text, TextRange(result.start, result.end))
        onInput(result.text)
        record(before, value, EditHistory.Kind.COMMAND)
    }

    /** Tapping the box drawn over a checklist's marker. */
    fun toggleTask(line: NoteMarkdown.Line) {
        val before = compositionBase ?: value
        compositionBase = null
        val text = NoteMarkdownEdit.setChecked(value.text, line, !line.checked) ?: return
        value = value.copy(text = text)
        onInput(text)
        record(before, value, EditHistory.Kind.COMMAND)
    }

    fun format(format: NoteMarkdownEdit.Format) {
        val selection = value.selection
        NoteMarkdownEdit.format(value.text, selection.start, selection.end, format)?.let(::apply)
    }

    fun insertTag(tag: String? = null) {
        val selection = value.selection
        apply(NoteMarkdownEdit.insertTag(value.text, selection.start, selection.end, tag))
    }

    /** Completes an active `#prefix` query with a suggested tag as one undo step. */
    fun applyTagSuggestion(query: NoteTags.TagQuery, tag: String) {
        apply(NoteTags.applySuggestion(value.text, query, tag))
    }

    /**
     * The toolbar's back button: one step of history, not an edit, so undoing never records
     * itself and never runs through the smart-edit rules.
     */
    fun undo() {
        compositionBase = null
        val back = history.undo(snapshot(value))
        if (back == null) {
            canUndo = history.canUndo
            canRedo = history.canRedo
            return
        }
        putBack(back)
    }

    fun redo() {
        compositionBase = null
        val forward = history.redo(snapshot(value))
        if (forward == null) {
            canUndo = history.canUndo
            canRedo = history.canRedo
            return
        }
        putBack(forward)
    }

    /** The line the toolbar's buttons act on. */
    fun currentLine(doc: NoteMarkdown.Doc): NoteMarkdown.Line = doc.lineAt(value.selection.start)

    private fun snapshot(v: TextFieldValue) = EditHistory.Snapshot(v.text, v.selection.min, v.selection.max)

    private fun record(before: TextFieldValue, after: TextFieldValue, kind: EditHistory.Kind) {
        history.record(snapshot(before), snapshot(after), kind)
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    /** Typing runs together while the writer keeps going; a replace or a jump stands alone. */
    private fun kindOf(before: TextFieldValue, after: TextFieldValue): EditHistory.Kind {
        val typing = before.selection.collapsed && after.selection.collapsed &&
            abs(after.text.length - before.text.length) <= 4
        return if (typing) EditHistory.Kind.TYPING else EditHistory.Kind.COMMAND
    }

    private fun putBack(s: EditHistory.Snapshot) {
        val text = s.text
        val changed = text != value.text
        value = TextFieldValue(text, TextRange(s.start.coerceIn(0, text.length), s.end.coerceIn(0, text.length)))
        canUndo = history.canUndo
        canRedo = history.canRedo
        if (changed) onInput(text)
    }
}
