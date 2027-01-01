package com.music.zenith.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    /** Kaca yang sama dengan pill mini player, dengan bentuk yang bisa berubah. */
    @Composable
    fun PillSurface(source: GlassSource, shape: androidx.compose.foundation.shape.RoundedCornerShape, modifier: Modifier)

    /** Sheet penuh milik modul kaca: detent, gestur geser, dan toolbar menyatu. */
    @Composable
    fun Sheet(
        source: GlassSource,
        title: String,
        startExpanded: Boolean,
        expand: Boolean,
        listState: LazyListState,
        showToolbar: Boolean,
        leading: @Composable () -> Unit,
        onLeading: () -> Unit,
        confirm: @Composable () -> Unit,
        confirmEnabled: Boolean,
        onConfirm: () -> Unit,
        onDismiss: () -> Unit,
        content: @Composable ColumnScope.(androidx.compose.ui.graphics.Color, PaddingValues, () -> Unit) -> Unit,
    )

    @Composable
    fun pressLight(modifier: Modifier, enabled: Boolean): Modifier

    /** Material kaca tanpa sampling latar, untuk tombol yang ikut di-scroll. */
    @Composable
    fun staticGlass(
        modifier: Modifier,
        shape: Shape,
        container: androidx.compose.ui.graphics.Color,
        dark: Boolean,
    ): Modifier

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
        /** True selagi panel player menggantikan mini player: kapsul kacanya disembunyikan. */
        nowPlayingHidden: () -> Boolean,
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
        /** Rekaman latar menu kaca; null di luar menu, lensa memakai warna card. */
        menuSource: GlassSource?,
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

    private val engine: GlassEngine? by lazy {
        runCatching {
            Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance() as GlassEngine
        }.getOrNull()
    }

    /** Pilihan pengguna: true = glass terbaru, false = glass lama. */
    var useNewGlass by mutableStateOf(true)

    val hasNewGlass: Boolean get() = engine != null

    /** Null saat glass lama dipilih, sehingga semua permukaan memakai glass lama. */
    val current: GlassEngine? get() = if (useNewGlass) engine else null
}