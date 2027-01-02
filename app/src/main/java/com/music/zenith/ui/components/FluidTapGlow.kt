package com.music.zenith.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch

private class Bloom(val origin: Offset) {
    val time = Animatable(0f)
}

/** Satu gumpalan cahaya: arah hanyut (dp), jeda mulai, dan kekuatannya. */
private class Blob(val dx: Float, val dy: Float, val delayMs: Int, val strength: Float)

private val BLOBS = listOf(
    Blob(0f, 0f, 0, 1f),
    Blob(34f, -10f, 60, 0.7f),
    Blob(-30f, 14f, 110, 0.6f),
)
private const val BLOOM_MS = 1100
private const val BLOOM_TOTAL_MS = BLOOM_MS + 110
private const val BLOOM_PEAK = 0.28f
private const val BLOOM_ALPHA = 0.36f
private val BloomEasing = CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f)
private val BloomTint = Color(0xFFFFD6DC)

/**
 * Cahaya cair yang mekar dari titik klik lalu memudar. Hanya untuk klik: jari
 * yang bergeser tidak memicunya, dan sentuhannya tidak dikonsumsi sehingga
 * baris menu tetap bekerja seperti biasa.
 */
@Composable
internal fun Modifier.fluidTapGlow(enabled: Boolean, reduceMotion: Boolean): Modifier {
    if (!enabled) return this
    val scope = rememberCoroutineScope()
    val blooms = remember { mutableStateListOf<Bloom>() }

    return this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var moved = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        moved = true
                    }
                    if (change.changedToUpIgnoreConsumed()) {
                        if (!moved) {
                            val bloom = Bloom(change.position)
                            blooms += bloom
                            scope.launch {
                                try {
                                    bloom.time.animateTo(1f, tween(BLOOM_TOTAL_MS, easing = LinearEasing))
                                } finally {
                                    blooms -= bloom
                                }
                            }
                        }
                        break
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            blooms.forEach { bloom ->
                val elapsed = bloom.time.value * BLOOM_TOTAL_MS
                BLOBS.forEach blob@{ blob ->
                    val t = (elapsed - blob.delayMs) / BLOOM_MS
                    if (t <= 0f || t >= 1f) return@blob
                    val rising = t < BLOOM_PEAK
                    val p = BloomEasing.transform(
                        if (rising) t / BLOOM_PEAK else (t - BLOOM_PEAK) / (1f - BLOOM_PEAK),
                    )
                    val alpha = BLOOM_ALPHA * blob.strength * if (rising) p else 1f - p
                    val drift = if (rising) lerp(0f, 0.5f, p) else lerp(0.5f, 1.6f, p)
                    val scaleX = if (rising) lerp(0.15f, 0.9f, p) else lerp(0.9f, 2.1f, p)
                    val scaleY = if (rising) lerp(0.15f, 0.75f, p) else lerp(0.75f, 1.5f, p)
                    val angle = if (rising) lerp(0f, 25f, p) else lerp(25f, 70f, p)
                    val center = if (reduceMotion) {
                        bloom.origin
                    } else {
                        bloom.origin + Offset(blob.dx.dp.toPx() * drift, blob.dy.dp.toPx() * drift)
                    }
                    val radius = 110.dp.toPx()
                    withTransform({
                        if (!reduceMotion) {
                            rotate(angle, center)
                            scale(scaleX, scaleY, center)
                        }
                    }) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to Color.White.copy(alpha = alpha),
                                0.45f to BloomTint.copy(alpha = alpha * 0.55f),
                                1f to Color.Transparent,
                                center = center,
                                radius = radius,
                            ),
                            radius = radius,
                            center = center,
                            blendMode = BlendMode.Plus,
                        )
                    }
                }
            }
        }
}