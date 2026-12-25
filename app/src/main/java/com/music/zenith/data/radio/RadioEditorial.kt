package com.music.zenith.data.radio

import com.music.zenith.data.Http
import com.music.zenith.data.model.RadioShelf
import com.music.zenith.data.model.RadioShelfKind
import com.music.zenith.data.model.RadioStation
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

/** Curated covers: SomaFM for live channels, Apple's public podcast lookup for episodes. */
internal object RadioEditorial {
    private val LIVE = listOf("groovesalad", "indiepop", "poptron", "u80s", "beatblender", "lush")
    private val LATEST = listOf("All Songs Considered", "Song Exploder", "Switched on Pop")
    private val TAKEOVER = listOf("Broken Record", "Tape Notes", "And The Writer Is")

    suspend fun load(): List<RadioShelf> = coroutineScope {
        val live = async { live() }
        val latest = async { episodes(LATEST) }
        val takeover = async { episodes(TAKEOVER) }
        listOf(
            RadioShelf("On Air Now", live.await(), RadioShelfKind.LIVE),
            RadioShelf("Latest Radio Episodes", latest.await(), RadioShelfKind.EPISODES),
            RadioShelf("Artists Take the Mic", takeover.await(), RadioShelfKind.EPISODES),
        ).filter { it.stations.isNotEmpty() }
    }

    private fun live(): List<RadioStation> = runCatching {
        val array = get("https://api.somafm.com/channels.json")!!.getJSONArray("channels")
        val byId = (0 until array.length()).map { array.getJSONObject(it) }.associateBy { it.optString("id") }
        LIVE.mapNotNull { id ->
            val item = byId[id] ?: return@mapNotNull null
            RadioStation(
                id = "soma:$id",
                name = item.optString("title"),
                streamUrl = "https://ice1.somafm.com/$id-128-mp3",
                artworkUrl = item.optString("xlimage").ifBlank { item.optString("largeimage") }
                    .replace("http://", "https://").ifBlank { null },
                country = "",
                genre = item.optString("genre").substringBefore('|'),
                bitrate = 128,
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun episodes(shows: List<String>): List<RadioStation> = coroutineScope {
        shows.map { async { show(it) } }.awaitAll()
            .flatten()
            .sortedByDescending { it.first }
            .map { it.second }
    }

    /** Pairs of ISO release date and episode, so the shelf can sort by date. */
    private fun show(name: String): List<Pair<String, RadioStation>> = runCatching {
        val term = URLEncoder.encode(name, "UTF-8")
        val id = get("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=1&term=$term")!!
            .getJSONArray("results").getJSONObject(0).getLong("collectionId")
        val array = get("https://itunes.apple.com/lookup?id=$id&entity=podcastEpisode&limit=4")!!
            .getJSONArray("results")
        (0 until array.length()).mapNotNull { i ->
            val item = array.getJSONObject(i)
            val url = item.optString("episodeUrl")
            if (!url.startsWith("https://")) return@mapNotNull null
            val released = item.optString("releaseDate")
            released to RadioStation(
                id = "ep:" + item.optLong("trackId"),
                name = item.optString("trackName"),
                streamUrl = url,
                artworkUrl = item.optString("artworkUrl600").ifBlank { null },
                country = "",
                genre = item.optString("collectionName"),
                bitrate = 0,
                date = formatDate(released),
                description = item.optString("description").replace(Regex("<[^>]*>|\\s+"), " ").trim(),
                explicit = item.optString("contentAdvisoryRating") == "Explicit",
            )
        }
    }.getOrDefault(emptyList())

    private fun formatDate(iso: String): String = runCatching {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso.take(10))!!
        SimpleDateFormat("MMMM d, yyyy", Locale.US).format(date).uppercase(Locale.US)
    }.getOrDefault("")

    private fun get(url: String): JSONObject? {
        val request = Request.Builder().url(url).header("User-Agent", "Zenith/1.0").build()
        return Http.client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string()?.let { JSONObject(it) } else null
        }
    }
}