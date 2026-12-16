package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AiAction
import com.assetboard.ui.notes.NoteEditorState
import com.assetboard.ui.notes.NoteFormatBar
import com.assetboard.ui.theme.AssetBoardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Single-row horizontally scrollable format bar with a pinned AI menu on the right:
 * compact height, every button reachable by scrolling, AI dropdown actions, and live inline highlights.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class NoteToolbarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val scrollableButtons = listOf(
        "待办清单", "无序列表", "有序列表",
        "一级标题", "二级标题", "三级标题",
        "加粗", "斜体", "引用", "标签",
        "行内代码", "删除线", "分割线",
        "增加缩进", "减少缩进", "撤销", "重做", "大纲",
    )

    private fun show(
        initialState: NoteEditorState? = null,
        onAi: (AiAction) -> Unit = {},
        onOutline: (() -> Unit)? = {},
    ): NoteEditorState {
        val state = initialState ?: NoteEditorState {}
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                NoteFormatBar(remember { state }, onAi = onAi, onOutline = onOutline)
            }
        }
        compose.waitForIdle()
        return state
    }

    private fun topOf(label: String) = compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.top

    @Test fun singleCompactRowAndEveryButtonReachableByHorizontalScroll() {
        show()
        val height = compose.onNodeWithTag("note-format-bar").fetchSemanticsNode().boundsInRoot.height
        assertTrue("toolbar is compact (<= 56dp), was ${height / compose.activity.resources.displayMetrics.density}dp",
            height <= 56 * compose.activity.resources.displayMetrics.density)

        val rowTop = topOf("待办清单")
        assertEquals("AI trigger shares the single row", rowTop, topOf("AI 助手"), 1f)
        compose.onNodeWithContentDescription("AI 助手").assertIsDisplayed()

        scrollableButtons.forEach { label ->
            val node = compose.onNodeWithContentDescription(label)
            node.performScrollTo()
            node.assertIsDisplayed()
            assertEquals("$label sits on the same single row", rowTop, topOf(label), 1f)
        }
    }

    @Test
    @Config(qualifiers = "w720dp-h880dp-xxhdpi")
    fun theButtonsSitOnOneRowOnAWideScreen() {
        show()
        val rowTop = topOf("待办清单")
        assertEquals("one row on a wide screen", rowTop, topOf("AI 助手"), 1f)
        compose.onNodeWithContentDescription("大纲").performScrollTo().assertIsDisplayed()
        assertEquals("end of strip shares row", rowTop, topOf("大纲"), 1f)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun aiMenuStaysPinnedAndOutlineIsReachableOnASmallPhone() {
        var outlineClicks = 0
        show(onOutline = { outlineClicks++ })
        compose.onNodeWithContentDescription("待办清单").assertIsDisplayed()
        compose.onNodeWithContentDescription("AI 助手").assertIsDisplayed()
        assertEquals(topOf("待办清单"), topOf("AI 助手"), 1f)

        compose.onNodeWithContentDescription("大纲").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, outlineClicks)
    }

    @Test fun aiMenuShowsFormatPolishAndSummarizeActions() {
        val triggered = mutableListOf<AiAction>()
        show(onAi = { triggered += it })

        compose.onNodeWithContentDescription("AI 助手").performClick()
        compose.onNodeWithText("AI 排版").assertIsDisplayed()
        compose.onNodeWithText("润色表达").assertIsDisplayed()
        compose.onNodeWithText("提炼要点").assertIsDisplayed()
        compose.onNodeWithText("AI 排版").performClick()

        compose.onNodeWithContentDescription("AI 助手").performClick()
        compose.onNodeWithText("润色表达").performClick()

        compose.onNodeWithContentDescription("AI 助手").performClick()
        compose.onNodeWithText("提炼要点").performClick()

        assertEquals(listOf(AiAction.FORMAT, AiAction.POLISH, AiAction.SUMMARIZE), triggered)
    }

    @Test fun inlineStyleButtonsHighlightInRealTimeForCursorSpan() {
        val text = "普通 **重点** *斜体* `code`"
        val state = show()

        compose.runOnIdle { state.edit(TextFieldValue(text, TextRange(text.indexOf("重点") + 1))) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("加粗").performScrollTo().assertIsSelected()
        compose.onNodeWithContentDescription("斜体").performScrollTo().assertIsNotSelected()
        compose.onNodeWithContentDescription("行内代码").performScrollTo().assertIsNotSelected()

        compose.runOnIdle { state.edit(TextFieldValue(text, TextRange(text.indexOf("斜体") + 1))) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("加粗").performScrollTo().assertIsNotSelected()
        compose.onNodeWithContentDescription("斜体").performScrollTo().assertIsSelected()
        compose.onNodeWithContentDescription("行内代码").performScrollTo().assertIsNotSelected()

        compose.runOnIdle { state.edit(TextFieldValue(text, TextRange(text.indexOf("code") + 2))) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("行内代码").performScrollTo().assertIsSelected()
        compose.onNodeWithContentDescription("加粗").performScrollTo().assertIsNotSelected()
        compose.onNodeWithContentDescription("斜体").performScrollTo().assertIsNotSelected()

        compose.runOnIdle { state.edit(TextFieldValue(text, TextRange(1))) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("加粗").performScrollTo().assertIsNotSelected()
        compose.onNodeWithContentDescription("斜体").performScrollTo().assertIsNotSelected()
        compose.onNodeWithContentDescription("行内代码").performScrollTo().assertIsNotSelected()
    }

    @Test fun aLongPressSaysWhatTheButtonDoes() {
        show()
        compose.onNodeWithContentDescription("加粗").performScrollTo().performTouchInput { longClick() }
        compose.waitUntil(3_000) {
            compose.onAllNodes(hasText("加粗", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
