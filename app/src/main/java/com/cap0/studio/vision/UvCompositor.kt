package com.cap0.studio.vision

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.CategoryGroup
import com.cap0.studio.data.model.FabricPattern
import com.cap0.studio.domain.ColorMath
import com.cap0.studio.render.AvatarSpec
import kotlin.random.Random

/**
 * Custom Bitmap UV compositor: builds the unified 2:1 garment atlas that the avatar shells
 * sample (left half = front, right half = back, mirrored), from scanned cut-outs and/or
 * procedural fabric. The planar front/back projection is baked in tools/gen_avatar.py.
 */
object UvCompositor {
    const val ATLAS_W = 1024
    const val ATLAS_H = 512
    private const val S = 512f

    fun uvGroup(category: Category): String = when (category.group) {
        CategoryGroup.TOPS -> "top"
        CategoryGroup.OUTERWEAR -> "outer"
        CategoryGroup.BOTTOMS -> "bottom"
        CategoryGroup.FOOTWEAR -> "shoe"
        CategoryGroup.ACCESSORIES -> when (category) {
            Category.CAP, Category.BEANIE -> "headwear"
            Category.BAG -> "bag"
            else -> "neckwear"
        }
    }

    /** world-space (w, h) of the projection plane for a group */
    private fun groupSize(group: String): Pair<Float, Float> {
        val b = AvatarSpec.UV_BOUNDS[group] ?: return 1f to 1f
        return if (group == "shoe") (b[5] - b[4]) to (b[3] - b[2]) else (b[1] - b[0]) to (b[3] - b[2])
    }

    private val noiseTile: Bitmap by lazy {
        val n = 128
        val rnd = Random(7)
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val px = IntArray(n * n) {
            val v = rnd.nextInt(0, 255)
            Color.argb(255, v, v, v)
        }
        bmp.setPixels(px, 0, n, 0, 0, n, n)
        bmp
    }

    fun compose(g: GarmentEntity, front: Bitmap?, back: Bitmap?): Bitmap {
        val out = Bitmap.createBitmap(ATLAS_W, ATLAS_H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val group = uvGroup(g.category)
        val hasPhoto = front != null
        for (half in 0..1) {
            c.save()
            c.translate(half * S, 0f)
            c.clipRect(0f, 0f, S, S)
            val isBack = half == 1
            if (hasPhoto) {
                c.drawColor(ColorMath.parse(g.primaryHex))
            } else {
                ProceduralFabric.paint(c, S, g, isBack)
            }
            val img = when {
                !isBack -> front
                back != null -> back
                group == "shoe" && front != null -> ImageIO.mirror(front)
                else -> null
            }
            if (img != null) {
                drawFitted(c, img, group,
                    if (isBack) g.uvBackScale else g.uvFrontScale,
                    if (isBack) g.uvBackX else g.uvFrontX,
                    if (isBack) g.uvBackY else g.uvFrontY)
            }
            if (!hasPhoto || img == null) ProceduralFabric.construction(c, S, g, isBack)
            fabricGrain(c, if (g.pattern == FabricPattern.LEATHER) 0.05f else 0.075f)
            c.restore()
        }
        return out
    }

    /** where the cut-out lands inside one 512x512 half (exposed for the alignment editor) */
    fun fittedRect(imgW: Int, imgH: Int, group: String, scale: Float, offX: Float, offY: Float): RectF {
        val (gw, gh) = groupSize(group)
        val a = imgW.toFloat() / imgH
        val worldW: Float
        val worldH: Float
        if (a > gw / gh) { worldW = gw * 0.98f; worldH = worldW / a } else { worldH = gh * 0.98f; worldW = worldH * a }
        val pw = worldW / gw * S * scale
        val ph = worldH / gh * S * scale
        val anchorTop = group == "top" || group == "outer" || group == "bottom"
        val left = (S - pw) / 2f + offX * S
        val top = (if (anchorTop) S * 0.01f else (S - ph) / 2f) + offY * S
        return RectF(left, top, left + pw, top + ph)
    }

    private fun drawFitted(c: Canvas, img: Bitmap, group: String, scale: Float, offX: Float, offY: Float) {
        val r = fittedRect(img.width, img.height, group, scale, offX, offY)
        c.drawBitmap(img, null, r, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun fabricGrain(c: Canvas, strength: Float) {
        val p = Paint().apply {
            shader = BitmapShader(noiseTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            alpha = (255 * strength).toInt()
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.OVERLAY)
        }
        c.drawRect(0f, 0f, S, S, p)
    }

    /** Flat 2D preview of the atlas front for cards (keeps parity with what the 3D shows). */
    fun frontPreview(atlas: Bitmap): Bitmap = Bitmap.createBitmap(atlas, 0, 0, ATLAS_H, ATLAS_H)
}

/** Procedural fabrics + garment construction details for starter / un-photographed pieces. */
object ProceduralFabric {
    private fun paint(color: Int, a: Int = 255, w: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; alpha = a; strokeWidth = w
        style = if (w > 0f) Paint.Style.STROKE else Paint.Style.FILL
    }

    fun paint(c: Canvas, s: Float, g: GarmentEntity, back: Boolean) {
        val p = ColorMath.parse(g.primaryHex)
        val sec = ColorMath.parse(g.secondaryHex, ColorMath.shade(p, 0.35f))
        c.drawColor(p)
        val rnd = Random(g.id.toInt() + if (back) 99 else 0)
        when (g.pattern) {
            FabricPattern.STRIPE -> {
                c.drawColor(sec)
                val stripe = paint(p, 255)
                var x = 0f
                while (x < s) { c.drawRect(x, 0f, x + 5f, s, stripe); x += 13f }
            }
            FabricPattern.DENIM -> {
                val light = paint(ColorMath.shade(p, 0.22f), 70, 1.4f)
                val dark = paint(ColorMath.shade(p, -0.25f), 60, 1.2f)
                var k = -s
                while (k < s) {
                    c.drawLine(k, s, k + s, 0f, light)
                    c.drawLine(k + 3f, s, k + s + 3f, 0f, dark)
                    k += 6f
                }
                // slubby vertical fade
                c.drawRect(0f, 0f, s, s, Paint().apply {
                    shader = LinearGradient(0f, 0f, s, 0f, intArrayOf(0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF, 0x1AFFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                })
            }
            FabricPattern.CHECK -> {
                val line = paint(sec, 150)
                var x = 0f
                while (x < s) { c.drawRect(x, 0f, x + 10f, s, line); c.drawRect(0f, x, s, x + 10f, line); x += 48f }
                val thin = paint(ColorMath.shade(sec, -0.3f), 120)
                x = 24f
                while (x < s) { c.drawRect(x, 0f, x + 2f, s, thin); c.drawRect(0f, x, s, x + 2f, thin); x += 48f }
            }
            FabricPattern.KNIT -> {
                val rib = paint(ColorMath.shade(p, -0.18f), 110, 2.2f)
                var x = 0f
                while (x < s) { c.drawLine(x, 0f, x, s, rib); x += 7f }
            }
            FabricPattern.TWILL -> {
                val t = paint(ColorMath.shade(p, 0.12f), 40, 1f)
                var k = -s
                while (k < s) { c.drawLine(k, s, k + s, 0f, t); k += 4f }
            }
            FabricPattern.MELANGE -> {
                val l = paint(ColorMath.shade(p, 0.25f), 90)
                val d = paint(ColorMath.shade(p, -0.25f), 90)
                repeat(5200) {
                    val x = rnd.nextFloat() * s; val y = rnd.nextFloat() * s
                    c.drawRect(x, y, x + 2.4f, y + 1.2f, if (it % 2 == 0) l else d)
                }
            }
            FabricPattern.LEATHER -> {
                val hi = paint(ColorMath.shade(p, 0.12f), 70)
                repeat(900) {
                    val x = rnd.nextFloat() * s; val y = rnd.nextFloat() * s
                    c.drawCircle(x, y, 1f + rnd.nextFloat() * 2.2f, hi)
                }
            }
            else -> Unit
        }
    }

    fun construction(c: Canvas, s: Float, g: GarmentEntity, back: Boolean) {
        val p = ColorMath.parse(g.primaryHex)
        val sec = ColorMath.parse(g.secondaryHex, ColorMath.shade(p, if (ColorMath.hsl(p)[2] > 0.5f) -0.3f else 0.3f))
        val accent = ColorMath.parse(g.accentHex, 0xFFFF3B1D.toInt())
        val seam = paint(ColorMath.shade(p, -0.32f), 170, 2f)
        val stitch = paint(if (g.pattern == FabricPattern.DENIM) sec else ColorMath.shade(p, 0.25f), 200, 1.6f).apply {
            pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
        }
        val cx = s / 2f
        when (g.category) {
            Category.TEE, Category.KNIT, Category.HOODIE, Category.CREWNECK -> {
                // rib neckline + hem
                val rib = paint(ColorMath.shade(p, -0.12f), 255)
                c.drawRect(cx - 60f, 0f, cx + 60f, 9f, rib)
                c.drawRect(0f, s - 16f, s, s, paint(ColorMath.shade(p, -0.08f), 255))
                c.drawLine(0f, s - 16f, s, s - 16f, seam)
                if (g.category == Category.HOODIE && !back) {
                    // kangaroo pocket + drawcords
                    val path = Path().apply {
                        moveTo(cx - 120f, s * 0.70f); lineTo(cx + 120f, s * 0.70f); lineTo(cx + 150f, s - 22f); lineTo(cx - 150f, s - 22f); close()
                    }
                    c.drawPath(path, seam)
                    c.drawLine(cx - 18f, 10f, cx - 22f, 90f, paint(sec, 255, 4f))
                    c.drawLine(cx + 18f, 10f, cx + 22f, 90f, paint(sec, 255, 4f))
                }
                if (g.pattern == FabricPattern.GRAPHIC) graphic(c, s, g, back, sec, accent)
                if (g.category == Category.KNIT) {
                    c.drawRect(0f, s - 26f, s, s, paint(ColorMath.shade(p, -0.1f), 255))
                    var x = 0f
                    val rr = paint(ColorMath.shade(p, -0.28f), 120, 2f)
                    while (x < s) { c.drawLine(x, s - 26f, x, s, rr); x += 5f }
                }
            }
            Category.SHIRT -> {
                c.drawRect(cx - 70f, 0f, cx + 70f, 14f, paint(ColorMath.shade(sec, -0.05f), 255))
                if (!back) {
                    c.drawRect(cx - 9f, 10f, cx + 9f, s, paint(ColorMath.shade(p, 0.06f), 60))
                    c.drawLine(cx - 9f, 10f, cx - 9f, s, seam); c.drawLine(cx + 9f, 10f, cx + 9f, s, seam)
                    var y = 44f
                    val btn = paint(0xFFF2F0EA.toInt())
                    val btnEdge = paint(0xFF9A9890.toInt(), 255, 1f)
                    while (y < s - 20f) { c.drawCircle(cx, y, 4.6f, btn); c.drawCircle(cx, y, 4.6f, btnEdge); y += 62f }
                    c.drawRect(cx + 40f, 100f, cx + 102f, 168f, seam)
                } else {
                    c.drawLine(0f, 70f, s, 70f, stitch) // yoke
                    c.drawLine(cx, 70f, cx, 120f, seam)
                }
            }
            Category.JACKET, Category.OVERSHIRT, Category.COAT -> {
                val isBomber = g.pattern == FabricPattern.TWILL && g.category == Category.JACKET
                c.drawRect(cx - 78f, 0f, cx + 78f, 22f, paint(ColorMath.shade(p, -0.15f), 255))
                if (isBomber) {
                    c.drawRect(0f, s - 34f, s, s, paint(ColorMath.shade(p, -0.2f), 255))
                    c.drawRect(0f, s - 24f, s, s - 19f, paint(accent, 230))
                    var x = 0f
                    val rr = paint(ColorMath.shade(p, -0.4f), 140, 2f)
                    while (x < s) { c.drawLine(x, s - 34f, x, s, rr); x += 5f }
                }
                if (!back) {
                    if (g.category == Category.JACKET) {
                        c.drawRect(cx - 3f, 18f, cx + 3f, s - 6f, paint(0xFFB8BCC2.toInt(), 255))
                        val tooth = paint(0xFF6E7278.toInt(), 255, 1.2f)
                        var y = 20f
                        while (y < s - 8f) { c.drawLine(cx - 3f, y, cx + 3f, y, tooth); y += 4f }
                    } else {
                        c.drawLine(cx, 18f, cx, s, seam)
                        var y = 50f
                        val btn = paint(ColorMath.shade(p, -0.4f))
                        while (y < s - 30f) { c.drawCircle(cx + 12f, y, 6f, btn); y += 72f }
                    }
                    c.drawRect(cx - 160f, s * 0.58f, cx - 70f, s * 0.58f + 8f, seam)
                    c.drawRect(cx + 70f, s * 0.58f, cx + 160f, s * 0.58f + 8f, seam)
                    if (g.pattern == FabricPattern.DENIM) {
                        c.drawLine(0f, 96f, s, 96f, stitch)
                        c.drawRect(cx - 150f, 110f, cx - 70f, 180f, stitch)
                        c.drawRect(cx + 70f, 110f, cx + 150f, 180f, stitch)
                    }
                } else {
                    c.drawLine(0f, 90f, s, 90f, stitch)
                }
            }
            Category.JEANS, Category.PANTS, Category.CARGOS, Category.SHORTS -> {
                c.drawRect(0f, 0f, s, 26f, paint(ColorMath.shade(p, -0.1f), 255))
                c.drawLine(0f, 26f, s, 26f, seam)
                val loop = paint(ColorMath.shade(p, -0.2f), 255)
                for (x in listOf(cx - 130f, cx - 40f, cx + 40f, cx + 130f)) c.drawRect(x - 4f, 0f, x + 4f, 30f, loop)
                if (!back) {
                    val fly = Path().apply { moveTo(cx + 14f, 28f); lineTo(cx + 14f, s * 0.22f); quadTo(cx + 14f, s * 0.26f, cx - 2f, s * 0.27f) }
                    c.drawPath(fly, if (g.category == Category.JEANS) stitch else seam)
                    c.drawCircle(cx, 13f, 6f, paint(if (g.category == Category.JEANS) 0xFFB08D57.toInt() else ColorMath.shade(p, -0.4f)))
                    val pocket = Path().apply { moveTo(cx - 150f, 28f); quadTo(cx - 120f, 90f, cx - 175f, 110f) }
                    val pocket2 = Path().apply { moveTo(cx + 150f, 28f); quadTo(cx + 120f, 90f, cx + 175f, 110f) }
                    c.drawPath(pocket, if (g.category == Category.JEANS) stitch else seam)
                    c.drawPath(pocket2, if (g.category == Category.JEANS) stitch else seam)
                    if (g.category == Category.PANTS) {
                        c.drawLine(cx - 95f, 30f, cx - 98f, s, paint(ColorMath.shade(p, -0.15f), 120, 2f))
                        c.drawLine(cx + 95f, 30f, cx + 98f, s, paint(ColorMath.shade(p, -0.15f), 120, 2f))
                    }
                } else {
                    c.drawRect(cx - 140f, 70f, cx - 50f, 150f, if (g.category == Category.JEANS) stitch else seam)
                    c.drawRect(cx + 50f, 70f, cx + 140f, 150f, if (g.category == Category.JEANS) stitch else seam)
                    if (g.category == Category.JEANS) c.drawRect(cx + 58f, 34f, cx + 96f, 56f, paint(0xFF8A5A3A.toInt()))
                }
                if (g.category == Category.CARGOS) {
                    for (x in listOf(8f, s - 98f)) {
                        c.drawRect(x, s * 0.42f, x + 90f, s * 0.6f, seam)
                        c.drawRect(x, s * 0.42f, x + 90f, s * 0.46f, paint(ColorMath.shade(p, -0.12f), 255))
                    }
                }
            }
            Category.SNEAKERS -> {
                // side projection: toe on the left of each half; sole stripe at the bottom
                c.drawRect(0f, s * 0.78f, s, s, paint(sec, 255))
                c.drawLine(0f, s * 0.78f, s, s * 0.78f, seam)
                val swoosh = Path().apply {
                    moveTo(s * 0.18f, s * 0.70f); quadTo(s * 0.5f, s * 0.78f, s * 0.86f, s * 0.38f); quadTo(s * 0.55f, s * 0.64f, s * 0.18f, s * 0.70f)
                }
                c.drawPath(swoosh, paint(ColorMath.parse(g.accentHex, ColorMath.shade(p, -0.5f)), 255))
                c.drawRect(s * 0.82f, s * 0.12f, s, s * 0.78f, paint(ColorMath.shade(p, -0.06f), 255))
                val lace = paint(ColorMath.shade(p, -0.25f), 200, 3f)
                var x = s * 0.2f
                while (x < s * 0.55f) { c.drawLine(x, s * 0.18f, x + 22f, s * 0.3f, lace); x += 30f }
            }
            Category.BOOTS -> {
                c.drawRect(0f, s * 0.84f, s, s, paint(ColorMath.shade(p, -0.3f), 255))
                c.drawRect(s * 0.55f, 0f, s * 0.75f, s * 0.55f, paint(ColorMath.shade(p, 0.1f), 255))
                c.drawRect(s * 0.86f, 0f, s * 0.93f, s * 0.1f, paint(ColorMath.shade(p, 0.25f), 255))
            }
            Category.CAP -> {
                if (!back) {
                    val tf = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sec; textSize = 60f; typeface = tf; textAlign = Paint.Align.CENTER }
                    c.drawText("CAP0", cx, s * 0.55f, tp)
                }
                c.drawLine(cx, 0f, cx, s, seam)
            }
            else -> Unit
        }
    }

    private fun graphic(c: Canvas, s: Float, g: GarmentEntity, back: Boolean, sec: Int, accent: Int) {
        val cx = s / 2f
        val tf = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        if (!back) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sec; textSize = 74f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER; letterSpacing = -0.04f }
            c.drawText("CAP0", cx, s * 0.36f, tp)
            c.drawLine(cx + 18f, s * 0.36f - 6f, cx + 98f, s * 0.36f - 62f, paint(accent, 255, 7f))
            val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sec; textSize = 20f; typeface = tf; textAlign = Paint.Align.CENTER; alpha = 200 }
            c.drawText("STUDIO // DIGITAL TWIN", cx, s * 0.36f + 38f, mono)
            c.drawRect(cx - 110f, s * 0.36f + 56f, cx + 110f, s * 0.36f + 60f, paint(accent, 220))
        } else {
            val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sec; textSize = 18f; typeface = tf; textAlign = Paint.Align.CENTER; alpha = 190 }
            c.drawText("CAP0 // 001", cx, 64f, mono)
        }
    }

    @Suppress("unused")
    private fun identity() = Matrix()
}
