package com.cap0.studio.render

import android.graphics.Bitmap
import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.FocusTarget
import com.cap0.studio.data.model.Slot
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

data class CameraTelemetry(val azimuth: Float, val elevation: Float, val distance: Float)

/**
 * Long-lived bridge between Compose state and a (possibly re-created) [StudioRenderer].
 * Everything here is read on the main thread inside the Choreographer frame callback.
 */
class StudioController {
    val camera = OrbitCamera()

    @Volatile
    var spec: SceneSpec = SceneSpec()
        private set

    @Volatile
    var specVersion: Long = 0
        private set

    @Volatile
    var themeDark: Float = 1f

    /** lighting, platform and mannequin finish for the active app theme */
    @Volatile
    var look: RenderLook = RenderLook.of(com.cap0.studio.data.model.StyleId.MONO)

    var shiftY: Float = 0.097f
        set(v) {
            field = v
            shiftDirty = true
        }
    var shiftDirty = true

    val fps = MutableStateFlow(0)
    val telemetry = MutableStateFlow(CameraTelemetry(34f, 9f, 3.75f))
    val loaded = MutableStateFlow(false)
    val qualityTier = MutableStateFlow(3)
    /** diagnostics: render into an opaque swapchain (studio backdrop drawn by Filament instead of Compose) */
    val opaqueMode = MutableStateFlow(false)
    /** render into a SurfaceView (opaque, lowest latency) instead of a TextureView */
    val surfaceMode = MutableStateFlow(false)
    @Volatile var postProcessing: Boolean = true
    @Volatile var clearColor: FloatArray = floatArrayOf(0.027f, 0.027f, 0.031f, 1f)
    var renderer: StudioRenderer? = null

    private val commands = ConcurrentLinkedQueue<(Long, AvatarRig.Pose) -> Unit>()
    private val pulses = HashMap<Slot, Long>()

    fun update(next: SceneSpec) {
        if (next != spec) {
            spec = next
            specVersion++
        }
    }

    fun invalidate() {
        specVersion++
    }

    fun preset(p: CameraPreset, focus: FocusTarget = FocusTarget.BODY, azimuth: Float? = null) {
        commands += { now, pose -> camera.applyPreset(p, now, focus, pose, azimuth) }
    }

    fun setAutoRotate(on: Boolean) {
        camera.autoRotate = on
    }

    fun consumeCommands(now: Long, pose: AvatarRig.Pose) {
        while (true) {
            val c = commands.poll() ?: break
            c(now, pose)
        }
    }

    /** celebratory turntable spin, e.g. after equipping a piece */
    fun spin(degPerSec: Float) {
        commands += { _, _ -> camera.fling(degPerSec) }
    }

    var introPlayed = false

    /** opening shot: the camera swings in from a low, wide angle to the home pose */
    fun intro() {
        commands += { now, _ ->
            camera.snapTo(OrbitCamera.Pose(-28f, 2f, 9.6f, 0f, 0.86f, 0f))
            camera.flyTo(OrbitCamera.HOME, now, 1500)
        }
    }

    fun pulse(slot: Slot) {
        pulses[slot] = System.nanoTime()
        specVersion++
    }

    fun pulseAmount(slot: Slot, now: Long): Float {
        val start = pulses[slot] ?: return 0f
        val t = (now - start) / 1e9f
        if (t < 0f || t > PULSE_SEC) return 0f
        val x = t / PULSE_SEC
        return (sin(x * PI * 1.5) * (1.0 - x)).toFloat().coerceAtLeast(-0.4f) * sqrt(1f - x)
    }

    fun hasActivePulse(now: Long): Boolean = pulses.values.any { (now - it) / 1e9f in 0f..PULSE_SEC }

    suspend fun snapshot(): Bitmap? = renderer?.snapshot()

    companion object {
        private const val PULSE_SEC = 0.5f
    }
}
