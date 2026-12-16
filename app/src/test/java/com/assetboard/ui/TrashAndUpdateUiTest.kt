package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.TodoDraft
import com.assetboard.data.net.Release
import com.assetboard.data.net.UpdateState
import com.assetboard.ui.settings.TrashScreen
import com.assetboard.ui.settings.UpdatePrompt
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** UI behavior tests for the trash bin restore flow and in-app update prompt dialog. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class TrashAndUpdateUiTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(composeRule).around(CloseTestContainers())
    private val compose get() = composeRule

    @Test fun trashListsDeletedTodoAndRestoresIt() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        val todoId = runBlocking(c.gate.bound()) {
            val id = c.todos.create(TodoDraft("过期的想法"))
            c.todos.delete(id)
            id
        }
        assertNotNull("Deleted todo should be soft-deleted in repository", runBlocking { c.todos.todo(todoId)?.deletedAt })
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    TrashScreen(onBack = {})
                }
            }
        }
        // Trash batches load independently of the live todo flow.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("待办 · 过期的想法")).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasText("恢复")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("待办 · 过期的想法").assertExists()
        compose.onNodeWithText("恢复").performClick()
        compose.waitUntil(10_000) { runBlocking { c.todos.todo(todoId)?.deletedAt } == null }
        assertNull("Restored todo should be live again in repository", runBlocking { c.todos.todo(todoId)?.deletedAt })
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("回收站是空的")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("回收站是空的").assertExists()
    }

    @Test fun updatePromptDisplaysReleaseNotes() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        c.updater.present(
            UpdateState.Available(
                Release(
                    version = "0.8.1",
                    notes = "## 新功能\n- **目标资产**：净资产卡片上的进度条\n- 待办可以长按拖动排序\n\n## 修复\n- 每日卡片的标题不再和格子重叠",
                    apkUrl = "",
                    size = 12_345_678,
                    page = "",
                ),
            ),
        )
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    UpdatePrompt()
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("发现新版本", substring = true).assertExists()
        compose.onNodeWithText("发现新版本 0.8.1").assertExists()
        compose.onNodeWithText("新功能").assertExists()
        compose.onNodeWithText("目标资产：净资产卡片上的进度条").assertExists()
        compose.onNodeWithText("待办可以长按拖动排序").assertExists()
        compose.onNodeWithText("修复").assertExists()
        compose.onNodeWithText("每日卡片的标题不再和格子重叠").assertExists()
        compose.onNodeWithText("下载更新").assertExists()
    }
}
