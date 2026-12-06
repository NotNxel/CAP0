package com.cap0.studio.vision

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Rect
import com.cap0.studio.data.model.BodyProfile
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Reads skin, hair and eye colour (plus a facial-hair hint) from one selfie, on the phone, with
 * ML Kit face contours. Nothing leaves the device.
 */
object SelfieMatch {
    data class Result(
        val skin: Long,
        val hair: Long?,
        val eye: Long?,
        val beardHint: String?,
        val note: String,
    )

    class NoFace : Exception("No face found — try a brighter, straight-on selfie")

    suspend fun analyze(source: Bitmap): Result {
        val bmp = if (max(source.width, source.height) > 1400) {
            val k = 1400f / max(source.width, source.height)
            Bitmap.createScaledBitmap(source, (source.width * k).toInt(), (source.height * k).toInt(), true)
        } else source
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .build(),
        )
        val faces = try { detector.process(InputImage.fromBitmap(bmp, 0)).await() } finally { detector.close() }
        val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: throw NoFace()
        return withContext(Dispatchers.Default) { sample(bmp, face) }
    }

    private fun sample(bmp: Bitmap, face: com.google.mlkit.vision.face.Face): Result {
        val box = face.boundingBox
        val w = box.width().toFloat()
        val h = box.height().toFloat()
        fun pts(t: Int): List<PointF> = face.getContour(t)?.points ?: emptyList()
        val lc = pts(FaceContour.LEFT_CHEEK).firstOrNull() ?: PointF(box.left + w * 0.28f, box.top + h * 0.62f)
        val rc = pts(FaceContour.RIGHT_CHEEK).firstOrNull() ?: PointF(box.left + w * 0.72f, box.top + h * 0.62f)
        val browTop = (pts(FaceContour.LEFT_EYEBROW_TOP) + pts(FaceContour.RIGHT_EYEBROW_TOP)).minOfOrNull { it.y } ?: (box.top + h * 0.3f)
        val forehead = PointF(box.exactCenterX(), (browTop + box.top) / 2f + h * 0.02f)

        // skin: three patches, specular highlights and shadows trimmed
        val r = (w * 0.06f).coerceAtLeast(3f)
        val skinPx = disc(bmp, lc, r) + disc(bmp, rc, r) + disc(bmp, forehead, r * 0.9f)
        val skin = trimmedMean(skinPx, 0.15f, 0.10f) ?: throw NoFace()

        // hair: a band right above the forehead; keep what clearly isn't skin
        val band = Rect(
            (box.left + w * 0.2f).toInt(), (box.top - h * 0.16f).toInt(),
            (box.right - w * 0.2f).toInt(), (box.top + h * 0.03f).toInt(),
        )
        val bandPx = rect(bmp, band)
        val hairPx = bandPx.filter { dist(it, skin) > 0.14f && lum(it) < lum(skin) * 1.15f }
        val hair = if (bandPx.isNotEmpty() && hairPx.size > bandPx.size * 0.3f) trimmedMean(hairPx, 0.1f, 0.2f) else null

        // eyes: inside the eye contours, drop the sclera (bright) and the pupil + lashes (darkest)
        val eyePx = ArrayList<Int>()
        for (c in listOf(FaceContour.LEFT_EYE, FaceContour.RIGHT_EYE)) eyePx += polygon(bmp, pts(c))
        val iris = if (eyePx.size > 12) {
            val sorted = eyePx.sortedBy { lum(it) }
            val band2 = sorted.subList((sorted.size * 0.18f).toInt(), (sorted.size * 0.55f).toInt().coerceAtLeast(1))
            trimmedMean(band2, 0f, 0f)?.let { nearestEye(it) }
        } else null

        // facial hair hint: chin/jaw below the lower lip vs. cheek skin
        val lip = pts(FaceContour.LOWER_LIP_BOTTOM).maxByOrNull { it.y }
        val chinBottom = pts(FaceContour.FACE).maxByOrNull { it.y }
        val beard = if (lip != null && chinBottom != null) {
            val chin = PointF(box.exactCenterX(), (lip.y + chinBottom.y) / 2f)
            val chinPx = disc(bmp, chin, r * 1.2f)
            trimmedMean(chinPx, 0.1f, 0.1f)?.let { c ->
                val ratio = lum(c) / max(1e-3f, lum(skin))
                when {
                    ratio < 0.62f -> "short_beard"
                    ratio < 0.82f -> "stubble"
                    else -> null
                }
            }
        } else null

        val parts = mutableListOf("skin")
        if (hair != null) parts += "hair"
        if (iris != null) parts += "eyes"
        return Result(skin.toLong() and 0xFFFFFFFFL or 0xFF000000L, hair?.let { it.toLong() and 0xFFFFFFFFL or 0xFF000000L }, iris,
            beard, "Matched ${parts.joinToString(", ")} from your selfie")
    }

    // ------------------------------------------------------------------------------ sampling
    private fun disc(b: Bitmap, c: PointF, r: Float): List<Int> {
        val out = ArrayList<Int>()
        val x0 = max(0, (c.x - r).toInt())
        val x1 = min(b.width - 1, (c.x + r).toInt())
        val y0 = max(0, (c.y - r).toInt())
        val y1 = min(b.height - 1, (c.y + r).toInt())
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - c.x
            val dy = y - c.y
            if (dx * dx + dy * dy <= r * r) out += b.getPixel(x, y)
        }
        return out
    }

    private fun rect(b: Bitmap, r: Rect): List<Int> {
        val out = ArrayList<Int>()
        val x0 = r.left.coerceIn(0, b.width - 1)
        val x1 = r.right.coerceIn(0, b.width - 1)
        val y0 = r.top.coerceIn(0, b.height - 1)
        val y1 = r.bottom.coerceIn(0, b.height - 1)
        val step = max(1, ((x1 - x0) * (y1 - y0) / 6000))
        var i = 0
        for (y in y0..y1) for (x in x0..x1) { if (i++ % step == 0) out += b.getPixel(x, y) }
        return out
    }

    private fun polygon(b: Bitmap, poly: List<PointF>): List<Int> {
        if (poly.size < 3) return emptyList()
        val out = ArrayList<Int>()
        val x0 = max(0, poly.minOf { it.x }.toInt())
        val x1 = min(b.width - 1, poly.maxOf { it.x }.toInt())
        val y0 = max(0, poly.minOf { it.y }.toInt())
        val y1 = min(b.height - 1, poly.maxOf { it.y }.toInt())
        for (y in y0..y1) for (x in x0..x1) if (inside(poly, x + 0.5f, y + 0.5f)) out += b.getPixel(x, y)
        return out
    }

    private fun inside(p: List<PointF>, x: Float, y: Float): Boolean {
        var c = false
        var j = p.size - 1
        for (i in p.indices) {
            if ((p[i].y > y) != (p[j].y > y) && x < (p[j].x - p[i].x) * (y - p[i].y) / (p[j].y - p[i].y + 1e-6f) + p[i].x) c = !c
            j = i
        }
        return c
    }

    private fun lin(c: Int) = (c / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
    private fun srgb(v: Float) = (if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f).coerceIn(0f, 1f)
    private fun lum(c: Int) = 0.2126f * lin((c shr 16) and 255) + 0.7152f * lin((c shr 8) and 255) + 0.0722f * lin(c and 255)

    private fun dist(a: Int, b: Int): Float {
        val dr = ((a shr 16) and 255) - ((b shr 16) and 255)
        val dg = ((a shr 8) and 255) - ((b shr 8) and 255)
        val db = (a and 255) - (b and 255)
        return sqrt((dr * dr + dg * dg + db * db).toFloat()) / 441f
    }

    /** mean in linear light after trimming the darkest/brightest fractions */
    private fun trimmedMean(px: List<Int>, dark: Float, bright: Float): Int? {
        if (px.isEmpty()) return null
        val s = px.sortedBy { lum(it) }
        val a = (s.size * dark).toInt()
        val b = (s.size * (1 - bright)).toInt().coerceAtLeast(a + 1).coerceAtMost(s.size)
        var r = 0f
        var g = 0f
        var bl = 0f
        for (i in a until b) {
            r += lin((s[i] shr 16) and 255); g += lin((s[i] shr 8) and 255); bl += lin(s[i] and 255)
        }
        val n = (b - a).toFloat()
        return (0xFF shl 24) or ((srgb(r / n) * 255).toInt() shl 16) or ((srgb(g / n) * 255).toInt() shl 8) or (srgb(bl / n) * 255).toInt()
    }

    /** irises photograph dark and desaturated: brighten, then snap to the nearest palette colour */
    private fun nearestEye(c: Int): Long {
        val boost = { v: Int -> (v * 1.35f).coerceAtMost(255f) }
        val r = boost((c shr 16) and 255)
        val g = boost((c shr 8) and 255)
        val b = boost(c and 255)
        return BodyProfile.EYE_PALETTE.minBy { (_, e) ->
            val er = ((e shr 16) and 255).toFloat()
            val eg = ((e shr 8) and 255).toFloat()
            val eb = (e and 255).toFloat()
            // weight blue/green separation over plain brightness
            abs(er - r) * 0.8f + abs(eg - g) * 1.0f + abs(eb - b) * 1.4f
        }.second
    }
}
