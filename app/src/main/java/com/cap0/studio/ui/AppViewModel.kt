package com.cap0.studio.ui

import com.cap0.studio.data.model.StyleId

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cap0.studio.AppContainer
import com.cap0.studio.data.Settings
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.db.SavedOutfitEntity
import com.cap0.studio.data.model.BodyProfile
import com.cap0.studio.data.model.CameraPreset
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.FocusTarget
import com.cap0.studio.data.model.OutfitSlotRef
import com.cap0.studio.data.model.Slot
import com.cap0.studio.domain.OutfitResolver
import com.cap0.studio.domain.OutfitSuggestion
import com.cap0.studio.domain.PieceState
import com.cap0.studio.domain.StyleEngine
import com.cap0.studio.scraper.ProductScraper
import com.cap0.studio.weather.WeatherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val code: String, val label: String) {
    STUDIO("01", "STUDIO"), SCANNER("02", "SCANNER"), WISHLIST("03", "WISHLIST"), OUTSMART("04", "OUTSMART"), VAULT("05", "VAULT")
}

enum class Tone { NEUTRAL, SUCCESS, WARN, WASH }

data class UiMessage(
    val text: String,
    val action: String? = null,
    val tone: Tone = Tone.NEUTRAL,
    val onAction: (() -> Unit)? = null,
    val onTimeout: (() -> Unit)? = null,
    val id: Long = System.nanoTime(),
)

data class CameraCommand(val preset: CameraPreset, val focus: FocusTarget = FocusTarget.BODY, val azimuth: Float? = null)

sealed interface ShareRequest {
    data class Link(val url: String) : ShareRequest
    data class Image(val uri: Uri) : ShareRequest
}

@OptIn(FlowPreview::class)
class AppViewModel(val c: AppContainer) : ViewModel() {
    val tab = MutableStateFlow(Tab.STUDIO)
    val settings: StateFlow<Settings> = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val garments: StateFlow<List<GarmentEntity>> = c.repo.garments.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val outfits: StateFlow<List<SavedOutfitEntity>> = c.repo.outfits.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val equippedIds = MutableStateFlow<Map<Slot, Long>>(emptyMap())
    val fit = MutableStateFlow(FitState())
    val body = MutableStateFlow(BodyProfile())
    val equipped: StateFlow<Map<Slot, GarmentEntity>> = combine(equippedIds, garments) { ids, gs ->
        val byId = gs.associateBy { it.id }
        ids.mapNotNull { (s, id) -> byId[id]?.takeIf { !it.isRetired }?.let { s to it } }.toMap()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val washCount: StateFlow<Int> = garments.map { gs -> gs.count { it.inWash } }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val weather = MutableStateFlow(WeatherState(loading = true))
    val autoRotate = MutableStateFlow(false)
    val preset = MutableStateFlow(CameraPreset.HERO)
    val message = MutableStateFlow<UiMessage?>(null)
    val equipEvents = MutableSharedFlow<Slot>(extraBufferCapacity = 16)
    val cameraEvents = MutableSharedFlow<CameraCommand>(replay = 1, extraBufferCapacity = 8)
    val panelRequest = MutableStateFlow<String?>(null)
    val pendingShare = MutableStateFlow<ShareRequest?>(null)
    val booted = MutableStateFlow(false)
    val outsmartPrompt = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            c.repo.ensureSeeded()
            val s = c.settings.current()
            body.value = s.body
            fit.value = s.fit
            if (s.equipped.isNotEmpty()) {
                equippedIds.value = s.equipped
            } else {
                val first = c.repo.outfits.first().minByOrNull { it.createdAt }
                if (first != null) {
                    equippedIds.value = first.slots.associate { it.slot to it.garmentId }
                    fit.value = first.fit
                }
            }
            booted.value = true
        }
        viewModelScope.launch {
            combine(equippedIds, fit) { e, f -> e to f }.drop(1).debounce(350).collect { (e, f) -> c.settings.setEquipped(e, f) }
        }
        viewModelScope.launch { body.drop(1).debounce(450).collect { c.settings.setBody(it) } }
        refreshWeather()
    }

    // ---------------------------------------------------------------- navigation / intents
    fun setTab(t: Tab) { tab.value = t }

    /** the app-wide Settings sheet */
    val settingsOpen = MutableStateFlow(false)

    /** open avatar editor tab (BODY, SKIN, FACE, EYES, HAIR, BEARD) or null when closed */
    val avatarEditor = MutableStateFlow<String?>(null)

    fun toast(text: String) = show(UiMessage(text.uppercase()))

    fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.hasExtra("cap0.tab") || intent.hasExtra("cap0.theme") || intent.hasExtra("cap0.open")) {
            settingsOpen.value = intent.getStringExtra("cap0.open") == "settings"
            val open = intent.getStringExtra("cap0.open")
            avatarEditor.value = if (open != null && open.startsWith("avatar")) open.substringAfter(':', "FACE").uppercase() else null
        }
        val t = intent.getIntExtra("cap0.tab", -1)
        if (t in Tab.entries.indices) tab.value = Tab.entries[t]
        intent.getStringExtra("cap0.theme")?.let { v ->
            val style = when (v.lowercase()) { "light" -> StyleId.ATELIER; "dark" -> StyleId.MONO; else -> StyleId.parse(v) }
            viewModelScope.launch { c.settings.setStyle(style) }
        }
        intent.getStringExtra("cap0.open")?.takeIf { it != "settings" && !it.startsWith("avatar") }?.let { panelRequest.value = it }
        if (intent.action == Intent.ACTION_SEND) {
            val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            val url = ProductScraper.extractUrl(text)
            when {
                url != null -> { pendingShare.value = ShareRequest.Link(url); tab.value = Tab.WISHLIST }
                stream != null && intent.type?.startsWith("image/") == true -> { pendingShare.value = ShareRequest.Image(stream); tab.value = Tab.WISHLIST }
                text != null -> show(UiMessage("NO PRODUCT LINK FOUND IN SHARED TEXT", tone = Tone.WARN))
            }
        }
    }

    fun setStyle(style: StyleId) = viewModelScope.launch { c.settings.setStyle(style) }

    /** Ask the renderer for a quick celebratory turntable spin (used after equips). */
    val spinEvents = kotlinx.coroutines.flow.MutableSharedFlow<Float>(extraBufferCapacity = 4)

    fun show(m: UiMessage) {
        message.value?.let { old -> if (old.id != m.id) old.onTimeout?.invoke() }
        message.value = m
    }

    fun dismissMessage(id: Long, actionTaken: Boolean) {
        val m = message.value ?: return
        if (m.id != id) return
        message.value = null
        if (actionTaken) m.onAction?.invoke() else m.onTimeout?.invoke()
    }

    fun refreshWeather() = viewModelScope.launch {
        weather.value = weather.value.copy(loading = true)
        weather.value = c.weather.fetch()
    }

    // ---------------------------------------------------------------- studio
    fun equip(g: GarmentEntity, toggle: Boolean = true) {
        val slot = g.category.slot
        val cur = equippedIds.value
        val removing = toggle && cur[slot] == g.id
        equippedIds.value = if (removing) cur - slot else cur + (slot to g.id)
        equipEvents.tryEmit(slot)
        if (!removing) spinEvents.tryEmit(if (slot.isAccessory) 90f else 220f)
        if (g.inWash && cur[slot] != g.id) show(UiMessage("${g.name.uppercase()} IS IN THE WASH // PREVIEW ONLY", tone = Tone.WASH))
    }

    fun unequip(slot: Slot) {
        equippedIds.value = equippedIds.value - slot
        equipEvents.tryEmit(slot)
    }

    fun clearAll() {
        equippedIds.value = emptyMap()
    }

    fun setFit(f: FitState) { fit.value = f }
    fun setBody(b: BodyProfile) { body.value = b }

    fun camera(cmd: CameraCommand) {
        preset.value = cmd.preset
        cameraEvents.tryEmit(cmd)
    }

    fun tryOn(g: GarmentEntity) {
        equip(g, toggle = false)
        tab.value = Tab.STUDIO
        val focus = when (g.category.slot) {
            Slot.HEAD, Slot.EYES -> FocusTarget.HEAD
            Slot.WRIST -> FocusTarget.WRIST
            Slot.WAIST, Slot.NECK -> if (g.category.slot == Slot.NECK) FocusTarget.HEAD else FocusTarget.WAIST
            Slot.FOOTWEAR -> FocusTarget.FEET
            else -> FocusTarget.BODY
        }
        camera(if (focus == FocusTarget.BODY) CameraCommand(CameraPreset.HERO) else CameraCommand(CameraPreset.ACCESSORY, focus))
    }

    fun applySuggestion(s: OutfitSuggestion) {
        equippedIds.value = s.items.mapValues { it.value.id }
        fit.value = s.fit
        tab.value = Tab.STUDIO
        camera(CameraCommand(CameraPreset.HERO))
        Slot.garmentLayers.forEach { equipEvents.tryEmit(it) }
    }

    // ---------------------------------------------------------------- wash cycle
    fun toggleWash(id: Long) = viewModelScope.launch {
        val g = c.repo.toggleWash(id) ?: return@launch
        show(UiMessage(if (g.inWash) "${g.name.uppercase()} → LAUNDRY BASKET" else "${g.name.uppercase()} → READY", tone = Tone.WASH))
    }

    fun sendToWash(ids: List<Long>) = viewModelScope.launch {
        c.repo.sendToWash(ids)
        show(UiMessage("${ids.size} PIECE${if (ids.size == 1) "" else "S"} → LAUNDRY BASKET", tone = Tone.WASH))
    }

    fun washComplete() = viewModelScope.launch {
        val n = c.repo.washComplete()
        show(UiMessage(if (n == 0) "BASKET ALREADY EMPTY" else "WASH COMPLETE // $n PIECES RETURNED TO CLOSET", tone = Tone.SUCCESS))
    }

    // ---------------------------------------------------------------- lifecycle
    fun retire(ids: List<Long>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        c.repo.retire(ids)
        equippedIds.value = equippedIds.value.filterValues { it !in ids }
        show(UiMessage("ARCHIVED // ${ids.size} PIECE${if (ids.size == 1) "" else "S"} RETIRED", "UNDO", onAction = {
            viewModelScope.launch { c.repo.restore(ids) }
        }))
    }

    fun restore(ids: List<Long>) = viewModelScope.launch {
        c.repo.restore(ids)
        show(UiMessage("RESTORED // ${ids.size} TO ACTIVE CLOSET", tone = Tone.SUCCESS))
    }

    fun deleteForever(ids: List<Long>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        val rows = c.repo.deleteRows(ids)
        equippedIds.value = equippedIds.value.filterValues { it !in ids }
        show(UiMessage("DELETED // ${rows.size} · PNGs PURGE ON DISMISS", "UNDO", tone = Tone.WARN,
            onAction = { viewModelScope.launch { c.repo.undoDelete(rows) } },
            onTimeout = { viewModelScope.launch { c.repo.purgeFiles(rows) } }))
    }

    fun markPurchased(g: GarmentEntity) = viewModelScope.launch {
        c.repo.markPurchased(g.id)
        show(UiMessage("PURCHASED // ${g.name.uppercase()} → MY CLOSET", tone = Tone.SUCCESS))
    }

    fun removeFromWishlist(g: GarmentEntity) = deleteForever(listOf(g.id))

    fun updateGarment(g: GarmentEntity) = viewModelScope.launch { c.repo.update(g) }

    fun launch(block: suspend () -> Unit) = viewModelScope.launch { block() }

    fun resetDemo() = viewModelScope.launch {
        c.repo.resetDemo()
        equippedIds.value = emptyMap()
        val first = c.repo.outfits.first().minByOrNull { it.createdAt }
        if (first != null) { equippedIds.value = first.slots.associate { it.slot to it.garmentId }; fit.value = first.fit }
        show(UiMessage("DEMO CLOSET RESTORED", tone = Tone.SUCCESS))
    }

    // ---------------------------------------------------------------- vault
    fun currentRefs(): List<OutfitSlotRef> = equipped.value.map { (slot, g) -> OutfitSlotRef(slot, g.id, g.name, g.primaryHex, g.category) }

    fun currentSynergy(): Int {
        val e = equipped.value
        val t = e[Slot.TOP]; val b = e[Slot.BOTTOM]; val f = e[Slot.FOOTWEAR]
        if (t == null || b == null || f == null) return 70
        val occ = StyleEngine.parseOccasion("daily", weather.value.condition)
        return (StyleEngine.scoreCore(t, b, f, e[Slot.OUTER], occ, weather.value.tempC ?: 26, System.currentTimeMillis()).first * 100).toInt().coerceIn(40, 99)
    }

    fun saveFit(name: String, occasion: String, render: Bitmap?, azimuth: Float) = viewModelScope.launch {
        if (equipped.value.isEmpty()) { show(UiMessage("NOTHING EQUIPPED TO SAVE", tone = Tone.WARN)); return@launch }
        val path = render?.let { bmp ->
            val composed = withContext(Dispatchers.Default) { composeRender(bmp, settings.value.darkTheme) }
            c.images.saveRender(composed)
        }
        val o = SavedOutfitEntity(
            name = name.ifBlank { "UNTITLED FIT // %02d".format(outfits.value.size + 1) }.uppercase(),
            occasion = occasion.uppercase(),
            weatherTag = weather.value.tag,
            synergyScore = currentSynergy(),
            slots = currentRefs(),
            fit = fit.value,
            cameraPreset = preset.value,
            cameraAzimuth = azimuth,
            renderPath = path,
        )
        c.repo.saveOutfit(o)
        show(UiMessage("SAVED TO VAULT // ${o.name}", "VIEW", tone = Tone.SUCCESS, onAction = { tab.value = Tab.VAULT }))
    }

    fun saveSuggestion(s: OutfitSuggestion) = viewModelScope.launch {
        val o = SavedOutfitEntity(
            name = s.title, occasion = s.occasion, weatherTag = "${s.tempC}°C // ${weather.value.condition}",
            synergyScore = s.overall,
            slots = s.items.map { (slot, g) -> OutfitSlotRef(slot, g.id, g.name, g.primaryHex, g.category) },
            fit = s.fit, cameraPreset = CameraPreset.HERO, cameraAzimuth = 34f, notes = s.critique,
        )
        c.repo.saveOutfit(o)
        show(UiMessage("SAVED TO VAULT // ${o.name}", "VIEW", tone = Tone.SUCCESS, onAction = { tab.value = Tab.VAULT }))
    }

    fun loadOutfit(o: SavedOutfitEntity) {
        val byId = garments.value.associateBy { it.id }
        val r = OutfitResolver.resolve(o, byId)
        equippedIds.value = r.pieces.filter { it.garment != null && it.state != PieceState.RETIRED }.associate { it.ref.slot to it.ref.garmentId }
        fit.value = o.fit
        tab.value = Tab.STUDIO
        camera(CameraCommand(o.cameraPreset, FocusTarget.BODY, o.cameraAzimuth))
        Slot.garmentLayers.forEach { equipEvents.tryEmit(it) }
        val flags = buildList {
            if (r.inWash > 0) add("${r.inWash} IN WASH: " + r.pieces.filter { it.state == PieceState.IN_WASH }.joinToString { it.ref.nameSnapshot.uppercase() })
            if (r.retired > 0) add("${r.retired} RETIRED")
            if (r.removed > 0) add("${r.removed} REMOVED PIECE${if (r.removed > 1) "S" else ""}")
        }
        show(if (flags.isEmpty()) UiMessage("LOADED // ${o.name}", tone = Tone.SUCCESS) else UiMessage("LOADED // ${flags.joinToString(" · ")}", tone = Tone.WASH))
    }

    fun logOutfit(o: SavedOutfitEntity?) = viewModelScope.launch {
        val ids = o?.slots?.map { it.garmentId } ?: equipped.value.values.map { it.id }
        if (ids.isEmpty()) return@launch
        val due = c.repo.logWear(ids, o?.id)
        show(
            if (due.isEmpty()) UiMessage("LOGGED TODAY'S FIT // ${ids.size} PIECES", tone = Tone.SUCCESS)
            else UiMessage("LOGGED // ${due.size} DUE FOR WASH: ${due.joinToString { it.name.uppercase() }}", "WASH", tone = Tone.WASH,
                onAction = { sendToWash(due.map { it.id }) }),
        )
    }

    fun deleteOutfit(o: SavedOutfitEntity) = viewModelScope.launch {
        c.repo.deleteOutfit(o)
        show(UiMessage("FIT REMOVED FROM VAULT", "UNDO", onAction = { viewModelScope.launch { c.repo.saveOutfit(o.copy(renderPath = null)) } }))
    }

    fun styleIt(g: GarmentEntity) {
        outsmartPrompt.value = "Style my ${g.name}"
        tab.value = Tab.OUTSMART
    }

    private fun composeRender(src: Bitmap, dark: Boolean): Bitmap {
        val w = src.width; val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val base = if (dark) 0xFF070708.toInt() else 0xFFF3F3F1.toInt()
        val glow = if (dark) 0xFF1B1B21.toInt() else 0xFFFFFFFF.toInt()
        cv.drawColor(base)
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = RadialGradient(w / 2f, h * 0.42f, maxOf(w, h) * 0.6f, glow, base, Shader.TileMode.CLAMP)
        })
        cv.drawBitmap(src, 0f, 0f, null)
        // crop to the avatar band for compact cards
        val top = (h * 0.08f).toInt(); val bottom = (h * 0.80f).toInt()
        return Bitmap.createBitmap(out, 0, top, w, (bottom - top).coerceAtLeast(1))
    }
}
