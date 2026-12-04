package com.cap0.studio.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.util.Log
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class Cutout(val bitmap: Bitmap, val method: String, val millis: Long, val coverage: Float)

/**
 * Background removal. Primary: Google ML Kit Subject Segmentation (on-device, offline once the
 * Play-services module is present). Fallback: a border-seeded colour flood fill that handles
 * product shots and garments photographed on plain backdrops.
 */
class Segmenter(private val context: Context) {
    private val client by lazy {
        SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build(),
        )
    }

    @Volatile var mlKitReady: Boolean = false
        private set

    fun prefetchModel() {
        runCatching {
            val install = ModuleInstall.getClient(context)
            val request = ModuleInstallRequest.newBuilder().addApi(client).build()
            install.installModules(request)
                .addOnSuccessListener { mlKitReady = true }
                .addOnFailureListener { Log.w(TAG, "ML Kit module install failed: ${it.message}") }
        }.onFailure { Log.w(TAG, "module install unavailable", it) }
    }

    suspend fun cutout(source: Bitmap): Cutout = withContext(Dispatchers.Default) {
        val start = System.currentTimeMillis()
        val input = ImageIO.scaleDown(source, 1280)
        val ml = runCatching {
            withTimeout(20_000) {
                client.process(InputImage.fromBitmap(input, 0)).await().foregroundBitmap
            }
        }.onFailure { Log.w(TAG, "ML Kit segmentation unavailable: ${it.message}") }.getOrNull()
        if (ml != null) {
            mlKitReady = true
            val cov = coverage(ml)
            if (cov > 0.02f) {
                val cropped = cropToContent(ml)
                return@withContext Cutout(cropped, "ML KIT SUBJECT SEGMENTATION", System.currentTimeMillis() - start, cov)
            }
        }
        val (fb, cov) = floodCutout(input)
        Cutout(cropToContent(fb), "EDGE-FLOOD FALLBACK", System.currentTimeMillis() - start, cov)
    }

    private fun coverage(b: Bitmap): Float {
        val step = max(1, min(b.width, b.height) / 96)
        var n = 0; var on = 0
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                n++
                if ((b.getPixel(x, y) ushr 24) > 40) on++
                x += step
            }
            y += step
        }
        return if (n == 0) 0f else on.toFloat() / n
    }

    /** Border-seeded flood fill on a downscaled copy; the mask is then upsampled and feathered. */
    private fun floodCutout(src: Bitmap): Pair<Bitmap, Float> {
        val small = ImageIO.scaleDown(src, 360)
        val w = small.width; val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        // background model from the border
        val border = ArrayList<Int>()
        for (x in 0 until w) { border += px[x]; border += px[(h - 1) * w + x] }
        for (y in 0 until h) { border += px[y * w]; border += px[y * w + w - 1] }
        fun med(sh: Int) = border.map { (it shr sh) and 0xFF }.sorted()[border.size / 2]
        val br = med(16); val bg = med(8); val bb = med(0)
        val spread = border.map { c ->
            val dr = ((c shr 16) and 0xFF) - br; val dg = ((c shr 8) and 0xFF) - bg; val db = (c and 0xFF) - bb
            sqrt((dr * dr + dg * dg + db * db).toFloat())
        }.sorted()[border.size * 3 / 4]
        val thr = (26f + spread * 1.6f).coerceIn(24f, 84f)
        val bgMask = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0; var tail = 0
        fun dist(c: Int, r: Int, g: Int, b: Int): Float {
            val dr = ((c shr 16) and 0xFF) - r; val dg = ((c shr 8) and 0xFF) - g; val db = (c and 0xFF) - b
            return sqrt((dr * dr + dg * dg + db * db).toFloat())
        }
        fun seed(i: Int) {
            if (!bgMask[i] && dist(px[i], br, bg, bb) < thr * 1.3f) { bgMask[i] = true; queue[tail++] = i }
        }
        for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
        for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
        while (head < tail) {
            val i = queue[head++]
            val x = i % w; val y = i / w
            val c = px[i]
            val cr = (c shr 16) and 0xFF; val cg = (c shr 8) and 0xFF; val cb = c and 0xFF
            val nbs = intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, if (y > 0) i - w else -1, if (y < h - 1) i + w else -1)
            for (n in nbs) {
                if (n < 0 || bgMask[n]) continue
                val toBg = dist(px[n], br, bg, bb)
                val toNb = dist(px[n], cr, cg, cb)
                if (toBg < thr || (toNb < thr * 0.42f && toBg < thr * 2.2f)) {
                    bgMask[n] = true; queue[tail++] = n
                }
            }
        }
        // keep the largest foreground component
        val label = IntArray(w * h) { -1 }
        var best = -1; var bestSize = 0; var comp = 0
        for (i in 0 until w * h) {
            if (bgMask[i] || label[i] >= 0) continue
            head = 0; tail = 0; queue[tail++] = i; label[i] = comp
            var size = 0
            while (head < tail) {
                val j = queue[head++]; size++
                val x = j % w; val y = j / w
                val nbs = intArrayOf(if (x > 0) j - 1 else -1, if (x < w - 1) j + 1 else -1, if (y > 0) j - w else -1, if (y < h - 1) j + w else -1)
                for (n in nbs) if (n >= 0 && !bgMask[n] && label[n] < 0) { label[n] = comp; queue[tail++] = n }
            }
            if (size > bestSize) { bestSize = size; best = comp }
            comp++
        }
        val cov = bestSize.toFloat() / (w * h)
        if (best < 0 || cov < 0.03f || cov > 0.97f) {
            return ImageIO.ensureArgb(src) to 1f
        }
        // fill interior holes: background pixels not reachable from the border after masking
        val alpha = IntArray(w * h)
        for (i in 0 until w * h) alpha[i] = if (label[i] == best) 255 else 0
        // feather 1px box blur
        val blurred = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until w && yy in 0 until h) { s += alpha[yy * w + xx]; n++ }
            }
            blurred[y * w + x] = s / n
        }
        val maskSmall = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val mp = IntArray(w * h) { Color.argb(blurred[it], 255, 255, 255) }
        maskSmall.setPixels(mp, 0, w, 0, 0, w, h)
        val mask = Bitmap.createScaledBitmap(maskSmall, src.width, src.height, true)
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(src, 0f, 0f, null)
        c.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        return out to cov
    }

    companion object {
        private const val TAG = "CAP0.Segmenter"

        fun cropToContent(b: Bitmap, maxSide: Int = 1024): Bitmap {
            val w = b.width; val h = b.height
            val row = IntArray(w)
            var minX = w; var maxX = -1; var minY = h; var maxY = -1
            for (y in 0 until h) {
                b.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    if ((row[x] ushr 24) > 24) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < minX || maxY < minY) return ImageIO.scaleDown(b, maxSide)
            val pad = ((maxX - minX + maxY - minY) * 0.015f).toInt()
            val r = Rect((minX - pad).coerceAtLeast(0), (minY - pad).coerceAtLeast(0), (maxX + pad + 1).coerceAtMost(w), (maxY + pad + 1).coerceAtMost(h))
            val cropped = Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
            return ImageIO.scaleDown(cropped, maxSide)
        }
    }
}
