package com.cap0.studio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Hairline industrial glyph set, drawn on a 24-unit grid. */
enum class Glyph {
    PLUS, CLOSE, CHECK, CHEVRON_DOWN, CHEVRON_UP, CHEVRON_LEFT, CHEVRON_RIGHT, CAMERA, GALLERY, LINK, SPARK,
    BOOKMARK, SHARE, TRASH, ARCHIVE, WASH, SUN, MOON, ROTATE, BODY, HANGER, SOCKET, SETTINGS, CLOUD, CART,
    EYE, FLIP, SCAN, VAULT, STUDIO, BOLT, RESTORE, EDIT, EXTERNAL, LAYERS, PLAY, DOT, GRID, TARGET, DROP, MINUS,
}

@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier, size: Dp = 20.dp, stroke: Float = 1.7f) {
    Canvas(modifier.size(size)) { drawGlyph(glyph, tint, stroke) }
}

fun DrawScope.drawGlyph(g: Glyph, c: Color, strokeUnits: Float = 1.7f) {
    val k = size.minDimension / 24f
    scale(k, k, pivot = Offset.Zero) {
        val st = Stroke(width = strokeUnits, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(c, Offset(x1, y1), Offset(x2, y2), strokeUnits, StrokeCap.Round)
        fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), c, style = st)
        fun circle(x: Float, y: Float, r: Float, fill: Boolean = false) =
            if (fill) drawCircle(c, r, Offset(x, y)) else drawCircle(c, r, Offset(x, y), style = st)
        fun rect(x: Float, y: Float, w: Float, h: Float, r: Float = 2f) =
            drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r, r), style = st)
        when (g) {
            Glyph.PLUS -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Glyph.MINUS -> line(5f, 12f, 19f, 12f)
            Glyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            Glyph.CHECK -> path { moveTo(5f, 12.5f); lineTo(10f, 17f); lineTo(19f, 7f) }
            Glyph.CHEVRON_DOWN -> path { moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f) }
            Glyph.CHEVRON_UP -> path { moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f) }
            Glyph.CHEVRON_LEFT -> path { moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f) }
            Glyph.CHEVRON_RIGHT -> path { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
            Glyph.CAMERA -> { rect(3f, 7f, 18f, 13f, 3f); path { moveTo(8f, 7f); lineTo(9.5f, 4.5f); lineTo(14.5f, 4.5f); lineTo(16f, 7f) }; circle(12f, 13.5f, 3.6f) }
            Glyph.GALLERY -> { rect(3.5f, 4.5f, 17f, 15f, 2.5f); path { moveTo(4f, 17f); lineTo(9f, 11.5f); lineTo(13f, 15.5f); lineTo(15.5f, 13f); lineTo(20f, 17f) }; circle(15.5f, 8.5f, 1.4f) }
            Glyph.LINK -> {
                path { moveTo(10.5f, 13.5f); lineTo(13.5f, 10.5f) }
                path { moveTo(9f, 11f); lineTo(6.5f, 13.5f); cubicTo(4.5f, 15.5f, 8.5f, 19.5f, 10.5f, 17.5f); lineTo(13f, 15f) }
                path { moveTo(15f, 13f); lineTo(17.5f, 10.5f); cubicTo(19.5f, 8.5f, 15.5f, 4.5f, 13.5f, 6.5f); lineTo(11f, 9f) }
            }
            Glyph.SPARK -> path {
                moveTo(12f, 3f); lineTo(13.8f, 10.2f); lineTo(21f, 12f); lineTo(13.8f, 13.8f); lineTo(12f, 21f); lineTo(10.2f, 13.8f); lineTo(3f, 12f); lineTo(10.2f, 10.2f); close()
            }
            Glyph.BOOKMARK -> path { moveTo(6.5f, 3.5f); lineTo(17.5f, 3.5f); lineTo(17.5f, 20.5f); lineTo(12f, 16f); lineTo(6.5f, 20.5f); close() }
            Glyph.SHARE -> { circle(6f, 12f, 2.4f); circle(17.5f, 6f, 2.4f); circle(17.5f, 18f, 2.4f); line(8.2f, 10.9f, 15.3f, 7.1f); line(8.2f, 13.1f, 15.3f, 16.9f) }
            Glyph.TRASH -> { line(4f, 6.5f, 20f, 6.5f); path { moveTo(9f, 6.5f); lineTo(9.5f, 3.5f); lineTo(14.5f, 3.5f); lineTo(15f, 6.5f) }; path { moveTo(6f, 6.5f); lineTo(7f, 20.5f); lineTo(17f, 20.5f); lineTo(18f, 6.5f) }; line(10f, 10f, 10f, 17f); line(14f, 10f, 14f, 17f) }
            Glyph.ARCHIVE -> { rect(3.5f, 4f, 17f, 5f, 1.5f); path { moveTo(5f, 9f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 9f) }; line(10f, 13f, 14f, 13f) }
            Glyph.WASH -> {
                path { moveTo(3.5f, 7f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(20.5f, 7f) }
                path { moveTo(4.5f, 12f); cubicTo(7f, 10f, 9f, 14f, 12f, 12f); cubicTo(15f, 10f, 17f, 14f, 19.5f, 12f) }
                circle(9f, 4f, 1.2f); circle(14.5f, 3.5f, 0.9f)
            }
            Glyph.DROP -> path { moveTo(12f, 3.5f); cubicTo(15f, 8f, 18.5f, 11f, 18.5f, 14.5f); cubicTo(18.5f, 18f, 15.5f, 20.5f, 12f, 20.5f); cubicTo(8.5f, 20.5f, 5.5f, 18f, 5.5f, 14.5f); cubicTo(5.5f, 11f, 9f, 8f, 12f, 3.5f); close() }
            Glyph.SUN -> { circle(12f, 12f, 4f); for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); line(12f + 6.8f * Math.cos(a).toFloat(), 12f + 6.8f * Math.sin(a).toFloat(), 12f + 9f * Math.cos(a).toFloat(), 12f + 9f * Math.sin(a).toFloat()) } }
            Glyph.MOON -> path { moveTo(19.5f, 14.5f); cubicTo(17f, 20f, 9f, 21f, 5.5f, 16f); cubicTo(2.5f, 11.5f, 5f, 5f, 10.5f, 4f); cubicTo(8f, 9f, 12f, 16f, 19.5f, 14.5f); close() }
            Glyph.ROTATE -> {
                path { moveTo(19f, 9f); cubicTo(17f, 4.5f, 10f, 3f, 6f, 7f); cubicTo(3f, 10f, 3.5f, 15.5f, 7f, 18f); cubicTo(10f, 20.5f, 15.5f, 20f, 18.5f, 16f) }
                path { moveTo(19.5f, 4.5f); lineTo(19f, 9f); lineTo(14.5f, 8.5f) }
            }
            Glyph.BODY -> { circle(12f, 4.8f, 2.3f); path { moveTo(6f, 9f); lineTo(18f, 9f) }; path { moveTo(12f, 9f); lineTo(12f, 14.5f); lineTo(8.5f, 21f) }; path { moveTo(12f, 14.5f); lineTo(15.5f, 21f) } }
            Glyph.HANGER -> { path { moveTo(10.2f, 6.5f); cubicTo(10.2f, 4f, 13.8f, 4f, 13.8f, 6.5f); cubicTo(13.8f, 8f, 12f, 8.5f, 12f, 10f) }; path { moveTo(12f, 10f); lineTo(3f, 17f); lineTo(21f, 17f); close() } }
            Glyph.SOCKET -> { circle(12f, 12f, 8f); circle(12f, 12f, 3f, true); line(12f, 2f, 12f, 5f); line(12f, 19f, 12f, 22f); line(2f, 12f, 5f, 12f); line(19f, 12f, 22f, 12f) }
            Glyph.TARGET -> { circle(12f, 12f, 7.5f); circle(12f, 12f, 3.5f); circle(12f, 12f, 0.8f, true) }
            Glyph.SETTINGS -> { circle(12f, 12f, 3f); for (i in 0 until 6) { val a = Math.toRadians(i * 60.0); line(12f + 5.5f * Math.cos(a).toFloat(), 12f + 5.5f * Math.sin(a).toFloat(), 12f + 8.5f * Math.cos(a).toFloat(), 12f + 8.5f * Math.sin(a).toFloat()) }; circle(12f, 12f, 6f) }
            Glyph.CLOUD -> path { moveTo(7f, 18f); cubicTo(3.5f, 18f, 3f, 13f, 6.5f, 12.5f); cubicTo(6.5f, 8f, 12.5f, 6.5f, 14.5f, 10f); cubicTo(18f, 9f, 21f, 12f, 19.5f, 15f); cubicTo(19f, 17f, 17.5f, 18f, 16f, 18f); close() }
            Glyph.CART -> { path { moveTo(3f, 4f); lineTo(5.5f, 4f); lineTo(8f, 15.5f); lineTo(18f, 15.5f); lineTo(20f, 7.5f); lineTo(6.3f, 7.5f) }; circle(9f, 19.5f, 1.4f); circle(17f, 19.5f, 1.4f) }
            Glyph.EYE -> { path { moveTo(2.5f, 12f); cubicTo(6f, 5.5f, 18f, 5.5f, 21.5f, 12f); cubicTo(18f, 18.5f, 6f, 18.5f, 2.5f, 12f); close() }; circle(12f, 12f, 3f) }
            Glyph.FLIP -> { line(12f, 3f, 12f, 21f); path { moveTo(9f, 7f); lineTo(3.5f, 17f); lineTo(9f, 17f); close() }; path { moveTo(15f, 7f); lineTo(20.5f, 17f); lineTo(15f, 17f); close() } }
            Glyph.SCAN -> {
                path { moveTo(3.5f, 8f); lineTo(3.5f, 3.5f); lineTo(8f, 3.5f) }; path { moveTo(16f, 3.5f); lineTo(20.5f, 3.5f); lineTo(20.5f, 8f) }
                path { moveTo(20.5f, 16f); lineTo(20.5f, 20.5f); lineTo(16f, 20.5f) }; path { moveTo(8f, 20.5f); lineTo(3.5f, 20.5f); lineTo(3.5f, 16f) }
                line(6f, 12f, 18f, 12f)
            }
            Glyph.VAULT -> { rect(3.5f, 4f, 17f, 16f, 2.5f); circle(12f, 12f, 4f); line(12f, 8f, 12f, 9.5f); line(16f, 12f, 14.5f, 12f); line(6.5f, 20f, 6.5f, 21.5f); line(17.5f, 20f, 17.5f, 21.5f) }
            Glyph.STUDIO -> { circle(12f, 7f, 3f); path { moveTo(6f, 21f); lineTo(8f, 12f); lineTo(16f, 12f); lineTo(18f, 21f) }; drawOval(c, Offset(4f, 19.5f), Size(16f, 3f), style = st) }
            Glyph.BOLT -> path { moveTo(13.5f, 3f); lineTo(5.5f, 13.5f); lineTo(11.5f, 13.5f); lineTo(10.5f, 21f); lineTo(18.5f, 10.5f); lineTo(12.5f, 10.5f); close() }
            Glyph.RESTORE -> { path { moveTo(5f, 12f); cubicTo(5f, 6f, 12.5f, 3f, 17f, 7.5f); cubicTo(21f, 11.5f, 19f, 19f, 12.5f, 19.5f); cubicTo(9.5f, 19.7f, 7f, 18.5f, 5.5f, 16f) }; path { moveTo(2.5f, 9.5f); lineTo(5f, 12.5f); lineTo(8f, 10f) } }
            Glyph.EDIT -> { path { moveTo(4f, 20f); lineTo(5f, 15.5f); lineTo(15.5f, 5f); lineTo(19f, 8.5f); lineTo(8.5f, 19f); close() }; line(13f, 7.5f, 16.5f, 11f) }
            Glyph.EXTERNAL -> { path { moveTo(13f, 4f); lineTo(20f, 4f); lineTo(20f, 11f) }; line(20f, 4f, 11f, 13f); path { moveTo(17f, 14f); lineTo(17f, 20f); lineTo(4f, 20f); lineTo(4f, 7f); lineTo(10f, 7f) } }
            Glyph.LAYERS -> { path { moveTo(12f, 3.5f); lineTo(21f, 8f); lineTo(12f, 12.5f); lineTo(3f, 8f); close() }; path { moveTo(3f, 12f); lineTo(12f, 16.5f); lineTo(21f, 12f) }; path { moveTo(3f, 16f); lineTo(12f, 20.5f); lineTo(21f, 16f) } }
            Glyph.PLAY -> path { moveTo(7f, 4.5f); lineTo(19f, 12f); lineTo(7f, 19.5f); close() }
            Glyph.DOT -> circle(12f, 12f, 4f, true)
            Glyph.GRID -> { rect(4f, 4f, 6.5f, 6.5f, 1.5f); rect(13.5f, 4f, 6.5f, 6.5f, 1.5f); rect(4f, 13.5f, 6.5f, 6.5f, 1.5f); rect(13.5f, 13.5f, 6.5f, 6.5f, 1.5f) }
        }
    }
}
