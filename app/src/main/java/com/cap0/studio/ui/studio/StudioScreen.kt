package com.cap0.studio.ui.studio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.data.model.BodyProfile
import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.FitType
import com.cap0.studio.data.model.FocusTarget
import com.cap0.studio.data.model.Slot
import com.cap0.studio.render.RenderLook
import com.cap0.studio.render.StudioController
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.CameraCommand
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareSlider
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PulsingDot
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.Wordmark
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.theme.Cap0
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class RailPanel { BODY, FIT, SOCKETS }

/** Staggered entrance: each element fades up a beat after the previous one. */
private fun Modifier.rise(progress: Float, index: Int, distancePx: Float): Modifier = graphicsLayer {
    val t = ((progress * 1.8f) - index * 0.16f).coerceIn(0f, 1f)
    val e = 1f - (1f - t) * (1f - t) * (1f - t)
    alpha = e
    translationY = (1f - e) * distancePx
}

@Composable
fun StudioHud(vm: AppViewModel, controller: StudioController, onSaveFit: () -> Unit, onLaundry: () -> Unit) {
    val c = Cap0.colors
    val settings by vm.settings.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val washCount by vm.washCount.collectAsStateWithLifecycle()
    val auto by vm.autoRotate.collectAsStateWithLifecycle()
    val preset by vm.preset.collectAsStateWithLifecycle()
    val panelReq by vm.panelRequest.collectAsStateWithLifecycle()
    val equipped by vm.equipped.collectAsStateWithLifecycle()
    val fit by vm.fit.collectAsStateWithLifecycle()
    var panel by remember { mutableStateOf<RailPanel?>(null) }
    var drawerFilter by remember { mutableStateOf<Slot?>(null) }
    var drawerExpandRequest by remember { mutableStateOf(0) }
    var drawerCollapseRequest by remember { mutableStateOf(0) }
    LaunchedEffect(panel) { if (panel != null) drawerCollapseRequest++ }
    val locationLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { vm.refreshWeather() }

    LaunchedEffect(panelReq) {
        when (panelReq) {
            "body" -> { panel = RailPanel.BODY; vm.panelRequest.value = null }
            "fit" -> { panel = RailPanel.FIT; vm.panelRequest.value = null }
            "sockets" -> { panel = RailPanel.SOCKETS; vm.panelRequest.value = null }
            "wardrobe" -> { panel = null; drawerExpandRequest++; vm.panelRequest.value = null }
            "hero" -> { vm.camera(CameraCommand(CameraPreset.HERO)); vm.autoRotate.value = true; vm.panelRequest.value = null }
        }
    }

    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    val lift = with(LocalDensity.current) { 22.dp.toPx() }
    val p = enter.value

    val day = remember { LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
    val title = if (equipped.isEmpty()) "Empty studio" else "$day fit"
    val subtitle = listOfNotNull(equipped[Slot.OUTER]?.name, equipped[Slot.TOP]?.name, equipped[Slot.BOTTOM]?.name).joinToString(" · ")

    Box(Modifier.fillMaxSize()) {
        // ---------------------------------------------------------------- header + title
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 14.dp, top = 8.dp)) {
            Row(Modifier.rise(p, 0, lift), verticalAlignment = Alignment.CenterVertically) {
                Wordmark(height = 20.dp)
                Spacer(Modifier.weight(1f))
                Pill(
                    if (weather.loading && weather.tempC == null) "SYNC…" else weather.tempC?.let { "${it}° ${weather.condition}" } ?: "--°",
                    glyph = if (weather.condition in listOf("CLEAR", "FAIR")) Glyph.SUN else Glyph.CLOUD,
                    height = 38.dp,
                ) {
                    if (vm.c.weather.hasLocationPermission()) vm.refreshWeather()
                    else locationLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                Spacer(Modifier.width(8.dp))
                GlyphButton(Glyph.SETTINGS, size = 40.dp) { vm.panelRequest.value = "settings" }
            }
            Spacer(Modifier.height(18.dp))
            Column(Modifier.rise(p, 1, lift).padding(end = 64.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsingDot(c.accent, dotSize = 5.dp)
                    MonoText("STUDIO · ${equipped.size} PIECES", color = c.muted)
                    if (washCount > 0) {
                        MonoText("  ·  $washCount IN WASH", color = c.wash, modifier = Modifier.tactile(onClick = onLaundry))
                    }
                }
                Spacer(Modifier.height(2.dp))
                AnimatedContent(
                    targetState = title,
                    transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
                    label = "title",
                ) { t -> Text(t, color = c.text, style = Cap0.type.headline, maxLines = 1) }
                if (subtitle.isNotEmpty()) {
                    AnimatedContent(targetState = subtitle, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "sub") { s ->
                        Text(s, color = c.muted, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }

        // ---------------------------------------------------------------- right tool column
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).offset(y = (-36).dp).rise(p, 2, lift)
                .glass(RoundedCornerShape(26.dp)).padding(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ToolButton(Glyph.BODY, panel == RailPanel.BODY) { panel = if (panel == RailPanel.BODY) null else RailPanel.BODY }
            ToolButton(Glyph.LAYERS, panel == RailPanel.FIT) { panel = if (panel == RailPanel.FIT) null else RailPanel.FIT }
            ToolButton(Glyph.SOCKET, panel == RailPanel.SOCKETS) { panel = if (panel == RailPanel.SOCKETS) null else RailPanel.SOCKETS }
            ToolButton(Glyph.ROTATE, auto) { vm.autoRotate.value = !auto }
            ToolButton(Glyph.EYE, false) {
                val next = when (preset) { CameraPreset.HERO -> CameraPreset.FRONT; CameraPreset.FRONT -> CameraPreset.BACK; else -> CameraPreset.HERO }
                vm.camera(CameraCommand(next))
            }
            ToolButton(Glyph.BOOKMARK, false, onClick = onSaveFit)
        }

        // ---------------------------------------------------------------- tool panels (slide out of the column)
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 70.dp).offset(y = (-36).dp)) {
            AnimatedContent(
                targetState = panel,
                transitionSpec = {
                    (slideInHorizontally { it / 3 } + fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut() + scaleOut(targetScale = 0.92f))
                },
                label = "panel",
            ) { pnl ->
                when (pnl) {
                    RailPanel.BODY -> BodyPanel(vm)
                    RailPanel.FIT -> FitPanel(vm)
                    RailPanel.SOCKETS -> SocketsPanel(vm) { slot, focus ->
                        vm.camera(CameraCommand(CameraPreset.ACCESSORY, focus))
                        drawerFilter = slot
                        drawerExpandRequest++
                        panel = null
                    }
                    null -> Spacer(Modifier.width(1.dp))
                }
            }
        }

        // ---------------------------------------------------------------- bottom: fit row + garments
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 80.dp)) {
            val top = equipped[Slot.TOP]
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp).rise(p, 3, lift),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonoText(if (top != null) "TOP · ${top.category.label}" else "FIT", color = c.muted, modifier = Modifier.weight(1f))
                SegmentedToggle(
                    listOf("OVERSIZED", "REGULAR"),
                    if (fit.fitType == FitType.OVERSIZED) 0 else 1,
                    Modifier.width(206.dp),
                    height = 34.dp,
                ) { i -> vm.setFit(fit.copy(fitType = if (i == 0) FitType.OVERSIZED else FitType.REGULAR)) }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.rise(p, 4, lift)) {
                WardrobeDrawer(
                    vm = vm,
                    slotFilter = drawerFilter,
                    onSlotFilter = { drawerFilter = it },
                    expandRequest = drawerExpandRequest,
                    onSaveFit = onSaveFit,
                    collapseRequest = drawerCollapseRequest,
                )
            }
        }
    }
}

@Composable
private fun ToolButton(glyph: Glyph, active: Boolean, onClick: () -> Unit) {
    val c = Cap0.colors
    val bg by androidx.compose.animation.animateColorAsState(if (active) c.accent else Color.Transparent, label = "tbg")
    val fg by androidx.compose.animation.animateColorAsState(if (active) c.accentInk else c.text, label = "tfg")
    Box(Modifier.size(42.dp).clip(CircleShape).background(bg).tactile(onClick = onClick), contentAlignment = Alignment.Center) {
        GlyphIcon(glyph, fg, size = 20.dp)
    }
}

// ---------------------------------------------------------------------------------- panels
@Composable
private fun PanelFrame(title: String, content: @Composable () -> Unit) {
    val c = Cap0.colors
    Column(Modifier.width(250.dp).glass(RoundedCornerShape(c.corner + 4.dp), strong = true, elevation = 10.dp).padding(16.dp)) {
        Text(title, color = c.text, style = Cap0.type.title)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun BodyPanel(vm: AppViewModel) {
    val c = Cap0.colors
    val body by vm.body.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    PanelFrame("Body") {
        HardwareSlider("HEIGHT", body.heightCm, 155f..200f, 45, "${body.heightCm.toInt()} CM") { vm.setBody(body.copy(heightCm = it)) }
        Spacer(Modifier.height(10.dp))
        HardwareSlider("BUILD", body.build, 0f..1f, 20, "%03d".format((body.build * 100).toInt())) { vm.setBody(body.copy(build = it)) }
        Spacer(Modifier.height(10.dp))
        HardwareSlider("SHOULDERS", body.shoulders, 0f..1f, 20, "%03d".format((body.shoulders * 100).toInt())) { vm.setBody(body.copy(shoulders = it)) }
        Spacer(Modifier.height(12.dp))
        MonoText("FINISH · ${if (body.skinTone < 0) "THEME" else BodyProfile.skinNames.getOrElse(body.skinTone) { "" }}")
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val themeFinish = Color(RenderLook.of(settings.style).finish)
            val selTheme = body.skinTone < 0
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(themeFinish)
                    .border(if (selTheme) 2.dp else 1.dp, if (selTheme) c.accent else c.glassBorder, CircleShape)
                    .tactile { vm.setBody(body.copy(skinTone = -1)) },
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.SPARK, Color(0xFF1A1916).copy(alpha = 0.6f), size = 11.dp) }
            BodyProfile.skinTones.take(7).forEachIndexed { i, tone ->
                val sel = i == body.skinTone
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(Color(tone))
                        .border(if (sel) 2.dp else 1.dp, if (sel) c.accent else c.glassBorder, CircleShape)
                        .tactile { vm.setBody(body.copy(skinTone = i)) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Pill("RESET", glyph = Glyph.RESTORE, height = 30.dp) { vm.setBody(BodyProfile(skinTone = body.skinTone)) }
    }
}

@Composable
private fun FitPanel(vm: AppViewModel) {
    val fit by vm.fit.collectAsStateWithLifecycle()
    PanelFrame("Fit & drape") {
        SegmentedToggle(listOf("TUCKED", "UNTUCKED"), if (fit.tucked) 0 else 1, height = 34.dp) { vm.setFit(fit.copy(tucked = it == 0)) }
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(listOf("OVERSIZED", "REGULAR", "SLIM"), when (fit.fitType) { FitType.OVERSIZED -> 0; FitType.REGULAR -> 1; FitType.SLIM -> 2 }, height = 34.dp) {
            vm.setFit(fit.copy(fitType = listOf(FitType.OVERSIZED, FitType.REGULAR, FitType.SLIM)[it]))
        }
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(listOf("ZIPPED", "OPEN"), if (fit.zipped) 0 else 1, height = 34.dp) { vm.setFit(fit.copy(zipped = it == 0)) }
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(listOf("CUFFED", "FULL"), if (fit.cuffed) 0 else 1, height = 34.dp) { vm.setFit(fit.copy(cuffed = it == 0)) }
    }
}

@Composable
private fun SocketsPanel(vm: AppViewModel, onSocket: (Slot, FocusTarget) -> Unit) {
    val c = Cap0.colors
    val equipped by vm.equipped.collectAsStateWithLifecycle()
    val sockets = listOf(
        Triple(Slot.HEAD, "HEAD", FocusTarget.HEAD), Triple(Slot.EYES, "EYES", FocusTarget.HEAD),
        Triple(Slot.NECK, "NECK", FocusTarget.HEAD), Triple(Slot.WRIST, "WRIST", FocusTarget.WRIST),
        Triple(Slot.WAIST, "WAIST", FocusTarget.WAIST), Triple(Slot.FOOTWEAR, "FEET", FocusTarget.FEET),
    )
    PanelFrame("Accessories") {
        sockets.forEach { (slot, label, focus) ->
            val g = equipped[slot]
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tactile { onSocket(slot, focus) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (g != null) c.accent else c.faint))
                Spacer(Modifier.width(8.dp))
                Text(label, color = c.text, style = Cap0.type.mono, modifier = Modifier.width(56.dp))
                Text(g?.name ?: "Empty", color = if (g != null) c.text else c.muted, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (g != null) {
                    Box(Modifier.size(26.dp).clip(CircleShape).tactile { vm.unequip(slot) }, contentAlignment = Alignment.Center) {
                        GlyphIcon(Glyph.CLOSE, c.muted, size = 14.dp)
                    }
                } else GlyphIcon(Glyph.CHEVRON_RIGHT, c.muted, size = 14.dp)
            }
        }
    }
}
