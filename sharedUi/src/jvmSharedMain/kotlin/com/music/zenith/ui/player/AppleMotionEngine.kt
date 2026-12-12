package com.music.zenith.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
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

    /**
     * Seperti [render], tetapi animasi swirl dimulai [startOffsetMs] ms ke dalam loop-nya,
     * supaya player yang dibuka lagi melanjutkan dari fase terakhir, bukan dari awal.
     * Implementasi yang belum mendukung boleh mengabaikan offset (bawaan: mulai dari awal).
     */
    suspend fun renderFrom(
        source: ImageBitmap,
        viewWidthPx: Int,
        viewHeightPx: Int,
        density: Density,
        layoutDirection: LayoutDirection,
        startOffsetMs: Long,
        onFrame: (ImageBitmap) -> Unit,
    ) = render(source, viewWidthPx, viewHeightPx, density, layoutDirection, onFrame)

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

    /** Fade UI player saat dock; [t] 0 = mini player, 1 = terbuka penuh. */
    fun dockFade(t: Float): Float

    /** Fade-in cepat di awal drag (sleeve dan backdrop). */
    fun dockFadeIn(t: Float): Float

    /** Kurva terbang cover; [cardEase] adalah kurva kartu bawaan untuk cover non-banner. */
    fun dockFlightEase(t: Float, fullBleed: Boolean, hasCanvas: Boolean, cardEase: Float): Float

    /** Progres garis lurus cover kartu dari mini player ke posisi akhirnya. */
    fun dockCardProgress(t: Float): Float

    /** Pertumbuhan sudut banner menuju sudut panel. */
    fun dockCornerGrow(t: Float, hasCanvas: Boolean): Float

    /** Seberapa jauh sudut banner dilepas di ujung drag (0..1). */
    fun dockCornerRelease(t: Float): Float

    /** Sudut panel tujuan banner, dalam dp. */
    fun dockCornerTargetDp(): Float

    /** Alpha sambungan blur canvas saat dock: memudar halus menuju mini player. */
    fun dockExtensionFade(t: Float): Float

    /** Kaki blur 40% bawah frame klip untuk halaman album (sejajar dengan klip, tidak digelapkan). */
    fun buildAlbumStrip(source: ImageBitmap): MotionStrip?

    /**
     * Sambungan blur canvas halaman album: kaki blur dilebur dari klip, dicerminkan di
     * [coverBottom] sampai [bottom] (px di [scope]), berujung di [pageColor] dan dikali [alpha].
     */
    fun drawAlbumExtension(
        scope: DrawScope,
        strip: MotionStrip,
        coverBottom: Float,
        bottom: Float,
        pageColor: Color,
        alpha: Float,
    )

    /**
     * Radius blur (px) cover/canvas hero halaman artis dan album saat di-scroll sejauh
     * [scrolledPx] dari hero setinggi [heroHeightPx]. 0 berarti tajam.
     */
    fun heroScrollBlur(scrolledPx: Float, heroHeightPx: Float, density: Density): Float = 0f

    /**
     * Menggambar mesh sutra bergerak untuk kartu Replay di Home ke [scope] (seluruh ukurannya).
     * [phase] 0..1 adalah satu putaran loop yang mulus. False berarti tidak digambar.
     */
    fun drawReplayMesh(scope: DrawScope, phase: Float): Boolean = false

    /**
     * Menggambar frame swirl langsung ke [scope] (seluruh ukurannya) lengkap dengan scrim
     * dan dither di resolusi layar, tanpa pembulatan 8-bit di antaranya, sehingga gradasi
     * gelap tidak bergaris. [seamY] > 0 memakai tata letak seam (cermin di bawah banner).
     * False berarti tidak didukung (API < 33); pemanggil memakai jalur gambar lama.
     */
    fun drawDitheredSwirl(
        scope: DrawScope,
        frame: ImageBitmap,
        seamY: Float,
        isDarkTheme: Boolean,
    ): Boolean = false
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