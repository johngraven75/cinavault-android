package com.cinavault.android

import com.cinavault.android.agent.AgentMood
import com.cinavault.android.agent.PortraitCalibration
import com.cinavault.android.agent.PortraitMath
import com.cinavault.android.agent.PortraitMesh
import com.cinavault.android.agent.PortraitPoint
import com.cinavault.android.agent.PortraitPose
import com.cinavault.android.data.CinaVaultUiState
import com.cinavault.android.data.MediaItem
import com.cinavault.android.data.smartSort
import com.cinavault.android.ui.ARTWORK_MAX_DISK_BYTES
import com.cinavault.android.ui.ArtworkCache
import com.cinavault.android.ui.artworkCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the 2026-11-30 performance review
 * (review/performance-20261130): F1 artwork cache keys, F6 search haystack,
 * F7 sort key, F14 mesh trig hoist + reduce-motion pose.
 */
class PerformanceRegressionTest {
    private val face = PortraitCalibration(
        leftEye = PortraitPoint(0.4, 0.4),
        rightEye = PortraitPoint(0.6, 0.4),
        mouth = PortraitPoint(0.5, 0.6),
    )

    @Test
    fun artworkCacheKeyIsAStableSha256Hex() {
        val key = artworkCacheKey("https://example.com/api/artwork/alpha")
        assertEquals(64, key.length)
        assertTrue(key.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(key, artworkCacheKey("https://example.com/api/artwork/alpha"))
        assertNotEquals(key, artworkCacheKey("https://example.com/api/artwork/beta"))
    }

    @Test
    fun artworkCacheBudgetsArePositive() {
        assertTrue(ArtworkCache.memoryCacheSizeKb() > 0)
        assertEquals(100L * 1024L * 1024L, ARTWORK_MAX_DISK_BYTES)
    }

    @Test
    fun searchHaystackIsPrecomputedLowercase() {
        val item = media("k1", "Arrival", "Science Fiction", "4K")
        assertEquals("arrival movie 2026 science fiction 4k h265", item.searchHaystack)
        // The haystack is the same object on repeat access (lazy, built once).
        assertTrue(item.searchHaystack === item.searchHaystack)
    }

    @Test
    fun filteredLibraryUsesTheHaystackAcrossFields() {
        val library = listOf(
            media("alpha", "Arrival", "Science Fiction", "4K"),
            media("beta", "Moonlight", "Drama", "1080p"),
        )
        val state = CinaVaultUiState(library = library, searchQuery = "  SCIENCE ")
        assertEquals(listOf("Arrival"), state.filteredLibrary.map { it.title })
        assertEquals(
            listOf("Moonlight"),
            state.copy(searchQuery = "drama").filteredLibrary.map { it.title },
        )
        assertEquals(2, state.copy(searchQuery = "").filteredLibrary.size)
    }

    @Test
    fun smartSortOrdersFavouritesVerifiedNewestThenTitle() {
        val items = listOf(
            media("c", "Zulu", "Drama", "4K", dateAdded = "2026-07-20"),
            media("a", "Beta", "Drama", "4K", favorite = true, dateAdded = "2026-07-01"),
            media("b", "Alpha", "Drama", "4K", verified = true, dateAdded = "2026-07-25"),
            media("d", "Alpha", "Drama", "4K", dateAdded = "2026-07-25"),
            media("e", "Gamma", "Drama", "4K", verified = true, dateAdded = "2026-07-10"),
        )
        // favourite first; then verified newest-first; then by title.
        assertEquals(
            listOf("a", "b", "e", "d", "c"),
            smartSort(items).map { it.mediaKey },
        )
    }

    @Test
    fun sortTitleKeyIsLowercaseOnce() {
        val item = media("k", "Arrival", "Drama", "4K")
        assertEquals("arrival", item.sortTitleKey)
    }

    @Test
    fun meshVerticesMatchPerVertexDeformWithHoistedTrig() {
        val mesh = PortraitMesh(face, aspect = 1.0, cols = 8, rows = 8)
        val pose = PortraitPose(yaw = 0.2, pitch = 0.1, roll = 0.05, blink = 0.3, brow = 0.2, mouth = 0.5)
        val vertices = FloatArray(mesh.vertexCount * 2)
        mesh.vertices(pose, 100f, 200f, vertices)
        for (index in 0 until mesh.vertexCount) {
            val u = (index % 9).toDouble() / 8
            val v = (index / 9).toDouble() / 8
            val expected = PortraitMath.deform(face, u, v, pose)
            assertEquals((expected.x * 100).toFloat(), vertices[index * 2], 1e-4f)
            assertEquals((expected.y * 200).toFloat(), vertices[index * 2 + 1], 1e-4f)
        }
    }

    @Test
    fun reduceMotionPoseIgnoresTime() {
        val first = PortraitMath.pose(AgentMood.Speaking, 1.0, mouth = 1.0, reduceMotion = true)
        val second = PortraitMath.pose(AgentMood.Speaking, 47.0, mouth = 1.0, reduceMotion = true)
        assertEquals(first, second)
        assertEquals(0.0, first.yaw, 0.0)
        assertEquals(0.0, first.mouth, 0.0)
    }

    private fun media(
        key: String,
        title: String,
        genre: String,
        resolution: String,
        favorite: Boolean = false,
        verified: Boolean = false,
        dateAdded: String = "2026-07-25",
    ) = MediaItem(
        mediaKey = key,
        title = title,
        mediaType = "movie",
        year = 2026,
        rating = 8.0,
        overview = "overview",
        genre = genre,
        duration = 7_200,
        fileSize = 1_000,
        resolution = resolution,
        codec = "h265",
        verified = verified,
        watched = false,
        favorite = favorite,
        dateAdded = dateAdded,
        lastPlayed = null,
        tmdbId = null,
        imdbId = null,
        artworkUrl = "/api/artwork/$key",
        streamUrl = "/api/stream/$key",
    )
}
