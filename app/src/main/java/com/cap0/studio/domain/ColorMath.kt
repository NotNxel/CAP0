package com.cap0.studio.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Small, allocation-light color helpers used by the stylist, palettes and UI swatches. */
object ColorMath {
    fun parse(hex: String?, fallback: Int = 0xFF808080.toInt()): Int {
        if (hex.isNullOrBlank()) return fallback
        val h = hex.trim().removePrefix("#")
        return runCatching {
            when (h.length) {
                6 -> (0xFF000000 or h.toLong(16)).toInt()
                8 -> h.toLong(16).toInt()
                3 -> {
                    val r = h[0].digitToInt(16); val g = h[1].digitToInt(16); val b = h[2].digitToInt(16)
                    (0xFF shl 24) or ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
                }
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    fun hex(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF

    /** h in 0..360, s/l in 0..1 */
    fun hsl(c: Int): FloatArray {
        val rf = r(c) / 255f; val gf = g(c) / 255f; val bf = b(c) / 255f
        val mx = max(rf, max(gf, bf)); val mn = min(rf, min(gf, bf))
        val l = (mx + mn) / 2f
        val d = mx - mn
        if (d < 1e-5f) return floatArrayOf(0f, 0f, l)
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        var h = when (mx) {
            rf -> (gf - bf) / d + (if (gf < bf) 6f else 0f)
            gf -> (bf - rf) / d + 2f
            else -> (rf - gf) / d + 4f
        }
        h *= 60f
        return floatArrayOf(h, s, l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2f * l - 1f)) * s
        val hp = ((h % 360f) + 360f) % 360f / 60f
        val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when {
            hp < 1 -> Triple(c, x, 0f)
            hp < 2 -> Triple(x, c, 0f)
            hp < 3 -> Triple(0f, c, x)
            hp < 4 -> Triple(0f, x, c)
            hp < 5 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c / 2f
        fun ch(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }

    fun luminance(c: Int): Float {
        fun lin(v: Int): Float {
            val f = v / 255f
            return if (f <= 0.04045f) f / 12.92f else Math.pow(((f + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        return 0.2126f * lin(r(c)) + 0.7152f * lin(g(c)) + 0.0722f * lin(b(c))
    }

    fun isNeutral(c: Int): Boolean {
        val (_, s, l) = hsl(c).let { Triple(it[0], it[1], it[2]) }
        return s < 0.16f || l < 0.13f || l > 0.90f || (s < 0.28f && (l < 0.25f || l > 0.78f))
    }

    fun isDenim(c: Int): Boolean {
        val v = hsl(c)
        return v[0] in 195f..235f && v[1] in 0.12f..0.62f && v[2] in 0.12f..0.62f
    }

    fun isEarthy(c: Int): Boolean {
        val v = hsl(c)
        return v[0] in 25f..75f && v[1] < 0.42f
    }

    fun hueDistance(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    /** 0..1 compatibility of two garment colors. */
    fun pairHarmony(a: Int, b: Int): Float {
        val ha = hsl(a); val hb = hsl(b)
        val na = isNeutral(a) || isDenim(a); val nb = isNeutral(b) || isDenim(b)
        val dl = abs(ha[2] - hb[2])
        val contrast = when {
            dl in 0.14f..0.6f -> 0.06f
            dl < 0.06f -> -0.05f
            else -> 0f
        }
        val base = when {
            na && nb -> 0.86f
            na || nb -> 0.84f + if (isEarthy(a) || isEarthy(b)) 0.04f else 0f
            else -> {
                val dh = hueDistance(ha[0], hb[0])
                val muted = ha[1] < 0.38f || hb[1] < 0.38f
                when {
                    dh < 28f -> 0.84f
                    dh in 150f..210f -> if (muted) 0.82f else 0.70f
                    dh in 110f..150f || dh in 210f..250f -> 0.66f
                    dh < 60f -> if (muted) 0.72f else 0.6f
                    else -> if (muted) 0.58f else 0.44f
                }
            }
        }
        return (base + contrast).coerceIn(0f, 1f)
    }

    fun outfitHarmony(colors: List<Int>): Float {
        if (colors.size < 2) return 0.8f
        var sum = 0f; var n = 0
        for (i in colors.indices) for (j in i + 1 until colors.size) {
            val w = if (i == 0 || j == 1) 1.4f else 1f
            sum += pairHarmony(colors[i], colors[j]) * w; n++
        }
        val avg = sum / (n * 1.15f)
        val saturated = colors.count { !isNeutral(it) && !isDenim(it) && hsl(it)[1] > 0.42f }
        val penalty = if (saturated > 2) 0.12f * (saturated - 2) else 0f
        return (avg - penalty).coerceIn(0f, 1f)
    }

    fun colorName(c: Int): String {
        val v = hsl(c); val h = v[0]; val s = v[1]; val l = v[2]
        if (l < 0.11f) return "obsidian"
        if (s < 0.12f) return when {
            l < 0.28f -> "charcoal"
            l < 0.55f -> "graphite"
            l < 0.8f -> "concrete"
            l < 0.93f -> "bone"
            else -> "white"
        }
        if (isDenim(c)) return if (l < 0.3f) "indigo" else "washed denim"
        if (s < 0.4f && h in 25f..65f) return if (l < 0.42f) "olive-brown" else if (l < 0.7f) "khaki" else "stone"
        return when {
            h < 15f || h >= 345f -> if (l < 0.35f) "oxblood" else "red"
            h < 40f -> if (l < 0.35f) "brown" else if (s > 0.6f) "orange" else "tan"
            h < 65f -> if (s > 0.55f) "mustard" else "sand"
            h < 85f -> if (l > 0.55f && s > 0.6f) "volt" else "olive"
            h < 160f -> if (l < 0.35f) "forest" else "sage"
            h < 195f -> "teal"
            h < 250f -> if (l < 0.3f) "navy" else if (l > 0.65f) "sky" else "blue"
            h < 290f -> "violet"
            else -> if (l > 0.6f) "pink" else "plum"
        }
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, y: Int) = (x + (y - x) * t).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r(a), r(b)) shl 16) or (ch(g(a), g(b)) shl 8) or ch(b(a), b(b))
    }

    fun shade(c: Int, f: Float): Int = mix(c, if (f < 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), abs(f))

    fun isGoldTone(c: Int): Boolean {
        val v = hsl(c)
        return v[0] in 28f..60f && v[1] > 0.28f
    }
}
