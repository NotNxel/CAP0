package com.cap0.studio.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.CategoryGroup
import com.cap0.studio.data.model.ItemSource
import com.cap0.studio.data.model.Slot
import com.cap0.studio.render.OrbitCamera
import com.cap0.studio.render.SceneSpec
import com.cap0.studio.render.StudioController
import com.cap0.studio.render.StudioViewport
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.ScanMode
import com.cap0.studio.ui.ScanStep
import com.cap0.studio.ui.ScannerViewModel
import com.cap0.studio.ui.components.Badge
import com.cap0.studio.ui.components.Cap0TextField
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.SwatchStrip
import com.cap0.studio.ui.components.drawGarmentSilhouette
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.themeProgress
import kotlinx.coroutines.launch

@Composable
fun ScannerScreen(app: AppViewModel, vm: ScannerViewModel, active: Boolean) {
    val c = Cap0.colors
    val context = LocalContext.current
    val s by vm.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.onGalleryPicked(it) } }
    LaunchedEffect(active) { if (active && !granted) permLauncher.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize().background(c.canvas)) {
        AnimatedContent(
            targetState = when (s.step) { ScanStep.FRONT, ScanStep.BACK -> 0; ScanStep.PROCESSING -> 1; ScanStep.REVIEW -> 2 },
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
            label = "scan",
        ) { phase ->
            when (phase) {
                0 -> CapturePhase(vm, granted && active, onGrant = { permLauncher.launch(Manifest.permission.CAMERA) },
                    onGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                1 -> ProcessingPhase(s.raw, s.processingSide)
                else -> ReviewPhase(app, vm, onCaptureBack = { vm.captureBackNow() })
            }
        }
    }
}

// ------------------------------------------------------------------------------------- capture
@Composable
private fun CapturePhase(vm: ScannerViewModel, cameraOn: Boolean, onGrant: () -> Unit, onGallery: () -> Unit) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val s by vm.state.collectAsStateWithLifecycle()
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val context = LocalContext.current
    val flash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (cameraOn) CameraPreview(imageCapture, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(32.dp).glass(RoundedCornerShape(24.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.CAMERA, c.text, size = 34.dp)
                Spacer(Modifier.height(10.dp))
                Text("CAMERA ACCESS NEEDED", color = c.text, style = Cap0.type.title)
                Spacer(Modifier.height(6.dp))
                MonoText("GRANT ACCESS — OR IMPORT A PHOTO FROM YOUR GALLERY", maxLines = 2)
                Spacer(Modifier.height(14.dp))
                HardwareButton("GRANT CAMERA", glyph = Glyph.CAMERA, onClick = onGrant)
            }
        }
        // guide frame
        GuideFrame(s.category, s.step == ScanStep.BACK, Modifier.fillMaxSize().padding(horizontal = 38.dp, vertical = 190.dp))

        // top controls
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("02 //", color = c.accent, style = Cap0.type.mono)
                Spacer(Modifier.width(6.dp))
                Text("SCANNER", color = c.text, style = Cap0.type.title)
                Spacer(Modifier.weight(1f))
                Badge(if (s.mode == ScanMode.GARMENT && s.category.twoAngleScan) "2-ANGLE" else "1-ANGLE", c.highlight)
            }
            Spacer(Modifier.height(8.dp))
            SegmentedToggle(listOf("GARMENT // FRONT+BACK", "ACCESSORY"), if (s.mode == ScanMode.GARMENT) 0 else 1, height = 36.dp) {
                vm.setMode(if (it == 0) ScanMode.GARMENT else ScanMode.ACCESSORY)
            }
            Spacer(Modifier.height(8.dp))
            val cats = Category.entries.filter { if (s.mode == ScanMode.GARMENT) it.group != CategoryGroup.ACCESSORIES && it.group != CategoryGroup.FOOTWEAR else it.group == CategoryGroup.ACCESSORIES || it.group == CategoryGroup.FOOTWEAR }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cats.forEach { cat -> Pill(cat.label, selected = cat == s.category, height = 30.dp) { vm.setCategory(cat) } }
            }
            Spacer(Modifier.height(10.dp))
            if (s.mode == ScanMode.GARMENT && s.category.twoAngleScan) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StepChip("STEP 1 // FRONT", s.step == ScanStep.FRONT, done = s.front != null, Modifier.weight(1f))
                    StepChip("STEP 2 // BACK", s.step == ScanStep.BACK, done = s.back != null, Modifier.weight(1f))
                }
            }
        }

        // bottom controls
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 92.dp, start = 28.dp, end = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphButton(Glyph.GALLERY, size = 50.dp, onClick = onGallery)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(82.dp).clip(CircleShape).border(3.dp, c.accent, CircleShape).padding(7.dp).clip(CircleShape)
                    .background(if (cameraOn && !busy) c.pill else c.faint)
                    .tactile(enabled = cameraOn && !busy) {
                        busy = true
                        h.confirm()
                        scope.launch { flash.snapTo(0.9f); flash.animateTo(0f, tween(380)) }
                        imageCapture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bmp = image.toBitmap().rotate(image.imageInfo.rotationDegrees)
                                image.close()
                                busy = false
                                vm.onCaptured(bmp)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                busy = false
                            }
                        })
                    },
                contentAlignment = Alignment.Center,
            ) {
                MonoText(if (s.step == ScanStep.BACK) "BACK" else "FRONT", color = c.pillInk)
            }
            Spacer(Modifier.weight(1f))
            if (s.step == ScanStep.BACK) GlyphButton(Glyph.CHEVRON_RIGHT, size = 50.dp) { vm.skipBack() }
            else Spacer(Modifier.size(50.dp))
        }
        if (s.step == ScanStep.BACK) {
            MonoText("SKIP BACK →", color = c.muted, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 74.dp, end = 26.dp))
        }
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
    }
}

private fun Bitmap.rotate(deg: Int): Bitmap {
    if (deg == 0) return this
    val m = Matrix().apply { postRotate(deg.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, m, true)
}

@Composable
private fun StepChip(label: String, active: Boolean, done: Boolean, modifier: Modifier) {
    val c = Cap0.colors
    Row(
        modifier.height(30.dp).clip(RoundedCornerShape(10.dp))
            .background(if (active) c.accent.copy(alpha = 0.18f) else c.glass)
            .border(1.dp, if (active) c.accent else c.glassBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) GlyphIcon(Glyph.CHECK, c.success, size = 14.dp) else Box(Modifier.size(7.dp).clip(CircleShape).background(if (active) c.accent else c.faint))
        Spacer(Modifier.width(6.dp))
        MonoText(label, color = if (active) c.text else c.muted)
    }
}

@Composable
fun CameraPreview(imageCapture: ImageCapture, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            runCatching {
                val p = future.get()
                provider = p
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { provider?.unbindAll() } }
    }
    AndroidView({ previewView }, modifier)
}

@Composable
private fun GuideFrame(category: Category, back: Boolean, modifier: Modifier) {
    val c = Cap0.colors
    val t = rememberInfiniteTransition(label = "guide")
    val pulse by t.animateFloat(0.45f, 0.9f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "p")
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val l = 26.dp.toPx(); val st = 2.5.dp.toPx()
            val w = size.width; val h = size.height
            val col = c.accent.copy(alpha = pulse)
            for ((x, y, dx, dy) in listOf(Quad(0f, 0f, 1f, 1f), Quad(w, 0f, -1f, 1f), Quad(0f, h, 1f, -1f), Quad(w, h, -1f, -1f))) {
                drawLine(col, Offset(x, y), Offset(x + dx * l, y), st)
                drawLine(col, Offset(x, y), Offset(x, y + dy * l), st)
            }
            drawLine(Color.White.copy(alpha = 0.25f), Offset(w / 2, h / 2 - 12.dp.toPx()), Offset(w / 2, h / 2 + 12.dp.toPx()), 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.25f), Offset(w / 2 - 12.dp.toPx(), h / 2), Offset(w / 2 + 12.dp.toPx(), h / 2), 1.dp.toPx())
            // dashed silhouette guide
            val ghost = com.cap0.studio.data.db.GarmentEntity(name = "", category = category, primaryHex = "#FFFFFF")
            val inset = size.minDimension * 0.08f
            drawContext.canvas.save()
            drawContext.transform.translate(inset, inset)
            drawContext.transform.scale(1f, 1f, Offset.Zero)
            drawGuide(ghost, Size(w - inset * 2, h - inset * 2), c.text.copy(alpha = 0.16f))
            drawContext.canvas.restore()
        }
        MonoText(
            if (back) "ALIGN BACK // FLIP GARMENT, KEEP COLLAR UP" else "ALIGN FRONT // COLLAR TO TOP GUIDE · FLAT LAY",
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
        )
    }
}

private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

private fun DrawScope.drawGuide(ghost: com.cap0.studio.data.db.GarmentEntity, area: Size, color: Color) {
    val scale = minOf(area.width, area.height) / size.minDimension
    drawContext.transform.translate((area.width - size.minDimension * scale) / 2, (area.height - size.minDimension * scale) / 2)
    drawContext.transform.scale(scale, scale, Offset.Zero)
    drawGarmentSilhouette(ghost, color)
}

// ------------------------------------------------------------------------------------- processing
@Composable
private fun ProcessingPhase(raw: Bitmap?, side: String) {
    val c = Cap0.colors
    val t = rememberInfiniteTransition(label = "laser")
    val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "y")
    Box(Modifier.fillMaxSize().background(c.canvas), contentAlignment = Alignment.Center) {
        if (raw != null) {
            Image(raw.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(26.dp))
        }
        Canvas(Modifier.fillMaxSize().padding(26.dp)) {
            val ly = size.height * y
            drawRect(c.canvas.copy(alpha = 0.55f), Offset(0f, 0f), Size(size.width, ly))
            val grid = 22.dp.toPx()
            var gx = 0f
            while (gx < size.width) { drawLine(c.accent.copy(alpha = 0.07f), Offset(gx, 0f), Offset(gx, ly), 1f); gx += grid }
            var gy = 0f
            while (gy < ly) { drawLine(c.accent.copy(alpha = 0.07f), Offset(0f, gy), Offset(size.width, gy), 1f); gy += grid }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.accent.copy(alpha = 0.45f)), startY = ly - 60.dp.toPx(), endY = ly), Offset(0f, ly - 60.dp.toPx()), Size(size.width, 60.dp.toPx()))
            drawLine(c.accent, Offset(0f, ly), Offset(size.width, ly), 2.5.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, ly), Offset(size.width, ly), 0.8.dp.toPx())
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp).glass(RoundedCornerShape(16.dp)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MonoText("SEGMENTING $side // ML KIT SUBJECT SEGMENTATION", color = c.text)
            MonoText("ON-DEVICE · OFFLINE · BACKGROUND → ALPHA", color = c.muted)
        }
    }
}

// ------------------------------------------------------------------------------------- review
@Composable
private fun ReviewPhase(app: AppViewModel, vm: ScannerViewModel, onCaptureBack: () -> Unit) {
    val c = Cap0.colors
    val s by vm.state.collectAsStateWithLifecycle()
    val atlas by vm.atlas.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val body by app.body.collectAsStateWithLifecycle()
    val fit by app.fit.collectAsStateWithLifecycle()
    val preview = remember { StudioController().apply { shiftY = 0f } }
    val themeT = themeProgress(settings.darkTheme)
    preview.themeDark = themeT
    val slot = s.category.slot
    LaunchedEffect(slot) {
        preview.setAutoRotate(true)
        preview.camera.snapTo(previewPose(slot))
    }
    LaunchedEffect(atlas, s, body) {
        preview.update(SceneSpec(body = body, equipped = mapOf(slot to vm.draftGarment(s)), fit = fit.copy(zipped = false), overrideAtlas = atlas, overrideSlot = slot))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp).padding(bottom = 110.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("UV ALIGNMENT", color = c.text, style = Cap0.type.title)
            Spacer(Modifier.width(8.dp))
            Badge(s.category.label, c.highlight)
            Spacer(Modifier.weight(1f))
            s.front?.let { MonoText("${if (it.method.startsWith("ML")) "ML KIT" else "FALLBACK"} ${it.millis}MS", color = c.muted) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(300.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1.15f).fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Brush.radialGradient(listOf(c.canvasGlow, c.canvas)))) {
                StudioViewport(preview, active = true, modifier = Modifier.fillMaxSize(), showPlatform = false)
                MonoText("LIVE 3D // ${slot.label}", color = c.muted, modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
            }
            Column(Modifier.weight(0.85f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CutoutTile("FRONT", s.front?.bitmap, Modifier.weight(1f), selected = !s.editingBack) { vm.edit { it.copy(editingBack = false) } }
                if (s.back != null) CutoutTile("BACK", s.back?.bitmap, Modifier.weight(1f), selected = s.editingBack) { vm.edit { it.copy(editingBack = true) } }
                else Box(Modifier.weight(1f).fillMaxWidth().glass(RoundedCornerShape(18.dp)).tactile(onClick = onCaptureBack), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(Glyph.FLIP, c.text, size = 22.dp)
                        Spacer(Modifier.height(4.dp))
                        MonoText("ADD BACK", color = c.text)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        AlignEditor(
            atlas = atlas,
            back = s.editingBack,
            category = s.category,
            onTransform = { pan, zoom, w ->
                vm.edit { st ->
                    if (st.editingBack) st.copy(backScale = (st.backScale * zoom).coerceIn(0.4f, 2.5f), backX = (st.backX + pan.x / w).coerceIn(-0.6f, 0.6f), backY = (st.backY + pan.y / w).coerceIn(-0.6f, 0.6f))
                    else st.copy(frontScale = (st.frontScale * zoom).coerceIn(0.4f, 2.5f), frontX = (st.frontX + pan.x / w).coerceIn(-0.6f, 0.6f), frontY = (st.frontY + pan.y / w).coerceIn(-0.6f, 0.6f))
                }
            },
            onReset = { vm.edit { st -> if (st.editingBack) st.copy(backScale = 1f, backX = 0f, backY = 0f) else st.copy(frontScale = 1f, frontX = 0f, frontY = 0f) } },
        )
        Spacer(Modifier.height(12.dp))
        s.swatches?.let { SwatchStrip(it.all) }
        Spacer(Modifier.height(12.dp))
        Cap0TextField(s.name, { v -> vm.edit { it.copy(name = v) } }, "NAME")
        Spacer(Modifier.height(8.dp))
        Cap0TextField(s.brand, { v -> vm.edit { it.copy(brand = v) } }, "BRAND (OPTIONAL)")
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(listOf("MY CLOSET", "WISHLIST"), if (s.destination == ItemSource.OWNED) 0 else 1, height = 36.dp) {
            vm.edit { st -> st.copy(destination = if (it == 0) ItemSource.OWNED else ItemSource.WISHLIST) }
        }
        if (s.destination == ItemSource.WISHLIST) {
            Spacer(Modifier.height(8.dp))
            Cap0TextField(s.price, { v -> vm.edit { it.copy(price = v.filter { ch -> ch.isDigit() }.take(7)) } }, "PRICE ₹", mono = true, keyboardType = KeyboardType.Number)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Category.entries.forEach { cat -> Pill(cat.label, selected = cat == s.category, height = 28.dp) { vm.setCategory(cat) } }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HardwareButton("RETAKE", glyph = Glyph.CAMERA, primary = false, modifier = Modifier.weight(0.8f)) { vm.retake() }
            HardwareButton("SAVE", glyph = Glyph.CHECK, primary = false, enabled = !s.saving, modifier = Modifier.weight(0.8f)) { vm.save(tryOn = false) }
            HardwareButton("SAVE + TRY ON", glyph = Glyph.STUDIO, enabled = !s.saving, modifier = Modifier.weight(1.3f)) { vm.save(tryOn = true) }
        }
    }
}

private fun previewPose(slot: Slot): OrbitCamera.Pose = when (slot) {
    Slot.TOP, Slot.OUTER -> OrbitCamera.Pose(18f, 6f, 2.25f, 0f, 1.18f, 0f)
    Slot.BOTTOM -> OrbitCamera.Pose(18f, 6f, 2.6f, 0f, 0.62f, 0f)
    Slot.FOOTWEAR -> OrbitCamera.Pose(60f, 14f, 1.05f, 0.05f, 0.1f, 0.05f)
    Slot.HEAD, Slot.EYES -> OrbitCamera.Pose(22f, 4f, 0.95f, 0f, 1.66f, 0.02f)
    Slot.NECK -> OrbitCamera.Pose(12f, 6f, 1.0f, 0f, 1.44f, 0.02f)
    Slot.WRIST -> OrbitCamera.Pose(70f, 4f, 0.8f, 0.32f, 0.96f, 0f)
    Slot.WAIST -> OrbitCamera.Pose(20f, 4f, 1.3f, 0f, 1.0f, 0f)
}

@Composable
private fun CutoutTile(label: String, bmp: Bitmap?, modifier: Modifier, selected: Boolean, onClick: () -> Unit) {
    val c = Cap0.colors
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).then(if (selected) Modifier.border(1.5.dp, c.accent, RoundedCornerShape(18.dp)) else Modifier.border(1.dp, c.glassBorder, RoundedCornerShape(18.dp)))
            .tactile(onClick = onClick),
    ) {
        Checkerboard(Modifier.fillMaxSize())
        if (bmp != null) Image(bmp.asImageBitmap(), label, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
        MonoText(label, color = c.text, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}

@Composable
fun Checkerboard(modifier: Modifier) {
    val c = Cap0.colors
    Canvas(modifier) {
        val s = 10.dp.toPx()
        drawRect(c.canvas)
        var y = 0; var yy = 0f
        while (yy < size.height) {
            var x = 0; var xx = 0f
            while (xx < size.width) {
                if ((x + y) % 2 == 0) drawRect(c.faint.copy(alpha = 0.5f), Offset(xx, yy), Size(s, s))
                xx += s; x++
            }
            yy += s; y++
        }
    }
}

@Composable
private fun AlignEditor(atlas: Bitmap?, back: Boolean, category: Category, onTransform: (Offset, Float, Float) -> Unit, onReset: () -> Unit) {
    val c = Cap0.colors
    val img = remember(atlas) { atlas?.asImageBitmap() }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoText("UV ATLAS // ${if (back) "BACK (U .5-1)" else "FRONT (U 0-.5)"}", color = c.text)
            Spacer(Modifier.weight(1f))
            Pill("RESET", glyph = Glyph.RESTORE, height = 28.dp, onClick = onReset)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                .pointerInput(back) {
                    detectTransformGestures { _, pan, zoom, _ -> onTransform(pan, zoom, size.width.toFloat()) }
                },
        ) {
            Checkerboard(Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                if (img != null) {
                    drawImage(img, srcOffset = IntOffset(if (back) 512 else 0, 0), srcSize = IntSize(512, 512), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                }
                val ghost = com.cap0.studio.data.db.GarmentEntity(name = "", category = category, primaryHex = "#000000")
                drawContext.canvas.save()
                drawGarmentSilhouette(ghost, c.highlight.copy(alpha = 0.0f))
                drawContext.canvas.restore()
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                drawLine(c.accent.copy(alpha = 0.6f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx(), pathEffect = dash)
                drawLine(c.accent.copy(alpha = 0.35f), Offset(0f, size.height * 0.08f), Offset(size.width, size.height * 0.08f), 1.dp.toPx(), pathEffect = dash)
                drawRect(c.glassBorder, style = Stroke(1.dp.toPx()))
            }
            MonoText("PINCH · DRAG TO ALIGN COLLAR / HEM / PRINT", color = c.text, modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp))
        }
    }
}
