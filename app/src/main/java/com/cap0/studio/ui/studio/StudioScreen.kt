package com.cap0.studio.ui.studio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.data.model.BodyProfile
import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.FitType
import com.cap0.studio.data.model.FocusTarget
import com.cap0.studio.data.model.Slot
import com.cap0.studio.render.StudioController
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.CameraCommand
import com.cap0.studio.ui.Tab
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareSlider
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.PulsingDot
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.Wordmark
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.theme.Cap0

enum class RailPanel { BODY, FIT, SOCKETS }

@Composable
fun StudioHud(vm: AppViewModel, controller: StudioController, onSaveFit: () -> Unit, onLaundry: () -> Unit) {
    val c = Cap0.colors
    val settings by vm.settings.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val washCount by vm.washCount.collectAsStateWithLifecycle()
    val auto by vm.autoRotate.collectAsStateWithLifecycle()
    val fps by controller.fps.collectAsState()
    val tele by controller.telemetry.collectAsState()
    val preset by vm.preset.collectAsStateWithLifecycle()
    val panelReq by vm.panelRequest.collectAsStateWithLifecycle()
    var panel by remember { mutableStateOf<RailPanel?>(null) }
    var railOpen by remember { mutableStateOf(true) }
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
            "hero" -> { vm.camera(CameraCommand(CameraPreset.HERO)); vm.setAutoRotate(true); vm.panelRequest.value = null }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // ---------------------------------------------------------------- top telemetry bar
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Wordmark(height = 20.dp)
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingDot(if (fps >= 50 || fps == 0) c.success else c.accent, dotSize = 5.dp)
                        MonoText("STUDIO // ${if (fps == 0) "--" else fps}FPS", color = c.muted)
                    }
                }
                Spacer(Modifier.weight(1f))
                ThemeMorphButton(settings.darkTheme) { vm.toggleTheme() }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(
                    if (weather.loading && weather.tempC == null) "SYNC…" else weather.tempC?.let { "${it}°C" } ?: "--°C",
                    glyph = if (weather.condition in listOf("CLEAR", "FAIR")) Glyph.SUN else Glyph.CLOUD,
                ) {
                    if (vm.c.weather.hasLocationPermission()) vm.refreshWeather()
                    else locationLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                Pill("WASH: $washCount", glyph = Glyph.WASH, tone = if (washCount > 0) PillTone.WASH else PillTone.GLASS, onClick = onLaundry)
                Pill("360°", glyph = Glyph.ROTATE, selected = auto) { vm.setAutoRotate(!auto) }
                Pill("SAVE FIT", glyph = Glyph.BOOKMARK, tone = PillTone.ACCENT, onClick = onSaveFit)
            }
        }

        // ---------------------------------------------------------------- left quick-control rail
        Row(Modifier.align(Alignment.CenterStart).padding(start = 10.dp).offset(y = (-70).dp), verticalAlignment = Alignment.Top) {
            Column(
                Modifier.glass(RoundedCornerShape(24.dp)).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlyphButton(if (railOpen) Glyph.CHEVRON_LEFT else Glyph.CHEVRON_RIGHT, size = 34.dp) { railOpen = !railOpen; if (!railOpen) panel = null }
                AnimatedVisibility(railOpen) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        RailButton(Glyph.BODY, "BODY", panel == RailPanel.BODY) { panel = if (panel == RailPanel.BODY) null else RailPanel.BODY }
                        RailButton(Glyph.LAYERS, "FIT", panel == RailPanel.FIT) { panel = if (panel == RailPanel.FIT) null else RailPanel.FIT }
                        RailButton(Glyph.SOCKET, "ACC", panel == RailPanel.SOCKETS) { panel = if (panel == RailPanel.SOCKETS) null else RailPanel.SOCKETS }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState = panel,
                transitionSpec = {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                },
                label = "rail",
            ) { p ->
                when (p) {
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

        // ---------------------------------------------------------------- right telemetry column
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).offset(y = (-60).dp),
            horizontalAlignment = Alignment.End,
        ) {
            AzimuthDial(tele.azimuth)
            Spacer(Modifier.height(6.dp))
            MonoText("AZ %05.1f°".format(((tele.azimuth % 360) + 360) % 360), color = c.text)
            MonoText("EL %04.1f°".format(tele.elevation))
            MonoText("D  %.2fM".format(tele.distance))
            Spacer(Modifier.height(4.dp))
            val body by vm.body.collectAsStateWithLifecycle()
            MonoText("H  ${body.heightCm.toInt()}CM")
        }

        // ---------------------------------------------------------------- bottom: presets + drawer
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 76.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedToggle(
                    options = CameraPreset.entries.map { it.label },
                    selected = preset.ordinal,
                    modifier = Modifier.weight(1f),
                    height = 34.dp,
                ) { i ->
                    val p = CameraPreset.entries[i]
                    vm.camera(CameraCommand(p, if (p == CameraPreset.ACCESSORY) FocusTarget.WRIST else FocusTarget.BODY))
                }
            }
            Spacer(Modifier.height(8.dp))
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

private fun AppViewModel.setAutoRotate(on: Boolean) { autoRotate.value = on }

@Composable
private fun RailButton(glyph: Glyph, label: String, active: Boolean, onClick: () -> Unit) {
    val c = Cap0.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphButton(glyph, active = active, size = 40.dp, onClick = onClick)
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (active) c.text else c.muted, style = Cap0.type.monoSmall)
    }
}

@Composable
fun ThemeMorphButton(dark: Boolean, onClick: () -> Unit) {
    val c = Cap0.colors
    val t by animateFloatAsState(if (dark) 1f else 0f, com.cap0.studio.ui.theme.Motion.bouncy, label = "morph")
    Box(Modifier.size(40.dp).glass(CircleShape).tactile(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp).rotate(t * 40f)) {
            val r = size.minDimension * (0.26f + 0.08f * t)
            val center = Offset(size.width / 2, size.height / 2)
            // rays shrink as we morph into the moon
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val inner = r + size.minDimension * 0.1f
                val outer = inner + size.minDimension * 0.14f * (1f - t)
                if (outer > inner + 0.5f) drawLine(c.text, Offset(center.x + inner * Math.cos(a).toFloat(), center.y + inner * Math.sin(a).toFloat()), Offset(center.x + outer * Math.cos(a).toFloat(), center.y + outer * Math.sin(a).toFloat()), 2.2f)
            }
            drawCircle(c.text, r, center)
            // the eclipse disc slides in to carve the crescent
            drawCircle(c.canvas, r * 0.92f, Offset(center.x + r * (1.6f - 0.9f * t), center.y - r * (1.2f - 0.6f * t)))
        }
    }
}

@Composable
private fun AzimuthDial(azimuth: Float) {
    val c = Cap0.colors
    Canvas(Modifier.size(54.dp).glass(CircleShape)) {
        val center = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 - 5.dp.toPx()
        for (i in 0 until 24) {
            val a = Math.toRadians(i * 15.0 - 90)
            val major = i % 6 == 0
            val r2 = r - (if (major) 6.dp else 3.dp).toPx()
            drawLine(if (major) c.text else c.muted.copy(alpha = 0.6f), Offset(center.x + r * Math.cos(a).toFloat(), center.y + r * Math.sin(a).toFloat()),
                Offset(center.x + r2 * Math.cos(a).toFloat(), center.y + r2 * Math.sin(a).toFloat()), 1.dp.toPx())
        }
        val a = Math.toRadians(azimuth - 90.0)
        drawLine(c.accent, center, Offset(center.x + (r - 8.dp.toPx()) * Math.cos(a).toFloat(), center.y + (r - 8.dp.toPx()) * Math.sin(a).toFloat()), 2.dp.toPx())
        drawCircle(c.accent, 2.5.dp.toPx(), center)
        drawCircle(c.glassBorder, r, center, style = Stroke(1f))
    }
}

// ---------------------------------------------------------------------------------- panels
@Composable
private fun PanelFrame(title: String, content: @Composable () -> Unit) {
    val c = Cap0.colors
    Column(Modifier.width(250.dp).glass(RoundedCornerShape(22.dp), strong = true).padding(14.dp)) {
        Text(title, color = c.accent, style = Cap0.type.monoSmall)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun BodyPanel(vm: AppViewModel) {
    val c = Cap0.colors
    val body by vm.body.collectAsStateWithLifecycle()
    PanelFrame("BODY CALIBRATION // BONE NODES") {
        HardwareSlider("HEIGHT", body.heightCm, 155f..200f, 45, "${body.heightCm.toInt()} CM") { vm.setBody(body.copy(heightCm = it)) }
        Spacer(Modifier.height(10.dp))
        HardwareSlider("BUILD / MASS", body.build, 0f..1f, 20, "%03d".format((body.build * 100).toInt())) { vm.setBody(body.copy(build = it)) }
        Spacer(Modifier.height(10.dp))
        HardwareSlider("SHOULDER WIDTH", body.shoulders, 0f..1f, 20, "%03d".format((body.shoulders * 100).toInt())) { vm.setBody(body.copy(shoulders = it)) }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoText("FINISH // ${BodyProfile.skinNames.getOrElse(body.skinTone) { "" }}")
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BodyProfile.skinTones.forEachIndexed { i, tone ->
                val sel = i == body.skinTone
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(Color(tone))
                        .border(if (sel) 2.dp else 1.dp, if (sel) c.accent else c.glassBorder, CircleShape)
                        .tactile { vm.setBody(body.copy(skinTone = i)) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Pill("RESET", glyph = Glyph.RESTORE, height = 30.dp) { vm.setBody(BodyProfile(skinTone = body.skinTone)) }
    }
}

@Composable
private fun FitPanel(vm: AppViewModel) {
    val fit by vm.fit.collectAsStateWithLifecycle()
    PanelFrame("FIT & DRAPE") {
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
    PanelFrame("ACCESSORY SNAP-SOCKETS") {
        sockets.forEach { (slot, label, focus) ->
            val g = equipped[slot]
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tactile { onSocket(slot, focus) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (g != null) c.accent else c.faint))
                Spacer(Modifier.width(8.dp))
                Text(label, color = c.text, style = Cap0.type.mono, modifier = Modifier.width(56.dp))
                Text(g?.name ?: "EMPTY // SNAP", color = if (g != null) c.text else c.muted, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (g != null) {
                    Box(Modifier.size(26.dp).clip(CircleShape).tactile { vm.unequip(slot) }, contentAlignment = Alignment.Center) {
                        GlyphIcon(Glyph.CLOSE, c.muted, size = 14.dp)
                    }
                } else GlyphIcon(Glyph.CHEVRON_RIGHT, c.muted, size = 14.dp)
            }
        }
    }
}

@Suppress("unused")
private val unusedTab = Tab.STUDIO

@Suppress("unused")
@Composable
private fun ScaleHint(visible: Boolean) {
    AnimatedVisibility(visible, enter = scaleIn(), exit = scaleOut()) { Spacer(Modifier.size(1.dp)) }
}
