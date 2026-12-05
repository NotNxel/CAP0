package com.cap0.studio.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import com.cap0.studio.data.model.StyleId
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

/** The CAP0 stencil wordmark (vectorised from the brand artwork); the slash takes the theme accent. */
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

/** Studio cyclorama behind the transparent Filament view: a slow-breathing spotlight per theme. */
@Composable
fun StudioBackdrop(modifier: Modifier = Modifier) {
    val c = Cap0.colors
    val t = rememberInfiniteTransition(label = "backdrop")
    val still = androidx.compose.runtime.remember { com.cap0.studio.ui.Diagnostics.isEmulator() }
    val breatheAnim by t.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(5200), RepeatMode.Reverse), label = "breathe")
    // software-rendered emulators can't keep up with a full-screen redraw every frame
    val breathe = if (still) 1f else breatheAnim
    Canvas(modifier.fillMaxSize()) {
        drawRect(c.canvas)
        val glowAlpha = when (c.style) { StyleId.GLASS -> 0.85f; StyleId.ATELIER -> 0.8f; StyleId.MONO -> 0.9f }
        drawRect(
            Brush.radialGradient(
                listOf(c.canvasGlow.copy(alpha = glowAlpha), c.canvasGlow.copy(alpha = glowAlpha * 0.35f), c.canvas.copy(alpha = 0f)),
                center = Offset(size.width / 2, size.height * 0.42f),
                radius = size.minDimension * 0.78f * breathe,
            ),
        )
        val horizon = size.height * 0.74f
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.canvas.copy(alpha = 0.9f)), startY = horizon, endY = size.height), topLeft = Offset(0f, horizon))
    }
}

private fun Tab.glyph() = when (this) {
    Tab.STUDIO -> Glyph.STUDIO
    Tab.SCANNER -> Glyph.SCAN
    Tab.WISHLIST -> Glyph.CART
    Tab.OUTSMART -> Glyph.SPARK
    Tab.VAULT -> Glyph.VAULT
}

private fun Tab.title() = when (this) {
    Tab.STUDIO -> "Studio"
    Tab.SCANNER -> "Scan"
    Tab.WISHLIST -> "Wishlist"
    Tab.OUTSMART -> "Stylist"
    Tab.VAULT -> "Vault"
}

/** Bottom navigation, drawn in the active theme's language. */
@Composable
fun Dock(selected: Tab, washCount: Int, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val c = Cap0.colors
    val shape = when (c.style) {
        StyleId.ATELIER -> RoundedCornerShape(22.dp)
        else -> RoundedCornerShape(32.dp)
    }
    val surface = when (c.style) {
        StyleId.GLASS -> Modifier.glass(shape, strong = false, elevation = 0.dp)
        StyleId.MONO -> Modifier.clip(shape).background(Color(0xFF141415)).border(1.dp, c.glassBorder, shape)
        StyleId.ATELIER -> Modifier.shadow(18.dp, shape, ambientColor = c.shadow, spotColor = c.shadow).clip(shape).background(c.glassStrong)
    }
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            .height(64.dp)
            .then(surface)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            val w by animateFloatAsState(if (active && c.style == StyleId.MONO) 1.9f else 1f, com.cap0.studio.ui.theme.Motion.snappy, label = "dockw")
            Box(Modifier.weight(w).fillMaxHeight().tactile { onSelect(tab) }, contentAlignment = Alignment.Center) {
                when (c.style) {
                    StyleId.MONO -> MonoDockItem(tab, active)
                    StyleId.GLASS -> GlassDockItem(tab, active)
                    StyleId.ATELIER -> AtelierDockItem(tab, active)
                }
                if (tab == Tab.VAULT && washCount > 0) {
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 22.dp).size(6.dp).clip(CircleShape).background(c.wash))
                }
            }
        }
    }
}

@Composable
private fun MonoDockItem(tab: Tab, active: Boolean) {
    val c = Cap0.colors
    val bg by animateColorAsState(if (active) c.accent else Color.Transparent, label = "mdbg")
    val fg by animateColorAsState(if (active) c.accentInk else c.muted, label = "mdfg")
    Row(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(bg).padding(horizontal = if (active) 14.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(tab.glyph(), fg, size = 20.dp)
        AnimatedVisibility(active, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
            Text(tab.title(), color = fg, style = Cap0.type.bodyStrong.copy(fontSize = 13.sp), maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun GlassDockItem(tab: Tab, active: Boolean) {
    val c = Cap0.colors
    val fg by animateColorAsState(if (active) c.accent else c.muted, label = "gdfg")
    val pill by animateFloatAsState(if (active) 1f else 0f, com.cap0.studio.ui.theme.Motion.bouncy, label = "gdpill")
    val glow = rememberInfiniteTransition(label = "glow")
    val gAnim by glow.animateFloat(0.10f, 0.26f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "g")
    val g = if (remember { com.cap0.studio.ui.Diagnostics.isEmulator() }) 0.2f else gAnim
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(42.dp).height(28.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { scaleX = 0.6f + 0.4f * pill; scaleY = 0.6f + 0.4f * pill; alpha = pill }
                    .clip(RoundedCornerShape(14.dp)).background(c.accent.copy(alpha = g)),
            )
            GlyphIcon(tab.glyph(), fg, size = 20.dp)
        }
        AnimatedVisibility(active, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Text(tab.title(), color = fg, style = Cap0.type.label.copy(fontSize = 10.sp), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun AtelierDockItem(tab: Tab, active: Boolean) {
    val c = Cap0.colors
    val fg by animateColorAsState(if (active) c.text else c.muted, label = "adfg")
    val dot by animateFloatAsState(if (active) 1f else 0f, com.cap0.studio.ui.theme.Motion.bouncy, label = "addot")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp * dot).clip(CircleShape).background(c.accent))
        if (dot > 0.05f) Spacer(Modifier.width(5.dp * dot))
        Text(tab.title(), color = fg, style = Cap0.type.label.copy(fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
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
            Text("DIGITAL TWIN WARDROBE // v${com.cap0.studio.BuildConfig.VERSION_NAME}", color = c.muted, style = Cap0.type.monoSmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp))
        }
    }
}
