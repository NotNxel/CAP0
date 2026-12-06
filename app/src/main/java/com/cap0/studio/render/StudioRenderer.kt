package com.cap0.studio.render

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.view.Choreographer
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import android.view.TextureView
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.BodyProfile
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.CategoryGroup
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.FitType
import com.cap0.studio.data.model.Slot
import com.cap0.studio.domain.ColorMath
import com.cap0.studio.vision.ImageIO
import com.cap0.studio.vision.UvCompositor
import com.google.android.filament.Camera
import com.google.android.filament.Colors
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.exp
import kotlin.math.sin

/** What the avatar should wear right now. */
data class SceneSpec(
    val body: BodyProfile = BodyProfile(),
    val equipped: Map<Slot, GarmentEntity> = emptyMap(),
    val fit: FitState = FitState(),
    /** live texture override (scanner UV alignment preview) */
    val overrideAtlas: Bitmap? = null,
    val overrideSlot: Slot? = null,
)

/**
 * Filament PBR renderer for the CAP0 fitting room: transparent TextureView over the Compose studio
 * gradient, procedural studio IBL, key/rim lighting with soft shadows, gltfio ubershader
 * materials and runtime albedo texture swapping on the garment shells.
 */
class StudioRenderer(
    private val context: Context,
    private val target: android.view.View,
    private val controller: StudioController,
    private val showPlatform: Boolean = true,
) : Choreographer.FrameCallback {
    private val textureView: TextureView? = target as? TextureView
    private val surfaceView: SurfaceView? = target as? SurfaceView

    private val engine: Engine = Engine.create()
    private var renderer: Renderer = engine.createRenderer()
    private lateinit var clearOptions: Renderer.ClearOptions
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null
    private val choreographer = Choreographer.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val materialProvider = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private var asset: FilamentAsset? = null
    private val nodes = HashMap<String, Int>()
    private val inScene = HashSet<String>()

    private val sun = EntityManager.get().create()
    private val rim = EntityManager.get().create()
    private val reflections: Texture
    private var ibl: IndirectLight
    private val colorGrading: ColorGrading

    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)
        .apply { setAnisotropy(8f) }
    private val repeatSampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        .apply { setAnisotropy(8f) }

    // avatar head textures (face albedo, iris, hair strands), composed off the render thread
    private var faceTex: Texture? = null
    private var faceKey: FaceTexture.Params? = null
    private var faceWanted: FaceTexture.Params? = null
    private var irisTex: Texture? = null
    private var irisKey: Int? = null
    private var irisWanted: Int? = null
    private val strandTex = HashMap<Boolean, Texture>()
    private var headJob: kotlinx.coroutines.Job? = null
    private val textures = HashMap<String, Texture>()
    private val pendingTextures = HashMap<String, Job>()
    private var overrideTexture: Texture? = null
    private var overrideBitmapRef: Bitmap? = null

    private var running = false
    private var destroyed = false
    private var lastFrame = 0L
    private var fpsFrames = 0
    private var fpsWindow = 0L
    private var lastLook: RenderLook? = null
    private var appliedVersion = -1L
    private var lastTelemetry = 0L
    private var width = 1
    private var height = 1

    var pose: AvatarRig.Pose = AvatarRig.pose(BodyProfile())
        private set

    /** 3 = MSAA4 + SSAO + bloom + soft shadows ... 0 = lite (emulator / struggling GPU). */
    private var quality = 3
    private var slowSeconds = 0
    private val emulator = isEmulator()

    private fun isEmulator(): Boolean {
        val f = android.os.Build.FINGERPRINT.lowercase()
        val h = android.os.Build.HARDWARE.lowercase()
        return f.contains("generic") || f.contains("emulator") || f.contains("sdk_gphone") || h.contains("ranchu") || h.contains("goldfish")
    }

    private fun applyQuality(q: Int) {
        view.setMultiSampleAntiAliasingOptions(View.MultiSampleAntiAliasingOptions().apply { enabled = q >= 2; sampleCount = 4 })
        view.setAntiAliasing(if (q >= 2) View.AntiAliasing.NONE else View.AntiAliasing.FXAA)
        view.setAmbientOcclusionOptions(View.AmbientOcclusionOptions().apply {
            enabled = q >= 3; radius = 0.18f; intensity = 0.85f; power = 1.2f
            quality = View.QualityLevel.MEDIUM; upsampling = View.QualityLevel.MEDIUM
        })
        view.setBloomOptions(View.BloomOptions().apply { enabled = q >= 2; strength = 0.035f; threshold = true })
        view.setShadowType(if (q >= 2) View.ShadowType.DPCF else View.ShadowType.PCF)
        // dynamic resolution only as a last resort on real GPUs (emulator GL translators can't cope)
        view.setDynamicResolutionOptions(View.DynamicResolutionOptions().apply {
            enabled = q == 0 && !emulator
            minScale = 0.6f
            maxScale = 1.0f
        })
        controller.qualityTier.value = q
    }

    init {
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                target.display?.let { displayHelper.attach(renderer, it) }
                Log.i(TAG, "swapchain created flags=${uiHelper.swapChainFlags} target=${target.javaClass.simpleName}")
            }

            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                    swapChain = null
                }
            }

            override fun onResized(width: Int, height: Int) {
                this@StudioRenderer.width = width.coerceAtLeast(1)
                this@StudioRenderer.height = height.coerceAtLeast(1)
                view.setViewport(Viewport(0, 0, width, height))
                updateProjection()
            }
        }
        val opaque = controller.opaqueMode.value || surfaceView != null
        uiHelper.isOpaque = opaque
        if (surfaceView != null) uiHelper.attachTo(surfaceView) else uiHelper.attachTo(textureView!!)

        view.setScene(scene)
        view.setCamera(camera)
        view.setBlendMode(if (opaque) View.BlendMode.OPAQUE else View.BlendMode.TRANSLUCENT)
        clearOptions = Renderer.ClearOptions().apply {
            clear = true
            clearColor = if (opaque) controller.clearColor else floatArrayOf(0f, 0f, 0f, 0f)
        }
        renderer.setClearOptions(clearOptions)
        Log.i(TAG, "renderer created opaque=$opaque")
        view.setRenderQuality(View.RenderQuality().apply { hdrColorBuffer = View.QualityLevel.HIGH })
        view.setSoftShadowOptions(View.SoftShadowOptions().apply { penumbraScale = 2.2f; penumbraRatioScale = 1.4f })
        quality = if (emulator) 0 else 3
        applyQuality(quality)
        colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.PBRNeutralToneMapper()).build(engine)
        view.setColorGrading(colorGrading)
        camera.setExposure(16f, 1f / 125f, 100f)

        reflections = StudioEnvironment.buildReflections(engine, 64)
        ibl = StudioEnvironment.build(engine, reflections, 0.5f, 26_000f)
        scene.setIndirectLight(ibl)

        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.97f, 0.93f)
            .intensity(56_000f)
            .direction(0.5f, -1.0f, -0.62f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                shadowFar = 9f
                constantBias = 0.0012f
                normalBias = 1.2f
                stable = true
            })
            .build(engine, sun)
        scene.addEntity(sun)

        LightManager.Builder(LightManager.Type.FOCUSED_SPOT)
            .color(1.0f, 0.82f, 0.72f)
            .intensity(90_000f)
            .position(-1.4f, 2.5f, -2.2f)
            .direction(1.4f, -1.4f, 2.2f)
            .spotLightCone(0.25f, 0.55f)
            .falloff(9f)
            .castShadows(false)
            .build(engine, rim)
        scene.addEntity(rim)

        loadAvatar()
    }

    private fun updateProjection() {
        val aspect = width.toDouble() / height
        val fov = if (aspect < 1.0) 27.0 else 22.0
        camera.setProjection(fov, aspect, 0.05, 40.0, Camera.Fov.VERTICAL)
        camera.setShift(0.0, controller.shiftY.toDouble())
    }

    private fun loadAvatar() {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.assets.open(AvatarSpec.ASSET).use { it.readBytes() }
            }
            if (destroyed) return@launch
            val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            buffer.put(bytes)
            buffer.rewind()
            val a = assetLoader.createAsset(buffer)
            if (a == null) {
                Log.e(TAG, "createAsset failed")
                return@launch
            }
            resourceLoader.loadResources(a)
            a.releaseSourceData()
            asset = a
            val rm = engine.renderableManager
            for (name in AvatarSpec.NODE_PART.keys) {
                val e = a.getFirstEntityByName(name)
                if (e != 0) {
                    nodes[name] = e
                    if (rm.hasComponent(e)) {
                        val ri = rm.getInstance(e)
                        val isPlatform = name.startsWith("platform")
                        rm.setCastShadows(ri, !isPlatform)
                        rm.setReceiveShadows(ri, true)
                        rm.setScreenSpaceContactShadows(ri, !isPlatform)
                    }
                }
            }
            appliedVersion = -1
            lastLook = null // platform + finish colours need the freshly loaded materials
            if (!controller.introPlayed) { controller.introPlayed = true; controller.intro() }
            controller.loaded.value = true
            Log.i(TAG, "avatar loaded: ${nodes.size} nodes")
        }
    }

    fun setActive(active: Boolean) {
        if (destroyed) return
        if (active && !running) {
            running = true
            lastFrame = 0L
            choreographer.postFrameCallback(this)
        } else if (!active && running) {
            running = false
            choreographer.removeFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running || destroyed) return
        choreographer.postFrameCallback(this)
        val dt = if (lastFrame == 0L) 0.016f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, 0.1f)
        lastFrame = frameTimeNanos

        val cam = controller.camera
        cam.bodyScale = pose.scale
        controller.consumeCommands(frameTimeNanos, pose)
        cam.update(frameTimeNanos, dt)
        val eye = cam.eye()
        val p = cam.current
        camera.lookAt(eye[0].toDouble(), eye[1].toDouble(), eye[2].toDouble(), p.tx.toDouble(), p.ty.toDouble(), p.tz.toDouble(), 0.0, 1.0, 0.0)
        if (controller.shiftDirty) {
            controller.shiftDirty = false
            updateProjection()
        }

        val look = controller.look
        if (look !== lastLook) applyTheme(look)
        if (controller.postProcessing != lastPost) {
            lastPost = controller.postProcessing
            view.setPostProcessingEnabled(lastPost)
            Log.i(TAG, "post-processing -> $lastPost")
        }

        if (asset != null && controller.specVersion != appliedVersion) {
            appliedVersion = controller.specVersion
            applySpec(controller.spec, frameTimeNanos)
        } else if (asset != null && controller.hasActivePulse(frameTimeNanos)) {
            applyTransforms(controller.spec, frameTimeNanos)
        }

        val sc = swapChain
        if (sc != null && uiHelper.isReadyToRender) {
            if (renderer.beginFrame(sc, frameTimeNanos)) {
                renderer.render(view)
                renderer.endFrame()
                rendered++
                skippedInRow = 0
                if (rendered == 1L) Log.i(TAG, "first frame presented")
            } else {
                skipped++
                // Frame-pacing watchdog: a GPU/driver whose fences never signal would otherwise
                // freeze the studio forever (seen on emulator GL translators). Recycle the renderer.
                if (++skippedInRow >= 24) {
                    skippedInRow = 0
                    recycleRenderer()
                }
            }
        }

        fpsFrames++
        if (fpsWindow == 0L) fpsWindow = frameTimeNanos
        if (frameTimeNanos - fpsWindow >= 1_000_000_000L) {
            val fps = (fpsFrames * 1e9 / (frameTimeNanos - fpsWindow)).toInt()
            controller.fps.value = fps
            if (++statSeconds % 5 == 1) {
                val e = cam.eye()
                Log.i(TAG, "stats fps=$fps rendered=$rendered skipped=$skipped recycles=$recycles q=$quality scene=${inScene.size} size=${width}x$height swap=${swapChain != null} ready=${uiHelper.isReadyToRender} eye=${e.joinToString { "%.2f".format(it) }}")
            }
            fpsFrames = 0
            fpsWindow = frameTimeNanos
            // adaptive quality: step down after 3 consecutive slow seconds (never oscillates back up)
            val targetFps = (target.display?.refreshRate ?: 60f).coerceAtMost(120f)
            if (asset != null && fps < targetFps * 0.72f && quality > 0) {
                if (++slowSeconds >= 3) {
                    quality--
                    applyQuality(quality)
                    slowSeconds = 0
                    Log.i(TAG, "adaptive quality -> $quality at ${fps}fps")
                }
            } else slowSeconds = 0
        }
        if (frameTimeNanos - lastTelemetry > 60_000_000L) {
            lastTelemetry = frameTimeNanos
            controller.telemetry.value = CameraTelemetry(p.azimuth, p.elevation, p.distance)
        }
    }

    private fun applyTheme(look: RenderLook) {
        lastLook = look
        val lm = engine.lightManager
        val si = lm.getInstance(sun)
        lm.setIntensity(si, look.sunIntensity)
        lm.setColor(si, look.sunRgb[0], look.sunRgb[1], look.sunRgb[2])
        val ri = lm.getInstance(rim)
        lm.setIntensity(ri, look.rimIntensity)
        lm.setColor(ri, look.rimRgb[0], look.rimRgb[1], look.rimRgb[2])
        ibl.setIntensity(look.iblIntensity)
        setFactor("platform_base", look.platformBase)
        setFactor("platform_ticks", look.platformTicks)
        setFactor("platform_tick_zero", look.accent)
        // re-apply the scene so a theme-following mannequin picks up the new finish
        appliedVersion = -1
    }

    private fun materialFor(name: String) = nodes[name]?.let { e ->
        val rm = engine.renderableManager
        if (!rm.hasComponent(e)) null else rm.getMaterialInstanceAt(rm.getInstance(e), 0)
    }

    private fun setFactor(name: String, argb: Int, alpha: Float = 1f) {
        val mi = materialFor(name) ?: return
        mi.setParameter("baseColorFactor", Colors.RgbaType.SRGB,
            ColorMath.r(argb) / 255f, ColorMath.g(argb) / 255f, ColorMath.b(argb) / 255f, alpha)
    }

    private fun setTexture(name: String, tex: Texture) {
        val mi = materialFor(name) ?: return
        mi.setParameter("baseColorMap", tex, sampler)
        mi.setParameter("baseColorFactor", Colors.RgbaType.SRGB, 1f, 1f, 1f, 1f)
    }

    private fun setRoughness(name: String, r: Float) {
        materialFor(name)?.setParameter("roughnessFactor", r)
    }

    // ---------------------------------------------------------------------------------------
    // scene composition
    // ---------------------------------------------------------------------------------------
    private fun nodesFor(slot: Slot, g: GarmentEntity, spec: SceneSpec): List<String> {
        val outer = spec.equipped[Slot.OUTER]
        val outerClosed = outer != null && spec.fit.zipped
        val cat = g.category
        return when (slot) {
            Slot.TOP -> if (cat == Category.CREWNECK) buildList {
                val over = spec.fit.fitType == FitType.OVERSIZED
                val v = if (over) "over" else "reg"
                if (!outerClosed) { add("top_crew_torso_$v"); add("top_crew_hem_$v"); add("top_crew_collar") }
                if (outer == null) { add("top_crew_sleeve_${v}L"); add("top_crew_sleeve_${v}R") }
            } else buildList {
                if (!outerClosed) add(if (spec.fit.tucked) "top_torso_tucked" else "top_torso_untucked")
                if (outer == null) {
                    if (cat == Category.TEE) { add("top_sleeve_shortL"); add("top_sleeve_shortR") }
                    else { add("top_sleeve_longL"); add("top_sleeve_longR") }
                }
                if (cat == Category.HOODIE) add("top_hood")
            }
            Slot.OUTER -> listOf(if (spec.fit.zipped) "outer_torso_closed" else "outer_torso_open", "outer_sleeveL", "outer_sleeveR")
            Slot.BOTTOM -> buildList {
                add("bottom_pelvis")
                when {
                    cat == Category.SHORTS -> { add("bottom_leg_shortL"); add("bottom_leg_shortR") }
                    spec.fit.cuffed -> { add("bottom_leg_cuffedL"); add("bottom_leg_cuffedR") }
                    else -> { add("bottom_leg_fullL"); add("bottom_leg_fullR") }
                }
            }
            Slot.FOOTWEAR -> if (cat == Category.BOOTS) listOf("boot_upperL", "boot_upperR", "shoe_soleL", "shoe_soleR")
            else listOf("shoe_upperL", "shoe_upperR", "shoe_soleL", "shoe_soleR")
            Slot.HEAD -> if (cat == Category.BEANIE) listOf("acc_beanie") else listOf("acc_cap_crown", "acc_cap_brim")
            Slot.EYES -> listOf("acc_sunglasses_lens", "acc_sunglasses_frame")
            Slot.NECK -> if (outerClosed) emptyList() else listOf(if (cat == Category.PENDANT) "acc_pendant" else "acc_chain")
            Slot.WRIST -> if (cat == Category.BRACELET) listOf("acc_bracelet") else listOf("acc_watch_band", "acc_watch_face")
            Slot.WAIST -> if (cat == Category.BAG) listOf("acc_bag_body", if (outer != null) "acc_bag_strap_outer" else "acc_bag_strap_top")
            else {
                val top = spec.equipped[Slot.TOP]
                if (top == null || spec.fit.tucked) listOf("acc_belt", "acc_belt_buckle") else emptyList()
            }
        }
    }

    private fun applySpec(spec: SceneSpec, now: Long) {
        pose = AvatarRig.pose(spec.body)
        specApplications++
        val visible = HashSet<String>()
        visible += listOf("body_pelvis", "body_torso", "body_head", "body_armL", "body_armR", "body_legL", "body_legR")
        visible += listOf("face_earL", "face_earR", "face_eye_scleraL", "face_eye_scleraR", "face_eye_irisL", "face_eye_irisR", "face_eye_pupilL", "face_eye_pupilR")
        val hatOn = spec.equipped[Slot.HEAD] != null
        val b = spec.body
        if (!b.mannequin) {
            val hair = when {
                b.hairStyle == "bald" || b.hairStyle !in AvatarSpec.HAIR_STYLES -> null
                hatOn -> "hair_buzz"
                else -> "hair_" + b.hairStyle
            }
            hair?.let { visible += it }
            if (b.beardStyle in AvatarSpec.BEARD_STYLES && b.beardStyle !in listOf("none", "light_stubble", "stubble")) visible += "beard_" + b.beardStyle
            if (b.moustacheStyle in AvatarSpec.MOUSTACHE_STYLES && b.moustacheStyle != "none") visible += "moustache_" + b.moustacheStyle
        }
        if (spec.equipped[Slot.FOOTWEAR] == null) { visible += "body_footL"; visible += "body_footR" }
        if (showPlatform) visible += listOf("platform_base", "platform_ticks", "platform_tick_zero")
        val owners = HashMap<String, Pair<Slot, GarmentEntity>>()
        for ((slot, g) in spec.equipped) {
            for (n in nodesFor(slot, g, spec)) { visible += n; owners[n] = slot to g }
        }
        // scene membership
        for ((name, e) in nodes) {
            val want = name in visible
            val has = name in inScene
            if (want && !has) { scene.addEntity(e); inScene += name }
            if (!want && has) { scene.removeEntity(e); inScene -= name }
        }
        // skin, face, eyes, hair
        val finish = controller.look.finish
        val skin = if (b.mannequin) finish else b.skinArgb.toInt()
        for (n in listOf("body_pelvis", "body_torso", "body_armL", "body_armR", "body_legL", "body_legR", "body_footL", "body_footR")) setFactor(n, skin)
        applyHead(b, finish, hatOn)
        // garments
        val needed = HashSet<String>()
        for ((name, owner) in owners) {
            val (slot, g) = owner
            when {
                spec.overrideAtlas != null && spec.overrideSlot == slot && isAtlasNode(name) -> {
                    bindOverride(spec.overrideAtlas)?.let { setTexture(name, it) }
                }
                isAtlasNode(name) -> {
                    val key = g.textureKey
                    needed += key
                    val tex = textures[key]
                    if (tex != null) setTexture(name, tex) else {
                        setFactor(name, ColorMath.parse(g.primaryHex))
                        requestTexture(g)
                    }
                }
                name.startsWith("shoe_sole") -> {
                    val fallback = if (g.category == Category.BOOTS) 0xFF1C1B1A.toInt() else 0xFFF2F1EC.toInt()
                    val sole = if (g.category == Category.BOOTS) ColorMath.parse(g.secondaryHex, fallback) else ColorMath.parse(g.secondaryHex, fallback)
                    setFactor(name, sole)
                }
                name == "acc_watch_face" -> setFactor(name, ColorMath.parse(g.secondaryHex, 0xFF15181D.toInt()))
                name == "acc_sunglasses_lens" -> setFactor(name, ColorMath.parse(g.secondaryHex, 0xFF101012.toInt()))
                name == "acc_belt_buckle" -> setFactor(name, 0xFFC9CCD1.toInt())
                else -> setFactor(name, ColorMath.parse(g.primaryHex))
            }
        }
        // free textures that are no longer referenced (keep a small warm cache)
        if (textures.size > 14) {
            val drop = textures.keys.filter { it !in needed }.take(textures.size - 10)
            for (k in drop) textures.remove(k)?.let { engine.destroyTexture(it) }
        }
        applyTransforms(spec, now)
        if (specApplications <= 3) Log.i(TAG, "applySpec #$specApplications: ${inScene.size} entities in scene, ${spec.equipped.size} equipped")
    }

    private fun applyHead(b: BodyProfile, finish: Int, hatOn: Boolean) {
        val fp = FaceTexture.Params.of(b, finish, hatOn)
        val faceNodes = listOf("body_head", "face_earL", "face_earR")
        val ft = faceTex
        if (ft != null && faceKey == fp) faceNodes.forEach { setTexture(it, ft) } else {
            if (ft == null) faceNodes.forEach { setFactor(it, fp.skin) }
            else faceNodes.forEach { setTexture(it, ft) }
            faceWanted = fp
        }
        val eye = if (b.mannequin) finish else b.eyeArgb.toInt()
        val it0 = irisTex
        if (it0 != null && irisKey == eye) listOf("face_eye_irisL", "face_eye_irisR").forEach { setTexture(it, it0) }
        else irisWanted = eye
        setFactor("face_eye_scleraL", if (b.mannequin) finish else 0xFFEDE8E1.toInt())
        setFactor("face_eye_scleraR", if (b.mannequin) finish else 0xFFEDE8E1.toInt())
        setFactor("face_eye_pupilL", if (b.mannequin) finish else 0xFF060606.toInt())
        setFactor("face_eye_pupilR", if (b.mannequin) finish else 0xFF060606.toInt())
        // hair + facial hair: strand texture tinted by the chosen colour
        val curly = b.hairStyle in listOf("curly", "afro", "curly_medium")
        for (name in inScene) {
            val isHair = name.startsWith("hair_")
            val isBeard = name.startsWith("beard_") || name.startsWith("moustache_")
            if (!isHair && !isBeard) continue
            val tex = strandTex[if (isHair) curly else true]
            val mi = materialFor(name) ?: continue
            if (tex != null) mi.setParameter("baseColorMap", tex, repeatSampler)
            val c = when {
                isHair -> b.hairArgb.toInt()
                name == "moustache_light" -> ColorMath.mix(b.skinArgb.toInt(), b.beardColor.toInt(), 0.55f)
                else -> b.beardColor.toInt()
            }
            mi.setParameter("baseColorFactor", Colors.RgbaType.SRGB, ColorMath.r(c) / 255f * 1.15f, ColorMath.g(c) / 255f * 1.15f, ColorMath.b(c) / 255f * 1.15f, 1f)
        }
        // face-shape morphs on every head-attached mesh that carries targets
        val weights = FloatArray(AvatarSpec.MORPHS.size) { k -> b.faceValue(AvatarSpec.MORPHS[k]).coerceIn(-1f, 1f) }
        val rm = engine.renderableManager
        for (name in AvatarSpec.MORPH_NODES) {
            val e = nodes[name] ?: continue
            if (name !in inScene || !rm.hasComponent(e)) continue
            val inst = rm.getInstance(e)
            if (rm.getMorphTargetCount(inst) >= weights.size) rm.setMorphWeights(inst, weights, 0)
        }
        requestHeadTextures()
    }

    private fun requestHeadTextures() {
        val fw = faceWanted
        val iw = irisWanted
        val needStrands = strandTex.isEmpty()
        if ((fw == null || fw == faceKey) && (iw == null || iw == irisKey) && !needStrands) return
        if (headJob?.isActive == true) return
        headJob = scope.launch {
            val face = fw?.takeIf { it != faceKey }?.let { p -> withContext(Dispatchers.Default) { runCatching { FaceTexture.compose(context, p) }.getOrNull() } }
            val iris = iw?.takeIf { it != irisKey }?.let { c -> withContext(Dispatchers.Default) { FaceTexture.iris(c, faceWanted?.flat == true) } }
            val strands = if (needStrands) withContext(Dispatchers.Default) {
                runCatching { FaceTexture.strands(context, false) to FaceTexture.strands(context, true) }.getOrNull()
            } else null
            if (destroyed) return@launch
            if (face != null && fw != null) {
                val tex = faceTex?.takeIf { it.getWidth(0) == face.width } ?: newTexture(face.width, face.height).also { faceTex = it }
                TextureHelper.setBitmap(engine, tex, 0, face)
                tex.generateMipmaps(engine)
                faceKey = fw
            }
            if (iris != null && iw != null) {
                val tex = irisTex ?: newTexture(iris.width, iris.height).also { irisTex = it }
                TextureHelper.setBitmap(engine, tex, 0, iris)
                tex.generateMipmaps(engine)
                irisKey = iw
            }
            strands?.let { (straight, curly) ->
                for ((k, bmp) in listOf(false to straight, true to curly)) {
                    val tex = newTexture(bmp.width, bmp.height)
                    TextureHelper.setBitmap(engine, tex, 0, bmp)
                    tex.generateMipmaps(engine)
                    strandTex[k] = tex
                }
            }
            appliedVersion = -1 // bind on the next frame
        }
    }

    private var specApplications = 0
    private var rendered = 0L
    private var skipped = 0L
    private var skippedInRow = 0
    private var recycles = 0

    private fun recycleRenderer() {
        displayHelper.detach()
        engine.destroyRenderer(renderer)
        renderer = engine.createRenderer()
        renderer.setClearOptions(clearOptions)
        target.display?.let { displayHelper.attach(renderer, it) }
        recycles++
        if (recycles <= 2 || recycles % 100 == 0) Log.w(TAG, "frame pacing stalled -> renderer recycled ($recycles)")
    }
    private var lastPost = true
    private var statSeconds = 0

    private fun isAtlasNode(name: String): Boolean =
        name.startsWith("top_") || name.startsWith("outer_") || name.startsWith("bottom_") ||
            name.startsWith("shoe_upper") || name.startsWith("boot_upper") ||
            name == "acc_cap_crown" || name == "acc_cap_brim" || name == "acc_beanie" || name == "acc_bag_body"

    private fun bindOverride(bmp: Bitmap): Texture? {
        if (overrideBitmapRef === bmp && overrideTexture != null) return overrideTexture
        val tex = overrideTexture?.takeIf { it.getWidth(0) == bmp.width && it.getHeight(0) == bmp.height } ?: run {
            overrideTexture?.let { engine.destroyTexture(it) }
            newTexture(bmp.width, bmp.height).also { overrideTexture = it }
        }
        TextureHelper.setBitmap(engine, tex, 0, bmp)
        tex.generateMipmaps(engine)
        overrideBitmapRef = bmp
        return tex
    }

    private fun newTexture(w: Int, h: Int): Texture {
        var levels = 1
        while ((maxOf(w, h) shr levels) > 0) levels++
        return Texture.Builder()
            .width(w).height(h).levels(levels)
            .sampler(Texture.Sampler.SAMPLER_2D)
            .format(Texture.InternalFormat.SRGB8_A8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)
    }

    private fun requestTexture(g: GarmentEntity) {
        val key = g.textureKey
        if (textures.containsKey(key) || pendingTextures.containsKey(key)) return
        pendingTextures[key] = scope.launch {
            val atlas = withContext(Dispatchers.Default) {
                runCatching {
                    val front = ImageIO.decodeFile(g.frontPath, 900)
                    val back = ImageIO.decodeFile(g.backPath, 900)
                    UvCompositor.compose(g, front, back)
                }.onFailure { Log.w(TAG, "atlas failed for ${g.name}", it) }.getOrNull()
            }
            pendingTextures.remove(key)
            if (destroyed || atlas == null) return@launch
            val tex = newTexture(atlas.width, atlas.height)
            TextureHelper.setBitmap(engine, tex, 0, atlas)
            tex.generateMipmaps(engine)
            textures[key] = tex
            appliedVersion = -1 // rebind on next frame
        }
    }

    private fun fitScale(fit: FitState): Float = fit.fitType.scale

    private fun applyTransforms(spec: SceneSpec, now: Long) {
        val tm = engine.transformManager
        val parts = pose.parts
        val topScale = if (spec.equipped[Slot.TOP] != null) fitScale(spec.fit) else 0.9f
        for ((name, e) in nodes) {
            if (name !in inScene) continue
            val part = AvatarSpec.NODE_PART[name] ?: continue
            val base = parts[part] ?: continue
            var sx = 1f
            var sy = 1f
            when {
                name == "top_torso_tucked" -> sx = minOf(fitScale(spec.fit), 1f)
                name.startsWith("top_crew_") -> sx = if (spec.fit.fitType == FitType.SLIM) 0.975f else 1f
                name.startsWith("top_") -> sx = fitScale(spec.fit)
                name.startsWith("outer_") || name == "acc_bag_strap_outer" -> sx = fitScale(spec.fit) * (if (spec.fit.fitType == FitType.SLIM) 1.01f else 1f)
                name == "acc_chain" || name == "acc_pendant" || name == "acc_bag_strap_top" -> sx = topScale
            }
            val slot = slotOfNode(name)
            val pulse = if (slot != null) controller.pulseAmount(slot, now) else 0f
            if (pulse != 0f) { sx *= 1f + 0.035f * pulse; sy *= 1f + 0.012f * pulse }
            val m = if (sx != 1f || sy != 1f) Mat4.mul(base, Mat4.scale(sx, sy, sx)) else base
            tm.setTransform(tm.getInstance(e), m)
        }
    }

    private fun slotOfNode(name: String): Slot? = when {
        name.startsWith("top_") -> Slot.TOP
        name.startsWith("outer_") -> Slot.OUTER
        name.startsWith("bottom_") -> Slot.BOTTOM
        name.startsWith("shoe_") || name.startsWith("boot_") -> Slot.FOOTWEAR
        name.startsWith("acc_cap") || name == "acc_beanie" -> Slot.HEAD
        name.startsWith("acc_sunglasses") -> Slot.EYES
        name == "acc_chain" || name == "acc_pendant" -> Slot.NECK
        name.startsWith("acc_watch") || name == "acc_bracelet" -> Slot.WRIST
        name.startsWith("acc_belt") || name.startsWith("acc_bag") -> Slot.WAIST
        else -> null
    }

    suspend fun snapshot(): Bitmap? {
        textureView?.let { return runCatching { it.bitmap }.getOrNull() }
        val sv = surfaceView ?: return null
        if (sv.width <= 0 || sv.height <= 0) return null
        val bmp = Bitmap.createBitmap(sv.width, sv.height, Bitmap.Config.ARGB_8888)
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            runCatching {
                PixelCopy.request(sv, bmp, { result -> cont.resumeWith(Result.success(if (result == PixelCopy.SUCCESS) bmp else null)) }, Handler(Looper.getMainLooper()))
            }.onFailure { cont.resumeWith(Result.success(null)) }
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        running = false
        choreographer.removeFrameCallback(this)
        scope.cancel()
        uiHelper.detach()
        asset?.let { assetLoader.destroyAsset(it) }
        asset = null
        textures.values.forEach { engine.destroyTexture(it) }
        faceTex?.let { engine.destroyTexture(it) }
        irisTex?.let { engine.destroyTexture(it) }
        strandTex.values.forEach { engine.destroyTexture(it) }
        textures.clear()
        overrideTexture?.let { engine.destroyTexture(it) }
        resourceLoader.destroy()
        assetLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()
        engine.destroyIndirectLight(ibl)
        engine.destroyTexture(reflections)
        engine.destroyColorGrading(colorGrading)
        engine.destroyEntity(sun)
        engine.destroyEntity(rim)
        EntityManager.get().destroy(sun)
        EntityManager.get().destroy(rim)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        swapChain?.let { engine.destroySwapChain(it) }
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroy()
    }

    companion object {
        private const val TAG = "CAP0.Renderer"
        init {
            Gltfio.init()
        }

        @Suppress("unused")
        private fun wobble(t: Float) = sin(t) * exp(-t)
    }
}
