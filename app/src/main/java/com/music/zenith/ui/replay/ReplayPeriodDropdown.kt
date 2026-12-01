package com.music.zenith.ui.replay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.data.stats.ReplayPeriod
import com.music.zenith.ui.components.GLASS_JELLY_PRESS
import com.music.zenith.ui.components.GLASS_JELLY_PRESS_WIDE
import com.music.zenith.ui.components.IosMenuRow
import com.music.zenith.ui.components.IosMenuScrollEnvironment
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.zenith.ui.components.glassJelly
import com.music.zenith.ui.components.iosMenuColors
import com.music.zenith.ui.components.iosMenuJelly
import com.music.zenith.ui.components.iosMenuTouchHost
import com.music.zenith.ui.components.isGlassSupported
import com.music.zenith.ui.components.liquidGlassRim
import com.music.zenith.ui.components.menuBackdropFrost
import com.music.zenith.ui.components.rememberJellyMenuTouch
import com.music.zenith.ui.components.touchGlow
import com.music.zenith.ui.icons.SfIcons
import kotlin.math.roundToInt

/** The period pill's height, also the room the heading keeps free for it. */
internal val PERIOD_PILL_HEIGHT = 42.dp

/** The purple the glass controls on this page lean towards. */
internal val ReplayGlassTint = Color(0xFFB45CF0)

private val PERIOD_MENU_WIDTH = 216.dp
private val ESTIMATED_LIST_HEIGHT = 192.dp

/**
 * Where the period pill sits, and whether its menu is open.
 *
 * The pill is drawn by [ReplayPeriodOverlay] over the list rather than inside
 * it, so growing into a menu never pushes the cards below around. The heading
 * only keeps a blank slot and reports where that slot is.
 */
@Stable
internal class ReplayPeriodMenuState {
    var open by mutableStateOf(false)
    var restY by mutableFloatStateOf(-1f)
    var rootY by mutableFloatStateOf(0f)
}

internal fun Modifier.replayMenuRoot(menu: ReplayPeriodMenuState): Modifier =
    onGloballyPositioned { menu.rootY = it.positionInRoot().y }

internal fun Modifier.replayPeriodAnchor(
    menu: ReplayPeriodMenuState,
    listState: LazyListState,
): Modifier = onGloballyPositioned {
    if (listState.firstVisibleItemIndex == 0) {
        menu.restY = it.positionInRoot().y + listState.firstVisibleItemScrollOffset
    }
}

/**
 * Liquid-glass look for in-page controls: tint, a soft sheen from the top, the
 * glass rim and a bright hairline, with the same jelly press as the Charts
 * button. The page is what the app records as the glass backdrop, so these
 * controls cannot sample it themselves — fill plus rim, like the Play pills.
 */
@Composable
internal fun Modifier.replayGlass(
    shape: CornerBasedShape,
    dark: Boolean,
    tint: Color = ReplayGlassTint,
    tintAlpha: Float = if (dark) 0.34f else 0.26f,
    sheen: Float = 1f,
    wide: Boolean = false,
): Modifier = this
    .glassJelly(if (wide) GLASS_JELLY_PRESS_WIDE else GLASS_JELLY_PRESS)
    .clip(shape)
    .background(tint.copy(alpha = tintAlpha), shape)
    .background(
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = (if (dark) 0.16f else 0.40f) * sheen),
                Color.White.copy(alpha = (if (dark) 0.02f else 0.06f) * sheen),
            ),
        ),
        shape,
    )
    .liquidGlassRim(shape)
    .border(0.6.dp, Color.White.copy(alpha = if (dark) 0.26f else 0.70f), shape)

/** The page's period menu, its scrim and its position, drawn over the list. */
@Composable
internal fun BoxScope.ReplayPeriodOverlay(
    menu: ReplayPeriodMenuState,
    listState: LazyListState,
    selected: ReplayPeriod,
    onSelect: (ReplayPeriod) -> Unit,
    backdrop: Backdrop?,
    onMenuOpenChange: (Boolean) -> Unit,
) {
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    LaunchedEffect(atTop) { if (!atTop) menu.open = false }
    LaunchedEffect(menu.open) { onMenuOpenChange(menu.open) }
    DisposableEffect(Unit) { onDispose { onMenuOpenChange(false) } }
    if (menu.open) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { menu.open = false } },
        )
    }
    if (atTop && menu.restY >= 0f) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = PAGE_GUTTER + 4.dp)
                .offset {
                    IntOffset(
                        0,
                        (menu.restY - menu.rootY - listState.firstVisibleItemScrollOffset).roundToInt(),
                    )
                },
        ) {
            ReplayPeriodDropdown(
                selected = selected,
                expanded = menu.open,
                onExpandedChange = { menu.open = it },
                onPick = {
                    menu.open = false
                    onSelect(it)
                },
                backdrop = backdrop,
            )
        }
    }
}

/**
 * The period picker as ONE glass box, as on the Charts page: the capsule widens
 * and drops down into the list of periods, and folds back on close.
 */
@Composable
internal fun ReplayPeriodDropdown(
    selected: ReplayPeriod,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPick: (ReplayPeriod) -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = iosMenuColors()
    val dark = colors.dark
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val still = backdrop as? SnapshotBackdrop
    val frost = backdrop != null && !reduceDynamicBlur && isGlassSupported() &&
        (still == null || still.hasStill)
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
        label = "replayPeriodDropdown",
    )
    val p = progress.coerceIn(0f, 1f)
    BackHandler(enabled = expanded) { onExpandedChange(false) }
    val touch = rememberJellyMenuTouch()

    val label = selected.localizedChip(context)
    var collapsedWidth by remember(label) { mutableStateOf(0.dp) }
    var listHeight by remember { mutableStateOf(ESTIMATED_LIST_HEIGHT) }
    val shape = remember { RoundedCornerShape(24.dp) }
    val slab = if (frost) colors.fill.copy(alpha = 0.55f) else colors.fill
    val glassFill = ReplayGlassTint.copy(alpha = if (dark) 0.34f else 0.26f)
    val fill = lerpColor(glassFill, slab, p)
    val sheen = 1f - p
    val edge = lerpColor(Color.White.copy(alpha = if (dark) 0.26f else 0.70f), colors.rim, p)
    val widthModifier = if (collapsedWidth > 0.dp) {
        Modifier.width(lerpDp(collapsedWidth, maxOf(collapsedWidth, PERIOD_MENU_WIDTH), p))
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .iosMenuJelly(touch, 1f, 0f)
            .then(widthModifier)
            .shadow(lerpDp(0.dp, 20.dp, p), shape, clip = false)
            .clip(shape)
            .then(
                if (frost && p > 0f && backdrop != null) {
                    Modifier.menuBackdropFrost(backdrop, shape, fill)
                } else {
                    Modifier.background(fill, shape)
                },
            )
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = (if (dark) 0.16f else 0.40f) * sheen),
                        Color.White.copy(alpha = (if (dark) 0.02f else 0.06f) * sheen),
                    ),
                ),
                shape,
            )
            .liquidGlassRim(shape)
            .border(0.6.dp, edge, shape)
            .touchGlow()
            .iosMenuTouchHost(touch, colors.pressed),
    ) {
        IosMenuScrollEnvironment(touch) {
            Row(
                modifier = Modifier
                    .onSizeChanged {
                        if (collapsedWidth == 0.dp) collapsedWidth = with(density) { it.width.toDp() }
                    }
                    .then(if (collapsedWidth > 0.dp) Modifier.fillMaxWidth() else Modifier)
                    .height(PERIOD_PILL_HEIGHT)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onExpandedChange(!expanded) },
                    )
                    .padding(start = 18.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    color = colors.label,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
                )
                DownChevron(
                    color = colors.label.copy(alpha = 0.75f),
                    modifier = Modifier.graphicsLayer { rotationZ = 180f * p },
                )
            }
            if (p > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(lerpDp(0.dp, listHeight, p))
                        .clipToBounds()
                        .graphicsLayer { alpha = ((p - 0.1f) / 0.6f).coerceIn(0f, 1f) },
                ) {
                    Column(
                        Modifier
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            .padding(bottom = 6.dp)
                            .onSizeChanged { listHeight = with(density) { it.height.toDp() } },
                    ) {
                        ReplayPeriod.entries.forEach { period ->
                            IosMenuRow(
                                label = period.localizedChip(context),
                                icon = if (period == selected) SfIcons.Check else null,
                                onClick = { onPick(period) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The single down chevron of an iOS pop-up button, drawn rather than loaded. */
@Composable
private fun DownChevron(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 12.dp, height = 7.dp)) {
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width / 2f, size.height)
            lineTo(size.width, 0f)
        }
        drawPath(path, color, style = stroke)
    }
}

/**
 * The foot of an artist card, as on Apple Music: the artwork again, blurred,
 * faded in from the middle of the card down, so the name and minutes sit on
 * frosted picture rather than on a flat dark ramp.
 */
@Composable
internal fun BoxScope.ReplayCardBottomBlur(model: Any?, cardWidth: Dp, cardHeight: Dp) {
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(cardHeight * 0.40f)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Black),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .requiredSize(cardWidth, cardHeight)
                .blur(26.dp),
        )
    }
}