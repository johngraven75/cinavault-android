package com.cinavault.android.cast.dlna

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * AVTransport control for a discovered DLNA renderer.
 *
 * Every call is a SOAP POST to the renderer's control URL (see [LanHttp]
 * for why this is a raw-socket LAN-only transport). All calls run on
 * [Dispatchers.IO] and return a [Result] — a SOAP fault or a non-200
 * response is a failure carrying the renderer's status, never a silent no-op.
 *
 * Known limit (review F2, shared with Chromecast): the renderer fetches the
 * stream URL itself, so an authenticated CinaVault stream needs a signed
 * cast URL from the server before the renderer can play it. Discovery and
 * transport here are real and complete; the auth half is a server follow-up
 * documented in docs/casting.md.
 */
class DlnaController {

    /** Set the renderer's URI to [uri] and start playback. */
    suspend fun play(device: DlnaProtocol.DlnaDevice, uri: String, title: String, mime: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            post(device, DlnaProtocol.setAvTransportUri(uri, title, mime))
                .mapCatching { post(device, DlnaProtocol.play()).getOrThrow() }
        }

    suspend fun pause(device: DlnaProtocol.DlnaDevice): Result<Unit> =
        withContext(Dispatchers.IO) {
            post(device, DlnaProtocol.pause())
        }

    suspend fun stop(device: DlnaProtocol.DlnaDevice): Result<Unit> =
        withContext(Dispatchers.IO) {
            post(device, DlnaProtocol.stop())
        }

    /** Seek to [seconds] from the start (REL_TIME). */
    suspend fun seek(device: DlnaProtocol.DlnaDevice, seconds: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            post(device, DlnaProtocol.seek(seconds))
        }

    /** Current playback position in seconds, or null if the renderer won't say. */
    suspend fun positionSeconds(device: DlnaProtocol.DlnaDevice): Result<Long?> =
        withContext(Dispatchers.IO) {
            postRaw(device, DlnaProtocol.getPositionInfo())
                .map { DlnaProtocol.parsePositionInfoSeconds(it) }
        }

    private fun post(device: DlnaProtocol.DlnaDevice, action: DlnaProtocol.SoapAction): Result<Unit> =
        postRaw(device, action).map { }

    private fun postRaw(device: DlnaProtocol.DlnaDevice, action: DlnaProtocol.SoapAction): Result<String> {
        return runCatching {
            val response = LanHttp.post(
                url = device.controlUrl,
                body = action.body.toByteArray(Charsets.UTF_8),
                contentType = "text/xml; charset=\"utf-8\"",
                headers = mapOf(
                    "SOAPAction" to "\"${action.serviceType}#${action.action}\"",
                ),
            )
            if (response.statusCode != 200) {
                throw IllegalStateException(
                    "Renderer refused ${action.action} (HTTP ${response.statusCode})",
                )
            }
            if (response.body.contains("<fault", ignoreCase = true) ||
                response.body.contains("s:Fault", ignoreCase = true)
            ) {
                throw IllegalStateException("Renderer reported a SOAP fault for ${action.action}")
            }
            response.body
        }
    }
}
