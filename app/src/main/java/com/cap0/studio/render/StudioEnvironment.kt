package com.cap0.studio.render

import android.util.Half
import com.google.android.filament.Engine
import com.google.android.filament.IndirectLight
import com.google.android.filament.Texture
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Procedural photo-studio environment: three soft boxes over a graded cyclorama, baked into a
 * small HDR reflection cubemap (blur per mip approximates roughness pre-filtering) plus a
 * 2-band SH irradiance. No HDRI assets needed, and it can be rebuilt per theme.
 */
object StudioEnvironment {
    private data class Box(val dx: Float, val dy: Float, val dz: Float, val size: Float, val power: Float, val r: Float, val g: Float, val b: Float)

    private fun norm(x: Float, y: Float, z: Float): FloatArray {
        val l = sqrt(x * x + y * y + z * z)
        return floatArrayOf(x / l, y / l, z / l)
    }

    private val boxes = listOf(
        Box(-0.55f, 0.55f, 0.65f, 0.28f, 9.0f, 1.0f, 0.97f, 0.93f),   // key soft box, front-left
        Box(0.75f, 0.25f, 0.45f, 0.22f, 3.6f, 0.92f, 0.96f, 1.0f),    // fill, right
        Box(0.0f, 1.0f, 0.0f, 0.42f, 4.5f, 1.0f, 1.0f, 1.0f),         // overhead strip
        Box(0.2f, 0.35f, -0.95f, 0.18f, 6.0f, 1.0f, 0.82f, 0.74f),    // warm rim, back
    )

    private fun radiance(d: FloatArray, blur: Float, out: FloatArray) {
        val y = d[1]
        // cyclorama: bright sweep above the horizon, dark floor
        val sky = 0.30f + 0.22f * max(0f, y)
        val floor = 0.06f
        val t = ((y + 0.15f) / 0.3f).coerceIn(0f, 1f)
        var r = floor + (sky - floor) * t
        var g = r
        var b = r * 1.02f
        for (bx in boxes) {
            val n = norm(bx.dx, bx.dy, bx.dz)
            val c = d[0] * n[0] + d[1] * n[1] + d[2] * n[2]
            val ang = 1f - c
            val width = bx.size * bx.size * 0.5f + blur * blur * 0.6f + 1e-4f
            val k = exp(-(ang * ang) / (width * width) * 0.5f).toFloat() * bx.power * (bx.size * bx.size * 0.5f + 1e-4f) / width
            r += k * bx.r; g += k * bx.g; b += k * bx.b
        }
        out[0] = r; out[1] = g; out[2] = b
    }

    /** face order +X, -X, +Y, -Y, +Z, -Z */
    private fun dirFor(face: Int, u: Float, v: Float): FloatArray = when (face) {
        0 -> norm(1f, -v, -u)
        1 -> norm(-1f, -v, u)
        2 -> norm(u, 1f, v)
        3 -> norm(u, -1f, -v)
        4 -> norm(u, -v, 1f)
        else -> norm(-u, -v, -1f)
    }

    fun buildReflections(engine: Engine, size: Int = 64): Texture {
        var levels = 1
        while ((size shr levels) >= 1) levels++
        val tex = Texture.Builder()
            .width(size).height(size).levels(levels)
            .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
            .format(Texture.InternalFormat.RGBA16F)
            .build(engine)
        val rgb = FloatArray(3)
        for (level in 0 until levels) {
            val dim = max(1, size shr level)
            val blur = level.toFloat() / (levels - 1).coerceAtLeast(1) * 1.4f
            val buf = ByteBuffer.allocateDirect(dim * dim * 6 * 4 * 2).order(ByteOrder.nativeOrder())
            for (face in 0 until 6) for (j in 0 until dim) for (i in 0 until dim) {
                val u = (i + 0.5f) / dim * 2f - 1f
                val v = (j + 0.5f) / dim * 2f - 1f
                radiance(dirFor(face, u, v), blur, rgb)
                buf.putShort(Half.toHalf(rgb[0]))
                buf.putShort(Half.toHalf(rgb[1]))
                buf.putShort(Half.toHalf(rgb[2]))
                buf.putShort(Half.toHalf(1f))
            }
            buf.flip()
            // The cubemap path sizes mips from the texture itself (the 3D path mis-sizes level > 0).
            val faceBytes = dim * dim * 4 * 2
            @Suppress("DEPRECATION")
            tex.setImage(engine, level, Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.HALF),
                IntArray(6) { it * faceBytes })
        }
        return tex
    }

    /** 2-band pre-scaled irradiance SH: L00, L1-1 (y), L10 (z), L11 (x) — rgb each. */
    fun irradianceSh(warm: Float): FloatArray {
        val base = floatArrayOf(0.62f + 0.04f * warm, 0.62f, 0.64f - 0.04f * warm)
        val up = 0.22f
        val front = 0.10f
        val side = -0.04f
        return floatArrayOf(
            base[0], base[1], base[2],
            up * base[0], up * base[1], up * base[2],
            front * base[0], front * base[1], front * base[2],
            side * base[0], side * base[1], side * base[2],
        )
    }

    fun build(engine: Engine, reflections: Texture, warm: Float, intensity: Float): IndirectLight =
        IndirectLight.Builder()
            .reflections(reflections)
            .irradiance(2, irradianceSh(warm))
            .intensity(intensity)
            .build(engine)
}
