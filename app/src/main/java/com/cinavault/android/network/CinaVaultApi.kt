package com.cinavault.android.network

import android.util.Base64
import com.cinavault.android.agent.PortraitCalibration
import com.cinavault.android.agent.PortraitPoint
import com.cinavault.android.data.AgentFace
import com.cinavault.android.data.AgentStatus
import com.cinavault.android.data.AgentUiState
import com.cinavault.android.data.ControlAction
import com.cinavault.android.data.ControlMetric
import com.cinavault.android.data.ControlSection
import com.cinavault.android.data.ControlSnapshot
import com.cinavault.android.data.MediaItem
import com.cinavault.android.data.RemoteSession
import com.cinavault.android.data.ServerInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** A non-2xx reply; [serverMessage] is the server's own explanation. */
class CinaVaultHttpException(
    val status: Int,
    val serverMessage: String,
) : IllegalStateException("CinaVault server returned HTTP $status: $serverMessage")

class CinaVaultApi {
    // Review F11: in-memory conditional-GET state for the two safe GETs.
    // Held in memory only — authenticated payloads are never written to a
    // disk HTTP cache. A server that sends no ETag simply re-downloads.
    private var serverInfoEtag: String? = null
    private var serverInfoBody: String? = null
    private var libraryEtag: String? = null
    private var libraryItems: List<MediaItem>? = null

    suspend fun loginWithPassword(
        endpoint: String,
        email: String,
        password: String,
    ): RemoteSession = withContext(Dispatchers.IO) {
        val normalizedEndpoint = normalizeEndpoint(endpoint)
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .toString()
        val json = JSONObject(
            requestText(
                endpoint = normalizedEndpoint,
                path = "/api/auth/password",
                method = "POST",
                body = body,
                token = null,
            ),
        )
        parseSession(normalizedEndpoint, json)
    }

    suspend fun loginWithAccessKey(
        endpoint: String,
        accessKey: String,
    ): RemoteSession = withContext(Dispatchers.IO) {
        val normalizedEndpoint = normalizeEndpoint(endpoint)
        val body = JSONObject().put("accessKey", accessKey.trim()).toString()
        val json = JSONObject(
            requestText(
                endpoint = normalizedEndpoint,
                path = "/api/auth/access-key",
                method = "POST",
                body = body,
                token = null,
            ),
        )
        parseSession(normalizedEndpoint, json)
    }

    suspend fun loadServerInfo(session: RemoteSession): ServerInfo =
        withContext(Dispatchers.IO) {
            // Review F11: conditional GET — a 304 reuses the last body instead
            // of re-downloading the info JSON on every refresh.
            val body = when (val result = requestConditional(session.endpoint, "/api/server/info", session.token, serverInfoEtag)) {
                is ConditionalResult.Fresh -> {
                    serverInfoEtag = result.etag
                    serverInfoBody = result.body
                    result.body
                }
                ConditionalResult.NotModified -> serverInfoBody
                    ?: throw IllegalStateException("Server info changed without a cached copy")
            }
            val json = JSONObject(body)
            ServerInfo(
                name = json.requiredString("name"),
                product = json.requiredString("product"),
                version = json.requiredString("version"),
                build = json.requiredString("build"),
                displayName = json.requiredString("displayName"),
                releaseTag = json.requiredString("releaseTag"),
                accountEmail = json.optString("accountEmail", session.email).ifBlank { session.email },
                permissions = json.optJSONArray("permissions").stringList(),
                remoteTransport = json.requiredString("remoteTransport"),
                mediaIdentifiers = json.requiredString("mediaIdentifiers"),
                localPathsExposed = json.optBoolean("localPathsExposed", false),
            )
        }

    suspend fun loadLibrary(session: RemoteSession): List<MediaItem> =
        withContext(Dispatchers.IO) {
            // Review F11 + F17: conditional GET (304 reuses the last list) and
            // a streaming JsonReader parse — the response is never held as a
            // whole String plus a JSONArray tree plus the item list.
            val connection = openConnection(session.endpoint, "/api/library", "GET", session.token, cacheable = true)
            libraryEtag?.let { connection.setRequestProperty("If-None-Match", it) }
            val status = connection.responseCode
            if (status == 304) {
                return@withContext libraryItems
                    ?: throw IllegalStateException("Library changed without a cached copy")
            }
            if (status !in 200..299) {
                val message = connection.errorStream?.readBytes()?.toString(Charsets.UTF_8).orEmpty()
                    .ifBlank { connection.responseMessage.orEmpty() }
                throw CinaVaultHttpException(status, message)
            }
            val items = connection.inputStream.use { stream ->
                parseLibraryStream(android.util.JsonReader(stream.reader(Charsets.UTF_8)))
            }
            libraryEtag = connection.getHeaderField("ETag")
            libraryItems = items
            items
        }

    /** Streaming parse of the `/api/library` JSON array, one item at a time. */
    private fun parseLibraryStream(reader: android.util.JsonReader): List<MediaItem> {
        val items = ArrayList<MediaItem>()
        reader.beginArray()
        while (reader.hasNext()) {
            items += parseMediaItem(reader)
        }
        reader.endArray()
        return items
    }

    private fun parseMediaItem(reader: android.util.JsonReader): MediaItem {
        var mediaKey = ""
        var title = "Untitled"
        var mediaType = "video"
        var year: Int? = null
        var rating: Double? = null
        var overview: String? = null
        var genre: String? = null
        var duration: Long? = null
        var fileSize: Long? = null
        var resolution: String? = null
        var codec: String? = null
        var verified = false
        var watched = false
        var favorite = false
        var dateAdded = ""
        var lastPlayed: String? = null
        var tmdbId: String? = null
        var imdbId: String? = null
        var artworkUrl: String? = null
        var streamUrl = ""
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "mediaKey" -> mediaKey = reader.nextStringOrNull().orEmpty()
                "title" -> title = reader.nextStringOrNull() ?: "Untitled"
                "mediaType" -> mediaType = reader.nextStringOrNull() ?: "video"
                "year" -> year = reader.nextIntOrNull()
                "rating" -> rating = reader.nextDoubleOrNull()
                "overview" -> overview = reader.nextStringOrNull()
                "genre" -> genre = reader.nextStringOrNull()
                "duration" -> duration = reader.nextLongOrNull()
                "fileSize" -> fileSize = reader.nextLongOrNull()
                "resolution" -> resolution = reader.nextStringOrNull()
                "codec" -> codec = reader.nextStringOrNull()
                "verified" -> verified = reader.nextBooleanOrFalse()
                "watched" -> watched = reader.nextBooleanOrFalse()
                "favorite" -> favorite = reader.nextBooleanOrFalse()
                "dateAdded" -> dateAdded = reader.nextStringOrNull().orEmpty()
                "lastPlayed" -> lastPlayed = reader.nextStringOrNull()
                "tmdbId" -> tmdbId = reader.nextStringOrNull()
                "imdbId" -> imdbId = reader.nextStringOrNull()
                "artworkUrl" -> artworkUrl = reader.nextStringOrNull()
                "streamUrl" -> streamUrl = reader.nextStringOrNull().orEmpty()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return MediaItem(
            mediaKey = mediaKey,
            title = title,
            mediaType = mediaType,
            year = year,
            rating = rating,
            overview = overview,
            genre = genre,
            duration = duration,
            fileSize = fileSize,
            resolution = resolution,
            codec = codec,
            verified = verified,
            watched = watched,
            favorite = favorite,
            dateAdded = dateAdded,
            lastPlayed = lastPlayed,
            tmdbId = tmdbId,
            imdbId = imdbId,
            artworkUrl = artworkUrl,
            streamUrl = streamUrl,
        )
    }

    private fun android.util.JsonReader.nextStringOrNull(): String? =
        if (peek() == android.util.JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextString().takeIf(String::isNotBlank)
        }

    private fun android.util.JsonReader.nextIntOrNull(): Int? =
        if (peek() == android.util.JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextInt()
        }

    private fun android.util.JsonReader.nextLongOrNull(): Long? =
        if (peek() == android.util.JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextLong()
        }

    private fun android.util.JsonReader.nextDoubleOrNull(): Double? =
        if (peek() == android.util.JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextDouble()
        }

    private fun android.util.JsonReader.nextBooleanOrFalse(): Boolean =
        if (peek() == android.util.JsonToken.NULL) {
            nextNull()
            false
        } else {
            nextBoolean()
        }

    suspend fun loadControlSnapshot(session: RemoteSession): ControlSnapshot =
        withContext(Dispatchers.IO) {
            val json = JSONObject(
                requestText(
                    endpoint = session.endpoint,
                    path = "/api/control/snapshot",
                    method = "GET",
                    body = null,
                    token = session.token,
                ),
            )
            parseControlSnapshot(json)
        }

    suspend fun runControlAction(
        session: RemoteSession,
        actionId: String,
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("actionId", actionId).toString()
        val json = JSONObject(
            requestText(
                endpoint = session.endpoint,
                path = "/api/control/action",
                method = "POST",
                body = body,
                token = session.token,
            ),
        )
        json.optString("message", "Control action completed")
    }

    suspend fun loadArtwork(
        session: RemoteSession,
        artworkPath: String,
    ): ByteArray = withContext(Dispatchers.IO) {
        requestBytes(
            endpoint = session.endpoint,
            path = artworkPath,
            token = session.token,
        )
    }

    suspend fun loadAgentStatus(session: RemoteSession): AgentStatus =
        withContext(Dispatchers.IO) {
            val json = JSONObject(
                requestText(session.endpoint, "/api/agent/status", "GET", null, session.token),
            )
            AgentStatus(
                enabled = json.optBoolean("enabled", false),
                configured = json.optBoolean("configured", false),
                hasFace = json.optBoolean("hasFace", false),
                messagesPerHour = json.optInt("messagesPerHour", 0),
            )
        }

    /** The owner's agent face, or null when none is set. */
    suspend fun loadAgentFace(session: RemoteSession): AgentFace? =
        withContext(Dispatchers.IO) {
            val text = try {
                requestText(session.endpoint, "/api/agent/face", "GET", null, session.token)
            } catch (error: CinaVaultHttpException) {
                if (error.status == 404) return@withContext null
                throw error
            }
            val json = JSONObject(text)
            val payload = AgentUiState.dataUrlPayload(json.optString("dataUrl"))
                ?: throw IllegalStateException("The server sent an unreadable agent face")
            val markers = json.getJSONObject("calibration")
            AgentFace(
                photo = Base64.decode(payload, Base64.DEFAULT),
                calibration = PortraitCalibration(
                    leftEye = markers.point("leftEye"),
                    rightEye = markers.point("rightEye"),
                    mouth = markers.point("mouth"),
                ),
            )
        }

    /** Sends one message to the agent and returns its reply. */
    suspend fun sendAgentMessage(session: RemoteSession, message: String): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("message", message).toString()
            val json = JSONObject(
                requestText(
                    endpoint = session.endpoint,
                    path = "/api/agent/chat",
                    method = "POST",
                    body = body,
                    token = session.token,
                    readTimeoutMillis = AGENT_READ_TIMEOUT_MILLIS,
                ),
            )
            json.optString("reply").ifBlank { "…" }
        }

    suspend fun resetAgent(session: RemoteSession) {
        withContext(Dispatchers.IO) {
            requestText(session.endpoint, "/api/agent/reset", "POST", null, session.token)
        }
    }

    fun absoluteUrl(session: RemoteSession, path: String): String =
        resolveUrl(session.endpoint, path)

    private fun parseSession(endpoint: String, json: JSONObject): RemoteSession {
        val token = json.optString("sessionToken").ifBlank {
            throw IllegalStateException("Server did not return a session token")
        }
        return RemoteSession(
            endpoint = endpoint,
            token = token,
            email = json.optString("email"),
            expiresAt = json.optString("expiresAt"),
            permissions = json.optJSONArray("permissions").stringList(),
        )
    }

    private fun parseControlSnapshot(json: JSONObject): ControlSnapshot {
        val sectionsObject = json.optJSONObject("sections") ?: JSONObject()
        val sections = buildMap {
            val keys = sectionsObject.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val sectionJson = sectionsObject.optJSONObject(key) ?: continue
                put(key, parseControlSection(key, sectionJson))
            }
        }
        return ControlSnapshot(
            available = json.optBoolean("available", true),
            generatedAt = json.optString("generatedAt"),
            message = json.optString("message", "Control state synchronized"),
            sections = sections,
        )
    }

    private fun parseControlSection(id: String, json: JSONObject): ControlSection =
        ControlSection(
            id = id,
            title = json.optString("title", id),
            subtitle = json.optString("subtitle"),
            metrics = json.optJSONArray("metrics").controlMetrics(),
            actions = json.optJSONArray("actions").controlActions(),
        )

    private fun requestText(
        endpoint: String,
        path: String,
        method: String,
        body: String?,
        token: String?,
        readTimeoutMillis: Int = DEFAULT_READ_TIMEOUT_MILLIS,
    ): String {
        val connection = openConnection(endpoint, path, method, token)
        connection.readTimeout = readTimeoutMillis
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { stream ->
                stream.write(body.toByteArray(Charsets.UTF_8))
            }
        }
        return connection.readResponse().toString(Charsets.UTF_8)
    }

    private fun requestBytes(
        endpoint: String,
        path: String,
        token: String,
    ): ByteArray {
        val connection = openConnection(endpoint, path, "GET", token)
        return connection.readResponse()
    }

    private fun openConnection(
        endpoint: String,
        path: String,
        method: String,
        token: String?,
        cacheable: Boolean = false,
    ): HttpsURLConnection {
        val url = URL(resolveUrl(endpoint, path))
        require(url.protocol.equals("https", ignoreCase = true)) {
            "CinaVault Android only accepts HTTPS server endpoints"
        }
        return (url.openConnection() as HttpsURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = DEFAULT_READ_TIMEOUT_MILLIS
            // Review F11: the two safe GETs (/api/library, /api/server/info)
            // use conditional requests with an in-memory ETag cache instead of
            // re-downloading on every refresh. Everything else — auth POSTs,
            // control actions, media bytes — stays no-store, and no
            // authenticated payload is ever written to a disk HTTP cache.
            useCaches = cacheable
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (!cacheable) setRequestProperty("Cache-Control", "no-store")
            token?.takeIf(String::isNotBlank)?.let { value ->
                setRequestProperty("Authorization", "Bearer $value")
            }
        }
    }

    /** Conditional GET result for the two cacheable endpoints (review F11). */
    private sealed interface ConditionalResult {
        data class Fresh(val body: String, val etag: String?) : ConditionalResult
        data object NotModified : ConditionalResult
    }

    private fun requestConditional(
        endpoint: String,
        path: String,
        token: String?,
        etag: String?,
    ): ConditionalResult {
        val connection = openConnection(endpoint, path, "GET", token, cacheable = true)
        etag?.let { connection.setRequestProperty("If-None-Match", it) }
        if (connection.responseCode == 304) return ConditionalResult.NotModified
        val bytes = connection.readResponse()
        return ConditionalResult.Fresh(bytes.toString(Charsets.UTF_8), connection.getHeaderField("ETag"))
    }

    private fun HttpsURLConnection.readResponse(): ByteArray {
        val status = responseCode
        val source = if (status in 200..299) inputStream else errorStream
        val output = ByteArrayOutputStream()
        source?.use { input -> input.copyTo(output) }
        val bytes = output.toByteArray()
        if (status !in 200..299) {
            val message = bytes.toString(Charsets.UTF_8).ifBlank { responseMessage }
            throw CinaVaultHttpException(status, message)
        }
        return bytes
    }

    private fun normalizeEndpoint(endpoint: String): String {
        val trimmed = endpoint.trim().trimEnd('/')
        val uri = URI(trimmed)
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Use the encrypted HTTPS CinaVault relay URL"
        }
        require(!uri.host.isNullOrBlank()) { "Enter a valid CinaVault server URL" }
        require(uri.userInfo.isNullOrBlank()) { "Credentials must not be embedded in the server URL" }
        return trimmed
    }

    private fun resolveUrl(endpoint: String, path: String): String {
        if (path.startsWith("https://")) return path
        require(!path.startsWith("http://")) { "Unencrypted media URLs are not accepted" }
        return endpoint.trimEnd('/') + "/" + path.trimStart('/')
    }

    private fun JSONArray?.stringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                optString(index).takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    private fun JSONArray?.controlMetrics(): List<ControlMetric> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                add(
                    ControlMetric(
                        label = item.optString("label"),
                        value = item.optString("value"),
                        status = item.optString("status", "normal"),
                    ),
                )
            }
        }
    }

    private fun JSONArray?.controlActions(): List<ControlAction> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                add(
                    ControlAction(
                        id = item.optString("id"),
                        label = item.optString("label"),
                        description = item.optString("description"),
                        enabled = item.optBoolean("enabled", true),
                        dangerous = item.optBoolean("dangerous", false),
                    ),
                )
            }
        }
    }

    private fun JSONObject.point(key: String): PortraitPoint {
        val point = getJSONObject(key)
        return PortraitPoint(point.getDouble("x"), point.getDouble("y"))
    }

    private fun JSONObject.requiredString(key: String): String =
        optString(key).trim().takeIf(String::isNotEmpty)
            ?: throw IllegalStateException("CinaVault server response is missing $key")

    private companion object {
        const val DEFAULT_READ_TIMEOUT_MILLIS = 45_000
        /** The agent may search the library a few times before it answers. */
        const val AGENT_READ_TIMEOUT_MILLIS = 150_000
    }
}
