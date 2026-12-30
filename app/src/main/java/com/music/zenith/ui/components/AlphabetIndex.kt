package com.music.zenith.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.music.zenith.data.model.Song
import kotlinx.coroutines.launch

private const val MIN_SONGS_FOR_INDEX = 30

/** Indeks A–Z di tepi kanan untuk daftar lagu yang diurutkan berdasarkan judul. */
@Composable
fun AlphabetIndex(
    songs: List<Song>,
    listState: LazyListState,
    topOffset: Dp,
    modifier: Modifier = Modifier,
) {
    if (songs.size < MIN_SONGS_FOR_INDEX) return

    // Huruf pertama dan posisi lagu pertamanya, mengikuti urutan daftar.
    val letters = remember(songs) {
        val found = LinkedHashMap<Char, Int>()
        songs.forEachIndexed { index, song ->
            val first = song.title.firstOrNull()?.uppercaseChar() ?: '#'
            val letter = if (first.isLetter()) first else '#'
            if (letter !in found) found[letter] = index
        }
        found.toList()
    }

    // Selisih antara posisi di LazyColumn dan posisi lagu; null selama belum ada lagu yang terlihat.
    val firstSongItem by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
                val key = item.key as? String
                val songIndex = key?.takeIf { it.startsWith("song-") }?.substringAfterLast('-')?.toIntOrNull()
                songIndex?.let { item.index - it }
            }
        }
    }
    val base = firstSongItem ?: return

    val scope = rememberCoroutineScope()
    val currentBase by rememberUpdatedState(base)
    val offsetPx = with(LocalDensity.current) { topOffset.roundToPx() }

    fun jump(y: Float, height: Int) {
        if (height <= 0 || letters.isEmpty()) return
        val position = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
        scope.launch { listState.scrollToItem(currentBase + letters[position].second, -offsetPx) }
    }

    Column(
        modifier = modifier
            .zIndex(1f)
            .fillMaxHeight(0.6f)
            .width(20.dp)
            .padding(end = 2.dp)
            .pointerInput(letters) {
                detectTapGestures { jump(it.y, size.height) }
            }
            .pointerInput(letters) {
                detectVerticalDragGestures { change, _ -> jump(change.position.y, size.height) }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { (letter, _) ->
            Text(
                text = letter.toString(),
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}