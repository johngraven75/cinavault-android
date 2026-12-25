package com.cinavault.android.ui

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import com.cinavault.android.ui.theme.CinaVaultBlue
import com.cinavault.android.ui.theme.CinaVaultCyan
import com.cinavault.android.ui.theme.CinaVaultInk
import com.cinavault.android.ui.theme.CinaVaultMagenta
import com.cinavault.android.ui.theme.CinaVaultOrchid
import kotlin.math.cos
import kotlin.math.sin

/**
 * Review F9: the old backdrop ran two infinite transitions and redrew a
 * full-screen Canvas every frame on every screen — including behind the
 * scrolling library grid — and ignored the reduce-motion setting.
 *
 * Now the backdrop is static by default. Callers pass [animated] only for a
 * hero/login screen, and animation is suppressed whenever the user has
 * reduce-motion on (`ANIMATOR_DURATION_SCALE == 0`).
 */
@Composable
fun ExperienceBackdrop(
    modifier: Modifier = Modifier,
    animated: Boolean = false,
) {
    val reduceMotion = rememberReduceMotionSetting()
    val animate = animated && !reduceMotion

    // The base gradient is remembered once, not rebuilt per recomposition.
    val baseBrush = remember {
        Brush.linearGradient(
            listOf(
                CinaVaultInk,
                Color(0xFF08031A),
                Color(0xFF031520),
            ),
        )
    }

    if (!animate) {
        Box(modifier = modifier.fillMaxSize().background(baseBrush)) {
            Canvas(Modifier.fillMaxSize()) { drawBackdropScene(phase = 0f, pulse = 1f) }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "cinavault-space")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(18_000),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbital-phase",
    )
    val pulse = transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(7_000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aurora-pulse",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush),
    ) {
        Canvas(Modifier.fillMaxSize()) { drawBackdropScene(phase.value, pulse.value) }
    }
}

/** True when the user turned animations off in system settings. */
@Composable
private fun rememberReduceMotionSetting(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** The aurora blobs, grid and orbital rings, drawn at a fixed phase/pulse. */
private fun DrawScope.drawBackdropScene(phase: Float, pulse: Float) {
    val width = size.width
    val height = size.height
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(CinaVaultBlue.copy(alpha = 0.32f), Color.Transparent),
            center = Offset(width * 0.12f, height * 0.08f),
            radius = width * 0.6f * pulse,
        ),
        radius = width * 0.6f * pulse,
        center = Offset(width * 0.12f, height * 0.08f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(CinaVaultMagenta.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(width * 0.92f, height * 0.18f),
            radius = width * 0.5f,
        ),
        radius = width * 0.5f,
        center = Offset(width * 0.92f, height * 0.18f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(CinaVaultCyan.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(width * 0.6f, height * 0.92f),
            radius = width * 0.44f,
        ),
        radius = width * 0.44f,
        center = Offset(width * 0.6f, height * 0.92f),
    )

    val spacing = 46f
    var x = -spacing
    while (x < width + spacing) {
        drawLine(
            color = CinaVaultCyan.copy(alpha = 0.055f),
            start = Offset(x + phase * spacing, height * 0.38f),
            end = Offset(x + phase * spacing, height),
            strokeWidth = 1f,
        )
        x += spacing
    }
    var y = height * 0.38f
    while (y < height) {
        drawLine(
            color = CinaVaultOrchid.copy(alpha = 0.05f),
            start = Offset(0f, y + phase * spacing),
            end = Offset(width, y + phase * spacing),
            strokeWidth = 1f,
        )
        y += spacing
    }

    val center = Offset(width * 0.82f, height * 0.78f)
    repeat(3) { index ->
        val radius = 54f + index * 30f
        drawCircle(
            color = if (index % 2 == 0) {
                CinaVaultCyan.copy(alpha = 0.14f)
            } else {
                CinaVaultMagenta.copy(alpha = 0.12f)
            },
            radius = radius,
            center = center,
            style = Stroke(width = 1.4f),
        )
    }
    repeat(5) { index ->
        val angle = (phase * 360f + index * 72f) * (Math.PI / 180f)
        val radius = 54f + (index % 3) * 30f
        drawCircle(
            color = if (index % 2 == 0) CinaVaultCyan else CinaVaultMagenta,
            radius = 3.5f,
            center = Offset(
                center.x + cos(angle).toFloat() * radius,
                center.y + sin(angle).toFloat() * radius,
            ),
        )
    }
}
