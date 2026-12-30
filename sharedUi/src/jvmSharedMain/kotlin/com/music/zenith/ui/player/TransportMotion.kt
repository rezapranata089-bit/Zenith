package com.music.zenith.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource

private class MorphLayer(val icon: DrawableResource, initialAlpha: Float) {
    val alpha = Animatable(initialAlpha)
}

/** Play/pause swap: contract to 30%, crossfade on the way, expand back. */
@Composable
internal fun PlayPauseMorph(
    target: DrawableResource,
    content: @Composable (DrawableResource) -> Unit,
) {
    var layers by remember { mutableStateOf(listOf(MorphLayer(target, 1f))) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (layers.size == 1 && layers.single().icon == target && scale.value == 1f) return@LaunchedEffect
        val incoming = layers.find { it.icon == target }
            ?: MorphLayer(target, 0f).also { layers = layers + it }
        coroutineScope {
            launch {
                scale.animateTo(0.3f, tween(60, easing = EaseOutQuad))
                scale.animateTo(1f, tween(220, easing = EaseOutQuad))
            }
            layers.forEach { layer ->
                launch {
                    if (layer === incoming) {
                        layer.alpha.animateTo(
                            maxOf(0.5f, layer.alpha.value),
                            tween(60, delayMillis = 20, easing = LinearEasing),
                        )
                        layer.alpha.animateTo(1f, tween(220, easing = LinearEasing))
                    } else {
                        layer.alpha.animateTo(0f, tween(80, easing = LinearEasing))
                    }
                }
            }
        }
        layers = listOf(incoming)
    }
    Box(
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        contentAlignment = Alignment.Center,
    ) {
        layers.forEach { layer ->
            key(layer.icon) {
                Box(Modifier.graphicsLayer { alpha = layer.alpha.value }) {
                    content(layer.icon)
                }
            }
        }
    }
}

private const val SKIP_DURATION_MS = 520

/** Spacing of the two resting triangles, as a fraction of the glyph size. */
private const val SKIP_SPACING = 419.3f / 960f

// millis, then position / scale / alpha for the entering, moving and exiting triangle.
private val SKIP_FRAMES = listOf(
    floatArrayOf(0f, -0.5f, 0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f),
    floatArrayOf(20f, -0.492f, 0.1f, 0.28f, 0.111f, 1f, 1f, 1.063f, 0.625f, 0.61f),
    floatArrayOf(40f, -0.428f, 0.2f, 0.42f, 0.196f, 0.975f, 1f, 1.126f, 0.475f, 0.44f),
    floatArrayOf(60f, -0.285f, 0.375f, 0.66f, 0.393f, 0.925f, 1f, 1.265f, 0.225f, 0.21f),
    floatArrayOf(80f, -0.219f, 0.45f, 0.78f, 0.478f, 0.9f, 1f, 1.326f, 0.125f, 0.14f),
    floatArrayOf(100f, -0.154f, 0.525f, 0.84f, 0.561f, 0.9f, 1f, 1.36f, 0f, 0f),
    floatArrayOf(160f, -0.026f, 0.725f, 0.95f, 0.771f, 0.875f, 1f, 1.36f, 0f, 0f),
    floatArrayOf(200f, 0.049f, 0.875f, 0.99f, 0.922f, 0.9f, 1f, 1.36f, 0f, 0f),
    floatArrayOf(260f, 0.069f, 1f, 1f, 1.031f, 0.95f, 1f, 1.36f, 0f, 0f),
    floatArrayOf(320f, 0.056f, 1f, 1f, 1.043f, 0.975f, 1f, 1.36f, 0f, 0f),
    floatArrayOf(420f, 0.014f, 1f, 1f, 1.028f, 1f, 1f, 1.36f, 0f, 0f),
    floatArrayOf(520f, 0f, 1f, 1f, 1f, 1f, 1f, 1.36f, 0f, 0f),
)

/** One triangle of ic_player_next, centred in the same 960 viewport. */
private val SkipTriangle: ImageVector by lazy {
    ImageVector.Builder(
        name = "skip_triangle",
        defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 960f, viewportHeight = 960f,
    ).addPath(
        pathData = addPathNodes(
            "M353.8,207.9 L671.3,434.4 A56,56 0 0 1 671.3,525.6 L353.8,752.1 " +
                "A56,56 0 0 1 265.2,706.5 L265.2,253.5 A56,56 0 0 1 353.8,207.9 Z",
        ),
        fill = SolidColor(Color.White),
    ).build()
}

/** Each tap feeds a new triangle in from behind while the front one shrinks away. */
@Composable
internal fun SkipGlyph(
    forward: Boolean,
    clickCount: Int,
    size: Dp,
    tint: Color,
    heightScale: Float,
) {
    val travel = remember { Animatable(clickCount.toFloat()) }
    LaunchedEffect(clickCount) {
        val remaining = clickCount - travel.value
        if (remaining > 0f) {
            val duration = (remaining * SKIP_DURATION_MS).roundToInt().coerceAtLeast(1)
            travel.animateTo(clickCount.toFloat(), tween(duration, easing = LinearEasing))
        }
    }
    val spacing = size * SKIP_SPACING
    Box(
        Modifier.size(size).graphicsLayer {
            scaleX = if (forward) 1f else -1f
            scaleY = heightScale
        },
    ) {
        repeat(3) { index ->
            Icon(
                imageVector = SkipTriangle,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        val millis = (travel.value % 1f) * SKIP_DURATION_MS
                        val next = SKIP_FRAMES.indexOfFirst { it[0] >= millis }.coerceAtLeast(1)
                        val a = SKIP_FRAMES[next - 1]
                        val b = SKIP_FRAMES[next]
                        val t = ((millis - a[0]) / (b[0] - a[0])).coerceIn(0f, 1f)
                        fun at(i: Int) = a[i] + (b[i] - a[i]) * t
                        val base = 1 + index * 3
                        translationX = (at(base) - 0.5f) * spacing.toPx()
                        scaleX = at(base + 1)
                        scaleY = at(base + 1)
                        alpha = at(base + 2)
                    },
            )
        }
    }
}