package com.music.zenith.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Popup player selalu memakai tampilan gelap, apa pun temanya. */
@Composable
fun isLightPopup(): Boolean = false

/** Warna teks dan ikon popup player. */
@Composable
fun popupInk(): Color = Color.White

/** Kaca popup di tema terang. */
val POPUP_LIGHT_GLASS = Color(0xFFF2F2F7)
const val POPUP_LIGHT_GLASS_ALPHA = 0.72f