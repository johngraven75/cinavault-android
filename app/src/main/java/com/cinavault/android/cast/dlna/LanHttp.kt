package com.cinavault.android.cast.dlna

import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

/**
 * Minimal HTTP/1.1 client over a raw socket, scoped to the LAN.
 *
 * Why a raw socket instead of `HttpsURLConnection`: the app's
 * network-security config forbids cleartext for all URL-based traffic
 * (`cleartextTrafficPermitted="false"`), and DLNA/UPnP control is plain
 * HTTP on the LAN by specification — no renderer offers HTTPS SOAP. Rather
 * than weakening the global config (which would open internet cleartext),
 * this transport speaks HTTP directly to a socket, and only ever to a
 * private LAN / loopback host: [DlnaProtocol.isPrivateLanHost] is enforced
 * before connecting, so an SSDP response pointing at an internet host is
 * refused outright. The stream URL itself stays HTTPS — only the
 * renderer-control traffic on the local network is plain HTTP, which is
 * what the UPnP standard requires.
 */
object LanHttp {

    data class Response(val statusCode: Int, val body: String)

    /**
     * Largest renderer response accepted (1 MiB). Device descriptions and
     * SOAP replies are a few kilobytes; without a cap, a hostile or broken
     * LAN device could exhaust the app's memory by streaming an unbounded
     * response (CodeAnt review on PR #32).
     */
    const val MAX_RESPONSE_BYTES = 1_048_576

    /** Reads at most [MAX_RESPONSE_BYTES] from [inputStream]; throws if more arrive. */
    fun readCapped(inputStream: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            if (out.size() + read > MAX_RESPONSE_BYTES) {
                throw java.io.IOException("LAN HTTP response exceeds $MAX_RESPONSE_BYTES bytes")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /** Plain-HTTP GET to a LAN host. Throws on a non-LAN host. */
    fun get(url: String, timeoutMillis: Int = 5000): String =
        request(url, method = "GET", body = null, contentType = null, headers = emptyMap(), timeoutMillis)
            .body

    /** Plain-HTTP POST to a LAN host. Throws on a non-LAN host. */
    fun post(
        url: String,
        body: ByteArray,
        contentType: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMillis: Int = 8000,
    ): Response = request(url, "POST", body, contentType, headers, timeoutMillis)

    private fun request(
        url: String,
        method: String,
        body: ByteArray?,
        contentType: String?,
        headers: Map<String, String>,
        timeoutMillis: Int,
    ): Response {
        val parsed = URL(url)
        require(parsed.protocol.equals("http", ignoreCase = true)) {
            "LanHttp only speaks plain HTTP to LAN hosts, not ${parsed.protocol}"
        }
        val host = parsed.host
        require(DlnaProtocol.isPrivateLanHost(host)) {
            "Refusing LAN HTTP to non-private host: $host"
        }
        val port = if (parsed.port != -1) parsed.port else 80
        val path = buildString {
            append(parsed.path.ifEmpty { "/" })
            if (!parsed.query.isNullOrBlank()) append("?").append(parsed.query)
        }
        Socket().use { socket ->
            socket.soTimeout = timeoutMillis
            socket.connect(InetSocketAddress(host, port), timeoutMillis)
            val out = socket.getOutputStream()
            val requestHead = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host${if (port != 80) ":$port" else ""}\r\n")
                append("Connection: close\r\n")
                if (contentType != null) append("Content-Type: $contentType\r\n")
                if (body != null) append("Content-Length: ${body.size}\r\n")
                for ((name, value) in headers) append("$name: $value\r\n")
                append("\r\n")
            }
            out.write(requestHead.toByteArray(Charsets.UTF_8))
            if (body != null) out.write(body)
            out.flush()
            val raw = readCapped(socket.getInputStream())
            return parseResponse(raw)
        }
    }

    /** Parse a raw HTTP/1.1 response (Content-Length, chunked, or close-delimited). */
    fun parseResponse(raw: ByteArray): Response {
        val headerEnd = findHeaderEnd(raw) ?: return Response(0, "")
        val headerText = String(raw, 0, headerEnd, Charsets.UTF_8)
        val headerLines = headerText.lines()
        val statusCode = headerLines.firstOrNull()
            ?.split(' ')
            ?.getOrNull(1)
            ?.toIntOrNull() ?: 0
        val headerMap = headerLines.drop(1).mapNotNull { line ->
            val colon = line.indexOf(':')
            if (colon <= 0) null else line.substring(0, colon).trim().lowercase() to
                line.substring(colon + 1).trim()
        }.toMap()
        val bodyStart = headerEnd + 4
        val bodyBytes = raw.copyOfRange(bodyStart, raw.size)
        val body = when {
            headerMap["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true ->
                decodeChunked(bodyBytes)
            headerMap["content-length"] != null -> {
                val length = headerMap["content-length"]?.toIntOrNull() ?: bodyBytes.size
                bodyBytes.copyOfRange(0, minOf(length, bodyBytes.size))
            }
            else -> bodyBytes
        }
        return Response(statusCode, String(body, Charsets.UTF_8))
    }

    private fun findHeaderEnd(raw: ByteArray): Int? {
        for (index in 0 until raw.size - 3) {
            if (raw[index] == '\r'.code.toByte() &&
                raw[index + 1] == '\n'.code.toByte() &&
                raw[index + 2] == '\r'.code.toByte() &&
                raw[index + 3] == '\n'.code.toByte()
            ) {
                return index
            }
        }
        return null
    }

    private fun decodeChunked(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var offset = 0
        while (offset < bytes.size) {
            val lineEnd = findLineEnd(bytes, offset) ?: break
            val sizeText = String(bytes, offset, lineEnd - offset, Charsets.UTF_8)
                .substringBefore(';').trim()
            val chunkSize = sizeText.toIntOrNull(16) ?: break
            if (chunkSize == 0) break
            val dataStart = lineEnd + 2
            val available = minOf(chunkSize, bytes.size - dataStart)
            if (available <= 0) break
            out.write(bytes, dataStart, available)
            offset = dataStart + available + 2
        }
        return out.toByteArray()
    }

    private fun findLineEnd(bytes: ByteArray, from: Int): Int? {
        for (index in from until bytes.size - 1) {
            if (bytes[index] == '\r'.code.toByte() && bytes[index + 1] == '\n'.code.toByte()) {
                return index
            }
        }
        return null
    }
}
