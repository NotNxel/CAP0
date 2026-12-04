package com.cap0.studio.render

import kotlin.math.cos
import kotlin.math.sin

data class Float3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Float3) = Float3(x + o.x, y + o.y, z + o.z)
    operator fun times(s: Float) = Float3(x * s, y * s, z * s)
}

/** Column-major 4x4 helpers (Filament convention). */
object Mat4 {
    fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

    fun translation(x: Float, y: Float, z: Float) = identity().also { it[12] = x; it[13] = y; it[14] = z }

    fun scale(x: Float, y: Float, z: Float) = identity().also { it[0] = x; it[5] = y; it[10] = z }

    fun rotZ(rad: Float): FloatArray {
        val c = cos(rad); val s = sin(rad)
        return identity().also { it[0] = c; it[1] = s; it[4] = -s; it[5] = c }
    }

    fun rotY(rad: Float): FloatArray {
        val c = cos(rad); val s = sin(rad)
        return identity().also { it[0] = c; it[2] = -s; it[8] = s; it[10] = c }
    }

    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (col in 0 until 4) for (row in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[k * 4 + row] * b[col * 4 + k]
            r[col * 4 + row] = s
        }
        return r
    }

    fun chain(vararg m: FloatArray): FloatArray = m.reduce { acc, x -> mul(acc, x) }

    fun transformPoint(m: FloatArray, p: Float3): Float3 = Float3(
        m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12],
        m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13],
        m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14],
    )
}

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

fun easeOutCubic(t: Float): Float {
    val u = 1f - t.coerceIn(0f, 1f)
    return 1f - u * u * u
}
