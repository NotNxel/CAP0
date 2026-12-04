package com.cap0.studio.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cap0.studio.AppContainer
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.FabricPattern
import com.cap0.studio.data.model.ItemSource
import com.cap0.studio.data.model.Silhouette
import com.cap0.studio.domain.OutfitSuggestion
import com.cap0.studio.domain.StyleContext
import com.cap0.studio.domain.StyleEngine
import com.cap0.studio.domain.Synergy
import com.cap0.studio.scraper.ProductScraper
import com.cap0.studio.vision.Cutout
import com.cap0.studio.vision.ImageIO
import com.cap0.studio.vision.PaletteExtractor
import com.cap0.studio.vision.Swatches
import com.cap0.studio.vision.UvCompositor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private fun silhouetteFromTitle(t: String): Silhouette {
    val s = t.lowercase(Locale.ROOT)
    return when {
        listOf("oversized", "relaxed", "boxy", "baggy", "loose", "wide", "drop shoulder", "drop-shoulder").any { s.contains(it) } -> Silhouette.RELAXED
        listOf("slim", "skinny", "tapered", "fitted", "muscle").any { s.contains(it) } -> Silhouette.SLIM
        else -> Silhouette.REGULAR
    }
}

// =====================================================================================
// SCANNER
// =====================================================================================
enum class ScanStep { FRONT, BACK, PROCESSING, REVIEW }
enum class ScanMode { GARMENT, ACCESSORY }

data class ScanState(
    val mode: ScanMode = ScanMode.GARMENT,
    val category: Category = Category.TEE,
    val step: ScanStep = ScanStep.FRONT,
    val processingSide: String = "FRONT",
    val raw: Bitmap? = null,
    val front: Cutout? = null,
    val back: Cutout? = null,
    val swatches: Swatches? = null,
    val name: String = "",
    val brand: String = "",
    val price: String = "",
    val destination: ItemSource = ItemSource.OWNED,
    val frontScale: Float = 1f, val frontX: Float = 0f, val frontY: Float = 0f,
    val backScale: Float = 1f, val backX: Float = 0f, val backY: Float = 0f,
    val editingBack: Boolean = false,
    val saving: Boolean = false,
)

@OptIn(FlowPreview::class)
class ScannerViewModel(private val c: AppContainer, private val app: AppViewModel) : ViewModel() {
    val state = MutableStateFlow(ScanState())
    val atlas = MutableStateFlow<Bitmap?>(null)
    private var atlasJob: Job? = null

    init {
        viewModelScope.launch {
            state.map { s -> listOf(s.front?.bitmap, s.back?.bitmap, s.frontScale, s.frontX, s.frontY, s.backScale, s.backX, s.backY, s.category, s.swatches) }
                .distinctUntilChanged()
                .debounce(90)
                .collect { rebuildAtlas() }
        }
    }

    fun setMode(m: ScanMode) = state.update {
        it.copy(mode = m, category = if (m == ScanMode.ACCESSORY) Category.WATCH else Category.TEE, step = ScanStep.FRONT, front = null, back = null, raw = null)
    }

    fun setCategory(cat: Category) = state.update { it.copy(category = cat) }

    fun onCaptured(bmp: Bitmap) {
        val s = state.value
        val side = if (s.step == ScanStep.BACK) "BACK" else "FRONT"
        state.update { it.copy(step = ScanStep.PROCESSING, processingSide = side, raw = bmp) }
        viewModelScope.launch {
            val cut = c.segmenter.cutout(bmp)
            val twoAngle = state.value.mode == ScanMode.GARMENT && state.value.category.twoAngleScan
            if (side == "FRONT") {
                val sw = withContext(Dispatchers.Default) { PaletteExtractor.extract(cut.bitmap) }
                state.update {
                    it.copy(front = cut, swatches = sw, step = if (twoAngle) ScanStep.BACK else ScanStep.REVIEW,
                        name = it.name.ifBlank { defaultName(it.category, sw.primary) })
                }
            } else {
                state.update { it.copy(back = cut, step = ScanStep.REVIEW) }
            }
        }
    }

    fun onGalleryPicked(uri: Uri) = viewModelScope.launch {
        val bmp = ImageIO.decodeUri(c.app, uri) ?: run {
            app.show(UiMessage("COULD NOT READ THAT IMAGE", tone = Tone.WARN)); return@launch
        }
        onCaptured(bmp)
    }

    fun skipBack() = state.update { it.copy(step = ScanStep.REVIEW) }
    fun retake() = state.update { ScanState(mode = it.mode, category = it.category) }
    fun captureBackNow() = state.update { it.copy(step = ScanStep.BACK) }
    fun edit(block: (ScanState) -> ScanState) = state.update(block)

    private fun defaultName(cat: Category, hex: String): String {
        val n = com.cap0.studio.domain.ColorMath.colorName(com.cap0.studio.domain.ColorMath.parse(hex))
        return "${n.replaceFirstChar { it.titlecase(Locale.ROOT) }} ${cat.label.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }}"
    }

    fun draftGarment(s: ScanState = state.value) = GarmentEntity(
        id = -1L,
        name = s.name.ifBlank { "Scanned piece" },
        brand = s.brand,
        category = s.category,
        source = s.destination,
        primaryHex = s.swatches?.primary ?: "#808080",
        secondaryHex = s.swatches?.secondary,
        accentHex = s.swatches?.accent,
        pattern = FabricPattern.PHOTO,
        silhouette = silhouetteFromTitle(s.name),
        priceInr = s.price.filter { it.isDigit() }.toIntOrNull(),
        uvFrontScale = s.frontScale, uvFrontX = s.frontX, uvFrontY = s.frontY,
        uvBackScale = s.backScale, uvBackX = s.backX, uvBackY = s.backY,
    )

    private fun rebuildAtlas() {
        val s = state.value
        val f = s.front?.bitmap ?: run { atlas.value = null; return }
        atlasJob?.cancel()
        atlasJob = viewModelScope.launch {
            atlas.value = withContext(Dispatchers.Default) { UvCompositor.compose(draftGarment(s), f, s.back?.bitmap) }
        }
    }

    fun save(tryOn: Boolean) = viewModelScope.launch {
        val s = state.value
        val front = s.front ?: return@launch
        state.update { it.copy(saving = true) }
        val fp = c.images.saveGarmentPng(front.bitmap, "front")
        val bp = s.back?.let { c.images.saveGarmentPng(it.bitmap, "back") }
        val g = draftGarment(s).copy(id = 0, frontPath = fp, backPath = bp)
        val id = c.repo.add(g)
        state.value = ScanState(mode = s.mode, category = s.category)
        atlas.value = null
        val saved = g.copy(id = id)
        app.show(UiMessage("SCANNED → ${if (saved.isWishlist) "WISHLIST" else "MY CLOSET"} // ${saved.name.uppercase()}", "TRY ON", tone = Tone.SUCCESS, onAction = { app.tryOn(saved) }))
        if (tryOn) app.tryOn(saved)
    }
}

// =====================================================================================
// WISHLIST
// =====================================================================================
class WishlistViewModel(private val c: AppContainer, private val app: AppViewModel) : ViewModel() {
    val input = MutableStateFlow("")
    val importing = MutableStateFlow(false)
    val log = MutableStateFlow<List<String>>(emptyList())
    val lastImported = MutableStateFlow<Long?>(null)

    val synergy: StateFlow<Map<Long, Synergy>> = app.garments
        .map { all -> withContext(Dispatchers.Default) { all.filter { it.isWishlist }.associate { it.id to StyleEngine.synergy(it, all) } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun line(s: String) = log.update { (it + s).takeLast(8) }

    fun importLink(raw: String) {
        if (importing.value) return
        val url = ProductScraper.extractUrl(raw) ?: raw.trim().takeIf { it.contains('.') }
        if (url == null) { app.show(UiMessage("PASTE A PRODUCT LINK (MYNTRA, AJIO, ZARA, H&M, UNIQLO)", tone = Tone.WARN)); return }
        importing.value = true
        log.value = emptyList()
        viewModelScope.launch {
            runCatching {
                val p = c.scraper.scrape(url) { line(it) }
                line("TITLE  // ${p.brand.uppercase()} ${p.title.uppercase()}".take(60))
                line("PRICE  // ${p.priceInr?.let { "₹" + "%,d".format(it) } ?: "NOT LISTED"}")
                line("CLASS  // ${p.category.label} → ${p.category.slot.label} SOCKET")
                var frontCut: Cutout? = null
                var backCut: Cutout? = null
                if (p.images.isNotEmpty()) {
                    line("IMAGE  // DOWNLOADING ${p.images.size} ASSETS")
                    val fb = c.scraper.downloadImage(p.images[0])
                    if (fb != null) {
                        line("SEGMENT// ML KIT BACKGROUND STRIP")
                        frontCut = c.segmenter.cutout(fb)
                        line("SEGMENT// ${frontCut.method} ${frontCut.millis}MS")
                    }
                    if (p.category.twoAngleScan && p.images.size > 1) {
                        c.scraper.downloadImage(p.images[1])?.let { backCut = c.segmenter.cutout(it) }
                    }
                }
                val sw = frontCut?.let { withContext(Dispatchers.Default) { PaletteExtractor.extract(it.bitmap) } }
                val fp = frontCut?.let { c.images.saveGarmentPng(it.bitmap, "wish") }
                val bp = backCut?.let { c.images.saveGarmentPng(it.bitmap, "wishback") }
                val g = GarmentEntity(
                    name = p.title, brand = p.brand, category = p.category, source = ItemSource.WISHLIST,
                    frontPath = fp, backPath = bp,
                    primaryHex = sw?.primary ?: ProductScraper.colorFromTitle(p.title) ?: "#2A2A2E", secondaryHex = sw?.secondary, accentHex = sw?.accent,
                    pattern = if (fp != null) FabricPattern.PHOTO else FabricPattern.SOLID,
                    silhouette = silhouetteFromTitle(p.title), priceInr = p.priceInr, productUrl = p.url, store = p.store,
                )
                val id = c.repo.add(g)
                line("MAP    // UV ATLAS → ${p.category.label} MESH ✓")
                lastImported.value = id
                input.value = ""
                app.show(UiMessage("ADDED TO WISHLIST // ${g.name.uppercase()}".take(64), "TRY ON", tone = Tone.SUCCESS, onAction = { app.tryOn(g.copy(id = id)) }))
            }.onFailure {
                line("ERROR  // ${it.message?.uppercase()?.take(40)}")
                app.show(UiMessage("IMPORT FAILED // ${it.message?.take(40)}", tone = Tone.WARN))
            }
            importing.value = false
        }
    }

    fun importImage(uri: Uri) {
        if (importing.value) return
        importing.value = true
        log.value = emptyList()
        viewModelScope.launch {
            line("IMAGE  // SHARED SCREENSHOT")
            val bmp = ImageIO.decodeUri(c.app, uri)
            if (bmp == null) {
                line("ERROR  // UNREADABLE IMAGE"); importing.value = false; return@launch
            }
            line("SEGMENT// ML KIT BACKGROUND STRIP")
            val cut = c.segmenter.cutout(bmp)
            val sw = withContext(Dispatchers.Default) { PaletteExtractor.extract(cut.bitmap) }
            val fp = c.images.saveGarmentPng(cut.bitmap, "shot")
            val name = "${com.cap0.studio.domain.ColorMath.colorName(com.cap0.studio.domain.ColorMath.parse(sw.primary)).replaceFirstChar { it.titlecase(Locale.ROOT) }} piece"
            val id = c.repo.add(GarmentEntity(name = name, category = Category.TEE, source = ItemSource.WISHLIST, frontPath = fp,
                primaryHex = sw.primary, secondaryHex = sw.secondary, accentHex = sw.accent, pattern = FabricPattern.PHOTO, store = "SCREENSHOT"))
            line("MAP    // UV ATLAS READY ✓  (EDIT DETAILS)")
            lastImported.value = id
            importing.value = false
        }
    }
}

// =====================================================================================
// OUTSMART
// =====================================================================================
class OutsmartViewModel(private val c: AppContainer, private val app: AppViewModel) : ViewModel() {
    val prompt = MutableStateFlow("")
    val includeWishlist = MutableStateFlow(false)
    val loading = MutableStateFlow(false)
    val results = MutableStateFlow<List<OutfitSuggestion>>(emptyList())
    val engineNote = MutableStateFlow<String?>(null)

    fun generate(text: String = prompt.value) {
        if (loading.value) return
        val p = text.ifBlank { "Daily fit" }
        prompt.value = p
        loading.value = true
        viewModelScope.launch {
            val all = app.garments.value
            val focusId = when {
                p.contains("wishlist", true) && p.contains("style", true) -> {
                    val syn = all.filter { it.isWishlist }.maxByOrNull { StyleEngine.synergy(it, all).unlocks }
                    includeWishlist.value = true
                    syn?.id
                }
                else -> all.filter { !it.isRetired }.sortedByDescending { it.name.length }.firstOrNull { p.contains(it.name, ignoreCase = true) }?.id
            }
            val w = app.weather.value
            val ctx = StyleContext(p, w.tempC, w.condition, includeWishlist.value, focusId)
            val s = app.settings.value
            val key = s.effectiveGeminiKey
            val out = if (key.isNotBlank()) {
                runCatching { c.gemini.suggest(key, s.geminiModel, all, ctx) }
                    .onFailure { engineNote.value = "GEMINI UNREACHABLE (${it.message?.take(36)}) → OFFLINE ENGINE" }
                    .getOrNull()?.takeIf { it.isNotEmpty() }?.also { engineNote.value = null }
            } else {
                engineNote.value = "OFFLINE HARMONY ENGINE // ADD A GEMINI KEY IN SETTINGS FOR AI CRITIQUE"
                null
            }
            results.value = out ?: withContext(Dispatchers.Default) { StyleEngine.suggest(all, ctx, 3) }
            if (results.value.isEmpty()) app.show(UiMessage("NOT ENOUGH CLEAN PIECES — CHECK THE LAUNDRY BASKET", tone = Tone.WARN))
            loading.value = false
        }
    }

    fun testKey(key: String, model: String) = viewModelScope.launch {
        val msg = runCatching { c.gemini.ping(key, model) }.getOrElse { "KEY FAILED // ${it.message?.take(40)}" }
        app.show(UiMessage(msg, tone = if (msg.startsWith("LINK OK")) Tone.SUCCESS else Tone.WARN))
    }
}
