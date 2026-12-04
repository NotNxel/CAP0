@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.cap0.studio.ui.vault

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.db.SavedOutfitEntity
import com.cap0.studio.domain.ColorMath
import com.cap0.studio.domain.OutfitResolver
import com.cap0.studio.domain.PieceState
import com.cap0.studio.domain.ResolvedOutfit
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.components.Badge
import com.cap0.studio.ui.components.GarmentThumb
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphButton
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.HatchOverlay
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.SectionHeader
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.hexColor
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.studio.LaundryRow
import com.cap0.studio.ui.studio.inr
import com.cap0.studio.ui.theme.Cap0
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DAY = 86_400_000L

@Composable
fun VaultScreen(app: AppViewModel) {
    val c = Cap0.colors
    val garments by app.garments.collectAsStateWithLifecycle()
    val outfits by app.outfits.collectAsStateWithLifecycle()
    val panelReq by app.panelRequest.collectAsStateWithLifecycle()
    val byId = remember(garments) { garments.associateBy { it.id } }
    var laundryOpen by rememberSaveable { mutableStateOf(true) }
    var selectMode by rememberSaveable { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(panelReq) {
        if (panelReq == "laundry") { laundryOpen = true; listState.animateScrollToItem(1); app.panelRequest.value = null }
    }

    val now = System.currentTimeMillis()
    val inWash = garments.filter { it.inWash }
    val due = garments.filter { it.dueForWash }
    val active = garments.filter { it.isOwned && !it.isRetired }
    val retired = garments.filter { it.isRetired }
    val underworn = active.filter { g -> (g.lastWornAt ?: g.createdAt) < now - 90 * DAY && !g.inWash }

    Box(Modifier.fillMaxSize().background(c.canvas)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = if (selectMode) 200.dp else 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("05 //", color = c.accent, style = Cap0.type.mono)
                        Spacer(Modifier.width(6.dp))
                        Text("VAULT", color = c.text, style = Cap0.type.display)
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            MonoText("${active.size} ACTIVE · ${inWash.size} WASH · ${retired.size} ARCHIVED", color = c.muted)
                            MonoText("${outfits.size} SAVED FITS", color = c.text)
                        }
                    }
                }
            }

            // ---------------------------------------------------------------- laundry basket
            item {
                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).animateContentSize().padding(14.dp)) {
                    Row(Modifier.fillMaxWidth().tactile { laundryOpen = !laundryOpen }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(c.wash.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                            GlyphIcon(Glyph.WASH, c.wash, size = 18.dp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("THE LAUNDRY BASKET", color = c.text, style = Cap0.type.label)
                            MonoText("WASH CYCLE MANAGER // ${inWash.size} IN CYCLE · ${due.size} DUE", color = c.wash)
                        }
                        GlyphIcon(if (laundryOpen) Glyph.CHEVRON_UP else Glyph.CHEVRON_DOWN, c.muted, size = 18.dp)
                    }
                    AnimatedVisibility(laundryOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Column(Modifier.padding(top = 10.dp)) {
                            if (inWash.isEmpty()) MonoText("BASKET EMPTY // EVERYTHING IS READY", color = c.muted)
                            inWash.forEach { g -> LaundryRow(g, "RETURN") { app.toggleWash(g.id) } }
                            if (due.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                MonoText("DUE FOR WASH // AUTO-WEAR COUNTER", color = c.wash)
                                due.forEach { g -> LaundryRow(g, "TO WASH") { app.toggleWash(g.id) } }
                            }
                            Spacer(Modifier.height(10.dp))
                            HardwareButton("WASH COMPLETE // RETURN ALL TO CLOSET", glyph = Glyph.WASH, enabled = inWash.isNotEmpty(), modifier = Modifier.fillMaxWidth(), height = 44.dp) {
                                app.washComplete()
                            }
                        }
                    }
                }
            }

            // ---------------------------------------------------------------- lookbook
            item { SectionHeader("A", "SAVED OUTFITS // THE FIT VAULT") }
            if (outfits.isEmpty()) item { MonoText("NO SAVED FITS YET // TAP SAVE FIT IN THE STUDIO") }
            items(outfits, key = { "o${it.id}" }) { o ->
                val r = OutfitResolver.resolve(o, byId)
                OutfitCard(r,
                    onLoad = { app.loadOutfit(o) },
                    onLog = { app.logOutfit(o) },
                    onShare = { scope.launch { shareOutfit(context, r) } },
                    onDelete = { app.deleteOutfit(o) })
            }

            // ---------------------------------------------------------------- declutter
            item { SectionHeader("B", "UNDERWORN // DECLUTTER CANDIDATES") }
            if (underworn.isEmpty()) item { MonoText("NOTHING UNTOUCHED FOR 90+ DAYS // CLOSET IN ROTATION") }
            items(underworn, key = { "u${it.id}" }) { g ->
                val days = ((now - (g.lastWornAt ?: g.createdAt)) / DAY).toInt()
                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(c.canvas.copy(alpha = 0.5f))) { GarmentThumb(g, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, color = c.text, style = Cap0.type.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MonoText("UNTOUCHED ${days}D // WORN ${g.wearCount}×", color = c.accent)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                        Pill("STYLE IT NOW", glyph = Glyph.SPARK, tone = PillTone.SOLID, height = 28.dp) { app.styleIt(g) }
                        Pill("REMOVE ITEM", glyph = Glyph.ARCHIVE, height = 28.dp) { app.retire(listOf(g.id)) }
                    }
                }
            }

            // ---------------------------------------------------------------- lifecycle manager
            item {
                SectionHeader("C", "REMOVE OLD CLOTHES") {
                    Pill(if (selectMode) "DONE" else "SELECT ITEMS TO REMOVE", glyph = if (selectMode) Glyph.CHECK else Glyph.GRID,
                        tone = if (selectMode) PillTone.SOLID else PillTone.GLASS, height = 30.dp) {
                        selectMode = !selectMode; selected.clear()
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 4) {
                    active.forEach { g ->
                        val sel = g.id in selected
                        Box(
                            Modifier.weight(1f).aspectRatio(0.8f).clip(RoundedCornerShape(16.dp))
                                .glass(RoundedCornerShape(16.dp))
                                .then(if (sel) Modifier.border(2.dp, c.accent, RoundedCornerShape(16.dp)) else Modifier)
                                .tactile {
                                    if (selectMode) { if (sel) selected.remove(g.id) else selected.add(g.id) } else app.tryOn(g)
                                },
                        ) {
                            GarmentThumb(g, Modifier.fillMaxSize())
                            if (selectMode) {
                                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(CircleShape)
                                    .background(if (sel) c.accent else c.canvas.copy(alpha = 0.6f)).border(1.dp, c.text.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center) { if (sel) GlyphIcon(Glyph.CHECK, Color.White, size = 12.dp, stroke = 2.4f) }
                            }
                            MonoText(g.category.label, color = c.muted, modifier = Modifier.align(Alignment.BottomStart).padding(5.dp))
                        }
                    }
                    repeat((4 - active.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (retired.isNotEmpty()) {
                item { SectionHeader("D", "ARCHIVE // RETIRED ITEMS") }
                items(retired, key = { "r${it.id}" }) { g ->
                    Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))) { GarmentThumb(g, Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.name, color = c.muted, style = Cap0.type.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MonoText("RETIRED · HISTORY KEPT IN SAVED FITS", color = c.muted)
                        }
                        GlyphButton(Glyph.RESTORE, size = 36.dp) { app.restore(listOf(g.id)) }
                        Spacer(Modifier.width(6.dp))
                        GlyphButton(Glyph.TRASH, size = 36.dp, tint = c.accent) { app.deleteForever(listOf(g.id)) }
                    }
                }
            }
        }

        // batch action bar
        AnimatedVisibility(selectMode, modifier = Modifier.align(Alignment.BottomCenter), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 84.dp)
                    .glass(RoundedCornerShape(20.dp), strong = true, elevation = 10.dp).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonoText("${selected.size} SELECTED", color = c.text, modifier = Modifier.weight(1f))
                HardwareButton("RETIRE", glyph = Glyph.ARCHIVE, primary = false, enabled = selected.isNotEmpty(), height = 40.dp) {
                    app.retire(selected.toList()); selected.clear(); selectMode = false
                }
                Spacer(Modifier.width(8.dp))
                HardwareButton("DELETE", glyph = Glyph.TRASH, enabled = selected.isNotEmpty(), height = 40.dp) {
                    app.deleteForever(selected.toList()); selected.clear(); selectMode = false
                }
            }
        }
    }
}

@Composable
private fun OutfitCard(r: ResolvedOutfit, onLoad: () -> Unit, onLog: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val c = Cap0.colors
    val o = r.outfit
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(12.dp)) {
        Row {
            Box(
                Modifier.size(width = 120.dp, height = 168.dp).clip(RoundedCornerShape(18.dp))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.canvasGlow, c.canvas))),
            ) {
                val render = o.renderPath?.takeIf { File(it).exists() }
                if (render != null) {
                    AsyncImage(File(render), o.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Collage(r, Modifier.fillMaxSize())
                }
                if (r.inWash > 0) HatchOverlay(Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(o.name, color = c.text, style = Cap0.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                MonoText("${o.occasion.ifBlank { "FIT" }} // ${o.weatherTag}", color = c.muted, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${o.synergyScore}", color = c.text, style = Cap0.type.monoLarge)
                    Spacer(Modifier.width(4.dp))
                    MonoText("AI SYNERGY", modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (r.wearable) Badge("READY", c.success, filled = true)
                    if (r.inWash > 0) Badge("${r.inWash} ITEM IN WASH", c.wash, filled = true)
                    if (r.wishlistCount > 0) Badge("WISHLIST ${inr(r.wishlistTotal)}", c.accent)
                    if (r.retired > 0) Badge("ITEM RETIRED", c.muted)
                    if (r.removed > 0) Badge("REMOVED PIECE", c.danger)
                }
                Spacer(Modifier.height(6.dp))
                MonoText("WORN ${o.timesWorn}× ${o.lastWornAt?.let { "· LAST ${((System.currentTimeMillis() - it) / DAY)}D AGO" } ?: ""}", color = c.muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            r.pieces.forEach { p ->
                val col = when (p.state) {
                    PieceState.READY -> c.text
                    PieceState.IN_WASH -> c.wash
                    PieceState.WISHLIST -> c.accent
                    PieceState.RETIRED, PieceState.REMOVED -> c.muted
                }
                Row(
                    Modifier.height(30.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, col.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(hexColor(p.garment?.primaryHex ?: p.ref.hexSnapshot)))
                    Spacer(Modifier.width(5.dp))
                    MonoText(
                        when (p.state) {
                            PieceState.REMOVED -> "REMOVED PIECE"
                            PieceState.RETIRED -> "RETIRED · ${p.ref.nameSnapshot.take(14)}"
                            else -> (p.garment?.name ?: p.ref.nameSnapshot).take(18)
                        },
                        color = col,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HardwareButton("LOAD IN 3D STUDIO", glyph = Glyph.STUDIO, height = 40.dp, modifier = Modifier.weight(1f), onClick = onLoad)
            HardwareButton("LOG TODAY", glyph = Glyph.CHECK, primary = false, height = 40.dp, onClick = onLog)
            GlyphButton(Glyph.SHARE, size = 40.dp, onClick = onShare)
            GlyphButton(Glyph.TRASH, size = 40.dp, tint = c.muted, onClick = onDelete)
        }
    }
}

@Composable
private fun Collage(r: ResolvedOutfit, modifier: Modifier) {
    val c = Cap0.colors
    val pieces = r.pieces.filter { it.garment != null }.take(4)
    Column(modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        pieces.chunked(2).forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { p ->
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(10.dp)).background(c.glass)) {
                        GarmentThumb(p.garment!!, Modifier.fillMaxSize(), showStatus = false)
                    }
                }
            }
        }
    }
}

/** Shares the saved 3D studio render (or a generated spec card) through the Android share sheet. */
private suspend fun shareOutfit(context: Context, r: ResolvedOutfit) {
    val o = r.outfit
    val file = withContext(Dispatchers.IO) {
        val render = o.renderPath?.let { File(it) }?.takeIf { it.exists() }
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val out = File(dir, "cap0_fit_${o.id}.png")
        val bmp = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(0xFF070708.toInt())
        if (render != null) {
            android.graphics.BitmapFactory.decodeFile(render.path)?.let { src ->
                val scale = minOf(1080f / src.width, 1050f / src.height)
                val w = src.width * scale; val h = src.height * scale
                cv.drawBitmap(src, null, android.graphics.RectF((1080 - w) / 2, 40f, (1080 + w) / 2, 40f + h), Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
        val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F4F6.toInt(); textSize = 34f; typeface = Typeface.MONOSPACE }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F4F6.toInt(); textSize = 58f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        cv.drawText(o.name, 56f, 1150f, title)
        cv.drawText("${o.occasion} // ${o.weatherTag} // SYNERGY ${o.synergyScore}", 56f, 1205f, mono)
        var x = 56f
        r.pieces.forEach { p ->
            cv.drawRect(x, 1240f, x + 70f, 1290f, Paint().apply { color = ColorMath.parse(p.garment?.primaryHex ?: p.ref.hexSnapshot) })
            x += 82f
        }
        val orange = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF3B1D.toInt(); strokeWidth = 6f }
        cv.drawText("CAP0", 900f, 1290f, title.apply { textSize = 44f })
        cv.drawLine(968f, 1290f, 1024f, 1250f, orange)
        java.io.FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        out
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "${o.name} — styled in CAP0")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share fit").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Suppress("unused")
private fun GarmentEntity.short() = name.take(12)
