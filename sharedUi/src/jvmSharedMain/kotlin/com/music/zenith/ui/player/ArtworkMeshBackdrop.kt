package com.music.zenith.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import coil3.compose.LocalPlatformContext
import com.music.zenith.ui.graphics.argbPixels
import com.music.zenith.ui.graphics.forPixelAccess
import com.music.zenith.ui.graphics.imageBitmapOf
import com.music.zenith.ui.graphics.toImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.zenith.ui.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import com.music.zenith.data.model.CARD_ART_PX
import com.music.zenith.data.model.PLAYER_ART_MEMORY_CACHE_KEY_EXTRA
import com.music.zenith.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The artwork's own colours, upside down and reduced to a mesh, for the player
 * to stand on.
 *
 * [MeshGradientBackground] answers a different question: it asks the quantiser
 * what colours a sleeve is *about* and paints four blobs of them. That is why a
 * cover that is nine-tenths black with a red stripe came out as a red screen —
 * the quantiser reports red because red is the interesting answer, and nothing
 * downstream knows how little of the picture it was. It also has no idea *where*
 * in the frame that red was.
 *
 * This is the other approach: no quantiser at all. The sleeve is averaged into a
 * [MESH_GRID] square of means; the row against the seam is kept in place, and
 * everything below it is flipped and then rotated sideways — see
 * [rotatedBelowSeam]. What the backdrop holds is the cover's own colours,
 * roughly in the cover's own proportions (nine-tenths black stays nine-tenths
 * black) and with each cell's neighbours exactly what they were in the source,
 * but not lined up in the cover's own *position*: a flip on its own reads as a
 * reflection on any cover with real structure to it — a face, a horizon, a
 * logo — however coarse the grid, because the layout still lines up column for
 * column with what's on screen above it. The rotation is what actually breaks
 * that column-for-column match; the coarseness just keeps any one cell from
 * being recognisable on its own.
 *
 * Held as a tiny bitmap rather than a list of colours because that is exactly
 * what the hardware wants: one [DrawScope.drawImage] with bilinear filtering
 * interpolates the whole mesh in the sampler. The alternative — a blob per cell,
 * as the old backdrop draws — would be thirty-six full-screen radial gradients.
 */
@Immutable
class ArtworkMesh internal constructor(internal val image: ImageBitmap)

/**
 * One pre-blurred bitmap for the full-cover player backdrop.
 *
 * This deliberately does not use Compose's full-screen `Modifier.blur`: that is
 * a live RenderEffect and the first frame which makes it visible can pay for a
 * screen-sized blur while the player is already animating. Instead a 128px copy
 * is decoded from Coil's existing artwork request, blurred once on a worker
 * thread, and cached by URL. Drawing it thereafter is one bilinear image sample.
 * The small decode and CPU pass are staggered by the caller after a song change,
 * so they never land on the track hand-off itself.
 *
 * The last cover's blur is held until the new one is ready, so a skip never
 * drops the backdrop to its fallback grey in between.
 */
@Composable
fun rememberFullArtworkBlurImage(
    imageUrl: String?,
    artPx: Int = CARD_ART_PX,
    prepare: Boolean = true,
    /** A frame off the playing clip; when set, the backdrop is its blur instead of the still's. */
    liveFrame: ImageBitmap? = null,
    /** Frame hampir hitam dilewati (refresh mesh). Frame beku panel tetap di-blur apa adanya. */
    rejectBlackFrame: Boolean = true,
    appleMusicStyle: Boolean = false,
): ImageBitmap? {
    val context = LocalPlatformContext.current
    val cache = if (appleMusicStyle) appleMusicBlurCache else fullBlurCache
    var image by remember(appleMusicStyle) { mutableStateOf(imageUrl?.let(cache::get)) }

    // The clip's own colours, so the light under the cover follows the clip. Small
    // frame, blurred off the main thread; the Crossfade in the backdrop eases it in.
    LaunchedEffect(liveFrame, appleMusicStyle) {
        val frame = liveFrame ?: return@LaunchedEffect
        // Frame grab bisa ~720px; diperkecil dulu ke ukuran blur supaya blur selesai
        // dalam hitungan milidetik dan panel tidak menunggu lama sebelum klip melebur.
        val blurred = withContext(Dispatchers.Default) {
            val small = frame.downscaledTo(FULL_BLUR_SOURCE_PX)
            if (rejectBlackFrame && isLikelyBlackFrame(small)) null
            else small.boxBlurred(
                passes = if (appleMusicStyle) APPLE_MUSIC_BLUR_PASSES else FULL_BLUR_PASSES,
                wideRadius = appleMusicStyle,
                saturationBoost = if (appleMusicStyle) APPLE_MUSIC_BLUR_SATURATION else 1f,
            )
        } ?: return@LaunchedEffect
        image = blurred
    }

    LaunchedEffect(imageUrl, artPx, prepare, appleMusicStyle) {
        imageUrl?.let(cache::get)?.let {
            image = it
            return@LaunchedEffect
        }
        if (!prepare || imageUrl == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            // Same URL as the player's 1200px sleeve, so this is a small decode
            // from Coil's shared fetch/disk result rather than another download.
            .data(imageUrl.artworkAt(artPx))
            .size(FULL_BLUR_SOURCE_PX)
            .forPixelAccess()
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val bitmap = (result as? SuccessResult)?.image?.toImageBitmap() ?: return@LaunchedEffect
        val blurred = withContext(Dispatchers.Default) {
            bitmap.boxBlurred(
                passes = if (appleMusicStyle) APPLE_MUSIC_BLUR_PASSES else FULL_BLUR_PASSES,
                wideRadius = appleMusicStyle,
                saturationBoost = if (appleMusicStyle) APPLE_MUSIC_BLUR_SATURATION else 1f,
            )
        }
        fullRawArtCache[imageUrl] = bitmap
        cache[imageUrl] = blurred
        image = blurred
    }
    return image
}

/**
 * Unblurred 128px copy of the artwork for Apple Music's moving 3-layer blur
 * backdrop when a track has no motion canvas.
 */
@Composable
fun rememberFullArtworkSourceImage(
    imageUrl: String?,
    artPx: Int = CARD_ART_PX,
    prepare: Boolean = true,
): ImageBitmap? {
    val context = LocalPlatformContext.current
    var image by remember { mutableStateOf(imageUrl?.let(fullRawArtCache::get)) }

    LaunchedEffect(imageUrl, artPx, prepare) {
        imageUrl?.let(fullRawArtCache::get)?.let {
            image = it
            return@LaunchedEffect
        }
        if (!prepare || imageUrl == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(artPx))
            .size(FULL_BLUR_SOURCE_PX)
            .forPixelAccess()
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val bitmap = (result as? SuccessResult)?.image?.toImageBitmap() ?: return@LaunchedEffect
        fullRawArtCache[imageUrl] = bitmap
        image = bitmap
    }
    return image
}

/**
 * Renders one frame of Apple Music's `LyricsBackgroundLayerView` motion blur:
 * 3 overlapping copies of [source] (2.5x saturation) rotating at 120s (-360°),
 * 90s (+360°), and 70s (+360°), warped through one of the 5x5 mesh presets
 * (`M1..M5`), heavily blurred, and cropped to remove the 1.3x overscan border.
 */
@Composable
private fun rememberAppleMusicMotionFrame(
    source: ImageBitmap?,
    viewWidthPx: Int,
    viewHeightPx: Int,
): ImageBitmap? {
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    LaunchedEffect(source, viewWidthPx, viewHeightPx) {
        val src = source ?: run {
            frame = null
            return@LaunchedEffect
        }
        if (viewWidthPx <= 0 || viewHeightPx <= 0 || src.width < 2 || src.height < 2) return@LaunchedEffect

        // Match Apple Music's ~24x downscale with 1.3x overscan border.
        val bw = ((viewWidthPx * MOTION_OVERSCAN) / MOTION_DOWNSCALE).roundToInt().coerceIn(48, 128)
        val bh = ((viewHeightPx * MOTION_OVERSCAN) / MOTION_DOWNSCALE).roundToInt().coerceIn(48, 160)
        val cropW = (bw / MOTION_OVERSCAN).roundToInt().coerceIn(1, bw)
        val cropH = (bh / MOTION_OVERSCAN).roundToInt().coerceIn(1, bh)
        val cropX = ((bw - cropW) / 2f).roundToInt().coerceIn(0, bw - cropW)
        val cropY = ((bh - cropH) / 2f).roundToInt().coerceIn(0, bh - cropH)

        val maxDim = (maxOf(bw, bh) * MOTION_OVERSCAN).roundToInt().coerceAtLeast(2)
        val maxDimF = maxDim.toFloat()
        val dx = (bw - maxDimF) / 2f
        val dy = (bh - maxDimF) / 2f

        val meshPreset = APPLE_MOTION_MESHES[(src.hashCode() and 0x7FFFFFFF) % APPLE_MOTION_MESHES.size]
        val meshVertices = rememberMotionVertices(meshPreset, bw.toFloat(), bh.toFloat())
        val satFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(MOTION_SATURATION) })

        val compositeBmp = ImageBitmap(bw, bh)
        val compositeCanvas = ComposeCanvas(compositeBmp)
        val warpedBmp = ImageBitmap(bw, bh)
        val warpedCanvas = ComposeCanvas(warpedBmp)
        val drawScope = CanvasDrawScope()
        val meshPaint = Paint().apply {
            shader = ImageShader(compositeBmp, TileMode.Mirror, TileMode.Mirror)
            filterQuality = FilterQuality.Low
        }

        val pixels = IntArray(bw * bh)
        val scratch = IntArray(bw * bh)
        val cropped = IntArray(cropW * cropH)
        val blurRadius = (minOf(bw, bh) / 4).coerceAtLeast(6)
        val startMs = System.nanoTime() / 1_000_000L

        while (isActive) {
            val elapsedMs = (System.nanoTime() / 1_000_000L) - startMs
            val angle1 = -360f * ((elapsedMs % 120_000L) / 120_000f)
            val angle2 = 360f * ((elapsedMs % 90_000L) / 90_000f)
            val angle3 = 360f * ((elapsedMs % 70_000L) / 70_000f)

            drawScope.draw(density, layoutDirection, compositeCanvas, Size(bw.toFloat(), bh.toFloat())) {
                // Layer 1: 120s counter-clockwise
                withTransform({
                    translate(dx, dy)
                    rotate(angle1, pivot = Offset(maxDimF / 2f, maxDimF / 2f))
                }) {
                    drawImage(
                        image = src,
                        dstSize = IntSize(maxDim, maxDim),
                        colorFilter = satFilter,
                        filterQuality = FilterQuality.Low,
                    )
                }
                // Layer 2: 90s clockwise, shifted top-left (-0.95w, -0.7h)
                withTransform({
                    translate(dx - 0.95f * bw, dy - 0.7f * bh)
                    rotate(angle2, pivot = Offset(maxDimF / 2f, maxDimF / 2f))
                }) {
                    drawImage(
                        image = src,
                        dstSize = IntSize(maxDim, maxDim),
                        colorFilter = satFilter,
                        filterQuality = FilterQuality.Low,
                    )
                }
                // Layer 3: 70s clockwise, shifted bottom (-0.5w, +0.7h) and rotated around canvas center
                withTransform({
                    rotate(angle3, pivot = Offset(bw / 2f, bh / 2f))
                    translate(dx - 0.5f * bw, dy + 0.7f * bh)
                    rotate(angle3, pivot = Offset(maxDimF / 2f, maxDimF / 2f))
                }) {
                    drawImage(
                        image = src,
                        dstSize = IntSize(maxDim, maxDim),
                        colorFilter = satFilter,
                        filterQuality = FilterQuality.Low,
                    )
                }
            }

            // 5x5 mesh warp (L.M1..M5)
            warpedCanvas.drawVertices(meshVertices, BlendMode.Modulate, meshPaint)

            // Blur + crop 1.3x overscan border off the main thread
            val nextFrame = withContext(Dispatchers.Default) {
                warpedBmp.readPixels(pixels)
                // LyricsBackgroundLayerView.a(): hitam 50% (0x7f0600c8) lalu putih 5%
                // (0x7f0600c9) di atas komposit sebelum diblur; digabung per piksel.
                for (i in pixels.indices) {
                    val c = pixels[i]
                    val r = (((c shr 16) and 0xFF) * MOTION_OVERLAY_KEEP + MOTION_OVERLAY_LIFT)
                        .toInt().coerceIn(0, 255)
                    val g = (((c shr 8) and 0xFF) * MOTION_OVERLAY_KEEP + MOTION_OVERLAY_LIFT)
                        .toInt().coerceIn(0, 255)
                    val b = ((c and 0xFF) * MOTION_OVERLAY_KEEP + MOTION_OVERLAY_LIFT)
                        .toInt().coerceIn(0, 255)
                    pixels[i] = (c and (0xFF shl 24)) or (r shl 16) or (g shl 8) or b
                }
                repeat(FULL_BLUR_PASSES) {
                    boxBlurPass(pixels, scratch, bw, bh, blurRadius, horizontal = true)
                    boxBlurPass(scratch, pixels, bw, bh, blurRadius, horizontal = false)
                }
                for (row in 0 until cropH) {
                    System.arraycopy(pixels, (cropY + row) * bw + cropX, cropped, row * cropW, cropW)
                }
                imageBitmapOf(cropped, cropW, cropH)
            }
            frame = nextFrame
            delay(MOTION_FRAME_DELAY_MS)
        }
    }
    return frame
}

private fun rememberMotionVertices(normalized: FloatArray, width: Float, height: Float): Vertices {
    val positions = ArrayList<Offset>(36)
    val texCoords = ArrayList<Offset>(36)
    for (row in 0..5) {
        for (col in 0..5) {
            val idx = (row * 6 + col) * 2
            positions.add(Offset(normalized[idx] * width, normalized[idx + 1] * height))
            texCoords.add(Offset((col / 5f) * width, (row / 5f) * height))
        }
    }
    val indices = ArrayList<Int>(5 * 5 * 6)
    for (row in 0 until 5) {
        for (col in 0 until 5) {
            val tl = row * 6 + col
            val tr = tl + 1
            val bl = tl + 6
            val br = bl + 1
            indices.add(tl); indices.add(tr); indices.add(bl)
            indices.add(tr); indices.add(br); indices.add(bl)
        }
    }
    return Vertices(
        vertexMode = VertexMode.Triangles,
        positions = positions,
        textureCoordinates = texCoords,
        colors = List(positions.size) { Color.White },
        indices = indices,
    )
}

/** Blur cover diam yang sudah tersimpan untuk [url] (tanpa memuat apa pun), atau null. */
internal fun cachedStillBlur(url: String?): ImageBitmap? = url?.let { fullBlurCache[it] }

/**
 * Warms everything the next cover needs the moment it is on screen: its
 * player-size decode, its backdrop blur, its mesh and its palette. Called when
 * AutoMix arms the incoming track, so none of it is first computed on the
 * frame the cover changes. Call on Main, like the effects that own the
 * URL-keyed caches.
 */
suspend fun prefetchAutoMixArtwork(context: PlatformContext, imageUrl: String) {
    val loader = SingletonImageLoader.get(context)
    if (meshCache[imageUrl] == null) {
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(ART_PX))
            .size(MESH_PX)
            .forPixelAccess()
            .build()
        val bitmap = (loader.execute(request) as? SuccessResult)?.image?.toImageBitmap()
        if (bitmap != null) {
            withContext(Dispatchers.Default) { meshOf(bitmap, imageUrl.hashCode()) }
                ?.let { meshCache[imageUrl] = it }
        }
    }
    if (fullBlurCache[imageUrl] == null) {
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(ART_PX))
            .size(FULL_BLUR_SOURCE_PX)
            .forPixelAccess()
            .build()
        val bitmap = (loader.execute(request) as? SuccessResult)?.image?.toImageBitmap()
        if (bitmap != null) {
            fullBlurCache[imageUrl] = withContext(Dispatchers.Default) { bitmap.boxBlurred(FULL_BLUR_PASSES) }
        }
    }
    prefetchArtworkPalette(context, imageUrl)
    // Same request as the player's own cover, so the sleeve finds it in memory.
    loader.execute(
        ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(ART_PX))
            .size(ART_PX)
            .memoryCacheKeyExtra(PLAYER_ART_MEMORY_CACHE_KEY_EXTRA, ART_PX.toString())
            .crossfade(false)
            .build(),
    )
}

/**
 * The phone and tablet player's backdrop — main player, lyrics and queue alike,
 * unless the legacy mesh is switched on: one copy of the cover cropped across
 * the complete bounds and blurred in place, with the artwork above feathering
 * its own bottom edge into it.
 *
 * The blur is baked into [image] (see [rememberFullArtworkBlurImage]), so this
 * is a plain image draw: nothing here re-blurs while the player moves or a
 * clip plays over it. A new cover crossfades in over the last one.
 *
 * It looks the same in all three states and reads nothing that moves, so moving
 * between them never redraws it: only what sits on top of it changes.
 */
@Composable
fun FullArtworkBlurBackdrop(
    image: ImageBitmap?,
    modifier: Modifier = Modifier,
    /**
     * Unblurred artwork for Apple Music's moving 3-layer swirl when no live
     * canvas frame is driving the backdrop.
     */
    motionSource: ImageBitmap? = null,
    /**
     * Blur cover yang sedang dipudarkan. Selama ada, ia tetap tergambar di
     * bawah [image] dan [image] masuk mengikuti [progress], jadi blur bawah
     * berganti dengan jam yang sama dengan cover di atasnya.
     */
    outgoing: ImageBitmap? = null,
    /** 0 = hanya [outgoing], 1 = hanya [image]. Dibaca di fase gambar. */
    progress: () -> Float = { 1f },
    /**
     * Where the sharp full-bleed banner ends, in this backdrop's pixels; 0 for none.
     * With a seam, the blur is cropped exactly as the banner crops the sleeve and its
     * bottom rows carry on below the seam, so the banner dissolves into its own
     * out-of-focus continuation instead of a differently cropped picture. Read in the
     * draw phase.
     */
    seam: () -> Float = { 0f },
    /**
     * Blur dari frame klip lama yang tetap digambar di atas [outgoing] lalu memudar
     * bersama klipnya, supaya peralihan dari blur klip ke blur cover diam tidak melompat.
     */
    clipOverlay: ImageBitmap? = null,
    /** Opasitas [clipOverlay], dibaca di fase gambar. */
    clipOverlayAlpha: () -> Float = { 0f },
    appleMusicStyle: Boolean = false,
    /**
     * Blur cover (still atau frame klip) tanpa swirl, dipakai lapisan L0 Apple Music
     * di bawah banner. Null = lapisan tidak dipakai.
     */
    coverBlur: ImageBitmap? = null,
    /** Tepi bawah banner cover dalam piksel backdrop. Dibaca di fase gambar. */
    coverBottom: () -> Float = { 0f },
    /** 0..1, opasitas lapisan L0. Dibaca di fase gambar. */
    coverEdgeAlpha: () -> Float = { 0f },
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val motionFrame = rememberAppleMusicMotionFrame(
        source = if (appleMusicStyle) motionSource else null,
        viewWidthPx = viewSize.width,
        viewHeightPx = viewSize.height,
    )
    val activeImage = motionFrame ?: image

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FallbackBackdrop)
            .onSizeChanged { viewSize = it },
    ) {
        if (outgoing != null) {
            val outgoingPainter = remember(outgoing, seam, appleMusicStyle) {
                SeamAlignedBlurPainter(outgoing, seam, highQuality = appleMusicStyle)
            }
            Image(
                painter = outgoingPainter,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (clipOverlay != null) {
            val overlayPainter = remember(clipOverlay, seam, appleMusicStyle) {
                SeamAlignedBlurPainter(clipOverlay, seam, highQuality = appleMusicStyle)
            }
            Image(
                painter = overlayPainter,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = clipOverlayAlpha().coerceIn(0f, 1f) },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (outgoing != null) progress().coerceIn(0f, 1f) else 1f
                },
        ) {
            // Blur baru yang baru selesai di tengah dissolve ikut dilebur di sini,
            // bukan ditukar mendadak di atas lapisan yang sedang naik.
            // The new blur is laid over the last one at rising alpha while the last
            // one stays opaque beneath. A Crossfade fades both out and in together, so
            // midway neither fully covers the dark backdrop and every refresh dipped
            // the light: a dark pulse each second while a clip plays.
            var base by remember { mutableStateOf(activeImage) }
            var incoming by remember { mutableStateOf<ImageBitmap?>(null) }
            val incomingAlpha = remember { Animatable(0f) }
            val lastChangeNs = remember { longArrayOf(0L) }
            val outgoingNow by rememberUpdatedState(outgoing)
            LaunchedEffect(activeImage) {
                val next = activeImage ?: return@LaunchedEffect
                if (next === base || next === incoming) return@LaunchedEffect
                // Dissolve baru mulai: blur tujuan langsung dipasang, karena alpha
                // lapisan ini sudah mengikuti progres mix (warna berubah merata).
                if (outgoingNow != null && progress() < 0.08f) {
                    base = next
                    incoming = null
                    return@LaunchedEffect
                }
                val now = System.nanoTime()
                val firstChange = lastChangeNs[0] == 0L
                val gapMs = (now - lastChangeNs[0]) / 1_000_000L
                lastChangeNs[0] = now
                if (base == null) {
                    base = next
                    return@LaunchedEffect
                }
                if (motionFrame != null && next === motionFrame && (firstChange || gapMs < LIVE_BLUR_GAP_MS)) {
                    // Continuous ~24fps Apple Music swirl: swap directly without per-frame tween overhead.
                    base = next
                    incoming = null
                    return@LaunchedEffect
                }
                incoming?.let { base = it }
                incoming = next
                incomingAlpha.snapTo(0f)
                // Frames of a playing clip arrive several times a second: each
                // one fades in over just under the gap before the next, linearly,
                // so the blur keeps moving instead of easing in and stopping per
                // frame. A track change or a stray refresh keeps the slow ease.
                val spec = if (gapMs < LIVE_BLUR_GAP_MS) {
                    tween<Float>((gapMs * 0.9f).toInt().coerceIn(LIVE_FADE_MIN_MS, 700), easing = LinearEasing)
                } else {
                    tween<Float>(700, easing = FastOutSlowInEasing)
                }
                incomingAlpha.animateTo(1f, spec)
                base = next
                incoming = null
            }
            base?.let { bitmap ->
                val painter = remember(bitmap, seam, appleMusicStyle) {
                    SeamAlignedBlurPainter(bitmap, seam, highQuality = appleMusicStyle)
                }
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            incoming?.let { bitmap ->
                val painter = remember(bitmap, seam, appleMusicStyle) {
                    SeamAlignedBlurPainter(bitmap, seam, highQuality = appleMusicStyle)
                }
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = incomingAlpha.value },
                )
            }
        }

        // Apple Music L0: blur cover menyambung dari tepi bawah banner (main player saja).
        if (appleMusicStyle && coverBlur != null) {
            AppleMusicCoverEdge(
                image = coverBlur,
                bottom = coverBottom,
                visibility = coverEdgeAlpha,
            )
        }

        // Everything on this is white: the lyrics, the queue and the main
        // player's controls. Preserve the cover's colour and layout, but keep
        // bright sleeves from lowering contrast.
        Canvas(Modifier.fillMaxSize()) {
            val seamY = seam().coerceIn(0f, size.height)
            if (seamY > 1f && seamY < size.height - 1f) {
                // Clear around the seam so the sharp banner dissolves into an
                // undarkened blur; the shade only deepens below it.
                val f = seamY / size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0f),
                        f * 0.6f to Color.Black.copy(alpha = 0f),
                        f to Color.Black.copy(alpha = 0.10f),
                        (f + 1f) / 2f to Color.Black.copy(alpha = 0.28f),
                        1f to Color.Black.copy(alpha = 0.44f),
                    ),
                )
            } else {
                if (appleMusicStyle) {
                    // Apple tidak memberi scrim di atas swirl lirik/queue; scrim ini hanya
                    // ikut main player (lapisan L0) dan memudar bersamanya.
                    drawRect(brush = AppleMusicArtworkScrim, alpha = coverEdgeAlpha().coerceIn(0f, 1f))
                } else {
                    drawRect(brush = FullArtworkScrim)
                }
            }
        }
    }
}

/**
 * The mesh for the artwork at [imageUrl], or null until one has been read.
 *
 * [canvasFrame] — a frame grabbed off a playing motion cover — takes over when
 * one arrives, for the reason [rememberArtworkColors] describes: a clip is
 * frequently graded nothing like the still sleeve it replaces. A caller that
 * keeps sending fresh ones gets a backdrop that follows the clip; see
 * [CanvasArtworkPlayer]'s `frameCapturePx` for what one of them costs.
 */
@Composable
fun rememberArtworkMesh(
    imageUrl: String?,
    canvasFrame: ImageBitmap? = null,
    /**
     * The artwork size to read, which should be the one the caller already has
     * on screen. Nothing here survives being averaged into thirty-six cells, so
     * resolution buys nothing and a shared disk-cache entry buys everything —
     * ask for a size no one is showing and the backdrop sits flat until a
     * second copy of the same cover comes over the wire.
     */
    artPx: Int = CARD_ART_PX,
): ArtworkMesh? {
    val context = LocalPlatformContext.current
    // The last mesh that was on screen, whatever it was read from. A cover
    // the cache has never seen decodes *over* this instead of blanking the
    // backdrop to nothing for the beat the decode takes — which is the
    // flicker a version switch showed every time its cut arrived carrying
    // its own thumbnail. Wrong colour for one decode is the trade; absent
    // colour was the flicker.
    val heldMesh = remember { mutableStateOf<ArtworkMesh?>(null) }
    // Seeded from the cache so a cover that has been seen before is on colour
    // in its first frame, with nothing to fade in from — and from
    // [heldMesh] otherwise, carried over for the reason above.
    var mesh by remember(imageUrl) {
        mutableStateOf(imageUrl?.let(meshCache::get) ?: heldMesh.value)
    }
    // What the mesh on screen was actually read from: null while it is a
    // carry-over from the previous cover. Without this the guard below would
    // read the carried mesh as this cover's own answer and never decode the
    // new one.
    var meshUrl by remember(imageUrl) {
        mutableStateOf(if (imageUrl != null && meshCache.get(imageUrl) != null) imageUrl else null)
    }
    LaunchedEffect(mesh) { heldMesh.value = mesh }

    LaunchedEffect(imageUrl, artPx) {
        if (imageUrl == null || meshUrl == imageUrl) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(artPx))
            .size(MESH_PX)
            .forPixelAccess() // the sleeve has to be read back pixel by pixel
            .build()
        // Tried more than once, because this effect is keyed on the artwork and
        // nothing else: a read that fails is not retried by Coil and cannot be
        // re-triggered from here, so one dropped connection used to leave the
        // backdrop flat — no colour behind the player at all — until the track
        // changed. The cover on top of it has the same guard for the same
        // reason; see [NowPlayingScreen]'s artAttempt.
        repeat(MESH_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(MESH_RETRY_DELAY_MS)
            val result = SingletonImageLoader.get(context).execute(request)
            val bitmap = (result as? SuccessResult)?.image?.toImageBitmap()
            if (bitmap != null) {
                val found = withContext(Dispatchers.Default) { meshOf(bitmap, imageUrl.hashCode()) }
                if (found != null) {
                    meshCache[imageUrl] = found
                    mesh = found
                }
                // A cover that decoded but had no mesh in it — see [meshOf] —
                // is an answer, not a failure. Asking again gets the same one.
                meshUrl = imageUrl
                return@LaunchedEffect
            }
        }
    }

    LaunchedEffect(canvasFrame) {
        val frame = canvasFrame ?: return@LaunchedEffect
        // Reject frames that are too dark or uniform — they are almost always
        // the first read after a surface recreation, before ExoPlayer has
        // decoded real content.  A frame whose mean luminance is below this
        // threshold is discarded; the last valid mesh is kept instead.
        if (isLikelyBlackFrame(frame)) return@LaunchedEffect
        mesh = withContext(Dispatchers.Default) { meshOf(frame, imageUrl?.hashCode() ?: 0) } ?: mesh
        meshUrl = imageUrl
    }
    return mesh
}

/**
 * The player's backdrop: [mesh] hung from where the artwork stops, and stretched
 * over everything below it.
 *
 * The mesh is anchored rather than centred. Its first row is the sleeve's own
 * bottom edge and it is drawn starting at [seam], so the colour immediately
 * under the artwork is the colour the artwork ended on and there is no join to
 * hide. Above [seam] that first row is simply held — that stretch is behind the
 * artwork, and holding it means the backdrop is continuous everywhere rather
 * than only below the sleeve.
 *
 * ### What this costs
 *
 * A full-screen [blur] is a `RenderEffect` over every pixel on screen, and it
 * is re-applied on every frame the backdrop is redrawn — so the bill is set by
 * how much of the time something is moving.
 *
 * A still sleeve is the cheap case and the usual one: the backdrop is drawn
 * once when the track changes and is then only composited, and the crossfade
 * costs its [MESH_FADE_MS] once per skip. A playing clip is the same case
 * repeated — one fade every few seconds, with the screen still in between; see
 * `MESH_REFRESH_MS` in `NowPlayingScreen` for the cadence.
 *
 * Each of those frames is made as cheap as it can be rather than merely rare.
 * The mesh is smoothed on the CPU before it is ever uploaded (see [MESH_TEX]),
 * so the blur is polish rather than the thing making the gradient smooth and
 * can stay narrow; and a fade frame redraws two stretched 32-texel quads and
 * nothing else — no decode, no readback, no sampling, all of which happen once
 * per read and off the main thread.
 *
 * The old backdrop paid a 60Hz blur permanently, for blobs orbiting behind a
 * screen nobody was looking at; see [MeshGradientBackground]'s note. This pays
 * it in bursts, and only while a clip is actually on screen and playing.
 */
@Composable
fun ArtworkMeshBackdrop(
    mesh: ArtworkMesh?,
    modifier: Modifier = Modifier,
    /**
     * How far down the surface the artwork's bottom edge sits. Zero for a
     * surface with no artwork over it, which puts the whole mesh on screen.
     */
    seam: Dp = 0.dp,
    /** What the surface is before any artwork has been read. */
    fallback: Color = FallbackBackdrop,
    /**
     * How far the mesh is smeared.
     *
     * Narrow on purpose, and not what makes the backdrop smooth: the grid is
     * already interpolated to [MESH_TEX] on the CPU with a curve that flattens
     * at every control point, so there are no creases left for this to remove.
     * It is here to take the last of the edge off, and a wider one would only
     * cost milliseconds — which matters, because a clip on screen asks for it
     * several times a second.
     */
    blurRadius: Dp = 32.dp,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // RenderEffect only; below API 31 `blur` is a no-op. It is not missed here —
    // the CPU-side interpolation is what carries the smoothness.
    val canBlur = !reduceDynamicBlur && renderEffectBlurSupported

    // The mesh on screen, and the one fading in over it. Two states rather than
    // one animated value because what crossfades here is a pair of bitmaps, not
    // a pair of colours: the outgoing one has to stay drawable until the fade
    // has finished with it.
    var shown by remember { mutableStateOf(mesh) }
    var incoming by remember { mutableStateOf<ArtworkMesh?>(null) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(mesh) {
        val next = mesh ?: return@LaunchedEffect
        // A change arriving mid-fade. Whatever was fading in has been on screen
        // for a while and is what the new one should fade *from*; leaving it in
        // [incoming] would restart the fade from the mesh before it, and a clip
        // sending frames faster than the fade runs would never settle at all.
        incoming?.let { shown = it }
        incoming = null
        val current = shown
        if (next === current) return@LaunchedEffect

        // Nothing to fade *from* on the first read, and nothing to fade at all
        // when the user has asked for less motion.
        if (current == null || reduceAnimation) {
            shown = next
            return@LaunchedEffect
        }
        incoming = next
        fade.snapTo(0f)
        fade.animateTo(1f, tween(MESH_FADE_MS, easing = FastOutSlowInEasing))
        shown = next
        incoming = null
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            // Outside the blur, so it is a flat opaque floor rather than
            // something the blur can thin out. The player is a sheet with the
            // app's own pages behind it and every pixel here has to be opaque:
            // an earlier pass blurred with `BlurredEdgeTreatment.Unbounded`,
            // whose decal tiling fades alpha inwards from each edge over the
            // whole blur radius, and the library showed through down both sides
            // and along the bottom. The default treatment clamps instead, which
            // cannot lose alpha — this is only here so nothing downstream can
            // reintroduce the bug.
            .background(fallback)
            .then(if (canBlur) Modifier.blur(blurRadius) else Modifier),
    ) {
        val seamY = seam.toPx().coerceIn(0f, size.height)
        shown?.let { drawMesh(it, seamY, alpha = 1f) }
        // Read here rather than in composition: an Animatable read inside a
        // draw lambda invalidates the drawing and leaves composition out of it.
        incoming?.let { drawMesh(it, seamY, alpha = fade.value) }

        // Enough of a scrim to keep white text off a bright sleeve, and no
        // more. The old backdrop needed a heavier one because it lightened
        // every colour it drew to a fixed band; these are the sleeve's own,
        // and a sleeve that ends dark should leave a dark screen.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.06f),
                    Color.Black.copy(alpha = 0.30f),
                ),
            ),
        )
    }
}

/**
 * Paints [mesh] over the whole surface: the grid from [seamY] down, and its
 * first row held from there up. Two draws of one small texture, both stretched
 * by the sampler.
 */
private fun DrawScope.drawMesh(mesh: ArtworkMesh, seamY: Float, alpha: Float) {
    if (alpha <= 0.001f) return
    val image = mesh.image
    val width = size.width.roundToInt()

    // Above the seam: the sleeve's bottom edge, held. Skipped when the seam is
    // at the very top, where there is no such stretch to fill.
    if (seamY > 0.5f) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, 1),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(width, seamY.roundToInt()),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }

    // From the seam down: the mesh itself, stretched over whatever is left.
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(0, seamY.roundToInt()),
        dstSize = IntSize(width, (size.height - seamY).roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Low,
    )
}

/**
 * The blurred cover laid out the way the full-bleed banner lays out the sharp one.
 *
 * Above [seam] it is a centre crop to the banner's own width and height, so each
 * blurred pixel sits right behind the sharp pixel it was made from. Below, the
 * cover's last rows are stretched down to the foot, which carries the colours the
 * banner ended on instead of jumping to another part of the picture. With no seam
 * (0) it is the plain centre crop over the whole bounds, as before.
 */
private class SeamAlignedBlurPainter(
    private val image: ImageBitmap,
    private val seam: () -> Float,
    private val highQuality: Boolean = false,
) : androidx.compose.ui.graphics.painter.Painter() {
    private val bottomEdgeColor: Color by lazy {
        if (!highQuality) Color.Transparent else sampleBottomEdgeColor(image)
    }

    override val intrinsicSize: androidx.compose.ui.geometry.Size =
        androidx.compose.ui.geometry.Size.Unspecified

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || image.width <= 0 || image.height <= 0) return
        val seamY = seam().coerceIn(0f, h)
        val coverH = if (seamY > 1f) seamY else h
        val scale = maxOf(w / image.width, coverH / image.height)
        val srcW = (w / scale).roundToInt().coerceIn(1, image.width)
        val srcH = (coverH / scale).roundToInt().coerceIn(1, image.height)
        val srcX = (image.width - srcW) / 2
        val srcY = (image.height - srcH) / 2
        drawImage(
            image = image,
            srcOffset = IntOffset(srcX, srcY),
            srcSize = IntSize(srcW, srcH),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(w.roundToInt(), coverH.roundToInt().coerceAtLeast(1)),
            filterQuality = if (highQuality) FilterQuality.High else FilterQuality.Low,
        )
        // L0 Apple Music (busur + gradien tepi) kini ada di AppleMusicCoverEdge, khusus main
        // player. Lirik dan queue memakai swirl LyricsBackgroundLayerView apa adanya.
        if (seamY > 1f && seamY < h - 1f) {
            // Only the last row or two: the colour below the seam has to be the colour
            // the cover ended on, or the join shows as a line across the screen.
            val band = (srcH * 0.012f).roundToInt().coerceIn(1, srcH)
            drawImage(
                image = image,
                srcOffset = IntOffset(srcX, srcY + srcH - band),
                srcSize = IntSize(srcW, band),
                dstOffset = IntOffset(0, seamY.roundToInt()),
                dstSize = IntSize(w.roundToInt(), (h - seamY).roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.Low,
            )
            // Mirror: the blurred cover is reflected across the seam, so the area
            // below it continues the picture instead of a stretched colour band.
            // Still the same live-blurred bitmap, so it follows the clip.
            val mirrorH = minOf(h - seamY, coverH)
            val mirrorSrcH = (mirrorH / scale).roundToInt().coerceIn(1, srcH)
            clipRect(top = seamY) {
                withTransform({ scale(1f, -1f, Offset(0f, seamY)) }) {
                    drawImage(
                        image = image,
                        srcOffset = IntOffset(srcX, srcY + srcH - mirrorSrcH),
                        srcSize = IntSize(srcW, mirrorSrcH),
                        dstOffset = IntOffset(0, (seamY - mirrorH).roundToInt()),
                        dstSize = IntSize(w.roundToInt(), mirrorH.roundToInt().coerceAtLeast(1)),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }
    }
}

/** Penghubung state dari NowPlayingScreen ke lapisan L0; dibaca di fase gambar. */
internal class AppleCoverEdgeLink {
    var bottom: () -> Float = { 0f }
    var visibility: () -> Float = { 0f }
}

/**
 * Port `com.apple.android.music.player.L0` (+ `L0$b`, `L0$c`): cover memudar ke blur
 * dirinya sendiri, lalu ke warna rata-rata tepi bawah di belakang kontrol.
 * Ganti blur cover dengan crossfade sendiri supaya ikut berganti saat lagu/frame berubah.
 */
@Composable
private fun AppleMusicCoverEdge(
    image: ImageBitmap,
    bottom: () -> Float,
    visibility: () -> Float,
) {
    var base by remember { mutableStateOf(image) }
    var incoming by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(0f) }
    val lastChangeNs = remember { longArrayOf(0L) }
    LaunchedEffect(image) {
        if (image === base || image === incoming) return@LaunchedEffect
        val now = System.nanoTime()
        val gapMs = if (lastChangeNs[0] == 0L) Long.MAX_VALUE else (now - lastChangeNs[0]) / 1_000_000L
        lastChangeNs[0] = now
        incoming?.let { base = it }
        incoming = image
        fade.snapTo(0f)
        // Frame klip datang beberapa kali per detik: fade linear sedikit lebih pendek dari
        // jarak antar frame supaya blur terus bergerak. Ganti lagu/cover memakai fade lambat.
        val spec = if (gapMs < LIVE_BLUR_GAP_MS) {
            tween<Float>((gapMs * 0.9f).toInt().coerceIn(LIVE_FADE_MIN_MS, 700), easing = LinearEasing)
        } else {
            tween<Float>(700, easing = FastOutSlowInEasing)
        }
        fade.animateTo(1f, spec)
        base = image
        incoming = null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = visibility().coerceIn(0f, 1f) },
    ) {
        val basePainter = remember(base) { AppleMusicCoverEdgePainter(base, bottom) }
        Image(
            painter = basePainter,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        incoming?.let { next ->
            val nextPainter = remember(next) { AppleMusicCoverEdgePainter(next, bottom) }
            Image(
                painter = nextPainter,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade.value },
            )
        }
    }
}

private class L0Strip(val bitmap: ImageBitmap, val color: Color)

/** Overlay L0.a Apple Music: hitam #59000000 lalu putih #0affffff. 0.65 * 0.96; 255 * 0.04. */
private const val L0_OVERLAY_KEEP = 0.624f
private const val L0_OVERLAY_LIFT = 10.2f

/** Radius box blur strip L0 terhadap lebar/tinggi strip; setara Toolkit.a(radius 25) pada bitmap W/80 x H/16. */
private const val L0_STRIP_BLUR_X = 0.45f
private const val L0_STRIP_BLUR_Y = 0.5f

/**
 * Tinggi awan blur L0 di atas tepi bawah banner (dp). Apple: view motion_blur mulai 150dp di atas
 * tepi bawah video; di sini dibuat lebih tinggi supaya seluruh pita pudar klip Zenith (termasuk
 * lekuk V di sisi) selalu berada di atas awan, bukan di atas blur cover yang terang.
 */
private const val APPLE_L0_CLOUD_SPAN_DP = 300f

/** Bagian atas awan yang naik dari transparan ke solid, sebagai porsi [APPLE_L0_CLOUD_SPAN_DP]. */
private const val APPLE_L0_CLOUD_RAMP = 0.4f

/**
 * Port L0.a: strip 1/8 bawah frame, diberi overlay gelap, diblur lebar (Apple: di-downscale
 * 16x lalu radius 25), lalu warna dasar = rata-rata strip yang sudah gelap itu.
 */
private fun buildL0Strip(image: ImageBitmap): L0Strip {
    val w = image.width
    val h = image.height
    if (w < 1 || h < 2) return L0Strip(image, FallbackBackdrop)
    val stripH = (h / 8).coerceIn(2, h)
    val all = image.argbPixels()
    val src = IntArray(w * stripH)
    System.arraycopy(all, (h - stripH) * w, src, 0, w * stripH)
    for (i in src.indices) {
        val c = src[i]
        val r = (((c shr 16) and 0xFF) * L0_OVERLAY_KEEP + L0_OVERLAY_LIFT).toInt().coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * L0_OVERLAY_KEEP + L0_OVERLAY_LIFT).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * L0_OVERLAY_KEEP + L0_OVERLAY_LIFT).toInt().coerceIn(0, 255)
        src[i] = argb(r, g, b)
    }
    val tmp = IntArray(src.size)
    // Apple: bitmap W/80 x H/16 diblur Toolkit radius 25 (sigma = 0.4 * 25 + 0.6 = 10.6 px),
    // yaitu sigma ~0.76 lebar dan ~0.59 tinggi bitmap. Box 3 lintasan dengan radius ~0.45 lebar
    // menyisakan sebaran warna kiri-kanan yang sama, jadi blur tidak belang seperti sebelumnya.
    val horizontalRadius = (w * L0_STRIP_BLUR_X).roundToInt().coerceAtLeast(1)
    val verticalRadius = (stripH * L0_STRIP_BLUR_Y).roundToInt().coerceAtLeast(1)
    repeat(3) {
        boxBlurPass(src, tmp, w, stripH, horizontalRadius, horizontal = true)
        boxBlurPass(tmp, src, w, stripH, verticalRadius, horizontal = false)
    }
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    // Apple merata-ratakan seluruh strip (resize 2x2), bukan hanya separuh bawah.
    for (y in 0 until stripH) {
        for (x in 0 until w) {
            val c = src[y * w + x]
            rSum += (c shr 16) and 0xFF
            gSum += (c shr 8) and 0xFF
            bSum += c and 0xFF
            count++
        }
    }
    val color = if (count == 0L) {
        FallbackBackdrop
    } else {
        Color((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }
    return L0Strip(imageBitmapOf(src, w, stripH), color)
}

private class AppleMusicCoverEdgePainter(
    private val image: ImageBitmap,
    private val coverBottom: () -> Float,
) : androidx.compose.ui.graphics.painter.Painter() {
    private val strip: L0Strip by lazy { buildL0Strip(image) }

    override val intrinsicSize: Size = Size.Unspecified

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || image.width <= 0 || image.height <= 0) return
        val bottom = coverBottom().coerceIn(0f, h)
        if (bottom < 1f) return

        // Di atas tepi bawah banner: blur di-crop persis seperti banner meng-crop cover,
        // jadi tiap piksel blur tepat di belakang piksel cover asalnya.
        val scale = maxOf(w / image.width, bottom / image.height)
        val srcW = (w / scale).roundToInt().coerceIn(1, image.width)
        val srcH = (bottom / scale).roundToInt().coerceIn(1, image.height)
        val srcX = (image.width - srcW) / 2
        val srcY = (image.height - srcH) / 2
        val dstW = w.roundToInt().coerceAtLeast(1)
        val bottomPx = bottom.roundToInt().coerceAtLeast(1)
        drawImage(
            image = image,
            srcOffset = IntOffset(srcX, srcY),
            srcSize = IntSize(srcW, srcH),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(dstW, bottomPx),
            filterQuality = FilterQuality.High,
        )
        if (bottom >= h - 1f) return

        val below = h - bottom
        val l0 = strip

        // L0$b (motion_blur): di layout Apple view ini mulai 150dp di atas tepi bawah video dan
        // DIBALIK (scaleY = -1). Baris paling bawah video jatuh tepat di tepi atas lapisan lalu
        // dicerminkan ke bawah, jadi blur menyambung langsung dengan klip. Pemudaran berbentuk
        // busur dikerjakan mask klip itu sendiri; di sini lapisan solid dari cloudTop ke bawah,
        // lebar 1.25x. Sebelumnya lapisan ini tidak dibalik dan dimulai di bawah pita pudar,
        // sehingga klip larut ke blur cover yang terang (kabut), bukan ke strip gelap.
        val cloudSpan = APPLE_L0_CLOUD_SPAN_DP.dp.toPx()
        val cloudTop = (bottom - cloudSpan).coerceAtLeast(0f)
        val cloudTopPx = cloudTop.roundToInt()
        val cloudRamp = (cloudSpan * APPLE_L0_CLOUD_RAMP).coerceAtLeast(1f)
        drawIntoCanvas { canvas ->
            canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, w, h), Paint())
            withTransform({ scale(1f, -1f, Offset(w / 2f, (cloudTop + h) / 2f)) }) {
                drawImage(
                    image = l0.bitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(l0.bitmap.width, l0.bitmap.height),
                    dstOffset = IntOffset((-0.125f * w).roundToInt(), cloudTopPx),
                    dstSize = IntSize(
                        (w * 1.25f).roundToInt().coerceAtLeast(1),
                        (h.roundToInt() - cloudTopPx).coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.High,
                )
            }
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color.Black,
                    startY = cloudTop,
                    endY = cloudTop + cloudRamp,
                ),
                blendMode = BlendMode.DstIn,
            )
            canvas.restore()
        }

        // L0$c: gradien [0, 0.7, 0.9, 1] pada 0.4 tinggi area, ke warna rata-rata strip gelap.
        val edge = l0.color
        drawRect(
            brush = Brush.verticalGradient(
                0f to edge.copy(alpha = 0f),
                0.7f to edge.copy(alpha = 0.80f),
                0.9f to edge.copy(alpha = 0.95f),
                1f to edge,
                startY = bottom,
                endY = bottom + below * 0.4f,
            ),
            topLeft = Offset(0f, bottom),
            size = Size(w, below),
        )
    }
}

/** The shade over the blurred cover, deepening toward the controls at the foot. */
private val FullArtworkScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.16f),
    0.55f to Color.Black.copy(alpha = 0.28f),
    1f to Color.Black.copy(alpha = 0.44f),
)

private val AppleMusicArtworkScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    0.45f to Color.Black.copy(alpha = 0.04f),
    0.75f to Color.Black.copy(alpha = 0.12f),
    1f to Color.Black.copy(alpha = 0.20f),
)

/** Drawn only until an artwork has been read — never a colour anyone chose. */
private val FallbackBackdrop = Color(0xFF121212)

/** A screen cannot recover detail discarded here; small is the performance feature. */
private const val FULL_BLUR_SOURCE_PX = 128

/** Image changes closer together than this are a live clip's frames, not a new track. */
private const val LIVE_BLUR_GAP_MS = 1_000L

/** The shortest fade between two live frames. */
private const val LIVE_FADE_MIN_MS = 80
private const val FULL_BLUR_PASSES = 3

/** Apple Music `LyricsBackgroundLayerView` motion blur constants. */
private const val MOTION_OVERSCAN = 1.3f
private const val MOTION_DOWNSCALE = 20f
private const val MOTION_SATURATION = 2.5f
private const val MOTION_FRAME_DELAY_MS = 42L

/**
 * Overlay Apple Music (mode gelap): hitam #80000000 lalu putih #0dffffff.
 * (1 - 0.5) * (1 - 0.05) = 0.475; 255 * 0.05 = 12.75.
 */
private const val MOTION_OVERLAY_KEEP = 0.475f
private const val MOTION_OVERLAY_LIFT = 12.75f

private val APPLE_MOTION_MESHES = arrayOf(
    floatArrayOf(
        0.0f, 0.0f, 0.2f, 0.0f, 0.4f, 0.0f, 0.6f, 0.0f, 0.8f, 0.0f, 1.0f, 0.0f,
        0.0f, 0.2f, -0.0933f, 0.4f, 0.4f, 0.2f, 0.6f, 0.2f, 0.3653f, 0.1335f, 1.0f, 0.2f,
        0.0f, 0.4f, 0.4232f, 0.359f, 0.3429f, 0.5349f, 0.6f, 0.4f, 0.832f, 0.4148f, 1.0f, 0.4f,
        0.0f, 0.6f, 0.2f, 0.6f, 0.2293f, 0.7775f, 0.7829f, 0.5595f, 0.6514f, 0.7302f, 1.0f, 0.6f,
        0.0f, 0.8f, 0.2f, 0.8f, 0.28f, 0.9195f, 0.4773f, 0.8f, 0.8f, 0.8f, 1.0f, 0.8f,
        0.0f, 1.0f, 0.6514f, 1.1073f, 0.4f, 1.0f, 1.0f, 1.0317f, 1.0f, 1.1302f, 1.0f, 1.0f,
    ),
    floatArrayOf(
        0.0f, 0.0f, 0.2f, 0.0f, 0.4f, 0.0f, 0.6f, 0.0f, 0.8f, 0.0f, 1.0f, 0.0f,
        0.0f, 0.2f, 0.3265f, 0.3839f, 0.4f, 0.2f, 0.462f, 0.3424f, 0.683f, 0.2797f, 1.0f, 0.2f,
        0.0f, 0.4f, 0.2f, 0.4f, 0.4f, 0.4f, 0.6f, 0.4903f, 0.6574f, 0.4903f, 1.1357f, 0.4f,
        -0.1173f, 0.4597f, 0.3771f, 0.4384f, 0.6415f, 0.5947f, 0.8254f, 0.6935f, 0.9334f, 0.5862f, 1.0f, 0.6f,
        -0.0437f, 0.6533f, 0.2f, 0.6618f, 0.683f, 0.7362f, 0.8139f, 0.833f, 0.9104f, 0.8085f, 1.0f, 0.8f,
        0.0f, 1.0f, 0.2f, 1.0f, 0.4f, 1.0f, 0.6f, 1.0f, 0.8f, 1.0f, 1.0f, 1.0f,
    ),
    floatArrayOf(
        0.0f, 0.0f, 0.2f, 0.0f, 0.4f, 0.0f, 0.7465f, -0.0935f, 0.9702f, -0.0872f, 1.5935f, -0.0308f,
        -0.1675f, 0.2878f, 0.7185f, 0.3087f, 0.5952f, 0.0728f, 0.7823f, 0.0815f, 0.9318f, 0.301f, 1.1369f, 0.3756f,
        0.0f, 0.4f, 0.3295f, 0.4607f, 0.7823f, 0.3087f, 0.7465f, 0.365f, 0.9514f, 0.4305f, 1.1514f, 0.4424f,
        0.0f, 0.6f, 0.2f, 0.6f, 0.3295f, 0.4424f, 0.5703f, 0.5f, 0.7887f, 0.4847f, 1.0f, 0.6f,
        0.0f, 0.8f, 0.2414f, 0.7926f, 0.0418f, 0.7303f, 0.5952f, 0.4688f, 0.9433f, 0.6929f, 1.0f, 0.8f,
        0.0f, 1.0f, 0.2f, 1.0f, 0.4f, 1.0f, 0.6f, 1.0f, 0.8f, 1.0f, 1.0f, 1.0f,
    ),
    floatArrayOf(
        -0.1739f, -0.0461f, 0.0712f, -0.0699f, 0.4773f, -0.0551f, 0.5871f, -0.0342f, 0.8f, 0.0f, 1.0f, 0.0f,
        -0.1192f, 0.0943f, 0.1034f, 0.0661f, 0.3712f, 0.1801f, 0.6161f, 0.2997f, 0.8f, 0.2f, 1.0f, 0.2f,
        -0.2158f, 0.2997f, 0.1034f, 0.1515f, 0.3712f, 0.2244f, 0.6676f, 0.3435f, 0.8f, 0.3911f, 1.2928f, 0.4824f,
        0.0f, 0.6f, 0.4225f, 0.5539f, 0.8283f, 0.5345f, 0.6676f, 0.4601f, 0.9739f, 0.4542f, 1.4767f, 0.5345f,
        0.0f, 0.8f, 0.2f, 0.8f, 0.6512f, 0.8179f, 0.6f, 0.8f, 1.2928f, 0.7271f, 1.6892f, 0.9235f,
        0.0f, 1.0f, 0.2f, 1.0f, 0.4f, 1.0f, 0.6f, 1.0f, 0.8f, 1.0f, 1.0f, 1.0f,
    ),
    floatArrayOf(
        -0.2351f, -0.0967f, 0.2135f, -0.1414f, 0.9221f, -0.0908f, 0.9221f, -0.0685f, 1.3027f, 0.0253f, 1.2351f, 0.1786f,
        -0.3768f, 0.1851f, 0.2f, 0.2f, 0.6615f, 0.3146f, 0.9543f, 0.0f, 0.6969f, 0.1911f, 1.0f, 0.2f,
        0.0f, 0.4f, 0.2f, 0.4f, 0.0776f, 0.2318f, 0.6f, 0.4f, 0.6615f, 0.3851f, 1.0f, 0.4f,
        0.0f, 0.6f, 0.1291f, 0.6f, 0.4f, 0.6f, 0.4f, 0.4304f, 0.4264f, 0.5792f, 1.2029f, 0.8188f,
        -0.1192f, 1.0f, 0.6f, 0.8f, 0.4264f, 0.8104f, 0.6f, 0.8f, 0.8f, 0.8f, 1.0f, 0.8f,
        0.0f, 1.0f, 0.0776f, 1.0283f, 0.4f, 1.0f, 0.6f, 1.0f, 0.8f, 1.0f, 1.1868f, 1.0283f,
    ),
)

private val fullRawArtCache = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 8
}
private fun sampleBottomEdgeColor(image: ImageBitmap): Color {
    val w = image.width
    val h = image.height
    if (w <= 0 || h <= 0) return FallbackBackdrop
    val pixels = image.argbPixels()
    val startY = (h * 0.92f).roundToInt().coerceIn(0, h - 1)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    for (y in startY until h) {
        val row = y * w
        for (x in 0 until w) {
            val c = pixels[row + x]
            rSum += (c ushr 16) and 0xFF
            gSum += (c ushr 8) and 0xFF
            bSum += c and 0xFF
            count++
        }
    }
    if (count == 0L) return FallbackBackdrop
    val r = (rSum / count).toInt().coerceIn(0, 255)
    val g = (gSum / count).toInt().coerceIn(0, 255)
    val b = (bSum / count).toInt().coerceIn(0, 255)
    return Color(r, g, b)
}

private const val APPLE_MUSIC_BLUR_PASSES = 3
private const val APPLE_MUSIC_BLUR_SATURATION = 1.4f

/** A handful of recent covers; each entry is only 64 KiB at 128x128 ARGB. */
private val fullBlurCache = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 8
}

private val appleMusicBlurCache = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 8
}

/** Rata-rata kotak ke sisi terpanjang [maxSide]; dikembalikan apa adanya bila sudah kecil. */
private fun ImageBitmap.downscaledTo(maxSide: Int): ImageBitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide || width < 1 || height < 1) return this
    val outWidth = (width.toLong() * maxSide / longest).toInt().coerceAtLeast(1)
    val outHeight = (height.toLong() * maxSide / longest).toInt().coerceAtLeast(1)
    val src = argbPixels()
    val out = IntArray(outWidth * outHeight)
    for (y in 0 until outHeight) {
        val y0 = y * height / outHeight
        val y1 = ((y + 1) * height / outHeight).coerceIn(y0 + 1, height)
        for (x in 0 until outWidth) {
            val x0 = x * width / outWidth
            val x1 = ((x + 1) * width / outWidth).coerceIn(x0 + 1, width)
            var red = 0
            var green = 0
            var blue = 0
            var count = 0
            for (sy in y0 until y1) {
                val row = sy * width
                for (sx in x0 until x1) {
                    val color = src[row + sx]
                    red += color shr 16 and 0xFF
                    green += color shr 8 and 0xFF
                    blue += color and 0xFF
                    count++
                }
            }
            out[y * outWidth + x] = argb(red / count, green / count, blue / count)
        }
    }
    return imageBitmapOf(out, outWidth, outHeight)
}

/** Three small box passes approximate a broad Gaussian blur at thumbnail scale. */
private fun ImageBitmap.boxBlurred(
    passes: Int,
    wideRadius: Boolean = false,
    saturationBoost: Float = 1f,
): ImageBitmap {
    val width = width
    val height = height
    if (width < 2 || height < 2) return this
    var source = argbPixels()
    var target = IntArray(source.size)
    val radius = if (wideRadius) {
        (minOf(width, height) / 16).coerceAtLeast(4)
    } else {
        (minOf(width, height) / 12).coerceAtLeast(2)
    }

    repeat(passes) {
        boxBlurPass(source, target, width, height, radius, horizontal = true)
        boxBlurPass(target, source, width, height, radius, horizontal = false)
    }
    if (saturationBoost != 1f) {
        for (i in source.indices) {
            val c = source[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val lum = 0.213f * r + 0.715f * g + 0.072f * b
            val sr = (lum + (r - lum) * saturationBoost).roundToInt().coerceIn(0, 255)
            val sg = (lum + (g - lum) * saturationBoost).roundToInt().coerceIn(0, 255)
            val sb = (lum + (b - lum) * saturationBoost).roundToInt().coerceIn(0, 255)
            source[i] = argb(sr, sg, sb)
        }
    }
    return imageBitmapOf(source, width, height)
}

private fun boxBlurPass(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val major = if (horizontal) width else height
    val minor = if (horizontal) height else width
    val window = radius * 2 + 1
    repeat(minor) { fixed ->
        var red = 0
        var green = 0
        var blue = 0
        fun pixel(at: Int): Int {
            // Mirror at the edges instead of clamping, so the blur does not
            // smear the outermost row/column of the cover.
            val reflected = if (at < 0) -at - 1 else if (at >= major) 2 * major - 1 - at else at
            val position = reflected.coerceIn(0, major - 1)
            return if (horizontal) source[fixed * width + position]
            else source[position * width + fixed]
        }
        for (offset in -radius..radius) {
            val color = pixel(offset)
            red += color shr 16 and 0xFF
            green += color shr 8 and 0xFF
            blue += color and 0xFF
        }
        repeat(major) { moving ->
            val index = if (horizontal) fixed * width + moving else moving * width + fixed
            target[index] = argb(red / window, green / window, blue / window)
            val leaving = pixel(moving - radius)
            val entering = pixel(moving + radius + 1)
            red += (entering shr 16 and 0xFF) - (leaving shr 16 and 0xFF)
            green += (entering shr 8 and 0xFF) - (leaving shr 8 and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

/**
 * Meshes already read, keyed by artwork URL — the artwork at a URL cannot
 * change, so reading it twice buys a decode and a downsample for the same
 * answer. Touched from composition and from the resumption of
 * [rememberArtworkMesh]'s effect, both on the main thread, so it needs no lock.
 *
 * Clip frames never land here: the next one for the same URL is a different
 * picture, and there would be a new entry several times a second.
 */
private val meshCache = object : LinkedHashMap<String, ArtworkMesh>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ArtworkMesh>) = size > MESH_CACHE_ENTRIES
}

/** A session's worth of covers, at four kilobytes of texture each. */
private const val MESH_CACHE_ENTRIES = 64

/**
 * What a still sleeve is decoded at before it is averaged down. A whole
 * multiple of [MESH_GRID], so every cell is an equal number of source pixels
 * and no column comes out weighted differently from its neighbour.
 */
private const val MESH_PX = 120

/**
 * How many goes the backdrop's read gets before it is given up on, and how long
 * it waits between them.
 *
 * Matched to the cover's own retry in [NowPlayingScreen] rather than chosen
 * separately: the two read the same URL out of the same cache, so a run of
 * attempts that gave up at a different point from the cover's would be a way for
 * the backdrop and the artwork on top of it to disagree about whether this track
 * has a picture.
 */
private const val MESH_ATTEMPTS = 4

/** @see MESH_ATTEMPTS */
private const val MESH_RETRY_DELAY_MS = 1_500L

/**
 * How many cells across the mesh is.
 *
 * Coarse deliberately — see [ArtworkMesh]. Enough that a cover's layout
 * survives (where the bright part was, how much of the frame it took) and few
 * enough that nothing recognisable does.
 */
private const val MESH_GRID = 6

/**
 * How far the grid is interpolated on the CPU before the GPU stretches it.
 *
 * Bilinear filtering straight off a 6x6 texture is smooth but not *soft*: it is
 * piecewise-linear, and the eye finds the crease at every cell boundary when
 * they are a hundred and eighty pixels apart. Resampling to this first, with a
 * curve that flattens at each control point, leaves creases too small to see
 * before they are magnified — and it is what lets the GPU blur be narrow, which
 * is what makes following a clip affordable. It costs about a thousand lerps,
 * off the main thread, and the control points come through untouched, so the
 * artwork's proportions are exactly what they were.
 */
private const val MESH_TEX = 32

/**
 * How long the backdrop takes to change colour, whether that is a track skip or
 * the next frame of a clip playing over the sleeve.
 *
 * Long enough to read as the screen changing colour rather than cutting, and
 * comfortably inside the interval a clip's frames arrive on — see
 * `MESH_REFRESH_MS` in `NowPlayingScreen`. It has to finish before the next one
 * lands, or every fade is cut off partway and the backdrop never settles where
 * a frame actually put it.
 */
private const val MESH_FADE_MS = 900

/**
 * The most rows and columns of [source] that are actually looked at.
 *
 * A still sleeve is decoded at [MESH_PX] and falls well under this, but a clip
 * frame is whatever size the caller grabbed it at, and every pixel of it would
 * be read to produce thirty-six averages. Sampling on a stride instead bounds
 * the work at a fixed cost per frame however large the frame is, which is what
 * makes it safe to do this several times a second.
 */
private const val MESH_SAMPLE = 128

/**
 * Averages [source] into the mesh texture, flipped top to bottom and then
 * rotated sideways — see [rotatedBelowSeam] for why the flip alone isn't the
 * finish line.
 *
 * Row 0 of the grid is the sleeve's own bottom edge and later rows run back up
 * into it, which is the order [ArtworkMeshBackdrop] draws down the screen.
 *
 * A mean per cell, not a quantised swatch: what should sit under the artwork is
 * what a blur of the artwork would leave there, and a blur has no opinion about
 * which colour in the frame was the interesting one.
 */
private fun meshOf(source: ImageBitmap, seed: Int): ArtworkMesh? {
    val width = source.width
    val height = source.height
    if (width < 1 || height < 1) return null

    // A cell nothing lands in would come out black, so the grid never asks for
    // more cells than the artwork has pixels.
    val cols = MESH_GRID.coerceAtMost(width)
    val rows = MESH_GRID.coerceAtMost(height)
    val rowStep = (height / MESH_SAMPLE).coerceAtLeast(1)
    val colStep = (width / MESH_SAMPLE).coerceAtLeast(1)

    val cells = rows * cols
    val red = LongArray(cells)
    val green = LongArray(cells)
    val blue = LongArray(cells)
    val count = IntArray(cells)

    // One row at a time, so the scratch buffer is the width of the artwork
    // rather than the whole of it. A clip frame read whole is megabytes.
    val line = IntArray(width)
    var y = 0
    while (y < height) {
        source.readPixels(line, startX = 0, startY = y, width = width, height = 1)
        // Flipped as it is read — see the note above.
        val rowBase = ((height - 1 - y) * rows / height) * cols
        var x = 0
        while (x < width) {
            val cell = rowBase + x * cols / width
            val pixel = line[x]
            red[cell] += (pixel shr 16) and 0xFF
            green[cell] += (pixel shr 8) and 0xFF
            blue[cell] += pixel and 0xFF
            count[cell]++
            x += colStep
        }
        y += rowStep
    }

    val grid = IntArray(cells) { cell ->
        val n = count[cell].coerceAtLeast(1)
        argb((red[cell] / n).toInt(), (green[cell] / n).toInt(), (blue[cell] / n).toInt()).lifted()
    }
    val texels = grid.rotatedBelowSeam(cols, rows, seed).resampled(cols, rows, MESH_TEX)
    return ArtworkMesh(imageBitmapOf(texels, MESH_TEX, MESH_TEX))
}

/**
 * Every row but row 0 — the seam row [meshOf] keeps literal, for the
 * no-visible-join reason [ArtworkMeshBackdrop] documents — rotated sideways
 * by the same random amount, and mirrored left-to-right half the time.
 *
 * The flip alone reads as a mirror on a cover with any real layout to it: a
 * face, a logo, a horizon line reappears upside down in the same columns it
 * left off in, and that symmetry is what makes the backdrop look like a
 * reflection rather than a colour field. An earlier version broke that by
 * shuffling every cell below the seam independently, which also broke the
 * *mesh*: a photo's neighbouring regions are usually close in colour, and a
 * random per-cell permutation puts wildly different cells next to each other
 * far more often than the photo itself ever did, so the smooth blend between
 * them read as a patchwork of small blended islands — a mosaic — rather than
 * the two or three broad blobs a real mesh gradient has.
 *
 * A cyclic shift doesn't have that problem: every cell keeps the exact
 * neighbours it started with, just carried around the row, so whatever
 * gradient existed between them survives untouched. What moves is *where on
 * screen* that gradient sits — which is exactly enough to stop the column
 * directly under the artwork's face or logo from being the same column that
 * face or logo was in above it, without inventing a single new boundary
 * between colours that weren't adjacent in the source.
 *
 * Seeded rather than re-rolled on every call: the same artwork should land in
 * the same arrangement each time it's read, or a canvas clip refreshing this
 * once a second (see `MESH_REFRESH_MS`) would show its layout visibly turning
 * underneath its own colours instead of just changing hue.
 */
private fun IntArray.rotatedBelowSeam(cols: Int, rows: Int, seed: Int): IntArray {
    if (rows <= 1) return this
    val random = Random(seed)
    val mirror = random.nextBoolean()
    val shift = random.nextInt(cols)
    val out = copyOf()
    for (row in 1 until rows) {
        val base = row * cols
        for (x in 0 until cols) {
            val src = if (mirror) cols - 1 - x else x
            out[base + x] = this[base + (src + shift) % cols]
        }
    }
    return out
}

/**
 * Smoothly resamples a [cols] x [rows] grid of control points up to a
 * [size] x [size] texture — see [MESH_TEX] for why this happens at all.
 */
private fun IntArray.resampled(cols: Int, rows: Int, size: Int): IntArray {
    val out = IntArray(size * size)
    for (ty in 0 until size) {
        val fy = (ty + 0.5f) / size * rows - 0.5f
        val y0 = floor(fy).toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val wy = smoothstep(fy - y0)
        for (tx in 0 until size) {
            val fx = (tx + 0.5f) / size * cols - 0.5f
            val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
            val x1 = (x0 + 1).coerceAtMost(cols - 1)
            val wx = smoothstep(fx - x0)
            val top = lerpArgb(this[y0 * cols + x0], this[y0 * cols + x1], wx)
            val bottom = lerpArgb(this[y1 * cols + x0], this[y1 * cols + x1], wx)
            out[ty * size + tx] = lerpArgb(top, bottom, wy)
        }
    }
    return out
}

/** Flat at both ends, so no cell boundary shows up as a crease once magnified. */
private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun lerpArgb(from: Int, to: Int, t: Float): Int {
    if (t <= 0f) return from
    if (t >= 1f) return to
    fun channel(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + ((b - a) * t)).roundToInt().coerceIn(0, 255)
    }
    return argb(channel(16), channel(8), channel(0))
}

private fun argb(red: Int, green: Int, blue: Int): Int =
    (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

/**
 * The one liberty taken with the artwork's colours.
 *
 * Saturation is nudged because averaging a block of pixels greys it — the mean
 * of a red stripe and the black around it is a dull maroon, and this puts back
 * roughly what the averaging took, not more. Lightness is only floored, off
 * pure black, which is not so much a colour choice as somewhere for the blur to
 * find an edge. Neither touches the *proportions*, which is the whole point of
 * this backdrop: a sleeve that is mostly black stays mostly black.
 */
private fun Int.lifted(): Int {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(this, it) }
    hsl[1] = (hsl[1] * MESH_VIBRANCE).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceAtLeast(MESH_FLOOR)
    return ColorUtils.HSLToColor(hsl)
}

private const val MESH_VIBRANCE = 1.12f
private const val MESH_FLOOR = 0.045f
