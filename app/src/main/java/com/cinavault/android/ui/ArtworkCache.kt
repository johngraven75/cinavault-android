package com.cinavault.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.cinavault.android.agent.PortraitMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Artwork cache (review F1): mirrors the Windows artwork-cache contract in
 * `data/SharedContracts.kt` — memory + bounded disk, downsampled to card size.
 *
 * - Memory: [LruCache] holding ~1/8 of the heap, keyed by the artwork URL.
 * - Disk: raw bytes under `<cacheDir>/artwork`, one file per URL keyed by the
 *   SHA-256 of the URL, LRU-evicted at [MAX_DISK_BYTES] (100 MB).
 * - Decode: `inJustDecodeBounds` + `inSampleSize` so a poster is never held
 *   at full resolution (card art is shown at a few hundred px).
 * - Freshness: the cache key is the URL alone. A library refresh does not
 *   invalidate posters; only a changed artwork URL (a new poster for the
 *   same title) fetches again. The old `refreshEpochMillis` produceState key
 *   that re-downloaded every poster on every refresh is gone.
 *
 * Disk entries live in the app-private cache dir (no backup, per the
 * manifest) and hold artwork bytes only — never the session token.
 */

/** Stable disk-cache file name for an artwork URL: hex SHA-256 of the URL. */
fun artworkCacheKey(url: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }
}

/** Longest decoded side for a card poster; matches the 720px face cap in spirit. */
const val ARTWORK_MAX_SIDE_PX: Int = 512

/** Default disk budget for cached artwork bytes. */
const val ARTWORK_MAX_DISK_BYTES: Long = 100L * 1024L * 1024L

class ArtworkCache private constructor(context: Context) {
    private val diskDir = File(context.applicationContext.cacheDir, "artwork").apply { mkdirs() }
    private val memoryCache = object : LruCache<String, Bitmap>(memoryCacheSizeKb()) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
    }
    private val diskLock = Mutex()

    /** Memory hit first, then disk (decoded downsampled), then network. Null when unavailable. */
    suspend fun load(url: String, token: String): Bitmap? {
        memoryCache.get(url)?.let { return it }
        val diskBitmap = withContext(Dispatchers.IO) { readDisk(url) }
        if (diskBitmap != null) {
            memoryCache.put(url, diskBitmap)
            return diskBitmap
        }
        val bytes = withContext(Dispatchers.IO) { download(url, token) } ?: return null
        withContext(Dispatchers.IO) { writeDisk(url, bytes) }
        val bitmap = decodeDownsampled(bytes) ?: return null
        memoryCache.put(url, bitmap)
        return bitmap
    }

    /** Evicts the oldest disk entries until the directory is within budget. Visible for tests. */
    fun evictDiskToBudget(maxBytes: Long = ARTWORK_MAX_DISK_BYTES) {
        val files = diskDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) break
            val size = file.length()
            if (file.delete()) total -= size
        }
    }

    private fun readDisk(url: String): Bitmap? {
        val file = File(diskDir, artworkCacheKey(url))
        if (!file.isFile) return null
        file.setLastModified(System.currentTimeMillis())
        return runCatching { file.readBytes() }.getOrNull()?.let(::decodeDownsampled)
    }

    private suspend fun writeDisk(url: String, bytes: ByteArray) {
        diskLock.withLock {
            runCatching {
                File(diskDir, artworkCacheKey(url)).writeBytes(bytes)
                evictDiskToBudget()
            }
        }
    }

    private fun download(url: String, token: String): ByteArray? {
        return runCatching {
            val connection = URL(url).openConnection() as HttpsURLConnection
            require(connection.url.protocol == "https")
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.connect()
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { it.readBytes() }
        }.getOrNull()
    }

    companion object {
        private const val MEMORY_CACHE_MAX_KB_DIVISOR = 8

        @Volatile
        private var instance: ArtworkCache? = null

        fun getInstance(context: Context): ArtworkCache =
            instance ?: synchronized(this) {
                instance ?: ArtworkCache(context).also { instance = it }
            }

        /** Memory budget in KB: ~1/8 of the heap, as the review specified. */
        fun memoryCacheSizeKb(): Int =
            (Runtime.getRuntime().maxMemory() / 1024L / MEMORY_CACHE_MAX_KB_DIVISOR).toInt()
    }
}

/** Decodes [bytes] downsampled so the longest side is about [ARTWORK_MAX_SIDE_PX]. */
fun decodeDownsampled(bytes: ByteArray, maxSide: Int = ARTWORK_MAX_SIDE_PX): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = PortraitMath.decodeSampleSize(bounds.outWidth, bounds.outHeight, maxSide)
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
