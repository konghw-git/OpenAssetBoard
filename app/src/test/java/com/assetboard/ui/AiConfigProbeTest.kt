package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.ai.AiGateway
import com.assetboard.ui.components.AiConfigSheet
import com.assetboard.ui.theme.AssetBoardTheme
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp")
class AiConfigProbeTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(CloseTestContainers()).around(compose)

    private fun show(c: AppContainer, onDismiss: () -> Unit = {}) {
        c.settings.setBool(c.settings.networkEnabled, true)
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AiConfigSheet(onDismiss) }
            }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
    private fun field(index: Int, text: String) = compose.onAllNodes(hasSetTextAction())[index].performTextReplacement(text)

    @Test fun probeUsesTheUnsavedEndpointAndOnlySaveNotifiesSync() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        val request = CompletableDeferred<Pair<String, String>>()
        server.createContext("/draft/chat/completions") { exchange ->
            val body = Json.parseToJsonElement(exchange.requestBody.bufferedReader().readText()).jsonObject
            request.complete(exchange.requestHeaders.getFirst("Authorization") to body.getValue("model").jsonPrimitive.content)
            val reply = """{"choices":[{"message":{"content":"正常"},"finish_reason":"stop"}]}""".toByteArray()
            exchange.sendResponseHeaders(200, reply.size.toLong())
            exchange.responseBody.use { it.write(reply) }
        }
        server.start()
        try {
            val c = TestContainers.open(ApplicationProvider.getApplicationContext())
            val sync = AtomicInteger()
            c.settings.setAiConfig("saved-key", "$base/saved", "saved-model")
            c.settings.onAiConfigChanged = { sync.incrementAndGet() }
            show(c)
            field(0, "draft-key")
            field(1, "$base/draft")
            field(2, "draft-model")
            tap("测试连接")
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("连接正常", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            assertEquals("Bearer draft-key" to "draft-model", kotlinx.coroutines.runBlocking { request.await() })
            assertEquals("saved-key", c.settings.aiApiKey.value)
            assertEquals("$base/saved", c.settings.aiBaseUrl.value)
            assertEquals("saved-model", c.settings.aiModel.value)
            assertEquals(0, sync.get())
            field(2, "updated-model")
            compose.onNodeWithText("连接正常", substring = true).assertDoesNotExist()
            compose.onNodeWithText("测试连接").assertExists()
            tap("保存配置")
            assertEquals("draft-key", c.settings.aiApiKey.value)
            assertEquals("$base/draft", c.settings.aiBaseUrl.value)
            assertEquals("updated-model", c.settings.aiModel.value)
            assertEquals(1, sync.get())
        } finally {
            server.stop(0)
        }
    }

    @Test fun editingAndChangingPresetInvalidateEvenALateReply() {
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val fake = object : AiGateway {
            override suspend fun complete(system: String, user: String): String = withContext(NonCancellable) {
                started.complete(Unit)
                release.await()
                finished.complete(Unit)
                "过时回复"
            }
        }
        val c = TestContainers.open(ApplicationProvider.getApplicationContext(), fake)
        c.settings.setAiConfig("test-key", "http://127.0.0.1", "saved")
        val dismissed = AtomicInteger()
        show(c) { dismissed.incrementAndGet() }
        field(2, "first-draft")
        tap("测试连接")
        compose.waitUntil(5_000) { started.isCompleted }
        tap("硅基流动")
        release.complete(Unit)
        compose.waitUntil(5_000) { finished.isCompleted }
        compose.waitForIdle()
        compose.onNodeWithText("过时回复", substring = true).assertDoesNotExist()
        compose.onNodeWithText("测试连接").assertExists()
        tap("取消")
        assertEquals(1, dismissed.get())
        assertEquals("saved", c.settings.aiModel.value)
    }
}
