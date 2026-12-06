package com.cap0.studio.ui.studio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.data.model.BodyProfile
import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.FocusTarget
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.CameraCommand
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareSlider
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.Motion
import com.cap0.studio.vision.ImageIO
import com.cap0.studio.vision.SelfieMatch
import kotlinx.coroutines.launch
import java.io.File

enum class AvatarTab(val label: String) { BODY("Body"), SKIN("Skin"), FACE("Face"), EYES("Eyes"), HAIR("Hair"), BEARD("Beard") }

/** Snapchat-style avatar editor: live 3D on top, categories and pickers below. */
@Composable
fun AvatarEditor(vm: AppViewModel, initial: AvatarTab, onClose: () -> Unit) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val body by vm.body.collectAsStateWithLifecycle()
    var tab by remember(initial) { mutableStateOf(initial) }
    var matching by remember { mutableStateOf(false) }
    val wasRotating = remember { vm.autoRotate.value }

    LaunchedEffect(tab) {
        vm.autoRotate.value = false
        vm.camera(CameraCommand(CameraPreset.ACCESSORY, if (tab == AvatarTab.BODY) FocusTarget.EDITOR_BODY else FocusTarget.PORTRAIT, if (tab == AvatarTab.BODY) 20f else 16f))
    }
    fun close() {
        vm.camera(CameraCommand(CameraPreset.HERO))
        vm.autoRotate.value = wasRotating
        onClose()
    }

    fun runMatch(bmp: Bitmap?) {
        if (bmp == null) return
        matching = true
        scope.launch {
            runCatching { SelfieMatch.analyze(bmp) }
                .onSuccess { r ->
                    var b = vm.body.value.copy(mannequin = false, skinArgb = r.skin)
                    r.hair?.let { b = b.copy(hairArgb = it) }
                    r.eye?.let { b = b.copy(eyeArgb = it) }
                    if (r.beardHint != null && b.beardStyle == "none") b = b.copy(beardStyle = r.beardHint)
                    vm.setBody(b)
                    h.confirm()
                    vm.toast(r.note + (r.beardHint?.let { " · added ${BodyProfile.BEARD_NAMES[it]?.lowercase()}" } ?: ""))
                }
                .onFailure { vm.toast(it.message ?: "Couldn't read that photo") }
            matching = false
        }
    }

    val selfieFile = remember { File(ctx.cacheDir, "selfie/selfie.jpg").apply { parentFile?.mkdirs() } }
    val selfieUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", selfieFile) }
    val camera = rememberLauncherForActivityResult(FrontCameraPicture()) { ok ->
        if (ok) scope.launch { runMatch(runCatching { ImageIO.decodeFile(selfieFile.absolutePath, 1400) }.getOrNull()) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { runMatch(runCatching { decodeUri(ctx, uri) }.getOrNull()) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelH = maxHeight * 0.52f
        // ------------------------------------------------------------------ top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphButton(Glyph.CLOSE, size = 42.dp) { close() }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Your avatar", color = c.text, style = Cap0.type.title)
                MonoText(if (body.mannequin) "MANNEQUIN MODE" else "MAKE IT LOOK LIKE YOU", color = c.muted)
            }
            Pill(if (matching) "READING…" else "SELFIE", glyph = Glyph.CAMERA, tone = PillTone.ACCENT, height = 38.dp) {
                if (!matching) camera.launch(selfieUri)
            }
        }
        // ------------------------------------------------------------------ bottom panel
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(panelH)
                .glass(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), strong = true, elevation = 16.dp)
                .navigationBarsPadding(),
        ) {
            TabRow(tab) { h.tick(); tab = it }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally { it / 4 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 * dir } + fadeOut())
                },
                label = "avatarTab",
                modifier = Modifier.weight(1f),
            ) { t ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp)) {
                    when (t) {
                        AvatarTab.BODY -> BodyTab(vm, body)
                        AvatarTab.SKIN -> SkinTab(vm, body) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        AvatarTab.FACE -> FaceTab(vm, body)
                        AvatarTab.EYES -> EyesTab(vm, body)
                        AvatarTab.HAIR -> HairTab(vm, body)
                        AvatarTab.BEARD -> BeardTab(vm, body)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun TabRow(selected: AvatarTab, onSelect: (AvatarTab) -> Unit) {
    val c = Cap0.colors
    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 38.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.faint))
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AvatarTab.entries.forEach { t ->
            val on = t == selected
            val bg by animateColorAsState(if (on) c.accent else Color.Transparent, label = "tabbg")
            val fg by animateColorAsState(if (on) c.accentInk else c.muted, label = "tabfg")
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(bg)
                    .border(1.dp, if (on) Color.Transparent else c.glassBorder, RoundedCornerShape(18.dp))
                    .tactile { onSelect(t) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(t.label, color = fg, style = Cap0.type.bodyStrong.copy(fontSize = 13.sp)) }
        }
    }
}

// --------------------------------------------------------------------------------- tabs
@Composable
private fun BodyTab(vm: AppViewModel, b: BodyProfile) {
    SegmentedToggle(listOf("ME", "MANNEQUIN"), if (b.mannequin) 1 else 0, height = 36.dp) { vm.setBody(b.copy(mannequin = it == 1)) }
    Spacer(Modifier.height(14.dp))
    HardwareSlider("HEIGHT", b.heightCm, 150f..205f, 55, "${b.heightCm.toInt()} CM") { vm.setBody(b.copy(heightCm = it)) }
    Gap()
    HardwareSlider("WEIGHT", b.weightKg, 45f..140f, 95, "${b.weightKg.toInt()} KG") { vm.setBody(b.copy(weightKg = it)) }
    Gap()
    HardwareSlider("MUSCLE", b.muscle, 0f..1f, 20, pct(b.muscle)) { vm.setBody(b.copy(muscle = it)) }
    Gap()
    HardwareSlider("SHOULDERS", b.shoulders, 0f..1f, 20, pct(b.shoulders)) { vm.setBody(b.copy(shoulders = it)) }
    Gap()
    HardwareSlider("ARM LENGTH", b.armLength, 0f..1f, 20, pct(b.armLength)) { vm.setBody(b.copy(armLength = it)) }
    Gap()
    HardwareSlider("ARM SIZE", b.armSize, 0f..1f, 20, pct(b.armSize)) { vm.setBody(b.copy(armSize = it)) }
    Gap()
    HardwareSlider("HEAD SIZE", b.headSize, 0f..1f, 20, pct(b.headSize)) { vm.setBody(b.copy(headSize = it)) }
    Spacer(Modifier.height(14.dp))
    MonoText("BMI ${"%.1f".format(b.bmi)} · USED ONLY TO SHAPE THE AVATAR", color = Cap0.colors.muted)
}

@Composable
private fun SkinTab(vm: AppViewModel, b: BodyProfile, onPickPhoto: () -> Unit) {
    val c = Cap0.colors
    Section("SKIN TONE")
    SwatchGrid(BodyProfile.SKIN_PALETTE, if (b.mannequin) null else b.skinArgb) { vm.setBody(b.copy(skinArgb = it, mannequin = false)) }
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.faint.copy(alpha = 0.35f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(Glyph.SPARK, c.accent, size = 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Match from a photo", color = c.text, style = Cap0.type.bodyStrong)
            Text("Reads skin, hair and eye colour on your phone. Nothing is uploaded.", color = c.muted, style = Cap0.type.caption)
        }
        Spacer(Modifier.width(8.dp))
        Pill("GALLERY", glyph = Glyph.GALLERY, height = 34.dp) { onPickPhoto() }
    }
}

@Composable
private fun FaceTab(vm: AppViewModel, b: BodyProfile) {
    Section("BROWS")
    HardwareSlider("THICKNESS", b.browThickness, 0f..1f, 20, pct(b.browThickness)) { vm.setBody(b.copy(browThickness = it)) }
    Spacer(Modifier.height(14.dp))
    Section("SHAPE")
    BodyProfile.FACE_SLIDERS.filter { it.first != "eyeSize" }.forEach { (key, label) ->
        HardwareSlider(label.uppercase(), b.faceValue(key), -1f..1f, 20, signed(b.faceValue(key))) { v ->
            vm.setBody(b.copy(face = b.face + (key to v)))
        }
        Gap()
    }
    Spacer(Modifier.height(6.dp))
    Pill("RESET FACE", glyph = Glyph.RESTORE, tone = PillTone.OUTLINE, height = 32.dp) { vm.setBody(b.copy(face = emptyMap(), browThickness = 0.5f)) }
}

@Composable
private fun EyesTab(vm: AppViewModel, b: BodyProfile) {
    Section("EYE COLOUR")
    NamedSwatches(BodyProfile.EYE_PALETTE, b.eyeArgb) { vm.setBody(b.copy(eyeArgb = it)) }
    Spacer(Modifier.height(14.dp))
    HardwareSlider("EYE SIZE", b.faceValue("eyeSize"), -1f..1f, 20, signed(b.faceValue("eyeSize"))) { vm.setBody(b.copy(face = b.face + ("eyeSize" to it))) }
}

@Composable
private fun HairTab(vm: AppViewModel, b: BodyProfile) {
    Section("COLOUR")
    ColorRow(BodyProfile.HAIR_PALETTE, b.hairArgb) { vm.setBody(b.copy(hairArgb = it)) }
    Spacer(Modifier.height(14.dp))
    Section("STYLE")
    StyleGrid(com.cap0.studio.render.AvatarSpec.HAIR_STYLES, "hair", BodyProfile.HAIR_NAMES, b.hairStyle) { vm.setBody(b.copy(hairStyle = it, mannequin = false)) }
}

@Composable
private fun BeardTab(vm: AppViewModel, b: BodyProfile) {
    Section("BEARD")
    StyleGrid(com.cap0.studio.render.AvatarSpec.BEARD_STYLES, "beard", BodyProfile.BEARD_NAMES, b.beardStyle) { vm.setBody(b.copy(beardStyle = it, mannequin = false)) }
    Spacer(Modifier.height(14.dp))
    Section("MOUSTACHE")
    StyleGrid(com.cap0.studio.render.AvatarSpec.MOUSTACHE_STYLES, "moustache", BodyProfile.MOUSTACHE_NAMES, b.moustacheStyle) { vm.setBody(b.copy(moustacheStyle = it, mannequin = false)) }
    Spacer(Modifier.height(14.dp))
    Section("COLOUR")
    SegmentedToggle(listOf("SAME AS HAIR", "CUSTOM"), if (b.beardArgb == 0L) 0 else 1, height = 34.dp) {
        vm.setBody(b.copy(beardArgb = if (it == 0) 0L else b.hairArgb))
    }
    if (b.beardArgb != 0L) {
        Spacer(Modifier.height(10.dp))
        ColorRow(BodyProfile.HAIR_PALETTE, b.beardArgb) { vm.setBody(b.copy(beardArgb = it)) }
    }
}

// --------------------------------------------------------------------------------- pickers
@Composable
private fun Section(text: String) {
    MonoText(text, color = Cap0.colors.muted)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Gap() = Spacer(Modifier.height(10.dp))

private fun pct(v: Float) = "%03d".format((v * 100).toInt())
private fun signed(v: Float) = (if (v >= 0) "+" else "−") + "%02d".format((kotlin.math.abs(v) * 100).toInt())

@Composable
private fun SwatchGrid(colors: List<Long>, selected: Long?, onPick: (Long) -> Unit) {
    val c = Cap0.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { col ->
                    val on = selected == col
                    val ring by animateDpAsState(if (on) 3.dp else 0.dp, label = "ring")
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            .then(if (on) Modifier.border(ring.coerceAtLeast(1.dp), c.accent, CircleShape) else Modifier)
                            .padding(ring + 2.dp).clip(CircleShape)
                            .background(Color(col)).tactile { onPick(col) },
                    )
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun NamedSwatches(colors: List<Pair<String, Long>>, selected: Long, onPick: (Long) -> Unit) {
    val c = Cap0.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (name, col) ->
                    val on = selected == col
                    Column(Modifier.weight(1f).tactile { onPick(col) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).border(if (on) 3.dp else 1.dp, if (on) c.accent else c.glassBorder, CircleShape)
                                .padding(if (on) 5.dp else 3.dp).clip(CircleShape).background(Color(col)),
                            contentAlignment = Alignment.Center,
                        ) { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF0B0B0B))) }
                        Spacer(Modifier.height(4.dp))
                        Text(name, color = if (on) c.text else c.muted, style = Cap0.type.caption.copy(fontSize = 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ColorRow(colors: List<Pair<String, Long>>, selected: Long, onPick: (Long) -> Unit) {
    val c = Cap0.colors
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { (name, col) ->
            val on = selected == col
            val k by animateFloatAsState(if (on) 1f else 0.86f, Motion.bouncy, label = "sw")
            Box(
                Modifier.size(42.dp).graphicsLayer { scaleX = k; scaleY = k }.clip(CircleShape)
                    .border(if (on) 3.dp else 1.dp, if (on) c.accent else c.glassBorder, CircleShape)
                    .padding(if (on) 5.dp else 2.dp).clip(CircleShape).background(Color(col)).tactile { onPick(col) },
            )
        }
    }
}

@Composable
private fun StyleGrid(styles: List<String>, kind: String, names: Map<String, String>, selected: String, onPick: (String) -> Unit) {
    val c = Cap0.colors
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        styles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { st ->
                    val on = st == selected
                    val shape = RoundedCornerShape(c.corner)
                    val res = remember(st) { ctx.resources.getIdentifier("thumb_${kind}_$st", "drawable", ctx.packageName) }
                    val k by animateFloatAsState(if (on) 1f else 0.97f, Motion.bouncy, label = "st")
                    Column(
                        Modifier.weight(1f).graphicsLayer { scaleX = k; scaleY = k }.clip(shape)
                            .background(if (on) c.accent.copy(alpha = 0.14f) else c.faint.copy(alpha = 0.25f))
                            .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.glassBorder, shape)
                            .tactile { onPick(st) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (res != 0) Image(painterResource(res), contentDescription = names[st] ?: st, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                        else Box(Modifier.fillMaxWidth().aspectRatio(1f))
                        Text(names[st] ?: st, color = if (on) c.text else c.muted, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// --------------------------------------------------------------------------------- camera + photos
/** a TakePicture contract that asks the camera app to open on the front lens */
private class FrontCameraPicture : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        putExtra("android.intent.extras.CAMERA_FACING", 1)
        putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
        putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

private fun decodeUri(ctx: Context, uri: Uri): Bitmap? {
    val tmp = File(ctx.cacheDir, "selfie/picked.jpg").apply { parentFile?.mkdirs() }
    ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: return null
    return ImageIO.decodeFile(tmp.absolutePath, 1400)
}
