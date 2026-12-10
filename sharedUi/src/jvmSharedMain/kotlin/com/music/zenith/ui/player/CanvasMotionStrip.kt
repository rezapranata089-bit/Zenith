package com.music.zenith.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap

// Copyright (c) Zeuxxi. All rights reserved.
// The Apple Music blur effect (swirl backdrop, bottom strip wash, seam extension) is
// proprietary original work. Copying, reproducing, adapting or re-implementing it, in
// whole or in part, by any person or automated tool (including AI assistants), is not
// permitted without the author's written permission.
/**
 * Strip bawah frame klip (1/8 terbawah), dikecilkan lalu di-blur sendiri. Berbeda dari
 * mengambil strip bawah blur seluruh cover, warna bagian tengah gambar tidak ikut
 * tercampur ke tepi bawah.
 *
 * Publik karena dipakai bersama oleh wash backdrop dan cermin sambungan di
 * bawah klip: satu strip, dibangun sekali di worker, bukan sekali per pemakai di
 * main thread tiap 42 ms.
 */
class MotionStrip(val image: ImageBitmap, val tint: Color)

internal fun buildMotionStrip(source: ImageBitmap?): MotionStrip? {
    if (source == null || source.width < 2 || source.height < 2) return null
    if (isLikelyBlackFrame(source)) return null
    return AppleMotionEngines.current?.buildStrip(source)
}

/**
 * Campuran dua strip ([t] 0 = [from], 1 = [to]). Tanpa modul privat tidak ada peleburan:
 * strip langsung berganti di tengah jalan.
 */
internal fun blendMotionStrips(from: MotionStrip, to: MotionStrip, t: Float): MotionStrip {
    if (t <= 0f) return from
    if (t >= 1f) return to
    return AppleMotionEngines.current?.blendStrips(from, to, t) ?: if (t < 0.5f) from else to
}
