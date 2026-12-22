package com.music.zenith.data.model

/** A live radio station as the Radio tab lists it. */
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val artworkUrl: String?,
    val country: String,
    val genre: String,
    val bitrate: Int,
)

enum class RadioShelfKind { TOP, LOCAL, GENRE }

/** One row of the Radio tab. [title] is only shown for [RadioShelfKind.GENRE]. */
data class RadioShelf(
    val title: String,
    val stations: List<RadioStation>,
    val kind: RadioShelfKind = RadioShelfKind.GENRE,
    /** Everything the row can expand to; [stations] is its first few. */
    val more: List<RadioStation> = stations,
)