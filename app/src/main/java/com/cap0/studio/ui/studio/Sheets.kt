package com.cap0.studio.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.components.Cap0TextField
import com.cap0.studio.ui.components.GarmentThumb
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.ScoreDial
import com.cap0.studio.ui.components.SwatchStrip
import com.cap0.studio.ui.theme.Cap0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Cap0Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = Cap0.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.glassStrong,
        scrimColor = c.canvas.copy(alpha = 0.45f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(width = 38.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.muted.copy(alpha = 0.5f)))
        },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
            content()
        }
    }
}

@Composable
fun SaveFitSheet(vm: AppViewModel, snapshot: Bitmap?, azimuth: Float, onDismiss: () -> Unit) {
    val c = Cap0.colors
    val weather by vm.weather.collectAsStateWithLifecycle()
    val outfits by vm.outfits.collectAsStateWithLifecycle()
    val equipped by vm.equipped.collectAsStateWithLifecycle()
    val occasions = listOf("NIGHT OUT", "LATE DINNER", "OFFICE", "GALLERY", "WEEKEND", "TRAVEL", "DATE")
    var occasion by remember { mutableStateOf(occasions.first()) }
    var name by remember { mutableStateOf("${weather.city} ${occasions.first()} // %02d".format(outfits.size + 1)) }
    val score = remember(equipped) { vm.currentSynergy() }
    Cap0Sheet(onDismiss) {
        Text("SAVE FIT // FIT VAULT", color = c.accent, style = Cap0.type.monoSmall)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 120.dp, height = 160.dp).clip(RoundedCornerShape(18.dp)).background(c.canvas)) {
                if (snapshot != null) Image(snapshot.asImageBitmap(), "render", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(160.dp))
                else MonoText("NO RENDER", modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                ScoreDial(score, "SYNERGY")
                Spacer(Modifier.height(8.dp))
                MonoText(weather.tag, color = c.text)
                MonoText("${equipped.size} PIECES // ${equipped.values.count { it.isWishlist }} WISHLIST")
            }
        }
        Spacer(Modifier.height(12.dp))
        SwatchStrip(equipped.values.map { it.primaryHex }.distinct())
        Spacer(Modifier.height(14.dp))
        Cap0TextField(name, { name = it.uppercase() }, "FIT NAME", mono = true)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            occasions.forEach { o ->
                Pill(o, selected = o == occasion, height = 30.dp) {
                    val oldPrefix = "${weather.city} $occasion"
                    occasion = o
                    if (name.startsWith(oldPrefix)) name = name.replaceFirst(oldPrefix, "${weather.city} $o")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        HardwareButton("SAVE TO VAULT", glyph = Glyph.VAULT, modifier = Modifier.fillMaxWidth()) {
            vm.saveFit(name, occasion, snapshot, azimuth)
            onDismiss()
        }
    }
}

@Composable
fun LaundrySheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = Cap0.colors
    val garments by vm.garments.collectAsStateWithLifecycle()
    val inWash = garments.filter { it.inWash }
    val due = garments.filter { it.dueForWash }
    Cap0Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("LAUNDRY BASKET", color = c.text, style = Cap0.type.title)
            Spacer(Modifier.weight(1f))
            MonoText("${inWash.size} IN CYCLE", color = c.wash)
        }
        Spacer(Modifier.height(12.dp))
        if (inWash.isEmpty()) MonoText("BASKET EMPTY // EVERYTHING READY TO WEAR", color = c.muted)
        inWash.forEach { g -> LaundryRow(g, "RETURN") { vm.toggleWash(g.id) } }
        if (due.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            MonoText("DUE FOR WASH // AUTO-WEAR THRESHOLD", color = c.wash)
            Spacer(Modifier.height(6.dp))
            due.forEach { g -> LaundryRow(g, "TO WASH") { vm.toggleWash(g.id) } }
        }
        Spacer(Modifier.height(16.dp))
        HardwareButton("WASH COMPLETE // RETURN ALL TO CLOSET", glyph = Glyph.WASH, modifier = Modifier.fillMaxWidth(), enabled = inWash.isNotEmpty()) {
            vm.washComplete(); onDismiss()
        }
    }
}

@Composable
fun LaundryRow(g: com.cap0.studio.data.db.GarmentEntity, action: String, onAction: () -> Unit) {
    val c = Cap0.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        GarmentThumb(g, Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(c.canvas.copy(alpha = 0.4f)), showStatus = false)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(g.name, color = c.text, style = Cap0.type.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MonoText("WEARS SINCE WASH ${g.wearsSinceLastWash}/${g.washThreshold} // TOTAL ${g.wearCount}")
        }
        Pill(action, glyph = Glyph.WASH, tone = PillTone.WASH, height = 30.dp, onClick = onAction)
    }
}
