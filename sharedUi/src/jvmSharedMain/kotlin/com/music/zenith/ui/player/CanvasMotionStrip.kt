package com.music.zenith.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.music.zenith.ui.graphics.argbPixels
import com.music.zenith.ui.graphics.imageBitmapOf

/**
 * Strip bawah frame klip (1/8 terbawah), dikecilkan lalu di-blur sendiri, seperti
 * L0.a Apple Music. Berbeda dari mengambil strip bawah blur seluruh cover, warna
 * bagian tengah gambar tidak ikut tercampur ke tepi bawah.
 */
internal class MotionStrip(val image: ImageBitmap, val tint: Color)

internal fun buildMotionStrip(source: ImageBitmap?): MotionStrip? {
    if (source == null || source.width < 2 || source.height < 2) return null
    if (isLikelyBlackFrame(source)) return null
    val w = source.width
    val h = source.height
    val pixels = source.argbPixels()
    val rows = (h / 8).coerceAtLeast(2).coerceAtMost(h)
    val outW = minOf(w, 24)
    val outH = minOf(rows, 6)
    val top = h - rows
    var current = IntArray(outW * outH)
    for (oy in 0 until outH) {
        val y0 = top + oy * rows / outH
        val y1 = (top + (oy + 1) * rows / outH).coerceIn(y0 + 1, h)
        for (ox in 0 until outW) {
            val x0 = ox * w / outW
            val x1 = ((ox + 1) * w / outW).coerceIn(x0 + 1, w)
            var r = 0
            var g = 0
            var b = 0
            var n = 0
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    val c = pixels[y * w + x]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                    n++
                }
            }
            n = n.coerceAtLeast(1)
            current[oy * outW + ox] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
    }
    var scratch = IntArray(current.size)
    val radiusX = (outW / 6).coerceAtLeast(2)
    val radiusY = 1
    repeat(3) {
        stripBlurPass(current, scratch, outW, outH, radiusX, horizontal = true)
        stripBlurPass(scratch, current, outW, outH, radiusY, horizontal = false)
    }
    var red = 0f
    var green = 0f
    var blue = 0f
    for (c in current) {
        red += ((c shr 16) and 0xFF) / 255f
        green += ((c shr 8) and 0xFF) / 255f
        blue += (c and 0xFF) / 255f
    }
    val count = current.size.coerceAtLeast(1)
    fun shade(value: Float): Float {
        val darkened = value / count * (1f - 0x59 / 255f)
        return darkened + (1f - darkened) * (0x0A / 255f)
    }
    return MotionStrip(
        image = imageBitmapOf(current, outW, outH),
        tint = Color(shade(red), shade(green), shade(blue)),
    )
}

private fun stripBlurPass(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val major = if (horizontal) width else height
    val minor = if (horizontal) height else width
    val window = radius * 2 + 1
    for (fixed in 0 until minor) {
        for (pos in 0 until major) {
            var r = 0
            var g = 0
            var b = 0
            for (o in -radius..radius) {
                val p = (pos + o).coerceIn(0, major - 1)
                val c = if (horizontal) src[fixed * width + p] else src[p * width + fixed]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
            }
            val index = if (horizontal) fixed * width + pos else pos * width + fixed
            dst[index] = (0xFF shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
        }
    }
}