package com.music.zenith.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

/** Rekaman milik app yang bisa disampling oleh kaca. */
interface GlassSource {
    val isCoordinatesDependent: Boolean

    fun DrawScope.draw(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    )
}

/** Rekaman halaman untuk navbar kaca. */
interface GlassPageBackdrop {
    fun record(modifier: Modifier): Modifier
}

interface GlassEngine {
    @Composable
    fun glass(modifier: Modifier, source: GlassSource, shape: Shape, dark: Boolean): Modifier

    @Composable
    fun Plate(source: GlassSource, corner: Dp, modifier: Modifier)

    @Composable
    fun pressLight(modifier: Modifier, enabled: Boolean): Modifier

    @Composable
    fun rememberPageBackdrop(): GlassPageBackdrop

    @Composable
    fun NavBar(
        tabs: List<Pair<String, ImageVector>>,
        selectedIndex: Int,
        onTabSelected: (Int) -> Unit,
        isInline: Boolean,
        scrollHint: Float,
        onExpandBar: () -> Unit,
        nowPlaying: (@Composable (Boolean, () -> Float) -> Unit)?,
        searchSeparate: Boolean,
        panelTravel: () -> Float,
        reduceTransparency: Boolean,
        backdrop: GlassPageBackdrop,
        modifier: Modifier,
    )

    @Composable
    fun Switch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier, enabled: Boolean)

    @Composable
    fun Slider(
        value: Float,
        onValueChange: (Float) -> Unit,
        valueRange: ClosedFloatingPointRange<Float>,
        modifier: Modifier,
        enabled: Boolean,
        activeColor: androidx.compose.ui.graphics.Color,
    )

    @Composable
    fun SegmentedControl(
        options: List<String>,
        selectedIndex: Int?,
        onSelect: (Int) -> Unit,
        modifier: Modifier,
        enabled: Boolean,
    )
}

object GlassEngines {
    private const val IMPLEMENTATION = "com.music.zenith.applemusicblur.GlassEngineImpl"

    val current: GlassEngine? by lazy {
        runCatching {
            Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance() as GlassEngine
        }.getOrNull()
    }
}