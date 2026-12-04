package com.cap0.studio.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.util.Log

/** Debug-only helpers driven by intents from the CI smoke test (`--es cap0.open snapshot`). */
object Diagnostics {
    private const val TAG = "CAP0.Diag"
    private var shots = 0

    fun isEmulator(): Boolean {
        val f = Build.FINGERPRINT.lowercase()
        val h = Build.HARDWARE.lowercase()
        return f.contains("generic") || f.contains("emulator") || f.contains("sdk_gphone") || h.contains("ranchu") || h.contains("goldfish")
    }

    fun snapshot(context: Context, bmp: Bitmap?) {
        if (bmp == null) { Log.i(TAG, "snapshot: null bitmap"); return }
        var opaque = 0; var n = 0; var r = 0L; var g = 0L; var b = 0L
        val step = 8
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                n++
                if ((c ushr 24) > 16) { opaque++; r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
                x += step
            }
            y += step
        }
        val avg = if (opaque == 0) "n/a" else String.format("#%02X%02X%02X", r / opaque, g / opaque, b / opaque)
        Log.i(TAG, "snapshot#${shots + 1} ${bmp.width}x${bmp.height} config=${bmp.config} visible=${"%.1f".format(opaque * 100f / n.coerceAtLeast(1))}% avg=$avg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "cap0_snap_${++shots}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CAP0")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            uri?.let { u -> context.contentResolver.openOutputStream(u)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            Log.i(TAG, "snapshot saved to Pictures/CAP0")
        }.onFailure { Log.w(TAG, "snapshot save failed", it) }
    }
}
