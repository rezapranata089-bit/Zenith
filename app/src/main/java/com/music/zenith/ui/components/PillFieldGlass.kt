package com.music.zenith.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Tepi kaca untuk tombol kapsul; tanpa efek saat Liquid Glass mati. */
internal val ButtonGlassRim: @Composable () -> Modifier = {
    Modifier.liquidGlassRim(CircleShape, strength = 0.8f)
}

/** Isian tembus pandang dengan tepi kaca; kembali solid saat Liquid Glass mati. */
internal val PillFieldGlass: @Composable (Color, androidx.compose.ui.unit.Dp) -> Modifier = { container, radius ->
    val shape = RoundedCornerShape(radius)
    if (LocalLiquidGlassEnabled.current && isGlassSupported()) {
        Modifier
            .background(container.copy(alpha = container.alpha * 0.55f), shape)
            .liquidGlassRim(shape, strength = 0.8f)
    } else {
        Modifier.background(container, shape)
    }
}