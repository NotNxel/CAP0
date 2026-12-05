package com.cap0.studio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cap0.studio.ui.theme.Cap0
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Backdrop the glass panels sample (set by the app root around the studio canvas). */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Theme panel surface. Liquid Glass: real backdrop blur (Haze, Android 12+) with a specular top
 * edge. Mono Gallery / Atelier: solid matte panels with a hairline border.
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    elevation: Dp = 0.dp,
    blur: Dp = 26.dp,
): Modifier {
    val colors = Cap0.colors
    val haze = LocalHazeState.current
    val tint = if (strong) colors.glassStrong else colors.glass
    val base = if (elevation > 0.dp) this.shadow(elevation, shape, ambientColor = colors.shadow, spotColor = colors.shadow) else this
    val blurred = if (haze != null && colors.blur) {
        base.clip(shape).hazeEffect(
            state = haze,
            style = HazeStyle(
                backgroundColor = colors.canvas,
                tint = HazeTint(tint),
                blurRadius = blur,
                noiseFactor = 0.06f,
                fallbackTint = HazeTint(colors.glassStrong),
            ),
        )
    } else {
        base.clip(shape).background(tint)
    }
    val bordered = blurred.border(1.dp, colors.glassBorder, shape)
    if (!colors.blur) return bordered
    return bordered
        .drawWithContent {
            drawContent()
            // specular top edge
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, colors.specular, colors.specular, Color.Transparent)),
                start = Offset(size.width * 0.06f, 0.75f),
                end = Offset(size.width * 0.94f, 0.75f),
                strokeWidth = 1.dp.toPx(),
            )
        }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, strong), content = content)
}
