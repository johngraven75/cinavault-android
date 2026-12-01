package com.cinavault.android.cast

/**
 * Pure (no Android framework, no Play Services) Chromecast media helpers.
 *
 * Kept free of `com.google.android.gms` types on purpose so the MIME mapping
 * and the auth contract are unit-testable on the JVM; [CastPlayer] is the thin
 * Play Services wrapper that consumes these values.
 *
 * Auth contract (review F2): a Chromecast receiver fetches the stream URL
 * itself, so the bearer token can never ride on the phone's ExoPlayer request
 * headers. The token is therefore handed to the receiver in the load
 * request's `customData` (`{"cinavault":{"authorization":"Bearer <token>"}}`),
 * which a CinaVault receiver can read and use. The stock receiver
 * (`CC1AD845`) ignores customData, so authenticated casting to it still
 * needs a server-side signed cast URL (or a custom receiver) — that
 * server-side piece is documented in docs/casting.md and is NOT faked here
 * by putting the token in the URL query string (the app's standing rule is
 * "token never in a URL").
 */
object CastMedia {

    /**
     * MIME type for a stream, from the container extension first, then the
     * codec, then the media type. The previous code hardcoded `video/mp4`,
     * which a receiver may reject for MKV/WebM/HLS/DASH.
     */
    fun mimeTypeFor(mediaType: String?, codec: String?, streamUrl: String?): String {
        mimeTypeForExtension(streamUrl)?.let { return it }
        val codecLower = codec?.lowercase().orEmpty()
        if (codecLower.contains("hevc") || codecLower.contains("h265")) return "video/mp4"
        if (codecLower.contains("vp9") || codecLower.contains("vp8")) return "video/webm"
        if (codecLower.contains("av1")) return "video/mp4"
        val typeLower = mediaType?.lowercase().orEmpty()
        if (typeLower.contains("audio") || typeLower.contains("music")) return "audio/mpeg"
        return "video/mp4"
    }

    /** MIME type from the stream URL's file extension, or null if unknown. */
    fun mimeTypeForExtension(streamUrl: String?): String? {
        val path = streamUrl?.substringBefore('?')?.substringBefore('#') ?: return null
        val extension = path.substringAfterLast('.', "").lowercase()
        return when (extension) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "m3u8" -> "application/x-mpegURL"
            "mpd" -> "application/dash+xml"
            "ts", "m2ts" -> "video/mp2t"
            "wmv" -> "video/x-ms-wmv"
            "flv" -> "video/x-flv"
            "3gp" -> "video/3gpp"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "ogg", "oga" -> "audio/ogg"
            "wav" -> "audio/wav"
            else -> null
        }
    }

    /**
     * JSON for the Cast load request's `customData`, carrying the bearer
     * token for a CinaVault-aware receiver. Null when there is no token, so
     * callers omit customData instead of sending an empty object.
     */
    fun castCustomDataJson(token: String?): String? {
        if (token.isNullOrBlank()) return null
        return """{"cinavault":{"authorization":"Bearer ${jsonEscape(token)}"}}"""
    }

    /** Minimal JSON string escaping (no org.json dependency in pure code). */
    fun jsonEscape(value: String): String {
        val out = StringBuilder(value.length + 2)
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                else -> {
                    if (ch < ' ') {
                        out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        return out.toString()
    }
}
