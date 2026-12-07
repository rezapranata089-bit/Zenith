package com.music.zenith.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.music.zenith.ui.graphics.argbPixels
import com.music.zenith.ui.graphics.imageBitmapOf

/**
 * Strip bawah frame klip (1/8 terbawah), dikecilkan lalu di-blur sendiri, seperti
 * L0.a Apple Music. Berbeda dari mengambil strip bawah blur seluruh cover, warna
 * bagian tengah gambar tidak ikut tercampur ke tepi bawah.
 *
 * Publik karena dipakai bersama oleh wash backdrop `L0$b` dan cermin sambungan di
 * bawah klip: satu strip, dibangun sekali di worker, bukan sekali per pemakai di
 * main thread tiap 42 ms.
 */
class MotionStrip(val image: ImageBitmap, val tint: Color)

internal fun buildMotionStrip(source: ImageBitmap?): MotionStrip? {
    if (source == null || source.width < 2 || source.height < 2) return null
    if (isLikelyBlackFrame(source)) return null
    val w = source.width
    val h = source.height
    val pixels = source.argbPixels()
    val rows = (h / 8).coerceAtLeast(2).coerceAtMost(h)
    val top = (h - rows).toFloat()
    // Seperti L0.a: strip 1/8 bawah dari bitmap ~viewW/8 x viewH/16 (sekitar 140x18).
    val outW = STRIP_W
    val outH = STRIP_H
    val current = IntArray(outW * outH)
    for (oy in 0 until outH) {
        val sy = (top + (oy + 0.5f) / outH * rows - 0.5f).coerceIn(top, (h - 1).toFloat())
        val y0 = sy.toInt()
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        val fy = sy - y0
        for (ox in 0 until outW) {
            val sx = ((ox + 0.5f) / outW * w - 0.5f).coerceIn(0f, (w - 1).toFloat())
            val x0 = sx.toInt()
            val x1 = (x0 + 1).coerceAtMost(w - 1)
            val fx = sx - x0
            fun ch(shift: Int): Int {
                val a = ((pixels[y0 * w + x0] shr shift) and 0xFF) * (1f - fx) +
                    ((pixels[y0 * w + x1] shr shift) and 0xFF) * fx
                val b = ((pixels[y1 * w + x0] shr shift) and 0xFF) * (1f - fx) +
                    ((pixels[y1 * w + x1] shr shift) and 0xFF) * fx
                return (a * (1f - fy) + b * fy).toInt().coerceIn(0, 255)
            }
            current[oy * outW + ox] = packRgb(ch(16), ch(8), ch(0))
        }
    }
    // L0.c: saturasi 1.4 dipasang saat strip digambar ke bitmap kecil, sebelum blur.
    for (i in current.indices) {
        val c = current[i]
        val r = ((c shr 16) and 0xFF).toFloat()
        val g = ((c shr 8) and 0xFF).toFloat()
        val b = (c and 0xFF).toFloat()
        val lum = 0.213f * r + 0.715f * g + 0.072f * b
        current[i] = packRgb(
            (lum + (r - lum) * STRIP_SATURATION + 0.5f).toInt().coerceIn(0, 255),
            (lum + (g - lum) * STRIP_SATURATION + 0.5f).toInt().coerceIn(0, 255),
            (lum + (b - lum) * STRIP_SATURATION + 0.5f).toInt().coerceIn(0, 255),
        )
    }
    val scratch = IntArray(current.size)
    repeat(3) {
        stripBlurPass(current, scratch, outW, outH, STRIP_BLUR_RADIUS, horizontal = true)
        stripBlurPass(scratch, current, outW, outH, STRIP_BLUR_RADIUS, horizontal = false)
    }
    // Strip Apple Music hasil ukur screenshot hampir seragam horizontal (selisih kiri-kanan
    // sekitar 6%), sedangkan blur lokal sigma ~10 kolom pada strip 140 px masih menyisakan
    // kontras hitam vs kulit. Strip dicampur ke warna rata-ratanya agar sambungan di bawah
    // cover satu warna dengan tint dan tidak ada tepi gelap yang tertinggal.
    var meanR = 0f
    var meanG = 0f
    var meanB = 0f
    for (c in current) {
        meanR += ((c shr 16) and 0xFF).toFloat()
        meanG += ((c shr 8) and 0xFF).toFloat()
        meanB += (c and 0xFF).toFloat()
    }
    val meanCount = current.size.coerceAtLeast(1)
    meanR /= meanCount
    meanG /= meanCount
    meanB /= meanCount
    val keepLocal = 1f - STRIP_UNIFORM_MIX
    for (i in current.indices) {
        val c = current[i]
        current[i] = packRgb(
            (meanR + (((c shr 16) and 0xFF) - meanR) * keepLocal + 0.5f).toInt().coerceIn(0, 255),
            (meanG + (((c shr 8) and 0xFF) - meanG) * keepLocal + 0.5f).toInt().coerceIn(0, 255),
            (meanB + ((c and 0xFF) - meanB) * keepLocal + 0.5f).toInt().coerceIn(0, 255),
        )
    }
    // L0.a Apple Music: setelah blur, dua warna dilukis ke bitmap strip itu sendiri
    // (res 0x7f0602b6 = #59000000, lalu 0x7f0602b7 = #0Affffff). Tint gradasi adalah
    // rata-rata bitmap yang sudah jadi, jadi strip dan tint selalu satu warna dan
    // tidak ada pita terang di bawah cover.
    var red = 0f
    var green = 0f
    var blue = 0f
    for (i in current.indices) {
        val c = current[i]
        var r = ((c shr 16) and 0xFF).toFloat()
        var g = ((c shr 8) and 0xFF).toFloat()
        var b = (c and 0xFF).toFloat()
        val keep = 1f - 0x59 / 255f
        r *= keep
        g *= keep
        b *= keep
        val lift = 0x0A / 255f
        r += (255f - r) * lift
        g += (255f - g) * lift
        b += (255f - b) * lift
        current[i] = packRgb(
            (r + 0.5f).toInt().coerceIn(0, 255),
            (g + 0.5f).toInt().coerceIn(0, 255),
            (b + 0.5f).toInt().coerceIn(0, 255),
        )
        red += r / 255f
        green += g / 255f
        blue += b / 255f
    }
    val count = current.size.coerceAtLeast(1)
    return MotionStrip(
        image = imageBitmapOf(current, outW, outH),
        tint = Color(red / count, green / count, blue / count),
    )
}

private fun packRgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

/**
 * Campuran dua strip ([t] 0 = [from], 1 = [to]). Dipakai untuk melebur pergantian strip
 * (frame cadangan ke frame klip, atau frame klip berikutnya) tanpa lompatan warna.
 */
internal fun blendMotionStrips(from: MotionStrip, to: MotionStrip, t: Float): MotionStrip {
    if (t <= 0f) return from
    if (t >= 1f) return to
    val a = from.image.argbPixels()
    val b = to.image.argbPixels()
    if (a.size != b.size || from.image.width != to.image.width) return to
    val out = IntArray(a.size)
    for (i in a.indices) {
        val x = a[i]
        val y = b[i]
        val r = (((x shr 16) and 0xFF) + ((((y shr 16) and 0xFF) - ((x shr 16) and 0xFF)) * t)).toInt()
        val g = (((x shr 8) and 0xFF) + ((((y shr 8) and 0xFF) - ((x shr 8) and 0xFF)) * t)).toInt()
        val bl = ((x and 0xFF) + (((y and 0xFF) - (x and 0xFF)) * t)).toInt()
        out[i] = packRgb(r.coerceIn(0, 255), g.coerceIn(0, 255), bl.coerceIn(0, 255))
    }
    return MotionStrip(
        image = imageBitmapOf(out, from.image.width, from.image.height),
        tint = androidx.compose.ui.graphics.lerp(from.tint, to.tint, t),
    )
}

/** Saturasi strip sambungan, sama dengan ColorMatrix L0.c Apple Music. */
internal const val STRIP_SATURATION = 1.4f

private const val STRIP_W = 140
private const val STRIP_H = 18

/** Setara RenderScript blur radius 25: tiga pass box radius 10 (sigma sekitar 10). */
private const val STRIP_BLUR_RADIUS = 10

/**
 * Porsi warna rata-rata strip (0 = blur lokal saja, 1 = satu warna). Apple Music (L0.a) tidak
 * meratakan strip: variasi warna kiri-kanan (bahu oranye, rambut krem) tetap terlihat di bawah cover.
 */
private const val STRIP_UNIFORM_MIX = 0f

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