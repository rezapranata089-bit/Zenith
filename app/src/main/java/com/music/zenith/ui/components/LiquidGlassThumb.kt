package com.music.zenith.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
/** The thumb at rest: plain drawing, so a column of switches stays cheap to scroll. */
@Composable
internal fun RestingThumb(modifier: Modifier = Modifier) {
    // Bayangan digambar sendiri: bayangan elevasi meleset di dalam popup beranimasi.
    Box(
        modifier
            .drawBehind {
                for (step in 1..2) {
                    val spread = step.dp.toPx()
                    val height = size.height + spread
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.06f),
                        topLeft = Offset(-spread / 2f, spread / 2f),
                        size = Size(size.width + spread, height),
                        cornerRadius = CornerRadius(height / 2f),
                    )
                }
            }
            .background(Color.White, CircleShape),
    )
}
