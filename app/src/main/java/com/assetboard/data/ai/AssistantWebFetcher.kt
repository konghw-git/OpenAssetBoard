package com.assetboard.data.ai

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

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

            val call = client.newCall(request)
            val job = currentCoroutineContext()[Job]
            val cancelHandle = job?.invokeOnCompletion {
                if (job.isCancelled) runCatching { call.cancel() }
            }
            try {
                call.awaitResponse().use { resp ->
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
                    val rawContentType = resp.header("Content-Type").orEmpty()
                    val mediaType = rawContentType.takeIf { it.isNotBlank() }?.toMediaTypeOrNull()
                    if (mediaType != null && !isReadableTextMediaType(mediaType)) {
                        throw IllegalArgumentException("不支持读取非文本网页内容（${mediaType.type}/${mediaType.subtype}）")
                    }
                    val body = resp.body
                    val rawBytes = body.byteStream().use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (total < MAX_BYTES) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf, 0, minOf(buf.size, MAX_BYTES - total))
                            if (n < 0) break
                            out.write(buf, 0, n)
                            total += n
                        }
                        out.toByteArray()
                    }
                    if (mediaType == null && rawBytes.take(512).any { it == 0.toByte() }) {
                        throw IllegalArgumentException("不支持读取二进制网页内容")
                    }
                    val charset = detectCharset(mediaType, rawBytes)
                    val html = String(rawBytes, charset)
                    val contentTypeLower = rawContentType.lowercase()
                    val host = resp.request.url.host
                    val (title, cleaned) = if ("html" in contentTypeLower || "xml" in contentTypeLower || html.trimStart().startsWith("<")) {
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
            } finally {
                cancelHandle?.dispose()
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

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    private fun isReadableTextMediaType(mt: MediaType): Boolean {
        val type = mt.type.lowercase()
        val sub = mt.subtype.lowercase()
        if (type == "text") return true
        if (type == "application") {
            return sub in setOf("json", "xml", "xhtml+xml", "rss+xml", "atom+xml", "ld+json", "problem+json", "javascript", "x-javascript") ||
                sub.endsWith("+json") || sub.endsWith("+xml")
        }
        return false
    }

    private fun detectCharset(mediaType: MediaType?, rawBytes: ByteArray): Charset {
        mediaType?.charset()?.let { return it }
        val head = String(rawBytes, 0, minOf(rawBytes.size, 4096), Charsets.ISO_8859_1)
        val metaCharset = Regex("""<meta[^>]+charset\s*=\s*["']?\s*([A-Za-z0-9._-]+)""", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.getOrNull(1)
        if (!metaCharset.isNullOrBlank()) {
            runCatching { Charset.forName(metaCharset) }.getOrNull()?.let { return it }
        }
        return Charsets.UTF_8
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
                ensurePublicIpv4Bytes(
                    b[0].toInt() and 0xFF,
                    b[1].toInt() and 0xFF,
                    b[2].toInt() and 0xFF,
                    b[3].toInt() and 0xFF,
                )
            }
            is Inet6Address -> {
                val b = addr.address
                fun u(i: Int) = b[i].toInt() and 0xFF
                fun word(i: Int) = (u(i) shl 8) or u(i + 1)

                // Block IPv6 Unique Local Addresses fc00::/7 (fc00..fdff) & link/site-local fe80::/10, fec0::/10
                require((u(0) and 0xFE) != 0xFC) { "禁止访问本地或私有网络地址" }
                require(!(u(0) == 0xFE && (u(1) and 0xC0) in setOf(0x80, 0xC0))) { "禁止访问本地或私有网络地址" }
                // Block documentation prefix 2001:db8::/32
                require(!(word(0) == 0x2001 && word(2) == 0x0DB8)) { "禁止访问本地或私有网络地址" }
                // Block RFC 8215 local-use NAT64 prefix 64:ff9b:1::/48
                require(!(word(0) == 0x0064 && word(2) == 0xFF9B && word(4) == 0x0001)) { "禁止访问本地或私有网络地址" }

                // Well-known NAT64 64:ff9b::/96 -> recursively validate embedded IPv4 in bytes 12..15
                if (word(0) == 0x0064 && word(2) == 0xFF9B && word(4) == 0 && word(6) == 0 && word(8) == 0 && word(10) == 0) {
                    ensureEmbeddedIpv4(b, 12)
                }
                // IPv4-compatible ::w.x.y.z (0:0:0:0:0:0:w.x:y.z)
                if (word(0) == 0 && word(2) == 0 && word(4) == 0 && word(6) == 0 && word(8) == 0 && word(10) == 0) {
                    ensureEmbeddedIpv4(b, 12)
                }
                // IPv4-mapped ::ffff:0:0/96 (0:0:0:0:0:ffff:w.x:y.z)
                if (word(0) == 0 && word(2) == 0 && word(4) == 0 && word(6) == 0 && word(8) == 0 && word(10) == 0xFFFF) {
                    ensureEmbeddedIpv4(b, 12)
                }
                // IPv4-translated SIIT ::ffff:0:0:0/96 (0:0:0:0:ffff:0:w.x:y.z)
                if (word(0) == 0 && word(2) == 0 && word(4) == 0 && word(6) == 0 && word(8) == 0xFFFF && word(10) == 0) {
                    ensureEmbeddedIpv4(b, 12)
                }
                // 6to4 2002::/16 -> embedded IPv4 in bytes 2..5
                if (word(0) == 0x2002) {
                    ensureEmbeddedIpv4(b, 2)
                }
                // Teredo 2001:0000::/32 -> server IPv4 in bytes 4..7, obfuscated client IPv4 in ~bytes 12..15
                if (word(0) == 0x2001 && word(2) == 0x0000) {
                    ensureEmbeddedIpv4(b, 4)
                    val clientIpv4 = byteArrayOf(
                        (u(12) xor 0xFF).toByte(),
                        (u(13) xor 0xFF).toByte(),
                        (u(14) xor 0xFF).toByte(),
                        (u(15) xor 0xFF).toByte(),
                    )
                    ensurePublicAddress(InetAddress.getByAddress(clientIpv4))
                }
            }
        }
    }

    private fun ensureEmbeddedIpv4(ipv6Bytes: ByteArray, offset: Int) {
        val ipv4 = InetAddress.getByAddress(ipv6Bytes.copyOfRange(offset, offset + 4))
        ensurePublicAddress(ipv4)
    }

    private fun ensurePublicIpv4Bytes(b0: Int, b1: Int, b2: Int, @Suppress("UNUSED_PARAMETER") b3: Int) {
        // Block 0.0.0.0/8, 10.0.0.0/8, 100.64.0.0/10 (CGNAT), 127.0.0.0/8, 169.254.0.0/16,
        // 172.16.0.0/12, 192.0.0.0/24, TEST-NET-1/2/3, 192.168.0.0/16, 198.18.0.0/15, 224.0.0.0/4+
        val blocked = b0 == 0 ||
            b0 == 10 ||
            b0 == 127 ||
            (b0 == 100 && (b1 and 0xC0) == 64) ||
            (b0 == 169 && b1 == 254) ||
            (b0 == 172 && (b1 and 0xF0) == 16) ||
            (b0 == 192 && b1 == 0 && (b2 == 0 || b2 == 2)) ||
            (b0 == 192 && b1 == 168) ||
            (b0 == 198 && (b1 and 0xFE) == 18) ||
            (b0 == 198 && b1 == 51 && b2 == 100) ||
            (b0 == 203 && b1 == 0 && b2 == 113) ||
            b0 >= 224
        require(!blocked) { "禁止访问本地或私有网络地址" }
    }

    internal fun extractReadableHtml(html: String): Pair<String, String> {
        val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.let(::decodeEntities)?.trim().orEmpty()
        var text = html
            .replace(Regex("<(script|style|noscript|svg|head)\\b[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            // Strip unclosed <script / <style / <noscript / <svg / <head tail when truncated mid-tag at MAX_BYTES.
            .replace(Regex("<(script|style|noscript|svg|head)\\b[^>]*>[\\s\\S]*$", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("<!--[\\s\\S]*$"), " ")
            .replace(Regex("<(br|p|div|li|tr|h[1-6])\\b[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("<[^>]*$"), " ")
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
