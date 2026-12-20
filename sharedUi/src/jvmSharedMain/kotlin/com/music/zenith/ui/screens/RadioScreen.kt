package com.music.zenith.ui.screens

import com.music.zenith.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.zenith.data.model.RadioShelf
import com.music.zenith.data.model.RadioShelfKind
import com.music.zenith.data.model.RadioStation
import com.music.zenith.data.model.UiState
import com.music.zenith.ui.components.EditorialShelfSkeleton
import com.music.zenith.ui.components.ElasticRefreshState
import com.music.zenith.ui.components.MessageState
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.components.PullToRefresh
import com.music.zenith.ui.components.SHELF_CARD_WIDTH
import com.music.zenith.ui.components.ShelfRow
import com.music.zenith.ui.components.ShelfSkeleton
import com.music.zenith.ui.components.instantPressClickable
import com.music.zenith.ui.components.shelfStagger

/*
 * The Radio tab, laid out the way Apple Music's is: the big heading, one
 * featured live station as a tall gradient card, then shelves of square
 * station tiles. Press, stagger, skeleton and pull-to-refresh motion are the
 * app's own shared components.
 */

private val RadioHeroShape = RoundedCornerShape(24.dp)
private val RadioTileShape = RoundedCornerShape(14.dp)

private val RadioTones = listOf(
    Color(0xFFFF5A3C), Color(0xFFFF4F8B), Color(0xFF8F5BFF), Color(0xFF3D7BFF),
    Color(0xFFFFA11F), Color(0xFF18B5D6), Color(0xFF1FCB8A), Color(0xFFE5484D),
)

private fun radioTone(name: String): Color =
    RadioTones[(name.hashCode() and Int.MAX_VALUE) % RadioTones.size]

private fun stationSubtitle(station: RadioStation): String =
    listOf(station.genre.replaceFirstChar { it.uppercase() }, station.country)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

@Composable
fun RadioScreen(
    state: UiState<List<RadioShelf>>,
    listState: LazyListState,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: ElasticRefreshState,
    contentPadding: PaddingValues,
    onStationClick: (RadioStation) -> Unit,
    modifier: Modifier = Modifier,
    /** The station playing now, by [RadioStation.id]; null when something else is. */
    playingStationId: String? = null,
    isPlaying: Boolean = false,
    showTitle: Boolean = true,
) {
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        topInset = contentPadding.calculateTopPadding(),
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = if (showTitle) {
                PaddingValues(
                    top = (contentPadding.calculateTopPadding() - HOME_TITLE_LIFT).coerceAtLeast(0.dp),
                    bottom = contentPadding.calculateBottomPadding(),
                )
            } else {
                contentPadding
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showTitle) {
                item(key = "radio-title") {
                    Text(
                        text = stringResource(Res.string.radio),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(
                            start = PAGE_GUTTER,
                            end = PAGE_GUTTER,
                            top = 8.dp,
                            bottom = 14.dp,
                        ),
                    )
                }
            }
            when (state) {
                UiState.Loading -> {
                    item(key = "radio-skeleton-hero") { EditorialShelfSkeleton() }
                    item(key = "radio-skeleton-shelf") { ShelfSkeleton(index = 1) }
                }
                is UiState.Error -> item(key = "radio-error") {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> radioShelves(
                    shelves = state.data,
                    playingStationId = playingStationId,
                    isPlaying = isPlaying,
                    onStationClick = onStationClick,
                )
            }
        }
    }
}

private fun LazyListScope.radioShelves(
    shelves: List<RadioShelf>,
    playingStationId: String?,
    isPlaying: Boolean,
    onStationClick: (RadioStation) -> Unit,
) {
    val hero = shelves.firstOrNull()?.stations?.firstOrNull()
    if (hero == null) {
        item(key = "radio-empty") { MessageState(stringResource(Res.string.radio_unavailable)) }
        return
    }
    item(key = "radio-hero") {
        val active = hero.id == playingStationId
        RadioHeroCard(
            station = hero,
            playing = active && isPlaying,
            onClick = { onStationClick(hero) },
        )
    }
    shelves.forEachIndexed { index, shelf ->
        val stations = if (index == 0) shelf.stations.drop(1) else shelf.stations
        if (stations.isEmpty()) return@forEachIndexed
        item(key = "radio-shelf:$index") {
            RadioShelfRow(
                shelf = shelf,
                stations = stations,
                rowKey = "radio:$index",
                playingStationId = playingStationId,
                isPlaying = isPlaying,
                onStationClick = onStationClick,
            )
        }
    }
}

@Composable
private fun RadioShelfRow(
    shelf: RadioShelf,
    stations: List<RadioStation>,
    rowKey: String,
    playingStationId: String?,
    isPlaying: Boolean,
    onStationClick: (RadioStation) -> Unit,
) {
    val title = when (shelf.kind) {
        RadioShelfKind.TOP -> stringResource(Res.string.radio_top_stations)
        RadioShelfKind.LOCAL -> stringResource(Res.string.radio_local_stations)
        RadioShelfKind.GENRE -> stringResource(Res.string.radio_genre_stations, shelf.title)
    }
    val rowState = rememberShelfListState(rowKey)
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(title)
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            state = rowState,
        ) {
            itemsIndexed(stations, key = { _, station -> station.id }) { index, station ->
                val active = station.id == playingStationId
                RadioTile(
                    station = station,
                    active = active,
                    playing = active && isPlaying,
                    onClick = { onStationClick(station) },
                    modifier = Modifier.shelfStagger(index),
                )
            }
        }
    }
}

@Composable
private fun RadioHeroCard(station: RadioStation, playing: Boolean, onClick: () -> Unit) {
    val tone = remember(station.name) { radioTone(station.name) }
    val deep = remember(tone) { lerp(tone, Color.Black, 0.6f) }
    Box(
        Modifier
            .padding(start = PAGE_GUTTER, end = PAGE_GUTTER, bottom = 26.dp)
            .fillMaxWidth()
            .aspectRatio(1.1f)
            .clip(RadioHeroShape)
            .background(Brush.linearGradient(listOf(tone, deep)))
            .instantPressClickable(shape = RadioHeroShape, onClick = onClick),
    ) {
        // A soft glow behind the logo, the way Apple's featured cards light their top.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-70).dp)
                .size(320.dp)
                .background(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.32f), Color.Transparent)),
                    CircleShape,
                ),
        )
        LiveBadge(Modifier.align(Alignment.TopStart).padding(16.dp))
        RadioLogo(station, 112.dp, Modifier.align(Alignment.Center).offset(y = (-26).dp))
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(150.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))),
        )
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 18.dp, end = 14.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stationSubtitle(station),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            PlayDisc(playing = playing, size = 46.dp, tint = tone)
        }
    }
}

@Composable
private fun RadioTile(
    station: RadioStation,
    active: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = remember(station.name) { radioTone(station.name) }
    val deep = remember(tone) { lerp(tone, Color.Black, 0.55f) }
    Column(modifier.width(SHELF_CARD_WIDTH)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RadioTileShape)
                .background(Brush.linearGradient(listOf(tone, deep)))
                .instantPressClickable(shape = RadioTileShape, onClick = onClick),
        ) {
            RadioLogo(station, 68.dp, Modifier.align(Alignment.Center))
            LiveBadge(Modifier.align(Alignment.TopStart).padding(8.dp), compact = true)
            if (active) {
                PlayDisc(
                    playing = playing,
                    size = 30.dp,
                    tint = tone,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }
        Text(
            text = station.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = stationSubtitle(station),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RadioLogo(station: RadioStation, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.22f))
            .background(Color.White.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center,
    ) {
        if (station.artworkUrl != null) {
            AsyncImage(
                model = station.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.12f),
            )
        } else {
            Text(
                text = station.name.take(1).uppercase(),
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Black,
                color = radioTone(station.name),
            )
        }
    }
}

@Composable
private fun PlayDisc(playing: Boolean, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.58f),
        )
    }
}

@Composable
private fun LiveBadge(modifier: Modifier = Modifier, compact: Boolean = false) {
    val pulse = rememberInfiniteTransition(label = "radioLive").animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "radioLiveDot",
    )
    Row(
        modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = if (compact) 3.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(if (compact) 5.dp else 7.dp)
                .graphicsLayer { alpha = pulse.value }
                .background(Color(0xFFFF3B30), CircleShape),
        )
        Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
        Text(
            text = stringResource(Res.string.radio_live),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = Color.White,
        )
    }
}