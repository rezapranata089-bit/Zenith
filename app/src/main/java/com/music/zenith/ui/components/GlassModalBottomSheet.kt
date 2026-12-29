package com.music.zenith.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Sheet kaca yang langsung tinggi penuh, dipasok ke sharedUi lewat LocalGlassSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassExpandedSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        content = content,
    )
}

/** Bottom sheet dengan alas kaca Glasmio; warna solid bila kaca tidak tersedia. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalAppBackdrop.current
    val glass = canUseGlasmioPlate(backdrop)
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = shape,
        containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = null,
        // Sisakan status bar supaya judul sheet tinggi penuh tidak tertutup.
        contentWindowInsets = { WindowInsets.statusBars.only(WindowInsetsSides.Top) },
    ) {
        // Kaca dipasang di isi sheet supaya ikut bergerak saat sheet digeser.
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (glass) Modifier.glasmioGlass(backdrop, shape) else Modifier)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                BottomSheetDefaults.DragHandle()
            }
            content()
        }
    }
}