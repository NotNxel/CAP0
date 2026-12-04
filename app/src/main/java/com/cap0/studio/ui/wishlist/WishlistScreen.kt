package com.cap0.studio.ui.wishlist

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.Category
import com.cap0.studio.domain.Synergy
import com.cap0.studio.scraper.ProductScraper
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.ShareRequest
import com.cap0.studio.ui.WishlistViewModel
import com.cap0.studio.ui.components.Badge
import com.cap0.studio.ui.components.Cap0TextField
import com.cap0.studio.ui.components.GarmentThumb
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.PulsingDot
import com.cap0.studio.ui.components.SwatchStrip
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.studio.inr
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.Motion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun WishlistScreen(app: AppViewModel, vm: WishlistViewModel) {
    val c = Cap0.colors
    val garments by app.garments.collectAsStateWithLifecycle()
    val synergy by vm.synergy.collectAsStateWithLifecycle()
    val pending by app.pendingShare.collectAsStateWithLifecycle()
    val lastImported by vm.lastImported.collectAsStateWithLifecycle()
    val panelReq by app.panelRequest.collectAsStateWithLifecycle()
    val wish = garments.filter { it.isWishlist && !it.isRetired }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(pending) {
        when (val p = pending) {
            is ShareRequest.Link -> { vm.input.value = p.url; vm.importLink(p.url); app.pendingShare.value = null }
            is ShareRequest.Image -> { vm.importImage(p.uri); app.pendingShare.value = null }
            null -> Unit
        }
    }
    LaunchedEffect(panelReq, wish.size) {
        if (panelReq == "detail" && wish.isNotEmpty()) { selected = wish.first().id; app.panelRequest.value = null }
    }
    LaunchedEffect(lastImported) { lastImported?.let { id -> if (garments.any { it.id == id && it.store == "SCREENSHOT" }) selected = id } }
    BackHandler(enabled = selected != null) { selected = null }

    SharedTransitionLayout(Modifier.fillMaxSize().background(c.canvas)) {
        AnimatedContent(
            targetState = selected?.let { id -> wish.firstOrNull { it.id == id } },
            transitionSpec = { fadeIn(spring(stiffness = Motion.STIFFNESS)) togetherWith fadeOut(spring(stiffness = Motion.STIFFNESS)) },
            contentKey = { it?.id },
            label = "wish",
        ) { item ->
            if (item == null) {
                WishlistList(app, vm, wish, synergy, this@SharedTransitionLayout, this) { selected = it }
            } else {
                WishlistDetail(app, vm, item, synergy[item.id], garments, this@SharedTransitionLayout, this) { selected = null }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun WishlistList(
    app: AppViewModel,
    vm: WishlistViewModel,
    wish: List<GarmentEntity>,
    synergy: Map<Long, Synergy>,
    shared: SharedTransitionScope,
    anim: AnimatedVisibilityScope,
    onOpen: (Long) -> Unit,
) {
    val c = Cap0.colors
    val context = LocalContext.current
    val input by vm.input.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("03 //", color = c.accent, style = Cap0.type.mono)
                    Spacer(Modifier.width(6.dp))
                    Text("WISHLIST", color = c.text, style = Cap0.type.display)
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        MonoText("${wish.size} PIECES", color = c.muted)
                        Text(inr(wish.sumOf { it.priceInr ?: 0 }), color = c.text, style = Cap0.type.monoLarge)
                    }
                }
                Spacer(Modifier.height(4.dp))
                MonoText("PRE-PURCHASE SIMULATOR // TRY BEFORE YOU BUY", color = c.muted)
                Spacer(Modifier.height(14.dp))
                Cap0TextField(
                    value = input, onValueChange = { vm.input.value = it },
                    placeholder = "Paste a Myntra / Ajio / Zara / H&M / Uniqlo link",
                    leading = Glyph.LINK, mono = true, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go,
                    onSubmit = { vm.importLink(input) },
                    trailing = {
                        if (importing) PulsingDot(c.accent, dotSize = 6.dp)
                        else Pill("IMPORT", tone = PillTone.ACCENT, height = 32.dp) { vm.importLink(input) }
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("PASTE", glyph = Glyph.EDIT, height = 30.dp) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        val url = ProductScraper.extractUrl(text)
                        if (url != null) { vm.input.value = url; vm.importLink(url) }
                        else app.show(com.cap0.studio.ui.UiMessage("CLIPBOARD HAS NO LINK", tone = com.cap0.studio.ui.Tone.WARN))
                    }
                    MonoText("OR SHARE FROM THE MYNTRA APP → CAP0", color = c.muted, modifier = Modifier.align(Alignment.CenterVertically))
                }
                AnimatedVisibility(log.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column(Modifier.padding(top = 10.dp).fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(12.dp)) {
                        log.forEach { MonoText("> $it", color = if (it.startsWith("ERROR")) c.accent else c.text) }
                        if (importing) MonoText("> _", color = c.accent)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (wish.isEmpty()) item {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { MonoText("NO WISHLIST PIECES YET // PASTE A LINK ABOVE") }
        }
        items(wish, key = { it.id }) { g ->
            WishCard(g, synergy[g.id], shared, anim,
                onOpen = { onOpen(g.id) },
                onTryOn = { app.tryOn(g) },
                onRemove = { app.removeFromWishlist(g) },
                onPurchased = { app.markPurchased(g) })
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun WishCard(
    g: GarmentEntity,
    syn: Synergy?,
    shared: SharedTransitionScope,
    anim: AnimatedVisibilityScope,
    onOpen: () -> Unit,
    onTryOn: () -> Unit,
    onRemove: () -> Unit,
    onPurchased: () -> Unit,
) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val dx = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxWidth().pointerInput(g.id) {
            val w = size.width.toFloat()
            detectHorizontalDragGestures(
                onDragEnd = {
                    scope.launch {
                        if (dx.value < -w * 0.3f) { h.confirm(); onRemove() }
                        dx.animateTo(0f, spring(dampingRatio = Motion.DAMPING, stiffness = Motion.STIFFNESS))
                    }
                },
            ) { ch, amt -> ch.consume(); scope.launch { dx.snapTo((dx.value + amt).coerceIn(-w * 0.6f, 0f)) } }
        },
    ) {
        if (dx.value < -4f) {
            Row(Modifier.matchParentSize().clip(RoundedCornerShape(22.dp)).background(c.accent.copy(alpha = 0.2f)).padding(end = 20.dp),
                horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.TRASH, c.accent); Spacer(Modifier.width(6.dp)); MonoText("REMOVE", color = c.accent)
            }
        }
        Row(
            Modifier.fillMaxWidth().offset { IntOffset(dx.value.roundToInt(), 0) }.glass(RoundedCornerShape(22.dp)).tactile(onClick = onOpen).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            with(shared) {
                Box(
                    Modifier.size(width = 92.dp, height = 112.dp)
                        .sharedElement(rememberSharedContentState("wish-img-${g.id}"), anim)
                        .clip(RoundedCornerShape(16.dp)).background(c.canvas.copy(alpha = 0.5f)),
                ) { GarmentThumb(g, Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonoText((g.brand.ifBlank { g.store ?: "" }).uppercase(), color = c.muted, modifier = Modifier.weight(1f))
                    g.store?.let { Badge(it, c.accent) }
                }
                Spacer(Modifier.height(2.dp))
                Text(g.name, color = c.text, style = Cap0.type.bodyStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(inr(g.priceInr), color = c.text, style = Cap0.type.mono)
                    Spacer(Modifier.width(8.dp))
                    Badge(g.category.label, c.muted)
                }
                Spacer(Modifier.height(6.dp))
                if (syn != null) MonoText("UNLOCKS ${syn.unlocks} // ${syn.paletteMatch}% MATCH", color = c.success)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("TRY ON AVATAR", glyph = Glyph.STUDIO, tone = PillTone.SOLID, height = 30.dp, onClick = onTryOn)
                    Pill("", glyph = Glyph.CART, height = 30.dp, onClick = onPurchased)
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun WishlistDetail(
    app: AppViewModel,
    vm: WishlistViewModel,
    g: GarmentEntity,
    syn: Synergy?,
    all: List<GarmentEntity>,
    shared: SharedTransitionScope,
    anim: AnimatedVisibilityScope,
    onClose: () -> Unit,
) {
    val c = Cap0.colors
    val context = LocalContext.current
    var price by remember(g.id) { mutableStateOf(g.priceInr?.toString() ?: "") }
    var name by remember(g.id) { mutableStateOf(g.name) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp).padding(bottom = 120.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.CHEVRON_LEFT, size = 40.dp, onClick = onClose)
            Spacer(Modifier.width(10.dp))
            MonoText("WISHLIST // DETAIL", color = c.muted)
            Spacer(Modifier.weight(1f))
            g.productUrl?.let { url ->
                Pill("STORE", glyph = Glyph.EXTERNAL, height = 32.dp) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        with(shared) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.05f)
                    .sharedElement(rememberSharedContentState("wish-img-${g.id}"), anim)
                    .clip(RoundedCornerShape(28.dp)).glass(RoundedCornerShape(28.dp)),
            ) {
                GarmentThumb(g, Modifier.fillMaxSize().padding(18.dp))
                Badge(g.store ?: "WISHLIST", c.accent, Modifier.align(Alignment.TopStart).padding(14.dp), filled = true)
            }
        }
        Spacer(Modifier.height(14.dp))
        MonoText(g.brand.uppercase(), color = c.muted)
        Text(g.name, color = c.text, style = Cap0.type.display)
        Spacer(Modifier.height(4.dp))
        Text(inr(g.priceInr), color = c.text, style = Cap0.type.monoLarge)
        Spacer(Modifier.height(16.dp))

        // Closet Synergy ("Closet Unlock Metric")
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp)).padding(16.dp)) {
            MonoText("CLOSET SYNERGY SCORE", color = c.accent)
            Spacer(Modifier.height(8.dp))
            if (syn == null) MonoText("COMPUTING…") else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${syn.unlocks}", color = c.text, style = Cap0.type.monoHuge)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.padding(bottom = 6.dp)) {
                        MonoText("NEW OUTFITS", color = c.text)
                        MonoText("UNLOCKED", color = c.muted)
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${syn.paletteMatch}%", color = c.success, style = Cap0.type.monoLarge)
                        MonoText("PALETTE MATCH")
                    }
                }
                Spacer(Modifier.height(4.dp))
                MonoText("UNLOCKS ${syn.unlocks} NEW OUTFITS // ${syn.paletteMatch}% PALETTE MATCH", color = c.muted)
                Spacer(Modifier.height(12.dp))
                MonoText("PAIRS BEST WITH // YOUR CLOSET", color = c.text)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    syn.bestPairings.forEach { p ->
                        Column(Modifier.width(78.dp).tactile { app.equip(p, toggle = false) }) {
                            Box(Modifier.size(78.dp).clip(RoundedCornerShape(14.dp)).background(c.canvas.copy(alpha = 0.5f))) { GarmentThumb(p, Modifier.fillMaxSize()) }
                            Spacer(Modifier.height(3.dp))
                            MonoText(p.category.slot.label, color = c.muted)
                            Text(p.name, color = c.text, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SwatchStrip(listOfNotNull(g.primaryHex, g.secondaryHex, g.accentHex))
        Spacer(Modifier.height(14.dp))
        HardwareButton("TRY ON AVATAR", glyph = Glyph.STUDIO, modifier = Modifier.fillMaxWidth()) { app.tryOn(g) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HardwareButton("MARK AS PURCHASED", glyph = Glyph.CART, primary = false, modifier = Modifier.weight(1f)) { app.markPurchased(g); onClose() }
            HardwareButton("REMOVE", glyph = Glyph.TRASH, primary = false, modifier = Modifier.weight(0.6f)) { app.removeFromWishlist(g); onClose() }
        }
        Spacer(Modifier.height(18.dp))
        MonoText("EDIT DETAILS", color = c.muted)
        Spacer(Modifier.height(6.dp))
        Cap0TextField(name, { name = it }, "NAME", onSubmit = { app.updateGarment(g.copy(name = name)) })
        Spacer(Modifier.height(8.dp))
        Cap0TextField(price, { price = it.filter { ch -> ch.isDigit() }.take(7) }, "PRICE ₹", mono = true, keyboardType = KeyboardType.Number,
            onSubmit = { app.updateGarment(g.copy(priceInr = price.toIntOrNull())) })
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Category.entries.forEach { cat ->
                Pill(cat.label, selected = cat == g.category, height = 28.dp) { app.updateGarment(g.copy(category = cat, washThreshold = cat.washThreshold)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Pill("SAVE EDITS", glyph = Glyph.CHECK, tone = PillTone.SOLID, height = 32.dp) {
            app.updateGarment(g.copy(name = name.ifBlank { g.name }, priceInr = price.toIntOrNull()))
        }
        @Suppress("UNUSED_VARIABLE") val unused = vm to all
    }
}
