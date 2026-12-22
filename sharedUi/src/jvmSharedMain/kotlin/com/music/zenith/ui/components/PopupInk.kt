package com.music.zenith.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** True saat tema terang aktif. */
@Composable
fun isLightPopup(): Boolean = MaterialTheme.colorScheme.surface.luminance() > 0.5f

/** Warna teks dan ikon popup: hitam di tema terang, putih di tema gelap. */
@Composable
fun popupInk(): Color = if (isLightPopup()) Color.Black else Color.White

/** Kaca popup di tema terang. */
val POPUP_LIGHT_GLASS = Color(0xFFF2F2F7)
const val POPUP_LIGHT_GLASS_ALPHA = 0.72f