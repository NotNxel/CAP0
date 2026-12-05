package com.cap0.studio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.FabricPattern
import com.cap0.studio.domain.ColorMath
import com.cap0.studio.ui.theme.Cap0
import java.io.File

/** Thumbnail: the scanned cut-out when we have one, otherwise a vector silhouette in the garment's colours. */
@Composable
fun GarmentThumb(g: GarmentEntity, modifier: Modifier = Modifier, showStatus: Boolean = true, overlay: @Composable BoxScope.() -> Unit = {}) {
    val c = Cap0.colors
    val retired = g.isRetired
    val desat = if (retired) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    Box(modifier, contentAlignment = Alignment.Center) {
        val path = g.frontPath
        if (path != null && File(path).exists()) {
            AsyncImage(
                model = File(path),
                contentDescription = g.name,
                contentScale = ContentScale.Fit,
                colorFilter = desat,
                modifier = Modifier.fillMaxSize().padding(6.dp).alpha(if (retired) 0.55f else 1f),
            )
        } else {
            Canvas(Modifier.fillMaxSize().padding(6.dp).alpha(if (retired) 0.5f else 1f)) {
                drawGarmentSilhouette(g, if (retired) Color.Gray else null)
            }
        }
        if (showStatus && g.inWash) {
            HatchOverlay(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)))
            Badge("IN WASH", c.wash, Modifier.align(Alignment.BottomStart).padding(4.dp), filled = true)
        }
        overlay()
    }
}

@Composable
fun HatchOverlay(modifier: Modifier = Modifier) {
    val c = Cap0.colors
    Canvas(modifier) {
        drawRect(c.canvas.copy(alpha = 0.35f))
        val step = 9.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(c.text.copy(alpha = 0.22f), Offset(x, size.height), Offset(x + size.height, 0f), 1.2.dp.toPx())
            x += step
        }
    }
}

private fun silhouette(cat: Category): Path = Path().apply {
    when (cat) {
        Category.TEE -> { moveTo(32f, 12f); lineTo(42f, 10f); quadraticTo(50f, 17f, 58f, 10f); lineTo(68f, 12f); lineTo(90f, 28f); lineTo(80f, 42f); lineTo(70f, 35f); lineTo(70f, 90f); lineTo(30f, 90f); lineTo(30f, 35f); lineTo(20f, 42f); lineTo(10f, 28f); close() }
        Category.SHIRT, Category.KNIT -> { moveTo(33f, 10f); lineTo(43f, 8f); lineTo(50f, 16f); lineTo(57f, 8f); lineTo(67f, 10f); lineTo(84f, 22f); lineTo(94f, 84f); lineTo(84f, 86f); lineTo(72f, 40f); lineTo(72f, 92f); lineTo(28f, 92f); lineTo(28f, 40f); lineTo(16f, 86f); lineTo(6f, 84f); lineTo(16f, 22f); close() }
        Category.CREWNECK -> { moveTo(36f, 10f); quadraticTo(50f, 18f, 64f, 10f); lineTo(86f, 20f); lineTo(96f, 82f); lineTo(84f, 86f); lineTo(74f, 40f); lineTo(76f, 92f); lineTo(24f, 92f); lineTo(26f, 40f); lineTo(16f, 86f); lineTo(4f, 82f); lineTo(14f, 20f); close() }
        Category.HOODIE -> { moveTo(36f, 16f); quadraticTo(36f, 2f, 50f, 2f); quadraticTo(64f, 2f, 64f, 16f); lineTo(84f, 24f); lineTo(94f, 84f); lineTo(84f, 86f); lineTo(72f, 42f); lineTo(72f, 92f); lineTo(28f, 92f); lineTo(28f, 42f); lineTo(16f, 86f); lineTo(6f, 84f); lineTo(16f, 24f); close() }
        Category.JACKET, Category.OVERSHIRT, Category.COAT -> { val bottom = if (cat == Category.COAT) 98f else 88f; moveTo(34f, 8f); lineTo(44f, 6f); lineTo(50f, 14f); lineTo(56f, 6f); lineTo(66f, 8f); lineTo(86f, 20f); lineTo(95f, 86f); lineTo(83f, 88f); lineTo(74f, 42f); lineTo(74f, bottom); lineTo(26f, bottom); lineTo(26f, 42f); lineTo(17f, 88f); lineTo(5f, 86f); lineTo(14f, 20f); close() }
        Category.JEANS, Category.PANTS, Category.CARGOS -> { moveTo(28f, 4f); lineTo(72f, 4f); lineTo(78f, 96f); lineTo(56f, 96f); lineTo(50f, 34f); lineTo(44f, 96f); lineTo(22f, 96f); close() }
        Category.SHORTS -> { moveTo(22f, 22f); lineTo(78f, 22f); lineTo(86f, 74f); lineTo(56f, 76f); lineTo(50f, 48f); lineTo(44f, 76f); lineTo(14f, 74f); close() }
        Category.SNEAKERS -> { moveTo(8f, 72f); lineTo(10f, 50f); quadraticTo(22f, 50f, 30f, 38f); lineTo(46f, 34f); quadraticTo(56f, 48f, 76f, 54f); quadraticTo(94f, 58f, 94f, 70f); lineTo(94f, 76f); lineTo(8f, 76f); close() }
        Category.BOOTS -> { moveTo(18f, 14f); lineTo(46f, 14f); lineTo(48f, 52f); quadraticTo(60f, 56f, 82f, 60f); quadraticTo(94f, 64f, 94f, 76f); lineTo(94f, 82f); lineTo(14f, 82f); lineTo(16f, 50f); close() }
        Category.CAP -> { moveTo(18f, 58f); quadraticTo(18f, 22f, 50f, 22f); quadraticTo(78f, 22f, 80f, 54f); lineTo(96f, 62f); quadraticTo(86f, 68f, 70f, 66f); lineTo(18f, 64f); close() }
        Category.BEANIE -> { moveTo(18f, 70f); lineTo(18f, 50f); quadraticTo(18f, 14f, 50f, 14f); quadraticTo(82f, 14f, 82f, 50f); lineTo(82f, 70f); close() }
        Category.SUNGLASSES -> { addOval(androidx.compose.ui.geometry.Rect(10f, 38f, 46f, 64f)); addOval(androidx.compose.ui.geometry.Rect(54f, 38f, 90f, 64f)) }
        Category.WATCH -> { addRect(androidx.compose.ui.geometry.Rect(40f, 6f, 60f, 94f)); addOval(androidx.compose.ui.geometry.Rect(30f, 32f, 70f, 68f)) }
        Category.BELT -> { addRect(androidx.compose.ui.geometry.Rect(4f, 42f, 96f, 58f)) }
        Category.BAG -> { addRoundRect(androidx.compose.ui.geometry.RoundRect(18f, 44f, 82f, 86f, 10f, 10f)) }
        else -> { addOval(androidx.compose.ui.geometry.Rect(20f, 20f, 80f, 80f)) }
    }
}

fun DrawScope.drawGarmentSilhouette(g: GarmentEntity, override: Color? = null) {
    val k = size.minDimension / 100f
    val dx = (size.width - 100f * k) / 2f
    val dy = (size.height - 100f * k) / 2f
    val primary = override ?: Color(ColorMath.parse(g.primaryHex))
    val secondary = override ?: Color(ColorMath.parse(g.secondaryHex, ColorMath.shade(ColorMath.parse(g.primaryHex), 0.3f)))
    val accent = Color(ColorMath.parse(g.accentHex, 0xFFFF3B1D.toInt()))
    val edge = if (ColorMath.hsl(ColorMath.parse(g.primaryHex))[2] < 0.2f) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.22f)
    translateScale(dx, dy, k) {
        val sil = silhouette(g.category)
        when (g.category) {
            Category.CHAIN, Category.PENDANT, Category.BRACELET -> {
                val r = if (g.category == Category.BRACELET) 22f else 34f
                drawCircle(Brush.sweepGradient(listOf(primary, Color.White.copy(alpha = 0.9f), primary, secondary, primary), Offset(50f, 50f)), r, Offset(50f, 46f), style = Stroke(if (g.category == Category.BRACELET) 7f else 4.5f))
                if (g.category == Category.PENDANT) drawCircle(primary, 7f, Offset(50f, 84f))
            }
            Category.WATCH -> {
                drawPath(sil, primary)
                drawCircle(secondary, 15f, Offset(50f, 50f))
                drawLine(primary, Offset(50f, 50f), Offset(50f, 40f), 2f, StrokeCap.Round)
                drawLine(accent, Offset(50f, 50f), Offset(58f, 54f), 1.6f, StrokeCap.Round)
                drawCircle(edge, 20f, Offset(50f, 50f), style = Stroke(1.2f))
            }
            Category.SUNGLASSES -> {
                drawPath(sil, secondary)
                drawPath(sil, primary, style = Stroke(4f))
                drawLine(primary, Offset(46f, 46f), Offset(54f, 46f), 3f)
            }
            Category.BAG -> {
                drawLine(secondary, Offset(26f, 46f), Offset(70f, 10f), 4f, StrokeCap.Round)
                drawLine(secondary, Offset(74f, 46f), Offset(70f, 10f), 4f, StrokeCap.Round)
                drawPath(sil, primary)
                drawLine(edge, Offset(22f, 60f), Offset(78f, 60f), 1.4f)
            }
            else -> {
                drawPath(sil, primary)
                clipPath(sil) {
                    when (g.pattern) {
                        FabricPattern.STRIPE -> { var x = 0f; while (x < 100f) { drawRect(secondary.copy(alpha = 0.55f), Offset(x, 0f), Size(2.4f, 100f)); x += 6f } }
                        FabricPattern.CHECK -> { var x = 0f; while (x < 100f) { drawRect(secondary.copy(alpha = 0.4f), Offset(x, 0f), Size(3f, 100f)); drawRect(secondary.copy(alpha = 0.4f), Offset(0f, x), Size(100f, 3f)); x += 14f } }
                        FabricPattern.DENIM -> { var x = -100f; while (x < 100f) { drawLine(Color.White.copy(alpha = 0.07f), Offset(x, 100f), Offset(x + 100f, 0f), 1f); x += 3f } }
                        FabricPattern.KNIT -> { var x = 0f; while (x < 100f) { drawLine(Color.Black.copy(alpha = 0.14f), Offset(x, 0f), Offset(x, 100f), 1.2f); x += 3.5f } }
                        FabricPattern.GRAPHIC -> { drawRect(secondary, Offset(36f, 38f), Size(28f, 8f)); drawRect(accent, Offset(36f, 49f), Size(28f, 2.4f)) }
                        FabricPattern.MELANGE -> { for (i in 0 until 120) drawCircle(if (i % 2 == 0) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.12f), 0.9f, Offset(((i * 37) % 100).toFloat(), ((i * 53) % 100).toFloat())) }
                        else -> Unit
                    }
                    // studio light falloff
                    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.18f)), Offset(0f, 0f), Offset(100f, 100f)))
                    when (g.category) {
                        Category.SNEAKERS -> { drawRect(secondary, Offset(0f, 66f), Size(100f, 12f)); drawLine(Color(ColorMath.parse(g.accentHex, ColorMath.shade(ColorMath.parse(g.primaryHex), -0.4f))), Offset(30f, 62f), Offset(72f, 48f), 5f, StrokeCap.Round) }
                        Category.BOOTS -> drawRect(Color.Black.copy(alpha = 0.35f), Offset(0f, 74f), Size(100f, 10f))
                        Category.JACKET -> drawLine(Color.White.copy(alpha = 0.5f), Offset(50f, 14f), Offset(50f, 88f), 1.6f)
                        Category.SHIRT, Category.OVERSHIRT -> for (y in listOf(30f, 46f, 62f, 78f)) drawCircle(Color.White.copy(alpha = 0.8f), 1.6f, Offset(50f, y))
                        Category.JEANS -> drawLine(secondary.copy(alpha = 0.7f), Offset(50f, 6f), Offset(50f, 30f), 1f)
                        else -> Unit
                    }
                }
                drawPath(sil, edge, style = Stroke(1.2f))
            }
        }
    }
}

private inline fun DrawScope.translateScale(dx: Float, dy: Float, k: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(dx, dy)
    scale(k, k, pivot = Offset.Zero) { block() }
    drawContext.transform.translate(-dx, -dy)
}

/** Simple dot status light. */
@Composable
fun StatusLight(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color))
}
