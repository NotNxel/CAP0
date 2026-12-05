package com.cap0.studio.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.BuildConfig
import com.cap0.studio.data.model.StyleId
import com.cap0.studio.render.RenderLook
import com.cap0.studio.ui.components.Cap0TextField
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.studio.Cap0Sheet
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.Motion
import com.cap0.studio.ui.theme.paletteFor
import com.cap0.studio.ui.theme.typeFor

/** App settings: theme picker first, then haptics, the Gemini key and data tools. */
@Composable
fun SettingsSheet(app: AppViewModel, vm: OutsmartViewModel, onDismiss: () -> Unit) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val settings by app.settings.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf(settings.geminiKey) }
    var model by remember { mutableStateOf(settings.geminiModel) }
    val storage = remember { app.c.images.storageBytes() }
    Cap0Sheet(onDismiss) {
        Text("Settings", color = c.text, style = Cap0.type.display)
        Spacer(Modifier.height(16.dp))
        MonoText("THEME", color = c.muted)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StyleId.entries.forEach { s ->
                ThemeCard(s, selected = settings.style == s) {
                    if (settings.style != s) { h.confirm(); app.setStyle(s) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        MonoText("FEEL", color = c.muted)
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(listOf("HAPTICS ON", "HAPTICS OFF"), if (settings.haptics) 0 else 1, height = 36.dp) {
            app.launch { app.c.settings.setHaptics(it == 0) }
        }
        Spacer(Modifier.height(20.dp))
        MonoText("AI STYLIST // GEMINI API KEY", color = c.muted)
        Spacer(Modifier.height(8.dp))
        Cap0TextField(key, { key = it.trim() }, if (BuildConfig.GEMINI_API_KEY.isNotBlank()) "USING BUILD KEY — PASTE TO OVERRIDE" else "AIza…", mono = true, password = true, leading = Glyph.BOLT)
        Spacer(Modifier.height(8.dp))
        Cap0TextField(model, { model = it.trim() }, "MODEL (gemini-2.5-flash)", mono = true)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HardwareButton("SAVE KEY", glyph = Glyph.CHECK, modifier = Modifier.weight(1f), height = 44.dp) {
                app.launch { app.c.settings.setGemini(key, model) }
                onDismiss()
            }
            HardwareButton("TEST", glyph = Glyph.BOLT, primary = false, height = 44.dp, enabled = key.isNotBlank() || BuildConfig.GEMINI_API_KEY.isNotBlank()) {
                vm.testKey(key.ifBlank { BuildConfig.GEMINI_API_KEY }, model)
            }
        }
        Spacer(Modifier.height(6.dp))
        MonoText("THE KEY STAYS ON THIS PHONE. WITHOUT ONE, THE STYLIST RUNS OFFLINE.", color = c.muted, maxLines = 3)
        Spacer(Modifier.height(20.dp))
        MonoText("DATA // ${storage / 1024} KB OF PHOTOS", color = c.muted)
        Spacer(Modifier.height(8.dp))
        Pill("RESET DEMO CLOSET", glyph = Glyph.RESTORE, tone = PillTone.OUTLINE) { app.resetDemo(); onDismiss() }
        Spacer(Modifier.height(18.dp))
        MonoText("CAP0 v${BuildConfig.VERSION_NAME}", color = c.muted)
    }
}

/** A theme option drawn in its own colours and type, so you see it before you pick it. */
@Composable
private fun ThemeCard(style: StyleId, selected: Boolean, onPick: () -> Unit) {
    val c = Cap0.colors
    val p = paletteFor(style)
    val t = typeFor(style)
    val look = RenderLook.of(style)
    val shape = RoundedCornerShape(20.dp)
    val border by animateColorAsState(if (selected) c.accent else c.glassBorder, label = "tcb")
    val press by animateFloatAsState(if (selected) 1f else 0.985f, Motion.bouncy, label = "tcs")
    Row(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = press; scaleY = press }
            .clip(shape).background(p.canvas).border(if (selected) 2.dp else 1.dp, border, shape)
            .tactile(onClick = onPick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // miniature studio: spotlight, turntable and a mannequin silhouette in the theme finish
        Canvas(Modifier.size(width = 66.dp, height = 78.dp).clip(RoundedCornerShape(14.dp))) {
            drawRect(p.canvas)
            drawRect(Brush.radialGradient(listOf(p.canvasGlow, p.canvas.copy(alpha = 0f)), Offset(size.width / 2, size.height * 0.42f), size.minDimension * 0.75f))
            val cx = size.width / 2
            val finish = Color(look.finish)
            val top = Color(look.previewTop)
            drawOval(p.glassBorder.copy(alpha = 1f), Offset(cx - size.width * 0.36f, size.height * 0.80f), Size(size.width * 0.72f, size.height * 0.12f))
            drawOval(Color(look.accent).copy(alpha = 0.9f), Offset(cx - size.width * 0.40f, size.height * 0.79f), Size(size.width * 0.80f, size.height * 0.14f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f))
            drawOval(finish, Offset(cx - size.width * 0.075f, size.height * 0.10f), Size(size.width * 0.15f, size.height * 0.15f))
            drawRoundRect(top, Offset(cx - size.width * 0.21f, size.height * 0.27f), Size(size.width * 0.42f, size.height * 0.27f), CornerRadius(size.width * 0.09f))
            drawRoundRect(Color(0xFF2C2C2E), Offset(cx - size.width * 0.13f, size.height * 0.52f), Size(size.width * 0.26f, size.height * 0.29f), CornerRadius(size.width * 0.04f))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (style == StyleId.ATELIER) "Atelier" else style.label.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
                color = p.text, style = t.title)
            Spacer(Modifier.height(3.dp))
            Text(style.tagline, color = p.muted, style = t.caption)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(p.canvas, p.text, p.accent, Color(look.finish)).forEach { sw ->
                    Box(Modifier.size(12.dp).clip(CircleShape).background(sw).border(1.dp, p.glassBorder.copy(alpha = 0.6f), CircleShape))
                }
            }
        }
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (selected) p.accent else Color.Transparent)
                .border(1.dp, if (selected) p.accent else p.muted.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) GlyphIcon(Glyph.CHECK, p.accentInk, size = 14.dp) }
    }
}
