package com.cap0.studio.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.cap0.studio.data.model.BodyProfile
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Paints the head's albedo at runtime from two baked region masks (tools/avatar_head.py):
 *  mask A: R lips, G brow distance field, B beard/stubble area, A scalp (hairline field)
 *  mask B: R blush, G eyelid / under-eye shading, B nostril + mouth-corner occlusion, A mouth line
 * Twin of `paint_face` in the Python tool, so previews and the app agree.
 */
object FaceTexture {
    const val SIZE = 512
    private var maskA: IntArray? = null
    private var maskB: IntArray? = null
    private var mottle: FloatArray? = null
    private var grain: FloatArray? = null

    private fun ensure(ctx: Context) {
        if (maskA != null) return
        fun load(name: String): IntArray {
            val opts = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false }
            val bmp = ctx.assets.open("avatar/$name").use { BitmapFactory.decodeStream(it, null, opts) }!!
            val px = IntArray(SIZE * SIZE)
            val scaled = if (bmp.width == SIZE && bmp.height == SIZE) bmp else Bitmap.createScaledBitmap(bmp, SIZE, SIZE, true)
            scaled.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
            return px
        }
        maskA = load("face_mask_a.png")
        maskB = load("face_mask_b.png")
        val rnd = Random(7)
        // smooth skin mottling: two octaves of bilinearly upsampled noise
        val m = FloatArray(SIZE * SIZE)
        for ((cell, amp) in listOf(16 to 0.8f, 4 to 0.4f)) {
            val n = SIZE / cell + 2
            val g = FloatArray(n * n) { (rnd.nextFloat() - 0.5f) * 3.4f }
            for (y in 0 until SIZE) for (x in 0 until SIZE) {
                val fx = x.toFloat() / cell
                val fy = y.toFloat() / cell
                val ix = fx.toInt()
                val iy = fy.toInt()
                val tx = fx - ix
                val ty = fy - iy
                val a = g[iy * n + ix] * (1 - tx) + g[iy * n + ix + 1] * tx
                val b = g[(iy + 1) * n + ix] * (1 - tx) + g[(iy + 1) * n + ix + 1] * tx
                m[y * SIZE + x] += (a * (1 - ty) + b * ty) * amp
            }
        }
        mottle = m
        grain = FloatArray(SIZE * SIZE) { rnd.nextFloat() }
    }

    private fun ss(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    data class Params(
        val skin: Int,
        val hair: Int,
        val beard: Int,
        val brow: Float,
        val stubble: Float,
        val scalpHair: Float,
        val flat: Boolean,
    ) {
        companion object {
            fun of(body: BodyProfile, finish: Int, hatOn: Boolean): Params {
                if (body.mannequin) return Params(finish, finish, finish, 0f, 0f, 0f, true)
                val stubble = when (body.beardStyle) {
                    "light_stubble" -> 0.45f
                    "stubble" -> 0.85f
                    "none" -> 0f
                    else -> 0.5f
                }
                val scalp = when {
                    body.hairStyle == "bald" -> 0f
                    body.hairStyle == "buzz" || hatOn -> 1f
                    else -> 0.35f
                }
                return Params(body.skinArgb.toInt(), body.hairArgb.toInt(), body.beardColor.toInt(), 0.25f + 0.35f * body.browThickness, stubble, scalp, false)
            }
        }
    }

    fun compose(ctx: Context, p: Params): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        if (p.flat) {
            out.eraseColor(p.skin or (0xFF shl 24))
            return out
        }
        ensure(ctx)
        val a = maskA!!
        val b = maskB!!
        val mot = mottle!!
        val gr = grain!!
        val sr = ((p.skin shr 16) and 255) / 255f
        val sg = ((p.skin shr 8) and 255) / 255f
        val sb = (p.skin and 255) / 255f
        val hr = ((p.hair shr 16) and 255) / 255f
        val hg = ((p.hair shr 8) and 255) / 255f
        val hb = (p.hair and 255) / 255f
        val br = ((p.beard shr 16) and 255) / 255f
        val bg = ((p.beard shr 8) and 255) / 255f
        val bb = (p.beard and 255) / 255f
        val lr = sr * 0.90f
        val lg = sg * 0.70f
        val lb = sb * 0.68f
        val px = IntArray(SIZE * SIZE)
        val stubAmt = minOf(1f, p.stubble * 1.4f) * 0.55f
        for (i in 0 until SIZE * SIZE) {
            val ma = a[i]
            val mb = b[i]
            val lips = ((ma shr 16) and 255) / 255f
            val brow = ((ma shr 8) and 255) / 255f
            val beardM = (ma and 255) / 255f
            val scalp = ((ma ushr 24) and 255) / 255f
            val blush = ((mb shr 16) and 255) / 255f
            val eyes = ((mb shr 8) and 255) / 255f
            val ao = (mb and 255) / 255f
            val line = ((mb ushr 24) and 255) / 255f
            val k = 1f + 0.018f * mot[i]
            var r = sr * k
            var g = sg * k
            var bl = sb * k
            // warmth on the cheeks
            r = r * (1 - 0.10f * blush) + 0.80f * sr * 1.25f * 0.10f * blush
            g = g * (1 - 0.10f * blush) + 0.36f * sg * 1.25f * 0.10f * blush
            bl = bl * (1 - 0.10f * blush) + 0.33f * sb * 1.25f * 0.10f * blush
            val shade = (1 - 0.13f * eyes) * (1 - 0.20f * ao)
            r *= shade; g *= shade; bl *= shade
            r = r * (1 - 0.55f * lips) + lr * 0.55f * lips
            g = g * (1 - 0.55f * lips) + lg * 0.55f * lips
            bl = bl * (1 - 0.55f * lips) + lb * 0.55f * lips
            val ln = 1 - 0.22f * line
            r *= ln; g *= ln; bl *= ln
            val n = gr[i]
            if (brow > 0f) {
                val ba = ss(1 - p.brow, 1 - p.brow + 0.18f, brow) * (0.75f + 0.25f * n)
                r = r * (1 - ba) + hr * 0.85f * ba
                g = g * (1 - ba) + hg * 0.85f * ba
                bl = bl * (1 - ba) + hb * 0.85f * ba
            }
            if (p.stubble > 0f && beardM > 0f) {
                val dot = if (n < 0.55f * p.stubble) 1f else 0f
                val sa = beardM * dot * stubAmt
                r = r * (1 - sa) + br * sa
                g = g * (1 - sa) + bg * sa
                bl = bl * (1 - sa) + bb * sa
                val d = 1 - 0.10f * p.stubble * beardM
                r *= d; g *= d; bl *= d
            }
            if (p.scalpHair > 0f && scalp > 0.5f) {
                val sc = ss(0.5f, 0.62f, scalp)
                val dot = if (((n * 977f) % 1f) < 0.7f) 1f else 0f
                val sa = sc * (0.35f + 0.55f * dot) * p.scalpHair
                r = r * (1 - sa) + hr * sa
                g = g * (1 - sa) + hg * sa
                bl = bl * (1 - sa) + hb * sa
            }
            px[i] = (0xFF shl 24) or ((r.coerceIn(0f, 1f) * 255).toInt() shl 16) or
                ((g.coerceIn(0f, 1f) * 255).toInt() shl 8) or (bl.coerceIn(0f, 1f) * 255).toInt()
        }
        out.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        return out
    }

    /** iris albedo: u wraps around the eye, v runs from the pupil (0) to the limbus (1) */
    fun iris(argb: Int, flat: Boolean): Bitmap {
        val n = 128
        val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        if (flat) {
            out.eraseColor(argb or (0xFF shl 24))
            return out
        }
        val r0 = ((argb shr 16) and 255) / 255f
        val g0 = ((argb shr 8) and 255) / 255f
        val b0 = (argb and 255) / 255f
        val px = IntArray(n * n)
        for (y in 0 until n) {
            val v = y / (n - 1f)
            val ring = 1 - 0.55f * ss(0.78f, 1f, v)
            val inner = 1 + 0.25f * ss(0.35f, 0f, v)
            for (x in 0 until n) {
                val u = x / (n - 1f)
                val fib = 0.75f + 0.25f * sin(u * 2 * PI.toFloat() * 90 + 1.3f) * sin(u * 2 * PI.toFloat() * 37)
                val l = fib * ring * inner
                px[y * n + x] = (0xFF shl 24) or ((r0 * l).coerceIn(0f, 1f).times(255).toInt() shl 16) or
                    ((g0 * l).coerceIn(0f, 1f).times(255).toInt() shl 8) or (b0 * l).coerceIn(0f, 1f).times(255).toInt()
            }
        }
        out.setPixels(px, 0, n, 0, 0, n, n)
        return out
    }

    fun strands(ctx: Context, curly: Boolean): Bitmap =
        ctx.assets.open(if (curly) "avatar/hair_curly.png" else "avatar/hair_straight.png").use { BitmapFactory.decodeStream(it)!! }
}
