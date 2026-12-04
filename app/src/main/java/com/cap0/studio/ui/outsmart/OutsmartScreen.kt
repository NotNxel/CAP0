package com.cap0.studio.ui.outsmart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.BuildConfig
import com.cap0.studio.data.model.Slot
import com.cap0.studio.domain.OutfitSuggestion
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.OutsmartViewModel
import com.cap0.studio.ui.components.Badge
import com.cap0.studio.ui.components.Cap0TextField
import com.cap0.studio.ui.components.GarmentThumb
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.ScoreDial
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.SwatchStrip
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.studio.Cap0Sheet
import com.cap0.studio.ui.studio.inr
import com.cap0.studio.ui.theme.Cap0

@Composable
fun OutsmartScreen(app: AppViewModel, vm: OutsmartViewModel) {
    val c = Cap0.colors
    val prompt by vm.prompt.collectAsStateWithLifecycle()
    val includeWish by vm.includeWishlist.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val note by vm.engineNote.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val weather by app.weather.collectAsStateWithLifecycle()
    val garments by app.garments.collectAsStateWithLifecycle()
    val external by app.outsmartPrompt.collectAsStateWithLifecycle()
    val panelReq by app.panelRequest.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(external) { external?.let { vm.prompt.value = it; vm.generate(it); app.outsmartPrompt.value = null } }
    LaunchedEffect(panelReq) {
        if (panelReq == "generate") { vm.generate("Late-night dinner, 18°C"); app.panelRequest.value = null }
        if (panelReq == "settings") { showSettings = true; app.panelRequest.value = null }
    }
    val clean = garments.count { it.isOwned && it.isWearable }
    val excluded = garments.count { it.isOwned && (it.inWash) }
    val hasKey = settings.effectiveGeminiKey.isNotBlank()

    LazyColumn(
        Modifier.fillMaxSize().background(c.canvas),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("04 //", color = c.accent, style = Cap0.type.mono)
                    Spacer(Modifier.width(6.dp))
                    Text("OUTSMART", color = c.text, style = Cap0.type.display)
                    Spacer(Modifier.weight(1f))
                    GlyphButton(Glyph.SETTINGS, size = 40.dp) { showSettings = true }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Badge(if (hasKey) "GEMINI // ${settings.geminiModel.uppercase()}" else "OFFLINE HARMONY ENGINE", if (hasKey) c.success else c.muted)
                    Spacer(Modifier.width(8.dp))
                    MonoText("${weather.tag} · $clean CLEAN · $excluded IN WASH EXCLUDED", color = c.muted)
                }
                Spacer(Modifier.height(14.dp))
                Cap0TextField(prompt, { vm.prompt.value = it }, "Describe the occasion, vibe or a piece to style…", leading = Glyph.SPARK,
                    singleLine = false, imeAction = ImeAction.Done, onSubmit = { vm.generate() })
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val temp = weather.tempC ?: 18
                    listOf("Late-night dinner, ${minOf(temp, 19)}°C", "Minimalist gallery fit", "Style my top Wishlist item with my current closet",
                        "Monsoon office day", "Airport, long-haul flight", "Weekend brunch, ${temp}°C").forEach { s ->
                        Pill(s, mono = false, height = 32.dp) { vm.prompt.value = s; vm.generate(s) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SegmentedToggle(listOf("OWNED ONLY", "INCLUDE WISHLIST"), if (includeWish) 1 else 0, Modifier.weight(1f), height = 38.dp) {
                        vm.includeWishlist.value = it == 1
                    }
                    Spacer(Modifier.width(8.dp))
                    HardwareButton(if (loading) "…" else "GENERATE", glyph = Glyph.SPARK, enabled = !loading, height = 38.dp) { vm.generate() }
                }
                note?.let { Spacer(Modifier.height(8.dp)); MonoText(it, color = c.muted, maxLines = 2) }
                AnimatedVisibility(loading) { Analyzing(garments.size) }
            }
        }
        if (results.isEmpty() && !loading) item {
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp)).padding(18.dp)) {
                MonoText("EDITORIAL FIT CRITIQUE", color = c.accent)
                Spacer(Modifier.height(6.dp))
                Text("Pick a scenario above. OUTSMART only styles pieces that are clean and active — anything in the wash or retired is excluded automatically.",
                    color = c.text, style = Cap0.type.body)
            }
        }
        itemsIndexed(results, key = { i, s -> s.title + i }) { i, s ->
            AnimatedVisibility(true, enter = fadeIn() + slideInVertically { it / 4 }) {
                CritiqueCard(s, onLoad = { app.applySuggestion(s) }, onSave = { app.saveSuggestion(s) })
            }
        }
    }
    if (showSettings) SettingsSheet(app, vm) { showSettings = false }
}

@Composable
private fun Analyzing(count: Int) {
    val c = Cap0.colors
    val t = rememberInfiniteTransition(label = "an")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "x")
    Column(Modifier.padding(top = 12.dp)) {
        MonoText("ANALYZING $count PIECES // PALETTE · PROPORTION · WEATHER", color = c.text)
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))) {
            drawRect(c.faint)
            val w = size.width * 0.3f
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.accent, Color.Transparent), startX = size.width * x - w, endX = size.width * x), Offset(size.width * x - w, 0f), Size(w, size.height))
        }
    }
}

@Composable
fun CritiqueCard(s: OutfitSuggestion, onLoad: () -> Unit, onSave: () -> Unit) {
    val c = Cap0.colors
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                MonoText(s.engine, color = c.accent)
                Spacer(Modifier.height(2.dp))
                Text(s.title, color = c.text, style = Cap0.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column { MonoText("HARMONY"); Text("${s.harmonyScore}", color = c.text, style = Cap0.type.mono) }
                    Column { MonoText("OVERALL"); Text("${s.overall}", color = c.text, style = Cap0.type.mono) }
                    Column { MonoText("TEMP"); Text("${s.tempC}°C", color = c.text, style = Cap0.type.mono) }
                }
            }
            ScoreDial(s.proportionScore, "PROPORTION", size = 88.dp)
        }
        Spacer(Modifier.height(12.dp))
        MonoText("COLOUR HARMONY STRIP", color = c.muted)
        Spacer(Modifier.height(4.dp))
        SwatchStrip(s.palette.distinct())
        Spacer(Modifier.height(12.dp))
        val order = listOf(Slot.OUTER, Slot.TOP, Slot.BOTTOM, Slot.FOOTWEAR, Slot.HEAD, Slot.EYES, Slot.NECK, Slot.WRIST, Slot.WAIST)
        order.mapNotNull { sl -> s.items[sl]?.let { sl to it } }.forEach { (slot, g) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(c.canvas.copy(alpha = 0.5f))) { GarmentThumb(g, Modifier.fillMaxSize(), showStatus = false) }
                Spacer(Modifier.width(10.dp))
                MonoText(slot.label, color = c.muted, modifier = Modifier.width(70.dp))
                Text(g.name, color = c.text, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (g.isWishlist) Badge("WISHLIST ${inr(g.priceInr)}", c.accent) else Badge("READY", c.success)
            }
        }
        Spacer(Modifier.height(10.dp))
        MonoText("HARDWARE / ACCESSORY COHESION", color = c.muted)
        Spacer(Modifier.height(4.dp))
        s.notes.forEach { n ->
            Row(Modifier.padding(vertical = 2.dp)) {
                Text("—", color = c.accent, style = Cap0.type.mono)
                Spacer(Modifier.width(6.dp))
                Text(n, color = c.text, style = Cap0.type.caption)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(s.critique, color = c.muted, style = Cap0.type.body)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Badge(if (s.fit.tucked) "TUCKED" else "UNTUCKED", c.muted)
            Badge(s.fit.fitType.label, c.muted)
            if (s.items[Slot.OUTER] != null) Badge(if (s.fit.zipped) "ZIPPED" else "OPEN", c.muted)
            if (s.fit.cuffed) Badge("CUFFED", c.muted)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HardwareButton("LOAD IN 3D STUDIO", glyph = Glyph.STUDIO, modifier = Modifier.weight(1.3f), onClick = onLoad)
            HardwareButton("SAVE TO VAULT", glyph = Glyph.VAULT, primary = false, modifier = Modifier.weight(1f), onClick = onSave)
        }
    }
}

@Composable
fun SettingsSheet(app: AppViewModel, vm: OutsmartViewModel, onDismiss: () -> Unit) {
    val c = Cap0.colors
    val settings by app.settings.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf(settings.geminiKey) }
    var model by remember { mutableStateOf(settings.geminiModel) }
    val storage = remember { app.c.images.storageBytes() }
    Cap0Sheet(onDismiss) {
        Text("SETTINGS", color = c.text, style = Cap0.type.title)
        Spacer(Modifier.height(14.dp))
        MonoText("GEMINI API KEY // AI STUDIO", color = c.accent)
        Spacer(Modifier.height(6.dp))
        Cap0TextField(key, { key = it.trim() }, if (BuildConfig.GEMINI_API_KEY.isNotBlank()) "USING BUILD KEY — PASTE TO OVERRIDE" else "AIza…", mono = true, password = true, leading = Glyph.BOLT)
        Spacer(Modifier.height(8.dp))
        Cap0TextField(model, { model = it.trim() }, "MODEL (gemini-2.5-flash)", mono = true)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HardwareButton("SAVE KEY", glyph = Glyph.CHECK, modifier = Modifier.weight(1f)) {
                app.launch { app.c.settings.setGemini(key, model) }
                onDismiss()
            }
            HardwareButton("TEST", glyph = Glyph.BOLT, primary = false, enabled = key.isNotBlank() || BuildConfig.GEMINI_API_KEY.isNotBlank()) {
                vm.testKey(key.ifBlank { BuildConfig.GEMINI_API_KEY }, model)
            }
        }
        Spacer(Modifier.height(6.dp))
        MonoText("KEY STAYS ON THIS DEVICE (DATASTORE). WITHOUT A KEY, OUTSMART RUNS THE OFFLINE ENGINE.", color = c.muted, maxLines = 3)
        Spacer(Modifier.height(18.dp))
        MonoText("STUDIO", color = c.accent)
        Spacer(Modifier.height(6.dp))
        SegmentedToggle(listOf("OBSIDIAN STUDIO", "ALABASTER ATELIER"), if (settings.darkTheme) 0 else 1, height = 36.dp) {
            if ((it == 0) != settings.darkTheme) app.toggleTheme()
        }
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(listOf("HAPTICS ON", "HAPTICS OFF"), if (settings.haptics) 0 else 1, height = 36.dp) {
            app.launch { app.c.settings.setHaptics(it == 0) }
        }
        Spacer(Modifier.height(18.dp))
        MonoText("DATA", color = c.accent)
        Spacer(Modifier.height(6.dp))
        MonoText("LOCAL PNG STORAGE // ${storage / 1024} KB", color = c.text)
        Spacer(Modifier.height(8.dp))
        Pill("RESET DEMO CLOSET", glyph = Glyph.RESTORE, tone = PillTone.OUTLINE) { app.resetDemo(); onDismiss() }
        Spacer(Modifier.height(18.dp))
        MonoText("CAP0 v${BuildConfig.VERSION_NAME} // FILAMENT PBR · ML KIT · GEMINI", color = c.muted)
    }
}

