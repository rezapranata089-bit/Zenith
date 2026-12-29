package com.music.zenith.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Bottom sheet kaca dari modul app: (onDismiss, isi). Null berarti pakai sheet bawaan. */
val LocalGlassSheet =
    staticCompositionLocalOf<(@Composable (() -> Unit, @Composable ColumnScope.() -> Unit) -> Unit)?> { null }