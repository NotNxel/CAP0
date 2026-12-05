package com.cap0.studio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.Motion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Spring press-scale + haptic tick, for every tappable hardware element. */
@Composable
fun Modifier.tactile(enabled: Boolean = true, haptic: Boolean = true, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && enabled) 0.95f else 1f, Motion.springFloat, label = "press")
    val h = Cap0.haptics
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val base = this.scale(s)
    return if (onLongClick == null) {
        base.clickable(interactionSource = source, indication = null, enabled = enabled) { if (haptic) h.tick(); click() }
    } else {
        base.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures(
                onPress = {
                    val press = androidx.compose.foundation.interaction.PressInteraction.Press(it)
                    source.emit(press)
                    val released = tryAwaitRelease()
                    source.emit(if (released) androidx.compose.foundation.interaction.PressInteraction.Release(press) else androidx.compose.foundation.interaction.PressInteraction.Cancel(press))
                },
                onTap = { if (haptic) h.tick(); click() },
                onLongPress = { h.confirm(); longClick?.invoke() },
            )
        }
    }
}

@Composable
fun MonoText(text: String, modifier: Modifier = Modifier, color: Color = Cap0.colors.muted, style: TextStyle = Cap0.type.monoSmall, maxLines: Int = 1) {
    Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

enum class PillTone { GLASS, SOLID, ACCENT, OUTLINE, WASH, HIGHLIGHT }

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    tone: PillTone = PillTone.GLASS,
    selected: Boolean = false,
    mono: Boolean = true,
    height: Dp = 34.dp,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val c = Cap0.colors
    val effTone = if (selected && tone == PillTone.GLASS) PillTone.SOLID else tone
    val bg by animateColorAsState(
        when (effTone) {
            PillTone.GLASS -> c.glass
            PillTone.SOLID -> c.pill
            PillTone.ACCENT -> c.accent
            PillTone.OUTLINE -> Color.Transparent
            PillTone.WASH -> c.wash.copy(alpha = 0.16f)
            PillTone.HIGHLIGHT -> c.highlight
        }, Motion.springSpec(), label = "pillBg",
    )
    val fg by animateColorAsState(
        when (effTone) {
            PillTone.GLASS, PillTone.OUTLINE -> c.text
            PillTone.SOLID -> c.pillInk
            PillTone.ACCENT -> c.accentInk
            PillTone.WASH -> c.wash
            PillTone.HIGHLIGHT -> c.highlightInk
        }, Motion.springSpec(), label = "pillFg",
    )
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(height)
            .then(if (effTone == PillTone.GLASS) Modifier.glass(shape) else Modifier.clip(shape).background(bg))
            .then(if (effTone == PillTone.OUTLINE || effTone == PillTone.WASH) Modifier.border(1.dp, if (effTone == PillTone.WASH) c.wash.copy(alpha = 0.5f) else c.glassBorder, shape) else Modifier)
            .tactile(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = if (text.isEmpty()) 8.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            GlyphIcon(glyph, fg.copy(alpha = if (enabled) 1f else 0.4f), size = 16.dp)
            if (text.isNotEmpty()) Spacer(Modifier.width(6.dp))
        }
        if (text.isNotEmpty()) {
            Text(text, color = fg.copy(alpha = if (enabled) 1f else 0.4f), style = if (mono) Cap0.type.monoSmall else Cap0.type.label, maxLines = 1)
        }
    }
}

@Composable
fun GlyphButton(glyph: Glyph, modifier: Modifier = Modifier, active: Boolean = false, size: Dp = 40.dp, tint: Color? = null, onClick: () -> Unit) {
    val c = Cap0.colors
    val bg by animateColorAsState(if (active) c.pill else Color.Transparent, Motion.springSpec(), label = "gb")
    Box(
        modifier.size(size).then(if (active) Modifier.clip(CircleShape).background(bg) else Modifier.glass(CircleShape))
            .tactile(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, tint ?: if (active) c.pillInk else c.text, size = size * 0.48f)
    }
}

/** Sliding segmented selector with a spring indicator. */
@Composable
fun SegmentedToggle(options: List<String>, selected: Int, modifier: Modifier = Modifier, height: Dp = 38.dp, onSelect: (Int) -> Unit) {
    val c = Cap0.colors
    val h = Cap0.haptics
    BoxWithConstraints(modifier.height(height).glass(RoundedCornerShape(50)).padding(3.dp)) {
        val segW = maxWidth / options.size
        val x by androidx.compose.animation.core.animateDpAsState(segW * selected, spring(dampingRatio = Motion.DAMPING, stiffness = Motion.STIFFNESS), label = "seg")
        Box(Modifier.offset(x = x).width(segW).fillMaxHeight().clip(RoundedCornerShape(50)).background(c.accent))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                val fg by animateColorAsState(if (i == selected) c.accentInk else c.muted, Motion.springSpec(), label = "segfg")
                Box(
                    Modifier.width(segW).fillMaxHeight().clip(RoundedCornerShape(50))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (i != selected) { h.tick(); onSelect(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = fg, style = Cap0.type.monoSmall, maxLines = 1) }
            }
        }
    }
}

@Composable
fun HardwareButton(
    text: String,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    primary: Boolean = true,
    enabled: Boolean = true,
    height: Dp = 50.dp,
    onClick: () -> Unit,
) {
    val c = Cap0.colors
    val shape = RoundedCornerShape(c.corner * 0.85f)
    val bg = if (primary) c.accent else c.faint.copy(alpha = 0.45f)
    val fg = if (primary) c.accentInk else c.text
    Row(
        modifier.height(height).clip(shape).background(if (enabled) bg else c.faint)
            .then(if (primary) Modifier else Modifier.border(1.dp, c.glassBorder, shape))
            .tactile(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) { GlyphIcon(glyph, fg, size = 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) fg else c.muted, style = Cap0.type.mono.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1)
    }
}

/** Precision slider with detent ticks, mono read-out and haptic on every detent. */
@Composable
fun HardwareSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    readout: String,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val density = LocalDensity.current
    var widthPx by remember { mutableFloatStateOf(1f) }
    val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val anim = remember { Animatable(frac) }
    LaunchedEffect(frac) { anim.animateTo(frac, spring(dampingRatio = 0.9f, stiffness = 900f)) }
    val change by rememberUpdatedState(onChange)
    fun setFromX(x: Float) {
        val f = (x / widthPx).coerceIn(0f, 1f)
        val stepF = if (steps > 0) (f * steps).roundToInt() / steps.toFloat() else f
        val v = range.start + stepF * (range.endInclusive - range.start)
        if (v != value) { h.tick(); change(v) }
    }
    androidx.compose.foundation.layout.Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = c.muted, style = Cap0.type.monoSmall)
            Spacer(Modifier.weight(1f))
            Text(readout, color = c.text, style = Cap0.type.mono)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(30.dp)
                .pointerInput(steps, range) {
                    widthPx = size.width.toFloat()
                    detectTapGestures { setFromX(it.x) }
                }
                .pointerInput(steps, range) {
                    widthPx = size.width.toFloat()
                    detectDragGestures { change2, _ -> change2.consume(); setFromX(change2.position.x) }
                },
        ) {
            Canvas(Modifier.fillMaxWidth().height(30.dp)) {
                widthPx = size.width
                val mid = size.height / 2f
                val tickCount = if (steps > 0) steps else 20
                for (i in 0..tickCount) {
                    val x = size.width * i / tickCount
                    val major = i % 5 == 0
                    drawLine(c.faint, Offset(x, mid + 6.dp.toPx()), Offset(x, mid + (if (major) 12.dp else 9.dp).toPx()), 1.dp.toPx())
                }
                drawRoundRect(c.faint, Offset(0f, mid - 1.5.dp.toPx()), Size(size.width, 3.dp.toPx()), CornerRadius(4f, 4f))
                drawRoundRect(c.accent, Offset(0f, mid - 1.5.dp.toPx()), Size(size.width * anim.value, 3.dp.toPx()), CornerRadius(4f, 4f))
                val tx = size.width * anim.value
                drawRoundRect(c.pill, Offset(tx - 6.dp.toPx(), mid - 11.dp.toPx()), Size(12.dp.toPx(), 22.dp.toPx()), CornerRadius(5.dp.toPx(), 5.dp.toPx()))
                drawLine(c.accent, Offset(tx, mid - 6.dp.toPx()), Offset(tx, mid + 6.dp.toPx()), 2.dp.toPx())
            }
        }
    }
    @Suppress("UNUSED_VARIABLE") val unused = density
}

@Composable
fun Badge(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier.clip(shape)
            .background(if (filled) color else color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = if (filled) 0f else 0.45f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = if (filled) (if (color.luminanceApprox() > 0.6f) Color(0xFF0C0C0E) else Color.White) else color, style = Cap0.type.monoSmall, maxLines = 1)
    }
}

private fun Color.luminanceApprox() = 0.299f * red + 0.587f * green + 0.114f * blue

@Composable
fun SectionHeader(index: String, title: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val c = Cap0.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$index //", color = c.accent, style = Cap0.type.mono)
        Spacer(Modifier.width(8.dp))
        Text(title, color = c.text, style = Cap0.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

@Composable
fun Cap0TextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    password: Boolean = false,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onSubmit: () -> Unit = {},
    leading: Glyph? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Cap0.colors
    val style = (if (mono) Cap0.type.mono else Cap0.type.body).copy(color = c.text)
    Row(
        modifier.glass(RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { GlyphIcon(leading, c.muted, size = 18.dp); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = c.muted, style = style.copy(color = c.muted), maxLines = if (singleLine) 1 else 3)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = style,
                cursorBrush = SolidColor(c.accent),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }, onGo = { onSubmit() }, onSend = { onSubmit() }, onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/** Score dial (0..100) with a sweeping arc. */
@Composable
fun ScoreDial(score: Int, label: String, modifier: Modifier = Modifier, size: Dp = 84.dp) {
    val c = Cap0.colors
    val anim = remember { Animatable(0f) }
    LaunchedEffect(score) { anim.animateTo(score / 100f, spring(dampingRatio = 0.85f, stiffness = 120f)) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val st = 5.dp.toPx()
            val inset = st / 2 + 2.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(c.faint, 135f, 270f, false, Offset(inset, inset), arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(st, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawArc(c.accent, 135f, 270f * anim.value, false, Offset(inset, inset), arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(st, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            for (i in 0..10) {
                val a = Math.toRadians(135.0 + 27.0 * i)
                val r1 = this.size.minDimension / 2 - inset - st
                val r2 = r1 - 4.dp.toPx()
                val cx = this.size.width / 2; val cy = this.size.height / 2
                drawLine(c.muted.copy(alpha = 0.5f), Offset(cx + (r1 * Math.cos(a)).toFloat(), cy + (r1 * Math.sin(a)).toFloat()), Offset(cx + (r2 * Math.cos(a)).toFloat(), cy + (r2 * Math.sin(a)).toFloat()), 1.dp.toPx())
            }
        }
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(anim.value * 100).roundToInt()}", color = c.text, style = Cap0.type.monoLarge)
            Text(label, color = c.muted, style = Cap0.type.monoSmall)
        }
    }
}

/** Horizontal colour swatch strip with mono hex codes. */
@Composable
fun SwatchStrip(hexes: List<String>, modifier: Modifier = Modifier, showHex: Boolean = true) {
    val c = Cap0.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        hexes.take(6).forEach { hex ->
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(6.dp)).background(hexColor(hex)).border(1.dp, c.glassBorder, RoundedCornerShape(6.dp)))
                if (showHex) { Spacer(Modifier.height(3.dp)); MonoText(hex.uppercase(), color = c.muted) }
            }
        }
    }
}

fun hexColor(hex: String?): Color = Color(com.cap0.studio.domain.ColorMath.parse(hex))

@Composable
fun rememberSpringOffset(): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> = remember { Animatable(0f) }

@Suppress("unused")
private fun intOffsetX(v: Float) = IntOffset(v.roundToInt(), 0)

@Composable
fun rememberLaunch(): (suspend () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return { block -> scope.launch { block() } }
}
