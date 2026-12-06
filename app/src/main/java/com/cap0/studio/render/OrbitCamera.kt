package com.cap0.studio.render

import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.FocusTarget
import kotlin.math.cos
import kotlin.math.sin

/**
 * Turntable orbit camera with eased preset flights (cubic ease-out), touch orbit/pinch and
 * auto-rotate. Thread-confined to the main thread (gestures + Choreographer both run there).
 */
class OrbitCamera {
    data class Pose(
        val azimuth: Float,
        val elevation: Float,
        val distance: Float,
        val tx: Float,
        val ty: Float,
        val tz: Float,
    )

    var current = HOME
        private set
    private var from = HOME
    private var to = HOME
    private var animStart = 0L
    private var animDur = 0L
    var autoRotate = false
    var interacting = false
    var bodyScale = 1f
    var preset: CameraPreset = CameraPreset.HERO
        private set
    var focus: FocusTarget = FocusTarget.BODY
        private set

    fun update(nowNanos: Long, dtSec: Float) {
        if (animDur > 0) {
            val t = ((nowNanos - animStart).toFloat() / animDur).coerceIn(0f, 1f)
            val e = easeOutCubic(t)
            current = Pose(
                lerpAngle(from.azimuth, to.azimuth, e), lerp(from.elevation, to.elevation, e),
                lerp(from.distance, to.distance, e), lerp(from.tx, to.tx, e), lerp(from.ty, to.ty, e), lerp(from.tz, to.tz, e),
            )
            if (t >= 1f) animDur = 0
        } else if (!interacting && kotlin.math.abs(flingVelocity) > 1.5f) {
            current = current.copy(azimuth = wrap(current.azimuth + flingVelocity * dtSec))
            flingVelocity *= kotlin.math.exp(-3.2f * dtSec)
        } else if (autoRotate && !interacting) {
            flingVelocity = 0f
            current = current.copy(azimuth = wrap(current.azimuth + 14f * dtSec))
        }
    }

    private var flingVelocity = 0f

    fun fling(degPerSec: Float) {
        flingVelocity = degPerSec.coerceIn(-720f, 720f)
    }

    fun cancelFling() {
        flingVelocity = 0f
    }

    fun eye(): FloatArray {
        val p = current
        val az = Math.toRadians(p.azimuth.toDouble())
        val el = Math.toRadians(p.elevation.toDouble())
        val d = p.distance
        return floatArrayOf(
            p.tx + (d * sin(az) * cos(el)).toFloat(),
            p.ty + (d * sin(el)).toFloat(),
            p.tz + (d * cos(az) * cos(el)).toFloat(),
        )
    }

    fun orbit(dxPx: Float, dyPx: Float) {
        animDur = 0
        current = current.copy(
            azimuth = wrap(current.azimuth - dxPx * 0.32f),
            elevation = (current.elevation + dyPx * 0.18f).coerceIn(-12f, 52f),
        )
    }

    fun zoom(factor: Float) {
        animDur = 0
        current = current.copy(distance = (current.distance / factor).coerceIn(0.8f, 11f * bodyScale))
    }

    fun flyTo(target: Pose, nowNanos: Long, durationMs: Long = 720) {
        from = current
        to = target.copy(azimuth = nearestAngle(current.azimuth, target.azimuth))
        animStart = nowNanos
        animDur = durationMs * 1_000_000
    }

    fun applyPreset(p: CameraPreset, nowNanos: Long, focusTarget: FocusTarget = focus, pose: AvatarRig.Pose? = null, azOverride: Float? = null) {
        preset = p
        if (p != CameraPreset.ACCESSORY) focus = FocusTarget.BODY else focus = focusTarget
        val s = bodyScale
        val target = when (p) {
            CameraPreset.FRONT -> Pose(0f, 5f, 7.6f * s, 0f, 0.92f * s, 0f)
            CameraPreset.BACK -> Pose(180f, 5f, 7.6f * s, 0f, 0.92f * s, 0f)
            CameraPreset.HERO -> Pose(34f, 8f, 7.3f * s, 0f, 0.92f * s, 0f)
            CameraPreset.ACCESSORY -> when (focusTarget) {
                FocusTarget.HEAD -> pose?.headCenter.let { c -> Pose(24f, 6f, 1.9f * s, 0f, c?.y ?: (1.64f * s), 0.02f) }
                FocusTarget.WRIST -> pose?.leftWrist.let { c -> Pose(68f, 4f, 1.6f * s, c?.x ?: 0.32f, c?.y ?: (0.96f * s), c?.z ?: 0f) }
                FocusTarget.WAIST -> Pose(22f, 4f, 2.4f * s, 0f, pose?.waist?.y ?: (1.02f * s), 0f)
                FocusTarget.FEET -> Pose(32f, 16f, 2.0f * s, 0f, 0.12f * s, 0.05f)
                FocusTarget.BODY -> Pose(34f, 8f, 7.3f * s, 0f, 0.92f * s, 0f)
                // avatar editor: face close-up / whole body, framed for the top half of the screen
                FocusTarget.PORTRAIT -> pose?.headCenter.let { c -> Pose(16f, 2f, 1.30f * s, 0f, (c?.y ?: (1.66f * s)) - 0.085f * s, 0.02f) }
                FocusTarget.EDITOR_BODY -> Pose(20f, 5f, 9.6f * s, 0f, 0.42f * s, 0f)
            }
        }
        flyTo(if (azOverride != null) target.copy(azimuth = azOverride) else target, nowNanos)
    }

    fun snapTo(p: Pose) {
        animDur = 0
        current = p
    }

    companion object {
        val HOME = Pose(34f, 8f, 7.3f, 0f, 0.92f, 0f)
        private fun wrap(a: Float): Float {
            var x = a % 360f
            if (x > 180f) x -= 360f
            if (x < -180f) x += 360f
            return x
        }
        private fun nearestAngle(from: Float, to: Float): Float {
            var d = (to - from) % 360f
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return from + d
        }
        private fun lerpAngle(a: Float, b: Float, t: Float) = a + (b - a) * t
    }
}
