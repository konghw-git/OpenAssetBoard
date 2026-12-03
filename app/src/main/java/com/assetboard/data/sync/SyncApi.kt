package com.assetboard.data.sync

import com.assetboard.data.net.Http
import com.assetboard.domain.LedgerException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

@Serializable
data class RemoteUser(val id: String, val username: String)

@Serializable
data class ServerSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long = 0,
    val user: RemoteUser,
)

@Serializable
data class RemoteMeta(
    val revision: Long = 0,
    val contentHash: String = "",
    val formatVersion: Int = 0,
    val schemaVersion: Int = 0,
    val size: Long = 0,
    val updatedAt: Long = 0,
)

/** A downloaded body with the revision and hash that belong to exactly this text (response headers). */
data class RemoteSnapshot(val text: String, val revision: Long, val contentHash: String)

@Serializable
data class RemoteAiConfig(
    val apiKey: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val updatedAt: Long = 0,
)

@Serializable
private data class RevisionsBody(val revisions: List<RemoteMeta> = emptyList())

@Serializable
private data class LoginBody(val username: String, val password: String)

@Serializable
private data class RefreshBody(val refreshToken: String)

@Serializable
private data class ChangePasswordBody(val oldPassword: String, val newPassword: String)

@Serializable
private data class HealthBody(val status: String = "", val version: String = "")

@Serializable
private data class UploadResult(val revision: Long)

@Serializable
private data class ErrorDetail(val code: String? = null, val message: String? = null)

@Serializable
private data class ErrorBody(val error: ErrorDetail? = null)

@Serializable
private data class ConflictBody(val error: ErrorDetail? = null, val revision: Long = 0)

/** A failed call with a message fit to show; [revision] is set for a 409. */
class ApiException(
    message: String,
    val status: Int = 0,
    val code: String? = null,
    val revision: Long? = null,
) : LedgerException(message)

/** The calls the account manager makes, small enough to fake in a test. */
interface SyncGateway {
    /** Round-trip to `/healthz`, in milliseconds; a fast way to tell "wrong network" from "wrong password". */
    suspend fun probe(serverUrl: String): Long
    suspend fun login(serverUrl: String, username: String, password: String): ServerSession
    suspend fun refresh(serverUrl: String, refreshToken: String): ServerSession
    suspend fun refresh(serverUrl: String, refreshToken: String, attemptId: String?): ServerSession =
        refresh(serverUrl, refreshToken)
    suspend fun logout(serverUrl: String, refreshToken: String)
    suspend fun changePassword(serverUrl: String, access: String, oldPassword: String, newPassword: String): ServerSession
    suspend fun getAiConfig(serverUrl: String, access: String): RemoteAiConfig? = null
    suspend fun putAiConfig(serverUrl: String, access: String, config: RemoteAiConfig): RemoteAiConfig? = null
    suspend fun meta(serverUrl: String, access: String): RemoteMeta
    suspend fun download(serverUrl: String, access: String): RemoteSnapshot?

    /** The server's retained versions, newest first (the service keeps 30 by default). */
    suspend fun revisions(serverUrl: String, access: String): List<RemoteMeta> = emptyList()
    suspend fun revision(serverUrl: String, access: String, revision: Long): RemoteSnapshot? = null

    suspend fun upload(serverUrl: String, access: String, baseRevision: Long, snapshotJson: String, contentHash: String): Long

    /** Server minus device clock, in milliseconds, as learned from the last response's Date header. */
    fun serverOffsetMs(): Long? = null
}

/**
 * The self-hosted account and snapshot service. The plain [Http] helper and the app's existing
 * JSON setup on purpose: the project avoids another HTTP stack for four endpoints.
 */
class SyncApi(private val networkAllowed: () -> Boolean = { true }) : SyncGateway {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun probe(serverUrl: String): Long = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        val raw = request(
            serverUrl, "GET", "/healthz", null, null,
            connectTimeout = 5_000, readTimeout = 5_000,
        )
        if (raw.status != 200) {
            throw ApiException(
                if (raw.status >= 500) {
                    "服务器暂时不可用（状态码 ${raw.status}），请稍后再试"
                } else {
                    "服务器没有正常响应（状态码 ${raw.status}），请检查服务器地址"
                },
            )
        }
        // A captive portal or a different service on this address can answer 200 with anything;
        // only the real server returns this shape, so the probe also validates the address.
        val health = runCatching { json.decodeFromString(HealthBody.serializer(), raw.body) }.getOrNull()
        if (health?.status != "ok") throw ApiException("这个地址不是日盈服务器，请检查服务器地址")
        (System.nanoTime() - started) / 1_000_000
    }

    override suspend fun login(serverUrl: String, username: String, password: String): ServerSession = withContext(Dispatchers.IO) {
        val raw = request(
            serverUrl, "POST", "/v1/auth/login",
            json.encodeToString(LoginBody.serializer(), LoginBody(username.trim(), password)), null,
            // A login is a small request: if it has not been answered in seconds the user is
            // better off being told to try another network than watching a spinner.
            connectTimeout = 6_000, readTimeout = 12_000,
        )
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(ServerSession.serializer(), raw.body) }
    }

    override suspend fun refresh(serverUrl: String, refreshToken: String): ServerSession =
        refresh(serverUrl, refreshToken, null)

    override suspend fun refresh(serverUrl: String, refreshToken: String, attemptId: String?): ServerSession = withContext(Dispatchers.IO) {
        val extra = if (!attemptId.isNullOrBlank()) mapOf("Idempotency-Key" to attemptId) else emptyMap()
        val raw = request(
            serverUrl, "POST", "/v1/auth/refresh",
            json.encodeToString(RefreshBody.serializer(), RefreshBody(refreshToken)), null,
            extra = extra,
            connectTimeout = 6_000, readTimeout = 12_000,
        )
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(ServerSession.serializer(), raw.body) }
    }

    override suspend fun logout(serverUrl: String, refreshToken: String) = withContext(Dispatchers.IO) {
        val raw = request(
            serverUrl, "POST", "/v1/auth/logout",
            json.encodeToString(RefreshBody.serializer(), RefreshBody(refreshToken)), null,
            connectTimeout = 5_000, readTimeout = 5_000,
        )
        if (raw.status >= 500) fail(raw)
    }

    override suspend fun changePassword(
        serverUrl: String,
        access: String,
        oldPassword: String,
        newPassword: String,
    ): ServerSession = withContext(Dispatchers.IO) {
        val raw = request(
            serverUrl, "POST", "/v1/auth/password",
            json.encodeToString(ChangePasswordBody.serializer(), ChangePasswordBody(oldPassword, newPassword)), access,
            connectTimeout = 6_000, readTimeout = 12_000,
        )
        // A server deployed before this endpoint existed; saying so is clearer than "404".
        if (raw.status == 404) throw ApiException("服务器版本过旧，还不支持在 App 内修改密码", 404)
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(ServerSession.serializer(), raw.body) }
    }

    override suspend fun getAiConfig(serverUrl: String, access: String): RemoteAiConfig? = withContext(Dispatchers.IO) {
        val raw = request(serverUrl, "GET", "/v1/me/ai", null, access, connectTimeout = 6_000, readTimeout = 10_000)
        if (raw.status == 404) return@withContext null
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(RemoteAiConfig.serializer(), raw.body) }
    }

    override suspend fun putAiConfig(serverUrl: String, access: String, config: RemoteAiConfig): RemoteAiConfig? = withContext(Dispatchers.IO) {
        val raw = request(
            serverUrl, "PUT", "/v1/me/ai",
            json.encodeToString(RemoteAiConfig.serializer(), config), access,
            connectTimeout = 6_000, readTimeout = 10_000,
        )
        if (raw.status == 404) return@withContext null
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(RemoteAiConfig.serializer(), raw.body) }
    }

    override suspend fun meta(serverUrl: String, access: String): RemoteMeta = withContext(Dispatchers.IO) {
        val raw = request(serverUrl, "GET", "/v1/sync/meta", null, access, connectTimeout = 8_000, readTimeout = 15_000)
        if (raw.status == 404) return@withContext RemoteMeta()
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(RemoteMeta.serializer(), raw.body) }
    }

    /** The snapshot, or null when the account has none yet. The headers describe this body. */
    override suspend fun download(serverUrl: String, access: String): RemoteSnapshot? = withContext(Dispatchers.IO) {
        val raw = request(serverUrl, "GET", "/v1/sync", null, access, connectTimeout = 10_000, readTimeout = 120_000)
        when (raw.status) {
            200 -> raw.snapshot()
            404 -> null
            else -> fail(raw)
        }
    }

    override suspend fun revisions(serverUrl: String, access: String): List<RemoteMeta> = withContext(Dispatchers.IO) {
        val raw = request(serverUrl, "GET", "/v1/sync/revisions", null, access, connectTimeout = 8_000, readTimeout = 15_000)
        if (raw.status == 404) return@withContext emptyList()
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(RevisionsBody.serializer(), raw.body).revisions }
    }

    override suspend fun revision(serverUrl: String, access: String, revision: Long): RemoteSnapshot? = withContext(Dispatchers.IO) {
        val raw = request(serverUrl, "GET", "/v1/sync/revisions/$revision", null, access, connectTimeout = 10_000, readTimeout = 120_000)
        when (raw.status) {
            200 -> raw.snapshot()
            404 -> null
            else -> fail(raw)
        }
    }

    override fun serverOffsetMs(): Long? = ServerClock.offsetMs

    override suspend fun upload(
        serverUrl: String,
        access: String,
        baseRevision: Long,
        snapshotJson: String,
        contentHash: String,
    ): Long = withContext(Dispatchers.IO) {
        val raw = request(
            serverUrl, "PUT", "/v1/sync", snapshotJson, access,
            mapOf("If-Match" to baseRevision.toString(), "X-Content-Hash" to contentHash),
            connectTimeout = 10_000, readTimeout = 120_000,
        )
        if (raw.status == 409) {
            val conflict = runCatching { json.decodeFromString(ConflictBody.serializer(), raw.body) }.getOrNull()
            throw ApiException(
                "云端已有新的版本，需要先决定保留哪一边",
                status = 409,
                code = conflict?.error?.code ?: "conflict",
                revision = conflict?.revision?.takeIf { it > 0 },
            )
        }
        if (raw.status != 200) fail(raw)
        decode(raw) { json.decodeFromString(UploadResult.serializer(), raw.body).revision }
    }

    private fun Http.Response.snapshot() = RemoteSnapshot(
        text = body,
        revision = header("X-Revision")?.toLongOrNull() ?: 0,
        contentHash = header("X-Content-Hash").orEmpty(),
    )

    private inline fun <T> decode(raw: Http.Response, block: () -> T): T =
        try {
            block()
        } catch (e: Exception) {
            if (e is ApiException) throw e
            throw ApiException("服务器返回的数据无法识别（状态码 ${raw.status}）", raw.status)
        }

    private fun fail(raw: Http.Response): Nothing {
        val detail = runCatching { json.decodeFromString(ErrorBody.serializer(), raw.body).error }.getOrNull()
        val message = when {
            raw.status == 400 -> when (detail?.code) {
                "invalid_password" -> "新密码需要 8 到 256 个字符"
                "same_password" -> "新密码不能与旧密码相同"
                else -> "请求无效，请更新 app 后再试"
            }
            raw.status == 401 -> when (detail?.code) {
                "invalid_old_password" -> "旧密码不正确"
                else -> "登录已过期，请重新登录"
            }
            raw.status == 403 -> "没有权限访问这个账号"
            raw.status == 413 -> "数据太大，服务器无法接收"
            raw.status == 429 -> "尝试太频繁，请稍后再试"
            raw.status >= 500 -> "服务器出错，请稍后再试"
            else -> detail?.message ?: "请求失败（状态码 ${raw.status}）"
        }
        throw ApiException(message, raw.status, detail?.code)
    }

    private fun request(
        serverUrl: String,
        method: String,
        path: String,
        body: String?,
        access: String?,
        extra: Map<String, String> = emptyMap(),
        connectTimeout: Int = 10_000,
        readTimeout: Int = 120_000,
    ): Http.Response {
        if (!networkAllowed()) throw ApiException("已关闭联网，无法同步")
        val base = normalize(serverUrl)
        val headers = buildMap {
            put("Accept", "application/json")
            if (access != null) put("Authorization", "Bearer $access")
            putAll(extra)
        }
        return try {
            Http.call(
                base + path, method, body, headers,
                connectTimeout = connectTimeout, readTimeout = readTimeout, followRedirects = false,
            ).also { ServerClock.learn(it.header("Date")) }
        } catch (e: IOException) {
            throw networkFailure(e)
        }
    }

    /**
     * The phone usually gets one of a few failures; each one has a different next step, so the
     * message says which. The code marks these as connectivity problems rather than answers.
     */
    private fun networkFailure(e: IOException): ApiException {
        val message = when (e) {
            is UnknownHostException -> "无法解析服务器地址，请检查网络或服务器地址是否正确"
            is SocketTimeoutException -> "连接服务器超时，请更换网络（Wi‑Fi 或移动数据）后重试"
            is SSLException -> "安全连接失败，请检查手机时间，或更换网络后重试"
            is ConnectException -> "无法连接服务器，请更换网络（Wi‑Fi 或移动数据）后重试"
            else -> "无法连接服务器，请检查网络（${e.message ?: "连接失败"}）"
        }
        return ApiException(message, code = "network")
    }

    /** HTTPS everywhere except a loopback development server. */
    private fun normalize(serverUrl: String): String {
        val trimmed = serverUrl.trim().trimEnd('/')
        val url = try {
            URL(trimmed)
        } catch (e: Exception) {
            throw ApiException("服务器地址无效")
        }
        if (url.protocol != "https" && url.host !in setOf("localhost", "127.0.0.1", "10.0.2.2")) {
            throw ApiException("服务器地址必须使用 https")
        }
        return trimmed
    }
}