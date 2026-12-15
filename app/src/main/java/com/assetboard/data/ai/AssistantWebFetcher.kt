package com.assetboard.data.ai

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Optional, strictly read-only web page fetcher for the AI Agent.
 * Only active when BOTH global `networkEnabled` AND user-toggled `assistantWebEnabled` are true.
 * Blocks private/loopback/link-local/CGNAT/ULA addresses at DNS resolution time and across every
 * redirect hop (SSRF guard), and strips HTML markup to clean readable text.
 */
object AssistantWebFetcher {
    private const val MAX_BYTES = 512 * 1024
    private const val MAX_TEXT_CHARS = 8_000
    private const val MAX_REDIRECTS = 5

    private val safeDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            ensurePublicHostname(hostname)
            val addrs = Dns.SYSTEM.lookup(hostname)
            if (addrs.isEmpty()) throw UnknownHostException("无法解析域名：$hostname")
            addrs.forEach(::ensurePublicAddress)
            return addrs
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .dns(safeDns)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    data class PageContent(val url: String, val title: String, val text: String, val truncated: Boolean)

    suspend fun fetch(rawUrl: String): PageContent = withContext(Dispatchers.IO) {
        var currentUri = parseAndValidateUri(rawUrl.trim())
        var hops = 0
        while (true) {
            val request = Request.Builder()
                .url(currentUri.toASCIIString())
                .header("User-Agent", "OpenAssetBoard-Assistant/1.0 (Read-Only)")
                .header("Accept", "text/html,application/xhtml+xml,text/plain,application/json;q=0.9")
                .get()
                .build()

            client.newCall(request).execute().use { resp ->
                if (resp.code in setOf(301, 302, 303, 307, 308)) {
                    val location = resp.header("Location")?.trim()
                        ?: throw IllegalStateException("网页重定向缺少目标地址")
                    if (++hops > MAX_REDIRECTS) throw IllegalStateException("网页重定向次数过多")
                    val resolved = runCatching { currentUri.resolve(location) }.getOrNull()
                        ?: throw IllegalArgumentException("重定向目标格式无效")
                    currentUri = parseAndValidateUri(resolved.toASCIIString())
                    return@use
                }
                if (!resp.isSuccessful) throw IllegalStateException("网页请求失败（HTTP ${resp.code}）")
                val body = resp.body
                val rawBytes = body.byteStream().use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (total < MAX_BYTES) {
                        val n = input.read(buf, 0, minOf(buf.size, MAX_BYTES - total))
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                    out.toByteArray()
                }
                val html = rawBytes.toString(Charsets.UTF_8)
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val host = resp.request.url.host
                val (title, cleaned) = if ("html" in contentType || html.trimStart().startsWith("<")) {
                    extractReadableHtml(html)
                } else {
                    host to html.replace(Regex("\\s+"), " ").trim()
                }
                val truncated = cleaned.length > MAX_TEXT_CHARS
                return@withContext PageContent(
                    url = resp.request.url.toString(),
                    title = title.ifBlank { host }.take(160),
                    text = cleaned.take(MAX_TEXT_CHARS),
                    truncated = truncated,
                )
            }
        }
        error("unreachable")
    }

    private fun parseAndValidateUri(raw: String): URI {
        val uri = runCatching { URI(raw) }.getOrNull()
            ?: throw IllegalArgumentException("网址格式无效：$raw")
        val scheme = uri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") { "仅支持 http:// 或 https:// 网址" }
        val host = uri.host?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("网址缺少有效域名")
        ensurePublicHost(host)
        return uri
    }

    internal fun ensurePublicHost(host: String) {
        ensurePublicHostname(host)
        val addrs = runCatching { InetAddress.getAllByName(host) }.getOrElse {
            throw IllegalArgumentException("无法解析域名：$host")
        }
        require(addrs.isNotEmpty()) { "无法解析域名：$host" }
        addrs.forEach(::ensurePublicAddress)
    }

    private fun ensurePublicHostname(host: String) {
        val lower = host.trim().trimEnd('.').lowercase()
        require(
            lower.isNotEmpty() &&
                lower != "localhost" &&
                !lower.endsWith(".localhost") &&
                !lower.endsWith(".local") &&
                !lower.endsWith(".internal"),
        ) { "禁止访问本地或内网地址" }
    }

    internal fun ensurePublicAddress(addr: InetAddress) {
        require(
            !addr.isAnyLocalAddress &&
                !addr.isLoopbackAddress &&
                !addr.isLinkLocalAddress &&
                !addr.isSiteLocalAddress &&
                !addr.isMulticastAddress,
        ) { "禁止访问本地或私有网络地址" }
        when (addr) {
            is Inet4Address -> {
                val b = addr.address
                val b0 = b[0].toInt() and 0xFF
                val b1 = b[1].toInt() and 0xFF
                // Block 0.0.0.0/8 ("this network"), 100.64.0.0/10 (CGNAT), 198.18.0.0/15 (benchmark), 240.0.0.0/4 (reserved)
                val blocked = b0 == 0 ||
                    (b0 == 100 && (b1 and 0xC0) == 64) ||
                    (b0 == 198 && (b1 and 0xFE) == 18) ||
                    b0 >= 240
                require(!blocked) { "禁止访问本地或私有网络地址" }
            }
            is Inet6Address -> {
                val b = addr.address
                val b0 = b[0].toInt() and 0xFF
                // Block IPv6 Unique Local Addresses fc00::/7 (fc00..fdff)
                require((b0 and 0xFE) != 0xFC) { "禁止访问本地或私有网络地址" }
            }
        }
    }

    internal fun extractReadableHtml(html: String): Pair<String, String> {
        val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.let(::decodeEntities)?.trim().orEmpty()
        var text = html
            .replace(Regex("<(script|style|noscript|svg|head)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<(br|p|div|li|tr|h[1-6])[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
        text = decodeEntities(text)
            .lines()
            .map { it.trim().replace(Regex("[ \\t]+"), " ") }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        return title to text
    }

    private fun decodeEntities(raw: String): String = raw
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
}
