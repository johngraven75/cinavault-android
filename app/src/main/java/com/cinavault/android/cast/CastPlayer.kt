package com.cinavault.android.cast

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.cinavault.android.data.MediaItem
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import org.json.JSONObject

/**
 * Thin Play Services wrapper for Chromecast playback handoff.
 *
 * Fixes the three gaps in the previous PlayerScreen cast button (review F2):
 * the content type is derived from the media instead of hardcoded
 * `video/mp4`; the bearer token is offered to the receiver in `customData`
 * (see [CastMedia] for why it cannot ride on request headers); and the
 * load result is actually checked — the caller gets a success/failure
 * callback instead of an unconditional "Casting …" toast.
 *
 * This keeps the deferred Cast initialisation from review F10: nothing here
 * touches [CastContext] until the user actually casts, so cold start never
 * pays for Cast setup.
 */
object CastPlayer {

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Current Cast session, or null when no receiver is connected. */
    fun currentCastSession(context: Context): CastSession? =
        runCatching { CastContext.getSharedInstance(context).sessionManager.currentCastSession }
            .getOrNull()

    /** Friendly name of the connected Cast device, or null. */
    fun currentDeviceName(context: Context): String? =
        currentCastSession(context)?.castDevice?.friendlyName

    /**
     * Load [media] onto the connected Cast receiver.
     *
     * Calls [onResult] on the main thread with (true, message) when the
     * receiver accepted the load, or (false, reason) when there is no session
     * or the load failed.
     */
    fun loadMedia(
        context: Context,
        media: MediaItem,
        streamUrl: String,
        token: String?,
        artworkUrl: String?,
        onResult: (Boolean, String) -> Unit,
    ) {
        val remoteClient: RemoteMediaClient? =
            currentCastSession(context)?.remoteMediaClient
        if (remoteClient == null) {
            mainHandler.post { onResult(false, "Choose a Cast device from the Cast button first.") }
            return
        }
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, media.title)
            val subtitle = listOfNotNull(
                media.year?.toString(),
                media.genre,
                media.resolution,
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) putString(MediaMetadata.KEY_SUBTITLE, subtitle)
            if (!artworkUrl.isNullOrBlank()) {
                addImage(
                    com.google.android.gms.common.images.WebImage(
                        android.net.Uri.parse(artworkUrl),
                    ),
                )
            }
        }
        val mediaInfoBuilder = MediaInfo.Builder(streamUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(CastMedia.mimeTypeFor(media.mediaType, media.codec, streamUrl))
            .setMetadata(metadata)
        CastMedia.castCustomDataJson(token)?.let { json ->
            runCatching { mediaInfoBuilder.setCustomData(JSONObject(json)) }
        }
        val request = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfoBuilder.build())
            .setAutoplay(true)
            .build()
        runCatching {
            remoteClient.load(request).setResultCallback { result ->
                mainHandler.post {
                    if (result.status.isSuccess) {
                        onResult(true, "Casting ${media.title}")
                    } else {
                        val reason = result.status.statusMessage
                            ?: "Receiver refused the load (status ${result.status.statusCode})"
                        onResult(false, "Cast failed: $reason")
                    }
                }
            }
        }.onFailure { error ->
            mainHandler.post {
                onResult(false, "Cast failed: ${error.message ?: "could not start load"}")
            }
        }
    }
}
