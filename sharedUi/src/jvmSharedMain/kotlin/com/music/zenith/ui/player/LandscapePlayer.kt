package com.music.zenith.ui.player

import com.music.zenith.sharedui.resources.*

import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import com.music.zenith.ui.graphics.FADE_CURVE_STOPS
import com.music.zenith.ui.graphics.smootherStep
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import com.music.zenith.ui.components.ExplicitBadge
import com.music.zenith.ui.components.menuAnchor
import com.music.zenith.ui.haptics.Haptic
import com.music.zenith.ui.icons.ZenithIcons
import com.music.zenith.ui.theme.stableStatusBarInsets
import com.music.zenith.data.canvas.CanvasArtwork
import com.music.zenith.data.model.LikeStatus
import com.music.zenith.data.model.Song

/**
 * The widest the two columns are allowed to get between them, centred in
 * whatever is left over.
 *
 * Without a cap the lyric column simply takes every pixel past the artwork,
 * and on a wide window that is a column of text with a hand's width of empty
 * backdrop trailing off the right of every line. Lyrics are read down, not
 * across: past a certain measure the extra width is further for the eye to
 * travel back rather than more room for the words.
 */
private val LANDSCAPE_PLAYER_MAX_WIDTH = 1100.dp

/**
 * Below this height the landscape player tightens its right column — smaller
 * transport, shorter gaps — so a phone on its side fits the credits, the
 * scrubber, the transport and the volume bar between its status and
 * navigation bars without any of them falling off the bottom.
 */
private val LANDSCAPE_COMPACT_HEIGHT = 440.dp

/**
 * Side margin of the landscape player's sleeve column and credits on a
 * phone-height window, in place of [PLAYER_GUTTER].
 */
private val LANDSCAPE_GUTTER_COMPACT = 20.dp

/**
 * Phone-height windows only: room under the right column's row, and past the
 * right edge, so the controls sit centred rather than low and to the right.
 */
private val LANDSCAPE_BOTTOM_COMPACT = 36.dp
private val LANDSCAPE_END_INSET_COMPACT = 56.dp
private val LANDSCAPE_PANE_GUTTER_COMPACT = 0.dp



/** Lyrics page on a phone: smaller lines. */
private const val LANDSCAPE_LYRICS_SCALE = 0.74f

/** How long the bottom row stays up over the lyrics after the last touch. */
private const val LANDSCAPE_ACTIONS_HIDE_MS = 4_000L
private const val LANDSCAPE_ACTIONS_HIDE_PHONE_MS = 5_000L

/** HP: tap setinggi ini dari dasar kolom memunculkan lagi baris tombol. */
private val LANDSCAPE_ACTIONS_TAP_ZONE = 96.dp

internal val LocalLandscapeCompact = staticCompositionLocalOf { false }

/** False selagi baris tombol bawah disembunyikan; tombol translate ikut sembunyi. */
internal val LocalLandscapeActionsShown = androidx.compose.runtime.compositionLocalOf { true }

/** Tempat header tunggal di antrean; [InlineQueue] melaporkan posisinya ke sini. */
internal class LandscapeHeaderSlot(val height: androidx.compose.ui.unit.Dp) {
    /** Posisi slot dari atas daftar (px); null = diam, NaN = di luar daftar. */
    var offsetPx by mutableStateOf<Float?>(null)
    var viewportPx by mutableIntStateOf(0)
}

/** Null di luar landscape HP. */
internal val LocalLandscapeHeaderSlot = staticCompositionLocalOf<LandscapeHeaderSlot?> { null }

/** Tinggi header tunggal: judul 21sp, jarak 2dp, artis 21sp. */
@Composable
private fun landscapeHeaderHeight(): androidx.compose.ui.unit.Dp =
    with(LocalDensity.current) { 42.sp.toDp() } + 2.dp

/** True where [PlayerActionRow] should spread its glyphs to the column's edges. */
internal val LocalWideActionRow = staticCompositionLocalOf { false }

/** Draws [content] at [scale] times its usual size; text keeps the user's font scale. */
@Composable
private fun LandscapeScaled(scale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * scale, density.fontScale),
        content = content,
    )
}

/**
 * Width of the full-bleed cover as a share of the window. Half the window is
 * exactly where the left column ends, whatever the window's width.
 */
private const val LANDSCAPE_FULL_BLEED_WIDTH_FRACTION = 0.5f

/** Where, across the full-bleed cover, the fade into the blurred backdrop begins. */
private const val LANDSCAPE_FULL_BLEED_FADE_START = 0.55f

/**
 * How the right column hands over between the player, the lyrics and the
 * queue. The left column never moves, so a crossfade is the whole transition —
 * the same page being turned, not a panel being opened.
 */
/** Merekam header melayang supaya ikut terbias di kaca popup lirik; diisi modul app. */
val LocalLyricsHeaderGlassSource = androidx.compose.runtime.staticCompositionLocalOf<
    (@Composable (Modifier) -> Modifier)?
> { null }

private const val LANDSCAPE_PANE_FADE_IN_MS = 220
private const val LANDSCAPE_PANE_FADE_IN_DELAY_MS = 90
private const val LANDSCAPE_PANE_FADE_OUT_MS = 140

/** [image] mengisi scope ini, di tengah dan di-crop seperti ContentScale.Crop. */
private fun DrawScope.drawLandscapeCropped(image: ImageBitmap) {
    if (size.width <= 0f || size.height <= 0f) return
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val srcWidth = (size.width / scale).roundToInt().coerceIn(1, image.width)
    val srcHeight = (size.height / scale).roundToInt().coerceIn(1, image.height)
    drawImage(
        image = image,
        srcOffset = IntOffset((image.width - srcWidth) / 2, (image.height - srcHeight) / 2),
        srcSize = IntSize(srcWidth, srcHeight),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    )
}

/** Blur bertahap di atas tepi cover/canvas full screen, mengikuti frame klip bila ada. */
@Composable
private fun LandscapeCoverSeam(
    source: State<ImageBitmap?>,
    clipFrame: () -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val currentClipFrame by rememberUpdatedState(clipFrame)
    BoxWithConstraints(modifier) {
        val aspect = constraints.maxWidth.toFloat() / constraints.maxHeight.coerceAtLeast(1)
        // Ganti lagu: wash lama dan baru dilebur; frame klip diperbarui di dalamnya.
        Crossfade(targetState = source.value, animationSpec = tween(700), label = "landscapeWash") { cover ->
            var wash by remember { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(cover, aspect) {
                snapshotFlow { currentClipFrame() ?: cover }.collect { frame ->
                    if (frame == null) return@collect
                    val built = withContext(Dispatchers.Default) {
                        AppleMotionEngines.current?.buildLandscapeWash(frame, aspect)
                    }
                    if (built != null) wash = built
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val image = wash ?: return@drawBehind
                        val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                        drawImage(image = image, dstSize = dstSize, filterQuality = FilterQuality.High)
                        drawRect(brush = DITHER_BRUSH)
                    },
            )
        }
    }
}

/** Which of its three things the player's content column is showing. */
internal enum class PlayerPane { Main, Lyrics, Queue }

/** The landscape sleeve's corner radius, at rest. */
internal val LANDSCAPE_ART_CORNER = 10.dp

/** The landscape sleeve's shape at rest, for a caller with no docking to do. */
private val LandscapeArtShape = RoundedCornerShape(LANDSCAPE_ART_CORNER)

/** Room above the landscape columns for the sheet's drag handle. */
private val LANDSCAPE_HANDLE_STRIP = 24.dp

/**
 * The player in a landscape window — a tablet, or a phone on its side. See
 * [landscapePlayerAvailable].
 *
 * Two columns of equal width. The left one is the sleeve alone. The right one
 * shows the credits and transport, the lyric sheet or the queue, with the
 * lyrics / output / queue row — the controls for *which* of the three — pinned
 * under it in every state.
 *
 * Purely the arrangement. Every slot is built by [NowPlayingScreen], which is
 * where the state behind all of them lives — the same state the portrait
 * player reads, so rotating mid-song carries the open panel, the scrub and the
 * translation mode straight across.
 *
 * Held to [LANDSCAPE_PLAYER_MAX_WIDTH] and centred, inside the safe-drawing
 * insets: a phone on its side has its status bar, navigation bar and camera
 * cutout down the short edges, and the player's content keeps clear of all
 * three while its backdrop still runs underneath them.
 */
@Composable
internal fun LandscapePlayerLayout(
    pane: PlayerPane,
    background: @Composable (Modifier) -> Unit,
    /** The sleeve; handed a modifier that already fixes its square size. */
    artwork: @Composable (Modifier) -> Unit,
    /** The row at the foot of the right column. */
    actions: @Composable () -> Unit,
    /** Credits and transport. [compact] is a phone-height window. */
    mainPane: @Composable (compact: Boolean) -> Unit,
    lyricsPane: @Composable () -> Unit,
    queuePane: @Composable () -> Unit,
    /** Judul, artis, like dan menu untuk semua halaman; hanya dipakai di HP. */
    header: @Composable () -> Unit,
    /** HP: tombol bawah hanya sembunyi otomatis selagi lagu diputar. */
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    /**
     * The cover runs edge to edge down the left half, up behind the status
     * bar and the navigation bar, and fades out to the right into the blurred
     * backdrop. [artwork] is then handed that area rather than a square.
     */
    fullBleed: Boolean = false,
    /** The sheet's drag handle; left out while the status bar is hidden. */
    showHandle: Boolean = true,
    /** Cover sumber sambungan blur Rockly Flow; null berarti tanpa sambungan. */
    seamSource: State<ImageBitmap?>? = null,
    /** Frame klip canvas terbaru; null berarti sambungan dibuat dari cover. */
    seamClipFrame: () -> ImageBitmap? = { null },
    /** Merekam semua lapisan latar sebagai sumber kaca popup dan tombol lirik. */
    captureModifier: Modifier = Modifier.fillMaxSize(),
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Latar, cover penuh, dan sambungannya direkam bersama supaya warna kaca
        // sama dengan yang terlihat.
        Box(captureModifier) {
            background(Modifier.fillMaxSize())

            if (fullBleed) {
                artwork(
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxHeight()
                        .fillMaxWidth(LANDSCAPE_FULL_BLEED_WIDTH_FRACTION),
                )
                if (seamSource != null) {
                    LandscapeCoverSeam(seamSource, seamClipFrame, Modifier.fillMaxSize())
                }
            }
        }

        // HP hanya menghindari notch, seperti Zee: ruang status bar tidak ikut
        // dipotong, jadi cover dan kolom kanan tidak terdorong ke bawah.
        val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val insets = if (windowHeight < LANDSCAPE_COMPACT_HEIGHT) {
            WindowInsets.displayCutout
        } else {
            WindowInsets.safeDrawing.union(stableStatusBarInsets())
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            val compact = maxHeight < LANDSCAPE_COMPACT_HEIGHT
            val gutter = if (compact) LANDSCAPE_GUTTER_COMPACT else PLAYER_GUTTER

            // HP: margin dihitung dari tepi layar, minimal 64dp di samping dan 40dp
            // di atas/bawah. Inset yang sudah dipakai induk dikurangkan.
            val safe = insets.asPaddingValues()
            val direction = LocalLayoutDirection.current
            val startPad = if (compact) (64.dp - safe.calculateStartPadding(direction)).coerceAtLeast(0.dp) else 0.dp
            val endPad = if (compact) (64.dp - safe.calculateEndPadding(direction)).coerceAtLeast(0.dp) else 0.dp
            val topPad = if (compact) {
                (40.dp - safe.calculateTopPadding()).coerceAtLeast(LANDSCAPE_HANDLE_STRIP)
            } else {
                LANDSCAPE_HANDLE_STRIP
            }
            val bottomPad = if (compact) (40.dp - safe.calculateBottomPadding()).coerceAtLeast(0.dp) else 20.dp
            val coverSize = minOf(
                (maxHeight - topPad - bottomPad).coerceAtLeast(1.dp),
                (maxWidth - startPad - endPad - 32.dp).coerceAtLeast(1.dp) * 0.46f,
            )
            val pinnedCover = compact && !fullBleed

            Row(
                modifier = Modifier
                    .widthIn(max = LANDSCAPE_PLAYER_MAX_WIDTH)
                    .fillMaxSize()
                    // Padding bawah dipasang per kolom: kolom lirik bisa melebar sampai dasar.
                    .padding(start = startPad, top = topPad, end = endPad),
            ) {
                // Left column: the sleeve only. A full-bleed cover is drawn
                // behind the columns, so this just holds its half.
                BoxWithConstraints(
                    modifier = if (pinnedCover) {
                        Modifier.width(coverSize).fillMaxHeight().padding(bottom = bottomPad)
                    } else {
                        Modifier.weight(1f).fillMaxHeight()
                            .padding(start = gutter, end = gutter, bottom = bottomPad)
                    },
                    contentAlignment = if (pinnedCover) Alignment.TopStart else Alignment.Center,
                ) {
                    if (!fullBleed) {
                        artwork(Modifier.size(minOf(maxWidth, maxHeight)))
                    }
                }

                if (pinnedCover) Spacer(Modifier.width(32.dp))

                // Right column: the current pane, with the lyrics / output /
                // queue row pinned under it.
                var touches by remember { mutableIntStateOf(0) }
                var actionsShown by remember { mutableStateOf(true) }
                LaunchedEffect(pane) { actionsShown = true }
                // Di HP hitungan sembunyi berhenti selagi lagu dijeda.
                LaunchedEffect(pane, touches, isPlaying, actionsShown, compact) {
                    if (pane == PlayerPane.Lyrics && actionsShown && (isPlaying || !compact)) {
                        delay(if (compact) LANDSCAPE_ACTIONS_HIDE_PHONE_MS else LANDSCAPE_ACTIONS_HIDE_MS)
                        actionsShown = false
                    }
                }
                val columnBottomPad by animateDpAsState(
                    targetValue = if (compact && pane == PlayerPane.Lyrics && !actionsShown) 0.dp else bottomPad,
                    animationSpec = tween(300),
                    label = "landscapeColumnBottom",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(bottom = columnBottomPad)
                        // Only watches: every touch still reaches its target,
                        // kecuali tap yang memunculkan lagi tombol di HP.
                        .pointerInput(pane, compact) {
                            awaitPointerEventScope {
                                var startX = 0f
                                var startY = 0f
                                var scrolled = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull() ?: continue
                                    // HP: hanya lirik yang menyembunyikan tombol.
                                    val hides = pane == PlayerPane.Lyrics ||
                                        (!compact && pane == PlayerPane.Queue)
                                    when (event.type) {
                                        PointerEventType.Press -> {
                                            startX = change.position.x
                                            startY = change.position.y
                                            scrolled = false
                                        }
                                        PointerEventType.Move -> {
                                            val dx = change.position.x - startX
                                            val dy = change.position.y - startY
                                            if (hides &&
                                                kotlin.math.abs(dy) > viewConfiguration.touchSlop &&
                                                kotlin.math.abs(dy) > kotlin.math.abs(dx)
                                            ) {
                                                scrolled = true
                                                // Jari turun = scroll naik: tampilkan lagi.
                                                actionsShown = dy > 0f
                                                // Titik acuan baru, agar balik arah langsung terbaca.
                                                startX = change.position.x
                                                startY = change.position.y
                                            }
                                        }
                                        PointerEventType.Release -> {
                                            if (!compact) {
                                                if (!scrolled || actionsShown) {
                                                    actionsShown = true
                                                    touches++
                                                }
                                            } else if (actionsShown) {
                                                // Memulai ulang hitungan sembunyi otomatis.
                                                touches++
                                            } else if (!scrolled &&
                                                change.position.y > size.height - LANDSCAPE_ACTIONS_TAP_ZONE.toPx()
                                            ) {
                                                actionsShown = true
                                                // Tap ini tidak ikut memilih baris lirik.
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val headerHeight = landscapeHeaderHeight()
                    val headerSlot = remember(headerHeight) { LandscapeHeaderSlot(headerHeight) }
                    if (compact) {
                        val detail = animateFloatAsState(
                            targetValue = if (pane == PlayerPane.Main) 0f else 1f,
                            animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
                            label = "landscapeHeaderLift",
                        )

                        // Tinggi nol: header melayang di atas pane tanpa menggeser isinya.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(0.dp)
                                // Di halaman lirik header ada di bawah pane, supaya popup menutupinya.
                                .zIndex(if (pane == PlayerPane.Lyrics) -1f else 1f)
                                .wrapContentHeight(Alignment.Top, unbounded = true),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .offset {
                                        val scrolled = headerSlot.offsetPx.takeIf { pane == PlayerPane.Queue }
                                        val base = (32.dp - 24.dp * detail.value).toPx()
                                        val delta = if (scrolled == null) 0f else scrolled - 4.dp.toPx()
                                        if (delta.isNaN()) {
                                            IntOffset(100_000, 0)
                                        } else {
                                            IntOffset(0, (base + delta).roundToInt())
                                        }
                                    }
                                    .graphicsLayer {
                                        val y = headerSlot.offsetPx.takeIf { pane == PlayerPane.Queue }
                                        alpha = if (y == null || y.isNaN()) {
                                            1f
                                        } else {
                                            (1f - (4.dp.toPx() - y) / size.height).coerceIn(0f, 1f)
                                        }
                                    }
                                    .drawWithContent {
                                        val y = headerSlot.offsetPx.takeIf { pane == PlayerPane.Queue }
                                        if (y == null || y.isNaN()) {
                                            drawContent()
                                        } else {
                                            // Terpotong di tepi atas dan bawah daftar antrean.
                                            clipRect(
                                                top = (-y).coerceAtLeast(0f),
                                                bottom = (headerSlot.viewportPx - y).coerceIn(0f, size.height),
                                            ) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                    }
                                    .height(headerHeight)
                                    .then(LocalLyricsHeaderGlassSource.current?.invoke(Modifier) ?: Modifier),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                header()
                            }
                        }
                    }
                    AnimatedContent(
                        targetState = pane,
                        transitionSpec = {
                            fadeIn(
                                tween(
                                    LANDSCAPE_PANE_FADE_IN_MS,
                                    delayMillis = LANDSCAPE_PANE_FADE_IN_DELAY_MS,
                                ),
                            ) togetherWith fadeOut(tween(LANDSCAPE_PANE_FADE_OUT_MS))
                        },
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        label = "landscapePane",
                    ) { shown ->
                        when (shown) {
                            PlayerPane.Main -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = if (compact) 0.dp else gutter)
                                    .padding(top = if (compact) 32.dp + headerHeight else 0.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                mainPane(compact)
                            }
                            // The lyric sheet and the queue both reach back across
                            // [PLAYER_GUTTER] on their own (see
                            // [bleedHorizontally]), so that is the padding they
                            // get: their scroll areas then run exactly to the
                            // column's edges.
                            PlayerPane.Lyrics -> Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = if (compact) LANDSCAPE_PANE_GUTTER_COMPACT else PLAYER_GUTTER),
                            ) {
                                CompositionLocalProvider(
                                    LocalLandscapeCompact provides compact,
                                    LocalLandscapeActionsShown provides actionsShown,
                                    content = lyricsPane,
                                )
                            }
                            PlayerPane.Queue -> Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = if (compact) 0.dp else PLAYER_GUTTER)
                                    .padding(top = if (compact) 4.dp else 0.dp),
                            ) {
                                CompositionLocalProvider(
                                    LocalLandscapeHeaderSlot provides if (compact) headerSlot else null,
                                    content = queuePane,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = actionsShown,
                        enter = expandVertically(tween(300)) + slideInVertically(tween(300)) { it } + fadeIn(tween(300)),
                        exit = shrinkVertically(tween(300)) + slideOutVertically(tween(300)) { it } + fadeOut(tween(200)),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.height(if (compact) 4.dp else 16.dp))
                            Box(
                                Modifier
                                    .padding(horizontal = if (compact) 2.dp else gutter)
                                    .widthIn(max = PLAYER_MAX_WIDTH)
                                    .fillMaxWidth(),
                            ) {
                                CompositionLocalProvider(
                                    LocalWideActionRow provides true,
                                    LocalLandscapeCompact provides compact,
                                ) {
                                    actions()
                                }
                            }
                        }
                    }
                }
            }

            // The sheet closes from a downward drag anywhere nothing else
            // claims, as it does in portrait; this is only the promise.
            // Di HP garis tarik selalu tampil, dengan posisi dan ukuran Zee.
            if (showHandle || compact) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = if (compact) 18.dp else 8.dp)
                        .width(if (compact) 58.dp else 38.dp)
                        .height(if (compact) 4.dp else 5.dp)
                        .shadow(2.dp, RoundedCornerShape(3.dp), clip = false)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            if (compact) Color.White.copy(alpha = 0.3f) else LocalPlayerTint.current.copy(alpha = 0.70f),
                        ),
                )
            }
        }
    }
}

/**
 * The landscape player's sleeve: the still cover, and over it the looping
 * clip when there is one.
 *
 * Draws from the screen's own [request][PlayerArtwork.request] rather than a
 * request of its own, so it shares the portrait sleeve's bitmap, its retries
 * and its [loaded][PlayerArtwork.loaded] — rotating never reloads the cover.
 *
 * The clip keeps playing whichever pane is up. The portrait player stops it
 * because its sleeve shrinks to a thumbnail behind a panel; this one never
 * shrinks.
 */
@Composable
internal fun LandscapeArtwork(
    artRequest: ImageRequest,
    artLoaded: Boolean,
    onArtState: (AsyncImagePainter.State) -> Unit,
    canvas: CanvasArtwork?,
    canvasRendered: Boolean,
    isPlaying: Boolean,
    onCanvasRenderedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Halts the clip for a transition — see [CanvasArtworkPlayer]'s own. */
    pausedForTransition: Boolean = false,
    /** Seperti sleeve portrait: klip disembunyikan selagi frame tangkapannya yang tampil. */
    presentationAlpha: () -> Float = { 1f },
    startPositionMs: Long = 0L,
    revealInstantly: Boolean = false,
    captureStill: Boolean = false,
    onStillCaptured: (ImageBitmap?, Long) -> Unit = { _, _ -> },
    onResumed: () -> Unit = {},
    /** Cover lama + efek transisi (slide / fluid shader), sama seperti sleeve portrait. */
    dissolve: ArtworkDissolve? = null,
    /** Diisi klip dengan pembaca frame hidupnya, diambil sesaat sebelum skip. */
    frameGrab: CanvasFrameGrab? = null,
    /**
     * The sleeve's shape, asked for each frame: its corner rounds off into the
     * mini player's cover's as the player docks into it.
     */
    sleeveShape: () -> Shape = { LandscapeArtShape },
    /** How much of the sleeve's shadow is cast, 1 at rest. */
    shadowFraction: () -> Float = { 1f },
    /** Full-bleed cover: dissolves its right edge into the backdrop. */
    fadeRightEdge: Boolean = false,
    /** Sambungan blur yang menutup tepi kanan, jadi cover tidak perlu dipudarkan. */
    blurSeam: Boolean = false,
    /** Menerima frame klip berkala untuk sambungan blur. */
    onClipFrame: ((ImageBitmap) -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val casts = artLoaded || canvasRendered ||
        dissolve?.outgoing != null || dissolve?.cutHold == true
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // What `.shadow` and then `.clip` laid down, asked for in the
                // layers' own blocks so a docking player can move them
                // without recomposing the sleeve.
                //
                // Only cast once there is a picture: on the flat placeholder
                // tile a shadow reads as a second, darker square.
                .graphicsLayer {
                    shadowElevation = if (casts) 14.dp.toPx() * shadowFraction() else 0f
                    shape = sleeveShape()
                    // As `.shadow` did: it clips only when it casts.
                    clip = casts
                }
                .graphicsLayer {
                    shape = sleeveShape()
                    clip = true
                    compositingStrategy = if (fadeRightEdge && !blurSeam) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                }
                .then(
                    if (fadeRightEdge) {
                        Modifier.drawWithContent {
                            drawContent()
                            if (!blurSeam) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                            val t = i / FADE_CURVE_STOPS.toFloat()
                                            t to Color.Black.copy(alpha = 1f - smootherStep(t))
                                        },
                                        startX = size.width * LANDSCAPE_FULL_BLEED_FADE_START,
                                        endX = size.width,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .background(Color.Black.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!artLoaded && !canvasRendered && dissolve?.outgoing == null && dissolve?.cutHold != true) {
                ZenithCoverPlaceholder(
                    modifier = Modifier.fillMaxSize(0.5f),
                )
            }
            AsyncImage(
                model = artRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = onArtState,
                // Not drawn under a clip that got there first — see the
                // portrait sleeve's note on TextureView stacking order.
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val d = dissolve ?: return@graphicsLayer
                        val ease = (1f - d.progress) * (1f - d.progress)
                        val framed = d.frame != null
                        val fluid = d.fluid && d.outgoing != null && !framed
                        val settle = if (d.light) {
                            1f + 0.02f * ease
                        } else if (fluid) {
                            1f + 0.045f * d.punch * ease
                        } else {
                            1f + (if (framed) 0.07f else 0.12f) * d.punch * ease
                        }
                        scaleX = settle
                        scaleY = settle
                        translationX = if (framed || fluid || d.light) {
                            0f
                        } else {
                            d.direction * d.punch * size.width * 0.05f * ease
                        }
                        renderEffect = if (framed && renderEffectBlurSupported && ease > 0.01f) {
                            BlurEffect(24f * d.punch * ease, 24f * d.punch * ease, TileMode.Clamp)
                        } else if (fluid) {
                            d.shaderIn.effect(
                                incoming = true,
                                progress = d.progress,
                                direction = d.direction,
                                punch = d.punch,
                                seed = d.seed,
                                width = size.width,
                                height = size.height,
                            )
                        } else {
                            null
                        }
                    }
                    .drawWithContent { if (artLoaded || !canvasRendered) drawContent() },
            )
            // Cover lama, selalu ter-mount (alpha 0 saat tidak ada transisi) supaya
            // tidak dimuat ulang: menutup frame kosong saat lagu berganti.
            if (dissolve != null) {
                AsyncImage(
                    model = dissolve.held.request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val sweeping = dissolve.outgoing != null
                            val framed = dissolve.frame != null
                            val t = dissolve.progress
                            alpha = when {
                                framed && sweeping -> 1f - t
                                framed -> 1f
                                sweeping && dissolve.fluid -> 1f
                                sweeping && dissolve.light -> 1f - smootherStep(t)
                                sweeping -> 1f - smootherStep(((t - 0.62f) / 0.38f).coerceIn(0f, 1f))
                                dissolve.cutHold -> 1f
                                else -> 0f
                            }
                            val plain = sweeping && !framed && !dissolve.fluid && !dissolve.light
                            val move = dissolve.direction * dissolve.punch
                            translationX = if (plain) -move * size.width * 0.30f * t else 0f
                            val shrink = when {
                                sweeping && framed -> 1f + 0.09f * dissolve.punch * t
                                sweeping && dissolve.fluid -> 1f + 0.035f * dissolve.punch * smootherStep(t)
                                sweeping && dissolve.light -> 1f - 0.02f * t
                                sweeping -> 1f - 0.08f * dissolve.punch * t
                                else -> 1f
                            }
                            scaleX = shrink
                            scaleY = shrink
                            rotationY = if (plain) move * 9f * t else 0f
                            renderEffect = if (sweeping && !framed && dissolve.fluid) {
                                dissolve.shaderOut.effect(
                                    incoming = false,
                                    progress = t,
                                    direction = dissolve.direction,
                                    punch = dissolve.punch,
                                    seed = dissolve.seed,
                                    width = size.width,
                                    height = size.height,
                                )
                            } else if (sweeping && !dissolve.light && renderEffectBlurSupported) {
                                val radius = if (framed) {
                                    30f * dissolve.punch * smootherStep((t * 1.4f).coerceIn(0f, 1f))
                                } else {
                                    12f * dissolve.punch * 4f * t * (1f - t)
                                }
                                if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
                            } else {
                                null
                            }
                            cameraDistance = 14f * this.density
                            compositingStrategy = if (sweeping || framed) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        }
                        .drawWithContent {
                            val grabbed = dissolve.frame
                            if (grabbed != null) {
                                drawLandscapeCropped(grabbed)
                                return@drawWithContent
                            }
                            val meshSource = dissolve.meshBitmap
                            if (dissolve.meshReady && meshSource != null) {
                                dissolve.meshWarp.draw(
                                    this,
                                    meshSource,
                                    dissolve.progress,
                                    dissolve.direction,
                                    dissolve.punch,
                                    dissolve.seed,
                                )
                                return@drawWithContent
                            }
                            drawContent()
                            if (dissolve.outgoing == null) return@drawWithContent
                            // Efek cair memakai mask shader, bukan sapuan.
                            if (dissolve.fluid || dissolve.light) return@drawWithContent
                            val feather = size.width * 0.75f
                            val forward = dissolve.direction >= 0f
                            val lead = feather * 0.6f
                            val ramp = smootherStep((dissolve.progress / 0.22f).coerceIn(0f, 1f))
                            val startEdge = if (forward) size.width - lead else -feather + lead
                            val endEdge = if (forward) -feather else size.width
                            val start = startEdge + (endEdge - startEdge) * dissolve.progress
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                        val s = i / FADE_CURVE_STOPS.toFloat()
                                        val base = if (forward) 1f - smootherStep(s) else smootherStep(s)
                                        val keep = 1f - (1f - base) * ramp
                                        s to Color.Black.copy(alpha = keep)
                                    },
                                    startX = start,
                                    endX = start + feather,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
            canvas?.let { clip ->
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = isPlaying,
                    pausedForTransition = pausedForTransition,
                    presentationAlpha = presentationAlpha,
                    startPositionMs = startPositionMs,
                    revealInstantly = revealInstantly,
                    captureStill = captureStill,
                    onStillCaptured = onStillCaptured,
                    onResumed = onResumed,
                    onRenderedChanged = onCanvasRenderedChange,
                    frameGrab = frameGrab,
                    onFrameCaptured = onClipFrame ?: {},
                    // Di bawah 50 ms memakai jalur PixelCopy: disalin tiap ada frame video baru.
                    refreshFrameEveryMs = if (onClipFrame != null && isPlaying) 16L else null,
                    frameCapturePx = if (onClipFrame != null) 256 else 0,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        overlay()
    }
}

/**
 * The landscape player's right column in its main state: where the session
 * came from, the credits, the current line, the scrubber, the transport and
 * the volume bar — the portrait half-player, less the row the left column
 * already has.
 *
 * Centred in the column rather than pinned to its foot: there is no artwork
 * above it here to hand the spare height to.
 */
@Composable
internal fun LandscapeMainPane(
    compact: Boolean,
    /** "Playing from …", or null where Settings hides it. */
    caption: String?,
    onOpenCaption: () -> Unit,
    credits: @Composable () -> Unit,
    /** The one-line lyric over the scrubber; null where synced lyrics are off. */
    lyricStrip: (@Composable () -> Unit)?,
    scrubber: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    /** Null where Settings hides the volume bar. */
    volume: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .widthIn(max = PLAYER_MAX_WIDTH)
            .fillMaxWidth()
            // HP: seekbar dan transport sejajar dengan posisi di MeiloX.
            .offset(y = if (compact) (-8).dp else 0.dp),
    ) {
        if (caption != null && !compact) {
            PlaybackOriginCaption(
                text = caption,
                onClick = onOpenCaption,
                textAlign = TextAlign.Start,
                contentPadding = PaddingValues(vertical = 2.dp),
            )
            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        }
        // Di HP judul dan artis digambar oleh header tunggal di layout.
        if (!compact) {
            credits()
            Spacer(Modifier.height(10.dp))
            lyricStrip?.invoke()
        }
        scrubber()
        Spacer(Modifier.height(if (compact) 16.dp else 8.dp))
        transport()
        if (volume != null && !compact) {
            Spacer(Modifier.height(if (compact) 0.dp else 12.dp))
            volume()
        }
    }
}

/**
 * Title, artist, like and the three-dot menu, for the landscape player.
 *
 * Marquee rather than a plain ellipsis, matching the portrait player: a tablet
 * is wider, not infinitely wide, and a long title truncated on the one surface
 * with room to scroll it would be the odd one out.
 */
@Composable
internal fun LandscapeCredits(
    song: Song,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    /** The menu glyph is briefly the undo arrow after a quality upgrade. */
    showRevertCue: Boolean,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    /** Null browse id for anyone but the lead credit — see [NowPlayingScreen]. */
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    modifier: Modifier = Modifier,
    /** HP posisi landscape: judul 18sp dan artis 17sp. */
    compact: Boolean = false,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Crossfade(
            targetState = song.title to song.artist,
            animationSpec = tween(durationMillis = 300),
            modifier = Modifier.weight(1f),
            label = "landscapeCredits",
        ) {
            Column {
                var titleOverflowing by remember { mutableStateOf(false) }
                val artistColor = LocalPlayerTint.current.copy(alpha = 0.55f)
                MarqueeText(
                    text = song.title,
                    style = if (compact) {
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    color = Color.White,
                    onOverflowChange = { titleOverflowing = it },
                    // After the title, in the artist line's colour; it travels with a crawling title.
                    badge = if (song.isExplicit == true) {
                        { ExplicitBadge(artistColor) }
                    } else {
                        null
                    },
                    badgeWidth = com.music.zenith.ui.components.explicitBadgeSide(),
                    modifier = Modifier.opensArtistPopup(
                        credit = remember(song.artist, song.artists, song.artistId) {
                            artistCredits(song.artist, song.artists, song.artistId).firstOrNull()
                        },
                        onOpenArtist = onOpenArtist,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                ArtistCreditsMarquee(
                    text = song.artist,
                    credits = remember(song.artist, song.artists, song.artistId) {
                        artistCredits(song.artist, song.artists, song.artistId)
                    },
                    style = if (compact) {
                        MaterialTheme.typography.bodyMedium.copy(fontSize = 17.sp, lineHeight = 21.sp)
                    } else {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W500)
                    },
                    color = Color.White.copy(alpha = 0.45f),
                    // A title that's also scrolling gets to go first — starting
                    // together reads as clutter, so the artist waits a beat.
                    startDelayMillis = if (titleOverflowing) MARQUEE_ARTIST_STAGGER_MS else 0L,
                    onOpenArtist = onOpenArtist,
                    modifier = Modifier.plusLighter(),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // Same gate as the portrait player's: no account to like against for a
        // guest — but a local file or a finished download is liked on the
        // device, which needs none.
        if ((signedIn || song.localUri != null) && !song.videoId.startsWith("radio:")) {
            val liked = likeStatus == LikeStatus.LIKE
            CircleGlyph(
                icon = if (liked) ZenithIcons.StarFilled else ZenithIcons.Star,
                contentDescription = stringResource(
                    if (liked) Res.string.remove_from_liked else Res.string.like,
                ),
                onClick = onToggleLike,
                active = liked,
                haptic = if (liked) Haptic.ToggleOff else Haptic.ToggleOn,
                popOnActive = true,
                size = 34.dp,
            )
            Spacer(Modifier.width(if (compact) 12.dp else 8.dp))
        }
        CircleGlyph(
            icon = if (showRevertCue) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.MoreHoriz,
            contentDescription = stringResource(Res.string.more),
            onClick = onOpenMenu,
            modifier = Modifier.menuAnchor(),
            size = 34.dp,
        )
    }
}

/**
 * The landscape player's right column with the lyrics open: the sheet, and
 * under it the romanize / translate bar.
 *
 * The bar is where the portrait player's two floating toggles went. The
 * provider credit is not here: as in portrait, it closes the lyrics themselves.
 */
@Composable
internal fun LandscapeLyricsPane(
    hasLyrics: Boolean,
    /** Shown in place of the sheet while there are no lines to draw. */
    placeholder: String,
    /** Whether lines are being picked, which is what the bar stands in for. */
    picking: Boolean = false,
    /** The pick bar itself, drawn in place of the row below. */
    pickBar: @Composable () -> Unit = {},
    /** Title, artist, like and more, above the lines. */
    header: @Composable () -> Unit,
    /** The translate / romanize / provider button, over the sheet's corner. */
    menuButton: @Composable () -> Unit,
    /** Digambar di atas seluruh pane, untuk popover menu globe. */
    overlay: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    panel: @Composable (Modifier) -> Unit,
) {
    val compact = LocalLandscapeCompact.current
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (compact) {
                // Ruang untuk header tunggal yang melayang di atas pane.
                Spacer(Modifier.height(landscapeHeaderHeight() + 16.dp))
            } else {
                // Hanya digeser secara visual: area lirik tetap, jadi jaraknya ke header melebar.
                Box(Modifier.offset(y = (-8).dp)) { header() }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (hasLyrics) {
                    LandscapeScaled(if (compact) LANDSCAPE_LYRICS_SCALE else 1f) {
                        CompositionLocalProvider(LocalLyricsTopFade provides 64.dp) {
                            panel(Modifier.fillMaxSize())
                        }
                    }
                    if (!picking) {
                        // Nama lengkap agar tidak terambil versi ColumnScope.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = LocalLandscapeActionsShown.current,
                            enter = fadeIn(tween(300)),
                            exit = fadeOut(tween(200)),
                            // Titik tengahnya sejajar dengan tombol antrean di bawahnya.
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = if (compact) 8.dp else 2.dp, bottom = 4.dp),
                        ) {
                            menuButton()
                        }
                    }
                } else {
                    // Held at a fixed line rather than through
                    // [LyricsUnavailableLine] or [LyricsLoadingLine]: those fade
                    // out after a few seconds, which here would leave the whole
                    // column blank for as long as the track keeps playing.
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            if (picking) {
                Box(Modifier.fillMaxWidth()) { pickBar() }
            }
        }
        overlay()
    }
}

/** One disc for translate, romanize and the lyrics provider. */
@Composable
internal fun LandscapeLyricsMenuButton(
    menu: LyricsGlobeMenu,
    loading: Boolean,
    active: Boolean,
    hazeState: HazeState,
) {
    val interaction = remember { MutableInteractionSource() }
    val compact = LocalLandscapeCompact.current
    Box(
        modifier = Modifier
            .size(if (compact) 32.dp else 40.dp)
            .onGloballyPositioned { menu.anchor = it.boundsInWindow() }
            .lyricsGlassDisc(active = active || menu.open, interaction = interaction, hazeState = hazeState)
            .clickable(interactionSource = interaction, indication = null) { menu.open = !menu.open },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                Modifier.size(if (compact) 16.dp else 18.dp),
                color = Color.White,
                strokeWidth = 1.7.dp,
            )
        } else {
            Icon(
                imageVector = ZenithIcons.Translate,
                contentDescription = stringResource(Res.string.translate_lyrics),
                tint = Color.White,
                modifier = Modifier.size(if (compact) 18.dp else 22.dp),
            )
        }
    }
}
