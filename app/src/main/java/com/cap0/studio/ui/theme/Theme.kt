package com.cap0.studio.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cap0.studio.R
import com.cap0.studio.data.model.StyleId

// ---------------------------------------------------------------------------------------------
// Color engine: three switchable looks — Mono Gallery, Liquid Glass, Atelier
// ---------------------------------------------------------------------------------------------
@Immutable
data class Cap0Colors(
    val canvas: Color,
    val canvasGlow: Color,
    val glass: Color,
    val glassStrong: Color,
    val glassBorder: Color,
    val specular: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentInk: Color,
    val highlight: Color,
    val highlightInk: Color,
    val wash: Color,
    val pill: Color,
    val pillInk: Color,
    val success: Color,
    val danger: Color,
    val shadow: Color,
    val isDark: Boolean,
    val style: StyleId = StyleId.MONO,
    /** real backdrop blur behind panels (Liquid Glass only) */
    val blur: Boolean = false,
    /** base corner radius of the look */
    val corner: Dp = 18.dp,
)

val MonoGallery = Cap0Colors(
    canvas = Color(0xFF0A0A0B),
    canvasGlow = Color(0xFF1D1D20),
    glass = Color(0xFF141415).copy(alpha = 0.94f),
    glassStrong = Color(0xFF161617).copy(alpha = 0.98f),
    glassBorder = Color.White.copy(alpha = 0.08f),
    specular = Color.Transparent,
    text = Color(0xFFF2F1EE),
    muted = Color(0xFF8A8985),
    faint = Color(0xFF2C2C2E),
    accent = Color(0xFFF2F1EE),
    accentInk = Color(0xFF0A0A0B),
    highlight = Color(0xFFF2F1EE),
    highlightInk = Color(0xFF0A0A0B),
    wash = Color(0xFFA9C1D9),
    pill = Color(0xFFF2F1EE),
    pillInk = Color(0xFF0A0A0B),
    success = Color(0xFF8AD9AE),
    danger = Color(0xFFFF7070),
    shadow = Color.Black.copy(alpha = 0.5f),
    isDark = true,
    style = StyleId.MONO,
    blur = false,
    corner = 18.dp,
)

val LiquidGlass = Cap0Colors(
    canvas = Color(0xFF0B0D14),
    canvasGlow = Color(0xFF2A2652),
    glass = Color(0xFF1A1D2B).copy(alpha = 0.55f),
    glassStrong = Color(0xFF171A26).copy(alpha = 0.86f),
    glassBorder = Color.White.copy(alpha = 0.13f),
    specular = Color.White.copy(alpha = 0.18f),
    text = Color(0xFFEEF0F7),
    muted = Color(0xFF9097AB),
    faint = Color(0xFF2E3245),
    accent = Color(0xFFB9B4FF),
    accentInk = Color(0xFF0B0D14),
    highlight = Color(0xFFB9B4FF),
    highlightInk = Color(0xFF0B0D14),
    wash = Color(0xFF8FD3FF),
    pill = Color(0xFFEEF0F7),
    pillInk = Color(0xFF0B0D14),
    success = Color(0xFF7BE0B5),
    danger = Color(0xFFFF7A8A),
    shadow = Color.Black.copy(alpha = 0.55f),
    isDark = true,
    style = StyleId.GLASS,
    blur = true,
    corner = 24.dp,
)

val Atelier = Cap0Colors(
    canvas = Color(0xFFECE7DF),
    canvasGlow = Color(0xFFFFFFFF),
    glass = Color(0xFFF8F5EF).copy(alpha = 0.95f),
    glassStrong = Color(0xFFF8F5EF).copy(alpha = 0.99f),
    glassBorder = Color(0xFF1A1916).copy(alpha = 0.09f),
    specular = Color.Transparent,
    text = Color(0xFF1A1916),
    muted = Color(0xFF6B655C),
    faint = Color(0xFFD9D2C6),
    accent = Color(0xFF3F4F36),
    accentInk = Color(0xFFF8F5EF),
    highlight = Color(0xFF1A1916),
    highlightInk = Color(0xFFF8F5EF),
    wash = Color(0xFF3D6A8A),
    pill = Color(0xFF1A1916),
    pillInk = Color(0xFFF8F5EF),
    success = Color(0xFF3F7A52),
    danger = Color(0xFFB3261E),
    shadow = Color(0xFF3C3223).copy(alpha = 0.14f),
    isDark = false,
    style = StyleId.ATELIER,
    blur = false,
    corner = 14.dp,
)

fun paletteFor(style: StyleId) = when (style) {
    StyleId.MONO -> MonoGallery
    StyleId.GLASS -> LiquidGlass
    StyleId.ATELIER -> Atelier
}

// ---------------------------------------------------------------------------------------------
// Typography per look
// ---------------------------------------------------------------------------------------------
val InterTight = FontFamily(
    Font(R.font.intertight_regular, FontWeight.Normal),
    Font(R.font.intertight_medium, FontWeight.Medium),
    Font(R.font.intertight_semibold, FontWeight.SemiBold),
    Font(R.font.intertight_extrabold, FontWeight.ExtraBold),
)
val SpaceGrotesk = FontFamily(
    Font(R.font.spacegrotesk_regular, FontWeight.Normal),
    Font(R.font.spacegrotesk_medium, FontWeight.Medium),
    Font(R.font.spacegrotesk_semibold, FontWeight.SemiBold),
    Font(R.font.spacegrotesk_bold, FontWeight.Bold),
)
val InstrumentSerif = FontFamily(
    Font(R.font.instrumentserif_regular, FontWeight.Normal),
    Font(R.font.instrumentserif_italic, FontWeight.Normal, FontStyle.Italic),
)
val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
)
val JetMono = FontFamily(
    Font(R.font.jbmono_regular, FontWeight.Normal),
    Font(R.font.jbmono_medium, FontWeight.Medium),
    Font(R.font.jbmono_bold, FontWeight.Bold),
)

@Immutable
data class Cap0Type(
    val hero: TextStyle,
    val display: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    val mono: TextStyle,
    val monoSmall: TextStyle,
    val monoLarge: TextStyle,
    val monoHuge: TextStyle,
    /** big italic/serif-capable headline used by screen titles */
    val headline: TextStyle,
)

private fun sansType(display: FontFamily, ui: FontFamily, mono: FontFamily, heavy: FontWeight) = Cap0Type(
    hero = TextStyle(fontFamily = display, fontWeight = heavy, fontSize = 32.sp, letterSpacing = (-1.0).sp, lineHeight = 34.sp),
    display = TextStyle(fontFamily = display, fontWeight = heavy, fontSize = 25.sp, letterSpacing = (-0.7).sp, lineHeight = 28.sp),
    title = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, letterSpacing = (-0.3).sp, lineHeight = 22.sp),
    body = TextStyle(fontFamily = ui, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodyStrong = TextStyle(fontFamily = ui, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    label = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    caption = TextStyle(fontFamily = ui, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    mono = TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.4.sp),
    monoSmall = TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = 1.0.sp),
    monoLarge = TextStyle(fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.5).sp),
    monoHuge = TextStyle(fontFamily = mono, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = (-1.5).sp),
    headline = TextStyle(fontFamily = display, fontWeight = heavy, fontSize = 30.sp, letterSpacing = (-0.9).sp, lineHeight = 32.sp),
)

private val AtelierType = Cap0Type(
    hero = TextStyle(fontFamily = InstrumentSerif, fontWeight = FontWeight.Normal, fontSize = 40.sp, letterSpacing = (-0.4).sp, lineHeight = 40.sp),
    display = TextStyle(fontFamily = InstrumentSerif, fontWeight = FontWeight.Normal, fontSize = 32.sp, letterSpacing = (-0.3).sp, lineHeight = 33.sp),
    title = TextStyle(fontFamily = InstrumentSerif, fontWeight = FontWeight.Normal, fontSize = 23.sp, letterSpacing = (-0.1).sp, lineHeight = 26.sp),
    body = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodyStrong = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    label = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.1.sp),
    caption = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    mono = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    monoSmall = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.3.sp),
    monoLarge = TextStyle(fontFamily = InstrumentSerif, fontWeight = FontWeight.Normal, fontSize = 26.sp, letterSpacing = (-0.2).sp),
    monoHuge = TextStyle(fontFamily = InstrumentSerif, fontWeight = FontWeight.Normal, fontSize = 46.sp, letterSpacing = (-0.6).sp),
    headline = TextStyle(fontFamily = InstrumentSerif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, fontSize = 40.sp, letterSpacing = (-0.3).sp, lineHeight = 40.sp),
)

private val MonoType = sansType(InterTight, InterTight, JetMono, FontWeight.SemiBold)
private val GlassType = sansType(SpaceGrotesk, SpaceGrotesk, JetMono, FontWeight.SemiBold)

fun typeFor(style: StyleId) = when (style) {
    StyleId.MONO -> MonoType
    StyleId.GLASS -> GlassType
    StyleId.ATELIER -> AtelierType
}

// ---------------------------------------------------------------------------------------------
// Motion
// ---------------------------------------------------------------------------------------------
object Motion {
    const val DAMPING = 0.78f
    const val STIFFNESS = 380f
    fun <T> springSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = DAMPING, stiffness = STIFFNESS)
    val springOffset: FiniteAnimationSpec<IntOffset> = spring(dampingRatio = DAMPING, stiffness = STIFFNESS)
    val springFloat = spring<Float>(dampingRatio = DAMPING, stiffness = STIFFNESS)
    val bouncy = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
    val snappy = spring<Float>(dampingRatio = 0.62f, stiffness = 520f)
    const val THEME_MS = 520
}

@Stable
class Haptics(private val enabled: Boolean, private val perform: (HapticFeedbackType) -> Unit) {
    fun tick() { if (enabled) perform(HapticFeedbackType.TextHandleMove) }
    fun confirm() { if (enabled) perform(HapticFeedbackType.LongPress) }
}

val LocalCap0Colors = staticCompositionLocalOf { MonoGallery }
val LocalCap0Type = staticCompositionLocalOf { MonoType }
val LocalHaptics = staticCompositionLocalOf { Haptics(false) {} }

object Cap0 {
    val colors: Cap0Colors @Composable get() = LocalCap0Colors.current
    val type: Cap0Type @Composable get() = LocalCap0Type.current
    val haptics: Haptics @Composable get() = LocalHaptics.current
}

@Composable
private fun animated(c: Color): Color {
    val v by animateColorAsState(c, tween(Motion.THEME_MS), label = "theme")
    return v
}

@Composable
fun Cap0Theme(style: StyleId, hapticsEnabled: Boolean = true, content: @Composable () -> Unit) {
    val t = paletteFor(style)
    val colors = Cap0Colors(
        canvas = animated(t.canvas), canvasGlow = animated(t.canvasGlow), glass = animated(t.glass),
        glassStrong = animated(t.glassStrong), glassBorder = animated(t.glassBorder), specular = animated(t.specular),
        text = animated(t.text), muted = animated(t.muted), faint = animated(t.faint), accent = animated(t.accent),
        accentInk = animated(t.accentInk), highlight = animated(t.highlight), highlightInk = animated(t.highlightInk),
        wash = animated(t.wash), pill = animated(t.pill), pillInk = animated(t.pillInk), success = animated(t.success),
        danger = animated(t.danger), shadow = animated(t.shadow), isDark = t.isDark, style = style, blur = t.blur, corner = t.corner,
    )
    val type = remember(style) { typeFor(style) }
    val hapticFeedback = LocalHapticFeedback.current
    val haptics = Haptics(hapticsEnabled) { hapticFeedback.performHapticFeedback(it) }
    val scheme = if (t.isDark) darkColorScheme(
        primary = colors.accent, background = colors.canvas, surface = colors.glassStrong, onSurface = colors.text, onBackground = colors.text,
        surfaceContainerLow = colors.glassStrong,
    ) else lightColorScheme(
        primary = colors.accent, background = colors.canvas, surface = colors.glassStrong, onSurface = colors.text, onBackground = colors.text,
        surfaceContainerLow = colors.glassStrong,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalCap0Colors provides colors,
            LocalCap0Type provides type,
            LocalHaptics provides haptics,
        ) { content() }
    }
}

@Composable
fun themeProgress(dark: Boolean): Float {
    val v by animateFloatAsState(if (dark) 1f else 0f, tween(Motion.THEME_MS), label = "themeProgress")
    return v
}
