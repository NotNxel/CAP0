package com.cap0.studio.render

import android.view.TextureView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cap0.studio.data.model.CameraPreset
import kotlin.math.floor

/**
 * Compose host for the Filament fitting room. The renderer lives as long as this composable;
 * rendering pauses when [active] is false or the activity is paused.
 */
@Composable
fun StudioViewport(
    controller: StudioController,
    active: Boolean,
    modifier: Modifier = Modifier,
    showPlatform: Boolean = true,
    gestures: Boolean = true,
    onDetent: () -> Unit = {},
) {
    var renderer by remember { mutableStateOf<StudioRenderer?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(true) }
    val detent by rememberUpdatedState(onDetent)

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(renderer, active, resumed) {
        renderer?.setActive(active && resumed)
    }

    val gestureModifier = if (!gestures) Modifier else Modifier
        .pointerInput(controller) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val cam = controller.camera
                cam.interacting = true
                cam.cancelFling()
                var lastDetent = floor(cam.current.azimuth / 15f)
                var velocity = 0f
                var lastTime = System.nanoTime()
                do {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.count { it.pressed }
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    if (pressed >= 2 && zoom != 1f) cam.zoom(zoom)
                    if (pan != Offset.Zero) {
                        val dy = if (pressed >= 2) pan.y * 0.4f else pan.y
                        cam.orbit(pan.x, dy)
                        val now = System.nanoTime()
                        val dt = ((now - lastTime) / 1e9f).coerceAtLeast(1e-3f)
                        lastTime = now
                        val inst = -pan.x * 0.32f / dt
                        velocity = velocity * 0.6f + inst * 0.4f
                    }
                    val d = floor(cam.current.azimuth / 15f)
                    if (d != lastDetent) {
                        lastDetent = d
                        detent()
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (event.changes.any { it.pressed })
                cam.interacting = false
                if (kotlin.math.abs(velocity) > 40f && System.nanoTime() - lastTime < 80_000_000L) cam.fling(velocity)
            }
        }
        .pointerInput(controller) {
            detectTapGestures(onDoubleTap = { controller.preset(CameraPreset.HERO) })
        }

    Box(modifier.then(gestureModifier)) {
        AndroidView(
            factory = { ctx ->
                val view: android.view.View = if (controller.surfaceMode.value) android.view.SurfaceView(ctx) else TextureView(ctx)
                view.also { v ->
                    val r = StudioRenderer(ctx, v, controller, showPlatform)
                    controller.renderer = r
                    controller.invalidate()
                    renderer = r
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = {
                renderer?.destroy()
                if (controller.renderer === renderer) controller.renderer = null
                controller.loaded.value = false
                renderer = null
            },
        )
    }
}
