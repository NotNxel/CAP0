package com.cap0.studio.vision

import android.graphics.Bitmap
import androidx.palette.graphics.Palette
import com.cap0.studio.domain.ColorMath
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class Swatches(val primary: String, val secondary: String?, val accent: String?, val all: List<String>)

/** Android Palette API over the opaque pixels of a cut-out. */
object PaletteExtractor {
    fun extract(bitmap: Bitmap): Swatches {
        val step = max(1, (sqrt((bitmap.width * bitmap.height) / 6000.0)).toInt())
        val samples = ArrayList<Int>(6000)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val c = bitmap.getPixel(x, y)
                if ((c ushr 24) > 200) samples += c or (0xFF shl 24)
                x += step
            }
            y += step
        }
        if (samples.size < 16) return Swatches("#808080", null, null, listOf("#808080"))
        val w = 64
        val h = (samples.size + w - 1) / w
        val sampleBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h) { samples[it % samples.size] }
        sampleBmp.setPixels(pixels, 0, w, 0, 0, w, h)
        val palette = Palette.from(sampleBmp).maximumColorCount(16).clearFilters().generate()
        val swatches = palette.swatches.sortedByDescending { it.population }
        val dominant = palette.dominantSwatch?.rgb ?: swatches.firstOrNull()?.rgb ?: samples[samples.size / 2]

        fun far(a: Int, b: Int): Boolean {
            val dr = ColorMath.r(a) - ColorMath.r(b); val dg = ColorMath.g(a) - ColorMath.g(b); val db = ColorMath.b(a) - ColorMath.b(b)
            return sqrt((dr * dr + dg * dg + db * db).toFloat()) > 48f
        }

        val secondary = swatches.map { it.rgb }.firstOrNull { far(it, dominant) }
        val accent = listOfNotNull(palette.vibrantSwatch?.rgb, palette.lightVibrantSwatch?.rgb, palette.darkVibrantSwatch?.rgb)
            .firstOrNull { far(it, dominant) && (secondary == null || far(it, secondary)) && ColorMath.hsl(it)[1] > 0.35f }
        val all = swatches.take(6).map { ColorMath.hex(it.rgb) }
        return Swatches(ColorMath.hex(dominant), secondary?.let(ColorMath::hex), accent?.let(ColorMath::hex), all)
    }

    fun looksPatterned(bitmap: Bitmap): Boolean {
        // luminance variance across opaque pixels: prints / checks score high
        var n = 0; var sum = 0.0; var sum2 = 0.0
        val step = max(2, bitmap.width / 64)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val c = bitmap.getPixel(x, y)
                if ((c ushr 24) > 200) {
                    val l = (ColorMath.r(c) * 0.3 + ColorMath.g(c) * 0.59 + ColorMath.b(c) * 0.11) / 255.0
                    sum += l; sum2 += l * l; n++
                }
                x += step
            }
            y += step
        }
        if (n < 10) return false
        val mean = sum / n
        return abs(sum2 / n - mean * mean) > 0.02
    }
}
