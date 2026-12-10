package com.music.zenith.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * Contract for the Apple Music swirl renderer.
 *
 * Only this interface is public. The implementation is closed source and lives in the
 * private :applemusicblur module (git submodule), which this module never depends on.
 */
interface AppleMotionEngine {
    /**
     * Renders swirl frames from [source] until the calling coroutine is cancelled, handing
     * each finished frame to [onFrame] on the caller's own dispatcher.
     */
    suspend fun render(
        source: ImageBitmap,
        viewWidthPx: Int,
        viewHeightPx: Int,
        density: Density,
        layoutDirection: LayoutDirection,
        onFrame: (ImageBitmap) -> Unit,
    )

    /** Strip bawah frame klip yang dikecilkan dan di-blur sendiri (wash dan sambungan). */
    fun buildStrip(source: ImageBitmap): MotionStrip?

    /** Campuran dua strip ([t] 0 = [from], 1 = [to]). */
    fun blendStrips(from: MotionStrip, to: MotionStrip, t: Float): MotionStrip

    /** Blur penuh gaya Apple Music untuk cover yang sudah dikecilkan. */
    fun blurCover(source: ImageBitmap): ImageBitmap

    /** Scrim hitam gaya Apple Music (dilukis lebih dulu). */
    fun scrimBlack(isDarkTheme: Boolean): Color

    /** Scrim putih gaya Apple Music (dilukis setelah scrim hitam). */
    fun scrimWhite(isDarkTheme: Boolean): Color

    /** Cover ter-blur selaras banner: sambungan, cermin di bawah seam, dan lengkung tepi bawah. */
    fun seamPainter(
        image: ImageBitmap,
        seam: () -> Float,
        highQuality: Boolean,
        edgeRamp: Boolean,
    ): Painter
}

/**
 * Finds the private implementation by name. Null when the module is not part of the build
 * (public checkouts, forks), in which case the player keeps its ordinary blurred backdrop.
 */
internal object AppleMotionEngines {
    private const val IMPLEMENTATION = "com.music.zenith.applemusicblur.AppleMotionEngineImpl"

    val current: AppleMotionEngine? by lazy {
        runCatching {
            Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance() as AppleMotionEngine
        }.getOrNull()
    }
}