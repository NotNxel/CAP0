package com.cap0.studio.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cap0.studio.R
import com.cap0.studio.ui.Tab
import com.cap0.studio.ui.Tone
import com.cap0.studio.ui.UiMessage
import com.cap0.studio.ui.brand.WordmarkGeometry
import com.cap0.studio.ui.theme.Cap0
import kotlinx.coroutines.delay

/** The CAP0 stencil wordmark (vectorised from the brand artwork) with its International Orange slash. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, height: Dp = 18.dp, color: Color = Cap0.colors.text, slash: Float = 1f) {
    val c = Cap0.colors
    Box(modifier.height(height).aspectRatio(WordmarkGeometry.VIEWPORT_W / WordmarkGeometry.VIEWPORT_H)) {
        Image(painterResource(R.drawable.cap0_wordmark_letters), contentDescription = "CAP0", colorFilter = ColorFilter.tint(color), modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / WordmarkGeometry.VIEWPORT_W
            val a = Offset(WordmarkGeometry.SLASH_AX * k, WordmarkGeometry.SLASH_AY * k)
            val b = Offset(WordmarkGeometry.SLASH_BX * k, WordmarkGeometry.SLASH_BY * k)
            val end = Offset(a.x + (b.x - a.x) * slash, a.y + (b.y - a.y) * slash)
            if (slash > 0f) drawLine(c.accent, a, end, WordmarkGeometry.SLASH_THICKNESS * k, StrokeCap.Butt)
        }
    }
}

@Composable
fun PulsingDot(color: Color, modifier: Modifier = Modifier, dotSize: Dp = 7.dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val r by t.animateFloat(1f, 2.4f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "r")
    Canvas(modifier.size(dotSize * 2.6f)) {
        val cx = size.width / 2; val cy = size.height / 2
        val base = dotSize.toPx() / 2
        drawCircle(color.copy(alpha = (1f - (r - 1f) / 1.4f) * 0.45f), base * r, Offset(cx, cy))
        drawCircle(color.copy(alpha = a), base, Offset(cx, cy))
    }
}

/** Studio cyclorama behind the transparent Filament view. */
@Composable
fun StudioBackdrop(modifier: Modifier = Modifier) {
    val c = Cap0.colors
    Canvas(modifier.fillMaxSize()) {
        drawRect(c.canvas)
        drawRect(
            Brush.radialGradient(
                listOf(c.canvasGlow, c.canvasGlow.copy(alpha = 0.55f), c.canvas.copy(alpha = 0f)),
                center = Offset(size.width / 2, size.height * 0.40f),
                radius = size.maxDimension * 0.62f,
            ),
        )
        // architectural floor line + faint grid
        val horizon = size.height * 0.70f
        val grid = c.text.copy(alpha = if (c.isDark) 0.035f else 0.05f)
        var x = 0f
        val step = size.width / 12f
        while (x <= size.width) { drawLine(grid, Offset(x, 0f), Offset(x, horizon), 1f); x += step }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.canvas.copy(alpha = 0.85f)), startY = horizon, endY = size.height), topLeft = Offset(0f, horizon))
    }
}

@Composable
fun Dock(selected: Tab, washCount: Int, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val c = Cap0.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
            .height(62.dp)
            .glass(RoundedCornerShape(22.dp), strong = true, elevation = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            val fg by animateColorAsState(if (active) c.text else c.muted, label = "dockfg")
            val bar = remember { Animatable(if (active) 1f else 0f) }
            LaunchedEffect(active) { bar.animateTo(if (active) 1f else 0f, com.cap0.studio.ui.theme.Motion.springFloat) }
            Column(
                Modifier.weight(1f).fillMaxSize().tactile { onSelect(tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box {
                    Text(tab.code, color = if (active) c.accent else c.muted, style = Cap0.type.monoSmall)
                    if (tab == Tab.VAULT && washCount > 0) {
                        Box(Modifier.align(Alignment.TopEnd).padding(start = 18.dp).size(6.dp).clip(RoundedCornerShape(50)).background(c.wash))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(tab.label, color = fg, style = Cap0.type.label.copy(fontSize = 10.5.sp), maxLines = 1)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(18.dp * bar.value).height(2.dp).clip(RoundedCornerShape(2.dp)).background(c.accent))
            }
        }
    }
}

@Composable
fun MessageHost(message: UiMessage?, modifier: Modifier = Modifier, onDismiss: (Long, Boolean) -> Unit) {
    val c = Cap0.colors
    LaunchedEffect(message?.id) {
        val m = message ?: return@LaunchedEffect
        delay(if (m.action != null) 5200 else 3200)
        onDismiss(m.id, false)
    }
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = slideInVertically(com.cap0.studio.ui.theme.Motion.springOffset) { it } + fadeIn(),
        exit = slideOutVertically(com.cap0.studio.ui.theme.Motion.springOffset) { it } + fadeOut(),
    ) {
        val m = message ?: return@AnimatedVisibility
        val tone = when (m.tone) {
            Tone.SUCCESS -> c.success
            Tone.WARN -> c.accent
            Tone.WASH -> c.wash
            Tone.NEUTRAL -> c.muted
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(RoundedCornerShape(16.dp), strong = true, elevation = 8.dp)
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(tone))
            Spacer(Modifier.width(10.dp))
            Text(m.text, color = c.text, style = Cap0.type.monoSmall, modifier = Modifier.weight(1f).padding(vertical = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (m.action != null) {
                Pill(m.action, tone = PillTone.SOLID, height = 32.dp) { onDismiss(m.id, true) }
            }
        }
    }
}

/** Hardware boot sequence: the slash draws across the wordmark while the engine spins up. */
@Composable
fun BootOverlay(visible: Boolean, status: String) {
    val c = Cap0.colors
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(tween(520))) {
        val slash = remember { Animatable(0f) }
        LaunchedEffect(Unit) { delay(180); slash.animateTo(1f, tween(620)) }
        Box(Modifier.fillMaxSize().background(c.canvas), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Wordmark(height = 56.dp, slash = slash.value)
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsingDot(c.accent, dotSize = 6.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(status, color = c.muted, style = Cap0.type.monoSmall)
                }
            }
            Text("DIGITAL TWIN WARDROBE // v0.1.0", color = c.faint, style = Cap0.type.monoSmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp))
        }
    }
}
