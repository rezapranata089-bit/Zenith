package com.music.zenith.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Serves covers of the listener's own files to anything that can't speak
 * [LocalArtFetcher]'s private `zenith-art:` scheme — above all Android Auto.
 *
 * The in-app player draws a local cover through Coil, which knows that scheme.
 * The media session hands the same string to other processes as the track's
 * artwork URI, and none of them can open it, so the cover showed in the app
 * and nowhere else. A `content://` URI served from here can be opened by
 * Android Auto itself, and by Media3's default bitmap loader for the
 * notification and lock screen, which read it in this process.
 *
 * Exported, because Android Auto is another app. That is safe for what it does:
 * it only ever answers with a decoded, downscaled *picture* — a file's embedded
 * cover, or a cover this app saved in its own folders — never with file
 * contents, and refuses any other source.
 */
class LocalArtProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        authority = context?.packageName?.let { "$it.localart" }
        return true
    }

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("No context")
        if (mode != "r") throw FileNotFoundException("Read-only")
        val src = uri.getQueryParameter(PARAM_SRC) ?: throw FileNotFoundException("No source")

        val dir = File(ctx.cacheDir, CACHE_DIR).apply { mkdirs() }
        val file = File(dir, sha1(src) + ".jpg")
        if (!file.isFile) {
            val bytes = bytesFor(ctx, src) ?: throw FileNotFoundException("No artwork for $src")
            // Written beside and renamed in, so a reader never sees half a picture.
            val temp = File(dir, "${file.name}.${System.nanoTime()}.part")
            try {
                temp.writeBytes(downscale(bytes))
                if (!temp.renameTo(file) && !file.isFile) throw FileNotFoundException("Could not store $src")
            } finally {
                temp.delete()
            }
            trim(dir)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** The picture behind [src], or null for anything this provider will not read. */
    private fun bytesFor(ctx: Context, src: String): ByteArray? {
        LocalArt.parse(src)?.let { return LocalArtFetcher.readBytes(ctx, it) }
        // A cover saved beside a download. Only this app's own folders: a
        // path from outside is somebody asking us to read a file for them.
        if (src.startsWith("file:")) {
            val file = runCatching { File(Uri.parse(src).path ?: return null).canonicalFile }.getOrNull() ?: return null
            val inside = listOf(ctx.filesDir, ctx.cacheDir)
                .any { file.path.startsWith(it.canonicalPath + File.separator) }
            return if (inside && file.isFile) file.readBytes() else null
        }
        return null
    }

    /** No larger than the notification's own size: enough for Auto, small enough for its Binder. */
    private fun downscale(bytes: ByteArray, maxEdge: Int = MAX_EDGE_PX): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return bytes
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return bytes
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    /** Keeps the folder from growing with the library: the least recently written go first. */
    private fun trim(dir: File) {
        val files = dir.listFiles { f -> f.name.endsWith(".jpg") } ?: return
        if (files.size <= MAX_CACHED) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_CACHED).forEach { it.delete() }
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    // A cover provider has no table, and nothing here is writable.
    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        private const val PARAM_SRC = "src"
        private const val CACHE_DIR = "localart"
        private const val MAX_EDGE_PX = 544
        private const val MAX_CACHED = 500

        /** Set when the provider starts, which is before any service or activity of the app. */
        @Volatile
        private var authority: String? = null

        /**
         * What the media session should carry as a track's artwork URI.
         *
         * A cover only this app can resolve (a local file's, or one saved
         * beside a download) becomes a `content://` URI served from here;
         * everything else — a YouTube thumbnail, a remote URL — is returned
         * as it came, and so is everything when the provider is not running
         * (a unit test).
         */
        fun forSession(url: String?): String? {
            val host = authority ?: return url
            if (url == null) return null
            val ours = LocalArt.parse(url) != null || url.startsWith("file:")
            if (!ours) return url
            return Uri.Builder()
                .scheme("content")
                .authority(host)
                .path("cover")
                .appendQueryParameter(PARAM_SRC, url)
                .build()
                .toString()
        }

        /**
         * The inverse of [forSession], for the places that read a MediaItem's
         * artwork back into the app: the UI keys its cover cache, and draws
         * through Coil, on the original URL.
         */
        fun original(uri: Uri?): String? {
            val host = authority
            return if (uri != null && host != null && uri.authority == host) {
                uri.getQueryParameter(PARAM_SRC)
            } else {
                uri?.toString()
            }
        }
    }
}
