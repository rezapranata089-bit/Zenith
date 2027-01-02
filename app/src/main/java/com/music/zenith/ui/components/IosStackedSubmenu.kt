package com.music.zenith.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.data.settings.GlassBarMetrics
import com.music.zenith.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.zenith.ui.player.PlayerBackHandler


@Composable
internal fun IosStackedSubmenu(
    open: Boolean,
    onBack: () -> Unit,
    parent: @Composable ColumnScope.() -> Unit,
    child: @Composable ColumnScope.() -> Unit,
    /**
     * Bila diisi, submenu jadi kartu selebar ini di kanan atas yang tidak ikut
     * menentukan ukuran panel, jadi panel tidak loncat saat dibuka atau ditutup.
     */
    childWidth: Dp = Dp.Unspecified,
) {
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val target = if (open) 1f else 0f
    val geometrySpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(if (open) 0.85f else 1f, 246.7f, 0.001f)
    }
    val appearanceSpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(1f, if (open) 987f else 158f, 0.001f)
    }
    val geometry = animateFloatAsState(target, geometrySpec, label = "submenuGeometry")
    val appearance = animateFloatAsState(target, appearanceSpec, label = "submenuAppearance")
    val childShown by remember(open) { derivedStateOf { open || appearance.value > 0.01f } }
    val colors = iosMenuColors()
    val shape = RoundedCornerShape(24.dp)
    val backdrop = LocalMenuBackdrop.current
    val glasmioPlate = canUseGlasmioPlate(backdrop)
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // Glass Classic: dipakai saat glass baru mati, dengan backdrop yang sama dengan menu induk.
    val classicGlass = !glasmioPlate && LocalLiquidGlassEnabled.current && isGlassSupported() &&
        !reduceDynamicBlur && backdrop != null && !(backdrop is SnapshotBackdrop && !backdrop.hasStill)

    PlayerBackHandler(enabled = open, onBack = onBack)

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = geometry.value.coerceIn(0f, 1f)
                    scaleX = 1f - 0.03f * p
                    scaleY = 1f - 0.03f * p
                    alpha = 1f - 0.5f * p
                },
        ) {
            val touch = LocalIosMenuTouch.current
            CompositionLocalProvider(LocalIosMenuTouch provides if (childShown) null else touch) {
                parent()
            }
        }
        if (childShown) {
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBack,
                    ),
            )
            Box(
                Modifier
                    .then(
                        if (childWidth != Dp.Unspecified) {
                            Modifier
                                .matchParentSize()
                                .wrapContentSize(Alignment.TopEnd)
                                .padding(6.dp)
                                .width(childWidth)
                        } else {
                            Modifier.padding(horizontal = 6.dp).fillMaxWidth()
                        },
                    )
                    .graphicsLayer {
                        val p = geometry.value
                        transformOrigin = if (childWidth != Dp.Unspecified) {
                            TransformOrigin(1f, 0f)
                        } else {
                            TransformOrigin(0.5f, 1f)
                        }
                        scaleX = 0.92f + 0.08f * p
                        scaleY = 0.6f + 0.4f * p
                        alpha = appearance.value.coerceIn(0f, 1f)
                    }
                    // Tanpa shadow elevasi: bayangannya terpotong lurus oleh
                    // verticalScroll induk dan tembus lewat permukaan kaca.
                    .clip(shape)
                    .then(
                        if (glasmioPlate) {
                            Modifier
                        } else if (classicGlass) {
                            Modifier
                                .liquidGlass(
                                    shape = shape,
                                    source = backdrop,
                                    clarityOverride = popupGlassClarity(),
                                    customOverride = popupGlassCustom(),
                                    edgeDepth = GlassBarMetrics.layout.edgeDepth,
                                )
                                .popupShade(if (colors.dark) 1f else 0.5f)
                        } else {
                            Modifier
                                .background(colors.fill.copy(alpha = 0.96f))
                                .border(0.5.dp, colors.rim, shape)
                        },
                    )
                    .fluidTapGlow(enabled = glasmioPlate && backdrop != null, reduceMotion = reduceMotion)
                    .pointerInput(Unit) {},
            ) {
                if (glasmioPlate && backdrop != null) {
                    GlasmioPlate(backdrop, 24.dp, Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().popupShade(if (colors.dark) 1f else 0.5f))
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (childWidth != Dp.Unspecified) {
                                Modifier.verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            },
                        )
                        .padding(vertical = 6.dp),
                    content = child,
                )
            }
        }
    }
}