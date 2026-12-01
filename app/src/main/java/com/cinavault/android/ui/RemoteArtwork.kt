package com.cinavault.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.cinavault.android.ui.theme.CinaVaultBlue
import com.cinavault.android.ui.theme.CinaVaultCyan
import com.cinavault.android.ui.theme.CinaVaultMagenta

/**
 * Poster art via [ArtworkCache] (review F1): memory + bounded disk cache,
 * downsampled decode, and a cache key of (URL, token) only.
 *
 * [refreshEpochMillis] is accepted for call-site compatibility but is
 * deliberately NOT part of the cache key: a library refresh must not
 * re-download every poster. Only a changed artwork URL fetches again.
 */
@Composable
fun RemoteArtwork(
    absoluteUrl: String?,
    token: String?,
    title: String,
    refreshEpochMillis: Long? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cache = remember(context) { ArtworkCache.getInstance(context) }
    val placeholderBrush = remember {
        Brush.linearGradient(
            listOf(
                CinaVaultBlue.copy(alpha = 0.55f),
                CinaVaultMagenta.copy(alpha = 0.42f),
                Color(0xFF071321),
            ),
        )
    }
    val bitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        key1 = absoluteUrl,
        key2 = token,
    ) {
        value = if (absoluteUrl.isNullOrBlank() || token.isNullOrBlank()) {
            null
        } else {
            cache.load(absoluteUrl, token)
        }
    }

    Box(
        modifier = modifier.background(placeholderBrush),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "$title poster",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = CinaVaultCyan.copy(alpha = 0.8f),
                modifier = Modifier.fillMaxSize(0.28f),
            )
        }
    }
}
