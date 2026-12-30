package com.music.zenith.ui.components

import android.content.Context
import com.music.zenith.ui.components.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import com.music.zenith.R
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loop videos for the mix cards: not bundled, downloaded and removed by the user. */
object MixClips {
    private const val BASE_URL = "https://github.com/rezapranata089-bit/Zenith/raw/main/mixclips/"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Bumped after every download or removal so that readers check the files again. */
    var revision by mutableIntStateOf(0)
        private set

    private val downloading = mutableStateListOf<String>()

    /** The clip that belongs to a mix, or null when it has none. */
    fun nameFor(title: String): String? = when (title.trim().lowercase()) {
        "new music mix", "new music" -> "new_music_mix"
        "heavy rotation mix", "heavy rotation" -> "heavy_rotation_mix"
        "your essentials" -> "your_essentials_mix"
        else -> null
    }

    fun file(context: Context, name: String): File = File(context.filesDir, "$name.mp4")

    fun isDownloading(name: String): Boolean = name in downloading

    fun download(context: Context, name: String) {
        if (name in downloading) return
        downloading.add(name)
        val app = context.applicationContext
        scope.launch {
            val ok = withContext(Dispatchers.IO) { fetch(app, name) }
            downloading.remove(name)
            revision++
            if (!ok) Toast.makeText(app, R.string.mix_video_failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun delete(context: Context, name: String) {
        file(context, name).delete()
        revision++
    }

    /** Written to a temporary file first, so a cut-off download is never played. */
    private fun fetch(context: Context, name: String): Boolean {
        val target = file(context, name)
        val temp = File(context.filesDir, "$name.mp4.part")
        var connection: HttpURLConnection? = null
        return try {
            connection = URL("$BASE_URL$name.mp4").openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (connection.responseCode != 200) return false
            val total = connection.contentLengthLong
            connection.inputStream.use { input -> temp.outputStream().use { input.copyTo(it) } }
            temp.length() > 0L && (total <= 0L || temp.length() == total) && temp.renameTo(target)
        } catch (e: Exception) {
            false
        } finally {
            connection?.disconnect()
            temp.delete()
        }
    }
}