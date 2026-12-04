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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.cap0.studio.R

// ---------------------------------------------------------------------------------------------
// Color engine: "Obsidian Studio" (dark) / "Alabaster Atelier" (light)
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
    val highlight: Color,
    val highlightInk: Color,
    val wash: Color,
    val pill: Color,
    val pillInk: Color,
    val success: Color,
    val danger: Color,
    val shadow: Color,
    val isDark: Boolean,
)

val OrangeIntl = Color(0xFFFF3B1D)
val Volt = Color(0xFFE2FF00)

val ObsidianStudio = Cap0Colors(
    canvas = Color(0xFF070708),
    canvasGlow = Color(0xFF15151A),
    glass = Color(0xFF121216).copy(alpha = 0.78f),
    glassStrong = Color(0xFF16161B).copy(alpha = 0.94f),
    glassBorder = Color.White.copy(alpha = 0.08f),
    specular = Color.White.copy(alpha = 0.14f),
    text = Color(0xFFF4F4F6),
    muted = Color(0xFF8A8A93),
    faint = Color(0xFF3A3A42),
    accent = OrangeIntl,
    highlight = Volt,
    highlightInk = Color(0xFF0C0C0E),
    wash = Color(0xFF00D4FF),
    pill = Color(0xFFF4F4F6),
    pillInk = Color(0xFF0C0C0E),
    success = Color(0xFF3DDC97),
    danger = Color(0xFFFF4D4D),
    shadow = Color.Black.copy(alpha = 0.5f),
    isDark = true,
)

val AlabasterAtelier = Cap0Colors(
    canvas = Color(0xFFF3F3F1),
    canvasGlow = Color(0xFFFFFFFF),
    glass = Color.White.copy(alpha = 0.82f),
    glassStrong = Color.White.copy(alpha = 0.95f),
    glassBorder = Color(0xFF0C0C0E).copy(alpha = 0.10f),
    specular = Color.White.copy(alpha = 0.9f),
    text = Color(0xFF0C0C0E),
    muted = Color(0xFF64646E),
    faint = Color(0xFFD6D6D2),
    accent = OrangeIntl,
    highlight = Color(0xFF0C0C0E),
    highlightInk = Color(0xFFF4F4F6),
    wash = Color(0xFF0077B6),
    pill = Color(0xFF0C0C0E),
    pillInk = Color(0xFFF4F4F6),
    success = Color(0xFF0E9F6E),
    danger = Color(0xFFD92D20),
    shadow = Color(0xFF0C0C0E).copy(alpha = 0.10f),
    isDark = false,
)

// ---------------------------------------------------------------------------------------------
// Typography: Syne (display), Plus Jakarta Sans (UI), JetBrains Mono (telemetry)
// ---------------------------------------------------------------------------------------------
val Syne = FontFamily(Font(R.font.syne_bold, FontWeight.Bold), Font(R.font.syne_extrabold, FontWeight.ExtraBold))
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
    val hero: TextStyle = TextStyle(fontFamily = Syne, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, letterSpacing = (-1.5).sp, lineHeight = 34.sp),
    val display: TextStyle = TextStyle(fontFamily = Syne, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, letterSpacing = (-1.2).sp, lineHeight = 28.sp),
    val title: TextStyle = TextStyle(fontFamily = Syne, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = (-0.6).sp, lineHeight = 22.sp),
    val body: TextStyle = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    val bodyStrong: TextStyle = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    val label: TextStyle = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.4.sp),
    val caption: TextStyle = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    val mono: TextStyle = TextStyle(fontFamily = JetMono, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    val monoSmall: TextStyle = TextStyle(fontFamily = JetMono, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = 0.6.sp),
    val monoLarge: TextStyle = TextStyle(fontFamily = JetMono, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.5).sp),
    val monoHuge: TextStyle = TextStyle(fontFamily = JetMono, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = (-1.5).sp),
)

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
    const val THEME_MS = 400
}

@Stable
class Haptics(private val enabled: Boolean, private val perform: (HapticFeedbackType) -> Unit) {
    fun tick() { if (enabled) perform(HapticFeedbackType.TextHandleMove) }
    fun confirm() { if (enabled) perform(HapticFeedbackType.LongPress) }
}

val LocalCap0Colors = staticCompositionLocalOf { ObsidianStudio }
val LocalCap0Type = staticCompositionLocalOf { Cap0Type() }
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
fun Cap0Theme(dark: Boolean, hapticsEnabled: Boolean = true, content: @Composable () -> Unit) {
    val t = if (dark) ObsidianStudio else AlabasterAtelier
    val colors = Cap0Colors(
        canvas = animated(t.canvas), canvasGlow = animated(t.canvasGlow), glass = animated(t.glass),
        glassStrong = animated(t.glassStrong), glassBorder = animated(t.glassBorder), specular = animated(t.specular),
        text = animated(t.text), muted = animated(t.muted), faint = animated(t.faint), accent = t.accent,
        highlight = animated(t.highlight), highlightInk = animated(t.highlightInk), wash = animated(t.wash),
        pill = animated(t.pill), pillInk = animated(t.pillInk), success = animated(t.success), danger = animated(t.danger),
        shadow = animated(t.shadow), isDark = dark,
    )
    val hapticFeedback = LocalHapticFeedback.current
    val haptics = Haptics(hapticsEnabled) { hapticFeedback.performHapticFeedback(it) }
    val scheme = if (dark) darkColorScheme(
        primary = OrangeIntl, background = colors.canvas, surface = colors.glassStrong, onSurface = colors.text, onBackground = colors.text,
        surfaceContainerLow = colors.glassStrong,
    ) else lightColorScheme(
        primary = OrangeIntl, background = colors.canvas, surface = colors.glassStrong, onSurface = colors.text, onBackground = colors.text,
        surfaceContainerLow = colors.glassStrong,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalCap0Colors provides colors,
            LocalCap0Type provides Cap0Type(),
            LocalHaptics provides haptics,
        ) { content() }
    }
}

@Composable
fun themeProgress(dark: Boolean): Float {
    val v by animateFloatAsState(if (dark) 1f else 0f, tween(Motion.THEME_MS), label = "themeProgress")
    return v
}
