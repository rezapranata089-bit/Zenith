package com.music.zenith.ui.components

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.model.Song
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.zenith.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import com.music.zenith.ui.player.PlayerDock

private class AppGlassSource(private val source: Backdrop) : GlassSource {
    override val isCoordinatesDependent: Boolean
        get() = source.isCoordinatesDependent

    override fun DrawScope.draw(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(source) { drawBackdrop(density, coordinates, layerBlock) }
    }
}

internal fun Backdrop.asGlassSource(): GlassSource = AppGlassSource(this)

@Composable
internal fun canUseGlasmioPlate(backdrop: Backdrop?): Boolean {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val glassOn = LocalLiquidGlassEnabled.current && isGlassSupported()
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        GlassEngines.current != null &&
        glassOn && !reduceDynamicBlur && backdrop != null &&
        !(backdrop is SnapshotBackdrop && !backdrop.hasStill)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun Modifier.glasmioGlass(
    backdrop: Backdrop,
    shape: Shape,
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f,
): Modifier {
    val engine = GlassEngines.current ?: return this
    val source = remember(backdrop) { AppGlassSource(backdrop) }
    return engine.glass(this, source, shape, dark)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun GlasmioPlate(backdrop: Backdrop, corner: Dp, modifier: Modifier = Modifier) {
    val engine = GlassEngines.current ?: return
    val source = remember(backdrop) { AppGlassSource(backdrop) }
    engine.Plate(source, corner, modifier)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun GlasmioPillSurface(
    backdrop: Backdrop,
    shape: androidx.compose.foundation.shape.RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    val engine = GlassEngines.current ?: return
    val source = remember(backdrop) { AppGlassSource(backdrop) }
    engine.PillSurface(source, shape, modifier)
}

/** Null bila glass baru tidak tersedia, sehingga pemanggil memakai glass lama. */
@Composable
fun Modifier.glasmioStaticGlass(shape: Shape, container: Color): Modifier? {
    val glassOn = LocalLiquidGlassEnabled.current && isGlassSupported()
    val engine = GlassEngines.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || engine == null || !glassOn) return null
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return engine.staticGlass(this, shape, container, dark)
}

@Composable
fun Modifier.glasmioPressLight(enabled: Boolean = true): Modifier {
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val engine = GlassEngines.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || engine == null) return this
    return engine.pressLight(this, enabled && !reduceMotion)
}

@Composable
internal fun rememberGlasmioPageBackdrop(enabled: Boolean): GlassPageBackdrop? {
    val engine = GlassEngines.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !enabled || engine == null) return null
    return engine.rememberPageBackdrop()
}

internal fun Modifier.recordForGlasmio(backdrop: GlassPageBackdrop?): Modifier =
    backdrop?.record(this) ?: this

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun GlasmioNavBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    scrollConnection: FloatingTabBarScrollConnection,
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    controlsLocked: Boolean,
    onBlockedControl: () -> Unit,
    dock: PlayerDock?,
    pull: MiniPlayerPull?,
    searchSeparate: Boolean,
    backdrop: GlassPageBackdrop,
    modifier: Modifier = Modifier,
) {
    val engine = GlassEngines.current ?: return
    val reduceTransparency by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val contentColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color.White else Color.Black
    val items = remember(tabs) { tabs.map { it.label to it.icon } }
    val nowPlaying: (@Composable (Boolean, () -> Float) -> Unit)? = if (song != null) {
        { compact, progress ->
            GlassNowPlaying(
                song = song,
                isInline = compact,
                inlineProgress = progress,
                isPlaying = isPlaying,
                isLoading = isLoading,
                contentColor = contentColor,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onExpand = onExpand,
                controlsLocked = controlsLocked,
                onBlockedControl = onBlockedControl,
                dock = dock,
                pull = pull,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        null
    }
    engine.NavBar(
        tabs = items,
        selectedIndex = selectedIndex,
        onTabSelected = onTabSelected,
        isInline = scrollConnection.isInline,
        scrollHint = scrollConnection.scrollHint,
        onExpandBar = { scrollConnection.expand() },
        nowPlaying = nowPlaying,
        searchSeparate = searchSeparate,
        panelTravel = { dock?.panelBottomTravel() ?: 0f },
        nowPlayingHidden = { dock?.panelShown == true },
        reduceTransparency = reduceTransparency,
        backdrop = backdrop,
        modifier = modifier.windowInsetsPadding(floatingBarInsets),
    )
}