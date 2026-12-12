package com.music.zenith.data.canvas

import com.music.zenith.data.model.Song

/**
 * Whether [this] is a file of the listener's own — one picked off the device,
 * or read from their WebDAV/SMB server — rather than a catalogue track.
 *
 * Such a row's whole identity is a URI (`content://…`, `file://…`, `webdav:…`,
 * `smb:…`), so a Canvas can only ever be guessed for it from its tags, and a
 * guess by title and artist is how a ripped live bootleg ends up wearing the
 * studio album's clip. A finished *download* is not one of these: it keeps its
 * catalogue video id and so keeps its catalogue lookup.
 */
fun Song.isLocalFile(): Boolean =
    videoId.startsWith("content://") || videoId.startsWith("file://") ||
        videoId.startsWith("webdav:") || videoId.startsWith("smb:")

/**
 * What "this song" means for the per-song Spotify Canvas switch: title and
 * artist folded the way [CanvasArtwork.matches] folds them, not the video id.
 *
 * A Canvas is searched for by title and artist, and a version switch swaps the
 * video id for another cut of the same song — keyed on the id, turning the
 * switch off would silently come undone the moment the song's audio version
 * played.
 */
fun Song.canvasKey(): String = "${title.normalizeForMatch()}|${artist.normalizeForMatch()}"

/**
 * Whether no Canvas at all, from any provider, may be looked up or shown for
 * [this]: it is a local file and local files are not allowed one.
 */
fun Song.canvasBlocked(allowLocalFiles: Boolean): Boolean = !allowLocalFiles && isLocalFile()

/**
 * Whether the listener switched Spotify's Canvas off for this one song. Only
 * that provider is affected: the others are still asked, in their usual order.
 */
fun Song.spotifyCanvasOff(disabledSongs: Set<String>): Boolean = canvasKey() in disabledSongs

/** [order] as it applies to [song]: without Spotify when its Canvas is switched off for the song. */
fun orderForSong(order: List<CanvasProvider>, song: Song, disabledSongs: Set<String>): List<CanvasProvider> =
    if (song.spotifyCanvasOff(disabledSongs)) order.filter { it != CanvasProvider.SPOTIFY } else order
