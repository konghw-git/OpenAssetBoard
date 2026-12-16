package com.assetboard.ui

import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.domain.AppClock
import com.assetboard.ui.components.Burst
import com.assetboard.ui.components.DustHost
import com.assetboard.ui.components.DustState
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.theme.AssetBoardTheme
import com.assetboard.ui.todo.TodoHomeScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/** A row swiped away turns to dust; when it comes back (undo, the trash) it must be visible again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class SwipeDeleteTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    private val dust = DustState()
    private val rows = mutableStateListOf("甲", "乙", "丙")

    private fun show() {
        compose.setContent {
            AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                CompositionLocalProvider(LocalDust provides dust) {
                    Box {
                        LazyColumn {
                            items(rows, key = { it }) { r ->
                                SwipeActionsBox(key = r, group = null, shape = RoundedCornerShape(18.dp), onDelete = { rows.remove(r) }) {
                                    Text(r, Modifier.fillMaxWidth().height(72.dp))
                                }
                            }
                        }
                        DustHost(dust)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun swipeAway(text: String) {
        // Put down and pushed: a deliberate drag, which the row takes (a flick would go to the pager).
        compose.onNodeWithText(text).performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(-10f, 0f)) }
            moveBy(Offset(-400f, 0f)); moveBy(Offset(-400f, 0f)); up()
        }
    }

    @Test fun aRowBroughtBackAfterTheDustIsVisible() {
        show()
        swipeAway("乙")
        compose.waitUntil(5_000) { "乙" !in rows }
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        // Restored from the trash, long after the dust settled.
        rows.add(1, "乙")
        compose.waitForIdle()
        assertFalse(dust.isHidden("乙"))
    }

    @Test fun aRowShowsAgainWhenItsDustSettlesOrItComesBack() {
        val image = ImageBitmap(1, 1)
        // The dust settles: the key no longer hides anything, so a restore later shows the row.
        val first = Burst("甲", image, Offset.Zero, FloatArray(0), 1f)
        dust.start(first)
        assertTrue(dust.isHidden("甲"))
        dust.finished(first)
        assertFalse(dust.isHidden("甲"))
        // An undo while the dust still drifts: the row composed again shows at once.
        val second = Burst("乙", image, Offset.Zero, FloatArray(0), 1f)
        dust.start(second)
        assertTrue(dust.isHidden("乙"))
        dust.cameBack("乙")
        assertFalse(dust.isHidden("乙"))
    }

    @Test fun todoRowSwipeDeletesWithDustAndUndo() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val today = AppClock.today()
        val todoId = runBlocking(c.gate.bound()) {
            val id = c.todos.create(TodoDraft("给导师发周报", planDate = today.minusDays(1), remindTime = LocalTime.of(9, 0)))
            c.todos.create(TodoDraft("交水电费", deadline = today, important = true))
            id
        }
        val localDust = DustState()
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c, LocalDust provides localDust) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    Box {
                        TodoHomeScreen({}, {}, initialView = "today")
                        DustHost(localDust)
                    }
                }
            }
        }
        compose.waitUntil(10_000) { c.todos.data.value != null }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("给导师发周报")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("吃补剂")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        // Robolectric draws only when something captures; the dust snapshots each card's recorded
        // layer, so draw once here or the swipe below finds nothing to dissolve.
        compose.onRoot().captureToImage()
        // A long left swipe: the card turns to dust, the undo bar comes up. The clock is driven
        // by hand, or waiting for idle would run the dust to its end.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("给导师发周报").performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(-10f, 0f)) }
            moveBy(Offset(-300f, 0f))
            moveBy(Offset(-300f, 0f))
            up()
        }
        repeat(60) {
            if (localDust.bursts.isEmpty()) {
                Thread.sleep(5)
                compose.mainClock.advanceTimeByFrame()
            }
        }
        assertTrue("A full swipe should start the dust", localDust.bursts.isNotEmpty())
        compose.mainClock.advanceTimeBy(400)
        compose.waitUntil(10_000) { c.todos.data.value?.todos?.none { it.title == "给导师发周报" } == true }
        assertNotNull("Swiped todo should be soft-deleted in repository", runBlocking { c.todos.todo(todoId)?.deletedAt })
        repeat(90) {
            if (compose.onAllNodes(hasText("撤销")).fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(10)
                compose.mainClock.advanceTimeByFrame()
            }
        }
        compose.onNodeWithText("撤销").assertExists()
        compose.onNodeWithText("撤销").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { runBlocking { c.todos.todo(todoId)?.deletedAt } == null }
        compose.waitUntil(10_000) { c.todos.data.value?.todos?.any { it.id == todoId && it.title == "给导师发周报" } == true }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertNull("Undo should restore the todo in repository", runBlocking { c.todos.todo(todoId)?.deletedAt })
        compose.onNodeWithText("给导师发周报").assertExists()
    }
}
