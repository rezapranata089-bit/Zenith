package com.music.zenith.data

import android.graphics.Bitmap
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import com.music.zenith.data.model.youTubeThumbnailFallback
import java.util.concurrent.ConcurrentHashMap

/**
 * Falls back to a YouTube video's `hqdefault` when the larger cover
 * [artworkAt][com.music.zenith.data.model.artworkAt] asked for isn't there.
 *
 * Old or low-resolution uploads answer 404 for `maxresdefault` / `sddefault`.
 * A URL found missing is remembered for the process, so the same cover isn't
 * asked for in vain on every recomposition. Every other request passes through.
 */
class YouTubeThumbnailFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed()
        val fallback = youTubeThumbnailFallback(url) ?: return load(chain, request, url)
        if (url !in missing) {
            val result = chain.proceed()
            if (result !is ErrorResult) return result
            missing.add(url)
        }
        return load(chain, request.newBuilder().data(fallback).build(), fallback)
    }

    /** Loads [url], trimming the bars when it names one of YouTube's 4:3 renditions. */
    private suspend fun load(chain: Interceptor.Chain, request: ImageRequest, url: String): ImageResult {
        val cropped = if (LETTERBOXED.containsMatchIn(url)) {
            request.newBuilder()
                .transformations(request.transformations + YouTubeLetterboxCrop)
                .build()
        } else {
            request
        }
        return chain.withRequest(cropped).proceed()
    }

    private companion object {
        val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val LETTERBOXED = Regex("ytimg\\.com/.*/(default|hqdefault|sddefault)\\.")
    }
}

/** Cuts a 4:3 thumbnail down to its 16:9 picture, only when both bars really are black. */
private object YouTubeLetterboxCrop : Transformation() {
    override val cacheKey = "youtube-letterbox-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        val bar = (h - w * 9 / 16) / 2
        // Anything that is not 4:3 has no baked-in bars of this kind.
        if (kotlin.math.abs(w * 3 - h * 4) > w / 10 || bar < 3) return input
        val row = IntArray(w)
        fun isBlack(y: Int): Boolean {
            input.getPixels(row, 0, w, 0, y, w, 1)
            val dark = row.count { p ->
                maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) <= 20
            }
            return dark >= w * 98 / 100
        }
        // The two rows nearest the picture are skipped: JPEG blends them.
        for (y in 0 until bar - 2) {
            if (!isBlack(y) || !isBlack(h - 1 - y)) return input
        }
        return Bitmap.createBitmap(input, 0, bar + 1, w, h - (bar + 1) * 2)
    }
}