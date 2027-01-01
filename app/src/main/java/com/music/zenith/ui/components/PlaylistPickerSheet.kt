package com.music.zenith.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.toArgb
import com.music.zenith.data.settings.GlassBarMetrics
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.music.zenith.ui.components.backdrop.Backdrop
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.ui.text.style.TextAlign
import com.music.zenith.ui.screens.Chevron
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.music.zenith.ui.icons.SfIcons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.zenith.R
import com.music.zenith.data.model.PlaylistPrivacy
import com.music.zenith.data.model.ROW_ART_PX
import com.music.zenith.data.model.Song
import com.music.zenith.data.model.UserPlaylist
import com.music.zenith.data.model.artworkAt
import com.music.zenith.ui.components.thumbnailBorder
import com.music.zenith.ui.icons.ZenithIcons
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Where a track goes: one of the account's playlists, or a new one.
 *
 * Two panels in one sheet rather than a sheet that opens a dialog. Creating a
 * playlist here is nearly always in service of adding the track that opened
 * this — so the form comes back to the same place, and the create request
 * carries the track with it instead of leaving a new empty playlist behind
 * for the user to add to a second time. The sheet is full height from the
 * start, so swapping panels never moves the window.
 *
 * [song] is null when the flow started from the Library tab rather than from a
 * track, which is the one case where the header has no track to draw and
 * "New playlist" is the whole point of the sheet.
 *
 * Playlists are ticked rather than picked: one track often belongs in more
 * than one list, and a sheet that closed on the first tap meant opening it
 * again for each. [onAdd] gets every ticked playlist at once.
 *
 * [offline] is the same sheet over the device's own playlists, for a track
 * that is a file on it: nothing is saved to the account, so the new-playlist
 * form says where it goes instead and has no visibility to pick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    playlists: List<UserPlaylist>,
    loading: Boolean,
    onAdd: (List<UserPlaylist>) -> Unit,
    onCreate: (String, PlaylistPrivacy, Uri?) -> Unit,
    onDismiss: () -> Unit,
    song: Song? = null,
    startCreating: Boolean = false,
    offline: Boolean = false,
    onCreateMix: ((String, PlaylistPrivacy, Uri?) -> Unit)? = null,
    backdrop: Backdrop? = null,
) {
    var creating by remember { mutableStateOf(startCreating) }
    // By id rather than by value: the list is re-fetched under an open sheet,
    // and a refreshed row must stay ticked.
    var selected by remember { mutableStateOf(emptySet<String>()) }

    // Tinggi tetap: sheet lama tidak bisa ditarik ke layar penuh.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val source = backdrop ?: LocalAppBackdrop.current
    val glass = canUseGlasmioPlate(source)
    val engine = GlassEngines.current.takeIf { glass }
    LaunchedEffect(creating) { if (creating && engine == null) sheetState.expand() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val nativeClose = remember { arrayOfNulls<() -> Unit>(1) }
    // Once only: the sheet is still up, and tappable, while it slides away, and
    // a second tap on the tick would file the track a second time.
    var closing by remember { mutableStateOf(false) }
    val closeAfter: (() -> Unit) -> Unit = { action ->
        if (!closing) {
            closing = true
            action()
            if (engine != null) {
                // Sheet memanggil onDismiss sendiri setelah animasinya selesai.
                nativeClose[0]?.invoke()
            } else {
                scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
            }
        }
    }
    val title = stringResource(if (song != null) R.string.add_to_playlist else R.string.your_playlists)
    val confirmDescription = if (selected.isEmpty()) {
        stringResource(R.string.add_to_playlist)
    } else {
        pluralStringResource(R.plurals.add_to_playlists_count, selected.size, selected.size)
    }
    val confirm: () -> Unit = { closeAfter { onAdd(playlists.filter { it.playlistId in selected }) } }
    val onBack: () -> Unit = { if (creating && !startCreating) creating = false else closeAfter {} }

    var formReady by remember { mutableStateOf(false) }
    val formSubmit = remember { arrayOfNulls<() -> Unit>(1) }
    val formListState = rememberLazyListState()
    val form: @Composable (PaddingValues) -> Unit = { inset ->
        NewPlaylistForm(
            topInset = inset.calculateTopPadding(),
            onToolbar = if (engine != null) {
                { ready: Boolean, submit: () -> Unit ->
                    formReady = ready
                    formSubmit[0] = submit
                }
            } else {
                null
            },
            // Nowhere to go back to when the sheet opened straight onto
            // the form, so that bar closes it instead.
            onBack = if (startCreating) null else ({ creating = false }),
            onClose = { closeAfter {} },
            onCreate = { name, privacy, cover, mix ->
                closeAfter {
                    val createMix = onCreateMix
                    if (mix && createMix != null) {
                        createMix(name, privacy, cover)
                    } else {
                        onCreate(name, privacy, cover)
                    }
                }
            },
            offline = offline,
            // Mix disembunyikan sementara: fitur ini masih banyak bug.
            showMix = false,
        )
    }
    val list: @Composable ColumnScope.(PaddingValues) -> Unit = { inset ->
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = inset.calculateTopPadding() + 8.dp,
                bottom = inset.calculateBottomPadding() + 16.dp,
            ),
        ) {
            item(key = "new_playlist") {
                NewPlaylistRow(onClick = { creating = true })
                Spacer(Modifier.height(16.dp))
            }
            when {
                // Only while there is nothing to show: re-fetching under a
                // list that is already up would replace it with a spinner.
                loading && playlists.isEmpty() -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                playlists.isEmpty() -> item(key = "empty") {
                    Text(
                        text = stringResource(R.string.no_playlists_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                else -> itemsIndexed(playlists, key = { _, it -> it.playlistId }) { index, playlist ->
                    val ticked = playlist.playlistId in selected
                    PlaylistRow(
                        playlist = playlist,
                        selected = ticked,
                        first = index == 0,
                        last = index == playlists.lastIndex,
                        onClick = {
                            selected = if (ticked) selected - playlist.playlistId else selected + playlist.playlistId
                        },
                    )
                }
            }
        }
    }

    if (engine != null) {
        val canGoBack = creating && !startCreating
        val canConfirm = if (creating) formReady else selected.isNotEmpty()
        val createLabel = stringResource(R.string.create_playlist)
        engine.Sheet(
            source = remember(source) { source.asGlassSource() },
            title = if (creating) stringResource(R.string.new_playlist) else title,
            startExpanded = startCreating,
            expand = creating,
            // Form memakai state kosong supaya blur toolbar tidak ikut posisi daftar.
            listState = if (creating) formListState else listState,
            showToolbar = true,
            leading = {
                Icon(
                    if (canGoBack) SfIcons.ArrowBack else SfIcons.Close,
                    contentDescription = stringResource(if (canGoBack) R.string.back else R.string.close),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            },
            onLeading = onBack,
            confirm = {
                Icon(
                    SfIcons.Check,
                    contentDescription = if (creating) createLabel else confirmDescription,
                    tint = if (canConfirm) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                )
            },
            confirmEnabled = canConfirm,
            onConfirm = { if (creating) formSubmit[0]?.invoke() else confirm() },
            onDismiss = onDismiss,
        ) { cell, inset, close ->
            nativeClose[0] = close
            BackHandler(onBack = onBack)
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(surfaceVariant = cell)) {
                CompositionLocalProvider(
                    LocalPickerNativeSheet provides true,
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                ) {
                    if (creating) form(inset) else list(inset)
                }
            }
        }
        return
    }

    val classicGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetTint = MaterialTheme.colorScheme.background.copy(alpha = 0.66f)
    val cell = if (classicGlass) {
        Color.White.copy(alpha = if (dark) 0.09f else 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RectangleShape,
        // The rounded surface is drawn below.
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        // Back is this sheet's to carry out, below: left to M3 it closes the whole
        // sheet from either panel, and takes the ticks with it.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        BackHandler(onBack = onBack)
        KeyboardCornerFill(sheetTint.copy(alpha = 0.96f))

        val glassModifier = if (classicGlass) {
            val custom = popupGlassCustom()
            Modifier.liquidGlass(
                PickerSheetShape,
                surfaceTint = sheetTint,
                source = source,
                clarityOverride = popupGlassClarity(),
                // Blur diperkuat supaya isi di belakang sheet tidak terbaca.
                customOverride = custom.copy(blur = custom.blur * 2.5f),
                edgeDepth = GlassBarMetrics.layout.edgeDepth,
            )
        } else {
            Modifier.background(MaterialTheme.colorScheme.background)
        }

        ClassicSheetPanel(
            expanded = creating,
            onOutsideTap = { closeAfter {} },
            onSwipeAway = { closeAfter {} },
            panelModifier = Modifier.clip(PickerSheetShape).then(glassModifier),
        ) {
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(surfaceVariant = cell)) {
                CompositionLocalProvider(
                    LocalPickerClassicGlass provides source.takeIf { classicGlass },
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                ) {
                    BottomSheetDefaults.DragHandle(Modifier.align(Alignment.CenterHorizontally))
                    if (creating) {
                        form(PaddingValues())
                    } else {
                        SheetTopBar(
                            leadingIcon = SfIcons.Close,
                            leadingDescription = stringResource(R.string.close),
                            onLeading = { closeAfter {} },
                            confirmDescription = confirmDescription,
                            confirmEnabled = selected.isNotEmpty(),
                            onConfirm = confirm,
                            title = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            },
                        )
                        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        list(PaddingValues(bottom = navBottom))
                    }
                }
            }
        }
    }
}

/** True saat isi picker digambar di dalam sheet milik modul kaca. */
private val LocalPickerNativeSheet = staticCompositionLocalOf { false }

/** Backdrop untuk sheet kaca lama (Classic); null bila sheet itu tidak dipakai. */
private val LocalPickerClassicGlass = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Sheet M3 berhenti di atas keyboard, jadi sudut keyboard yang melengkung
 * memperlihatkan halaman. Background window dialog diisi setinggi keyboard.
 */
@Composable
private fun KeyboardCornerFill(color: Color) {
    val view = androidx.compose.ui.platform.LocalView.current
    val imeHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    androidx.compose.runtime.SideEffect {
        val window = generateSequence<Any>(view) { (it as? android.view.View)?.parent }
            .filterIsInstance<androidx.compose.ui.window.DialogWindowProvider>()
            .firstOrNull()
            ?.window ?: return@SideEffect
        val paint = android.graphics.Paint().apply { this.color = color.toArgb() }
        window.setBackgroundDrawable(
            object : android.graphics.drawable.Drawable() {
                override fun draw(canvas: android.graphics.Canvas) {
                    if (imeHeight <= 0) return
                    canvas.drawRect(
                        bounds.left.toFloat(),
                        (bounds.bottom - imeHeight).toFloat(),
                        bounds.right.toFloat(),
                        bounds.bottom.toFloat(),
                        paint,
                    )
                }

                override fun setAlpha(alpha: Int) = Unit

                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit

                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
            },
        )
    }
}

/**
 * Panel sheet Classic: tepi bawahnya selalu menempel di dasar layar, yang berubah
 * hanya tingginya, jadi tidak pernah ada celah saat ditarik. Di bawah tinggi awal
 * panel digeser turun, lalu ditutup.
 */
@Composable
private fun ClassicSheetPanel(
    expanded: Boolean,
    onOutsideTap: () -> Unit,
    onSwipeAway: () -> Unit,
    panelModifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val half = constraints.maxHeight * 0.62f
        val large = (
            constraints.maxHeight - WindowInsets.statusBars.getTop(density) - with(density) { 8.dp.toPx() }
            ).coerceAtLeast(half)
        val height = remember { Animatable(if (expanded) large else half) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(expanded, half, large) {
            if (expanded) height.animateTo(large, spring(dampingRatio = 0.9f, stiffness = 380f))
        }

        // dy positif = jari turun.
        fun dragBy(dy: Float) {
            val target = (height.value - dy).coerceIn(0f, large)
            scope.launch { height.snapTo(target) }
        }

        fun settle(velocity: Float) {
            val projected = height.value - velocity * 0.15f
            if (projected < half * 0.65f) {
                onSwipeAway()
            } else {
                val target = if (projected > (half + large) / 2f) large else half
                scope.launch {
                    height.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 380f), -velocity)
                }
            }
        }

        val connection = remember(half, large) {
            object : NestedScrollConnection {
                // Tarik ke atas: sheet membesar dulu, baru daftar ter-scroll.
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y >= 0f || height.value >= large) {
                        return Offset.Zero
                    }
                    dragBy(available.y)
                    return Offset(0f, available.y)
                }

                // Daftar sudah di puncak: tarikan turun mengecilkan sheet.
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) dragBy(available.y)
                    return available
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val now = height.value
                    if (kotlin.math.abs(now - half) < 1f || kotlin.math.abs(now - large) < 1f) return Velocity.Zero
                    settle(available.y)
                    return available
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                // Semua geseran ditangani di sini supaya sheet M3 tidak ikut bergerak.
                .draggable(
                    state = rememberDraggableState { dragBy(it) },
                    orientation = Orientation.Vertical,
                    onDragStopped = { settle(it) },
                ),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOutsideTap,
                    ),
            )
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .layout { measurable, outer ->
                        val current = height.value
                        val shown = maxOf(current, half).roundToInt()
                        // Kaca dilebihkan ke bawah layar supaya rim bawahnya tidak terlihat.
                        val placeable = measurable.measure(
                            Constraints.fixed(outer.maxWidth, shown + 32.dp.roundToPx()),
                        )
                        layout(placeable.width, shown) {
                            placeable.place(0, (half - current).coerceAtLeast(0f).roundToInt())
                        }
                    }
                    .then(panelModifier)
                    .pointerInput(Unit) {}
                    .padding(bottom = 32.dp)
                    .nestedScroll(connection),
                content = content,
            )
        }
    }
}

/** Alas kaca bulat untuk tombol ikon di top bar sheet. */
@Composable
private fun Modifier.sheetGlassCircle(): Modifier {
    if (LocalPickerNativeSheet.current) {
        return background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
    }
    if (LocalPickerClassicGlass.current != null) {
        // Tanpa sampling backdrop: tombol ada di atas sheet, bukan di atas halaman.
        return size(44.dp)
            .glassJelly()
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .liquidGlassRim(CircleShape)
    }
    val backdrop = LocalAppBackdrop.current
    return if (canUseGlasmioPlate(backdrop)) {
        glassJelly()
            .glasmioGlass(backdrop, CircleShape)
    } else {
        this
    }
}

/** Tombol utama sheet: kaca berwarna aksen, atau tombol Material saat kaca mati. */
@Composable
internal fun SheetGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val backdrop = LocalAppBackdrop.current
    val shape = RoundedCornerShape(26.dp)
    if (!canUseGlasmioPlate(backdrop)) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            modifier = modifier,
            content = content,
        )
        return
    }
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .glassJelly()
            .glasmioGlass(backdrop, shape)
            .clip(shape)
            .background(scheme.primary.copy(alpha = if (enabled) 0.82f else 0.24f))
            .clickable(
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides
                if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
        ) {
            content()
        }
    }
}

/**
 * Way out on the left, tick on the right, and whatever the panel wants to say
 * in between: the sheet's two panels share these, so the tick stays put when
 * one swaps for the other.
 */
@Composable
private fun SheetTopBar(
    leadingIcon: ImageVector,
    leadingDescription: String,
    onLeading: () -> Unit,
    confirmDescription: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    title: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) },
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (LocalPickerNativeSheet.current || LocalPickerClassicGlass.current != null) 16.dp else 8.dp,
                vertical = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onLeading, modifier = Modifier.sheetGlassCircle()) {
            Icon(
                leadingIcon,
                contentDescription = leadingDescription,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        title()
        IconButton(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.sheetGlassCircle(),
        ) {
            Icon(
                SfIcons.Check,
                contentDescription = confirmDescription,
                tint = if (confirmEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
            )
        }
    }
}

private val PickerSheetShape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp)
private val PickerCellRadius = 26.dp

/** The first row of the sheet, alone in its own card. */
@Composable
private fun NewPlaylistRow(onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(PickerCellRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = ZenithIcons.Plus,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.new_playlist),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Chevron()
    }
}

/** One cell of the playlist card; the first and last rows round its corners. */
@Composable
private fun PlaylistRow(
    playlist: UserPlaylist,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val top = if (first) PickerCellRadius else 0.dp
    val bottom = if (last) PickerCellRadius else 0.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        if (!first) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = playlist.thumbnailUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .thumbnailBorder(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.background),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlist.subtitle.isNotBlank()) {
                    Text(
                        text = playlist.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * Name and visibility, and nothing else. YouTube also takes a description,
 * which nobody fills in from a phone at the moment of saving a song.
 */
@Composable
private fun NewPlaylistForm(
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    onCreate: (String, PlaylistPrivacy, Uri?, Boolean) -> Unit,
    offline: Boolean,
    showMix: Boolean = false,
    topInset: Dp = 0.dp,
    onToolbar: ((Boolean, () -> Unit) -> Unit)? = null,
) {
    var name by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var nameFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked != null) cover = picked
    }

    // The form exists to be typed into; opening it with the keyboard already
    // up saves the tap that would otherwise always follow.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val submitAs: (Boolean) -> Unit = { mix ->
        if (name.isNotBlank()) {
            focusManager.clearFocus()
            onCreate(name, privacy, if (offline) null else cover, mix)
        }
    }
    val submit: () -> Unit = { submitAs(false) }

    Column(
        Modifier
            .fillMaxWidth()
            // Sheet milik modul kaca sudah menghindari keyboard sendiri.
            .then(if (LocalPickerNativeSheet.current) Modifier else Modifier.imePadding())
            .verticalScroll(rememberScrollState()),
    ) {
        if (onToolbar != null) {
            // Toolbar milik sheet; form hanya melaporkan status tombol centang.
            androidx.compose.runtime.SideEffect { onToolbar(name.isNotBlank(), submit) }
            Spacer(Modifier.height(topInset))
        } else {
            SheetTopBar(
                leadingIcon = if (onBack != null) SfIcons.ArrowBack else SfIcons.Close,
                leadingDescription = stringResource(if (onBack != null) R.string.back else R.string.close),
                onLeading = {
                    focusManager.clearFocus()
                    (onBack ?: onClose)()
                },
                confirmDescription = stringResource(R.string.create_playlist),
                confirmEnabled = name.isNotBlank(),
                onConfirm = submit,
                title = {
                    Text(
                        text = stringResource(R.string.new_playlist),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                },
            )
        }

        // Cover dari galeri, dengan pratinjaunya langsung di kotak ini.
        if (!offline) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            focusManager.clearFocus()
                            pickCover.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val picked = cover
                    if (picked != null) {
                        AsyncImage(
                            model = picked,
                            contentDescription = stringResource(R.string.playlist_cover_change),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.playlist_cover_change),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { cover = null },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.playlist_cover_remove),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.playlist_cover_add),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(PickerCellRadius))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 20.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (name.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_name),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { nameFocused = it.isFocused },
                )
            }
            if (name.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { name = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // A playlist on the device is seen by whoever holds the device.
        if (!offline) {
            Text(
                text = stringResource(R.string.who_can_see_it),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 36.dp, end = 36.dp, bottom = 8.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(PickerCellRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                PlaylistPrivacy.entries.forEachIndexed { index, option ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 56.dp, end = 20.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    PrivacyOptionRow(
                        option = option,
                        selected = option == privacy,
                        onClick = {
                            focusManager.clearFocus()
                            privacy = option
                        },
                    )
                }
            }
        }
        Text(
            text = stringResource(
                if (offline) R.string.saved_on_this_device else R.string.saved_to_youtube_music_account,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 16.dp),
        )
        // Mix: playlist khusus tempat transisi custom (titik, panjang, kurva) bisa diedit.
        if (showMix) {
            androidx.compose.material3.OutlinedButton(
                onClick = { submitAs(true) },
                // Dimatikan sementara: fitur Mix masih banyak bug.
                enabled = false,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
                    .height(52.dp),
            ) {
                Text(
                    text = "Buat Mix",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

private val PlaylistPrivacy.hint: Int
    get() = when (this) {
        PlaylistPrivacy.PRIVATE -> R.string.playlist_privacy_private_hint
        PlaylistPrivacy.UNLISTED -> R.string.playlist_privacy_unlisted_hint
        PlaylistPrivacy.PUBLIC -> R.string.playlist_privacy_public_hint
    }

/** Satu baris penuh per pilihan: label tidak lagi terpotong ("Publi / c") di layar sempit. */
@Composable
private fun PrivacyOptionRow(option: PlaylistPrivacy, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = option.label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(option.hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Tempat centang selalu disediakan supaya teks tidak bergeser.
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                Icon(
                    imageVector = SfIcons.Check,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Renaming one of the account's playlists: what [BrowseActionsMenu]'s Rename
 * hands on to, raised by the host as a sheet of its own — a text field and its
 * keyboard have no place on a floating menu. Same reason the create form lives
 * inside [PlaylistPickerSheet].
 */
@Composable
internal fun RenamePlaylistForm(
    playlist: UserPlaylist,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Ganti cover dari galeri; Uri null = hapus cover kustom. Null menyembunyikan bagian cover. */
    onChangeCover: ((Uri?) -> Unit)? = null,
) {
    var name by remember { mutableStateOf(playlist.title) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var coverRemoved by remember { mutableStateOf(false) }
    var nameFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked != null) {
            cover = picked
            coverRemoved = false
        }
    }

    // Tombol simpan ikut digulirkan ke area yang terlihat saat keyboard naik,
    // sehingga kolom nama (tepat di atasnya) tidak tertutup keyboard.
    val saveBring = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    var imeUp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        // Pengaman: tidak memakai delay tetap. Tinggi keyboard dipantau, dan
        // setiap kali berubah (animasi naik/turun, ganti keyboard, gesture
        // insets) scroll dibatalkan lalu diulang. Tombol Save baru
        // digulirkan ke area terlihat setelah tinggi keyboard benar-benar
        // berhenti berubah, sehingga kolom nama di atasnya ikut terlihat.
        snapshotFlow { imeInsets.getBottom(density) }
            .distinctUntilChanged()
            .collectLatest { bottom ->
                imeUp = bottom > 0
                if (bottom > 0) {
                    delay(120)
                    saveBring.bringIntoView()
                }
            }
    }
    // Pratinjau cover mengecil saat keyboard naik supaya kolom nama dan Save
    // selalu muat di area sisa, juga di layar pendek.
    val coverSize by animateDpAsState(
        targetValue = if (imeUp) 80.dp else 128.dp,
        label = "renameCoverSize",
    )

    val changed = cover != null || coverRemoved || name != playlist.title
    val submit: () -> Unit = {
        if (name.isNotBlank() && changed) {
            focusManager.clearFocus()
            val picked = cover
            if (onChangeCover != null) {
                if (picked != null) onChangeCover(picked) else if (coverRemoved) onChangeCover(null)
            }
            onRename(name)
        }
    }

    // The form opens with the keyboard already up, which on a bottom sheet
    // would otherwise sit over the button the form exists to reach.
    Column(
        modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 22.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.glassJelly()) {
                Icon(
                    SfIcons.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = stringResource(R.string.rename_playlist),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        // Cover: pratinjau langsung, ketuk untuk memilih dari galeri.
        if (onChangeCover != null) {
            val shown: Any? = when {
                cover != null -> cover
                coverRemoved -> null
                else -> playlist.thumbnailUrl
            }
            // Hanya cover kustom (dari galeri) yang bisa dihapus.
            val removable = cover != null ||
                (!coverRemoved && playlist.thumbnailUrl?.startsWith("file:") == true)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            focusManager.clearFocus()
                            pickCover.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (shown != null) {
                        AsyncImage(
                            model = shown,
                            contentDescription = stringResource(R.string.playlist_cover_change),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.playlist_cover_change),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.playlist_cover_add),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (removable) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable {
                                    if (cover != null) cover = null else coverRemoved = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.playlist_cover_remove),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    1.5.dp,
                    if (nameFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    RoundedCornerShape(14.dp),
                )
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { nameFocused = it.isFocused },
            )
            if (name.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { name = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Button(
            onClick = submit,
            enabled = name.isNotBlank() && changed,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .bringIntoViewRequester(saveBring)
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .height(52.dp),
        ) {
            Text(
                text = stringResource(R.string.save_name),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

/**
 * The glyph that says what a visibility actually means — a padlock, a shared
 * link, a globe. Three words that all sound like degrees of the same thing
 * read much faster as three different shapes.
 */
private val PlaylistPrivacy.icon: ImageVector
    get() = when (this) {
        PlaylistPrivacy.PRIVATE -> Icons.Rounded.Lock
        PlaylistPrivacy.UNLISTED -> Icons.Rounded.Link
        PlaylistPrivacy.PUBLIC -> Icons.Rounded.Public
    }


