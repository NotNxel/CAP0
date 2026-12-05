package com.cap0.studio.ui.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.CategoryGroup
import com.cap0.studio.data.model.Slot
import com.cap0.studio.ui.AppViewModel
import com.cap0.studio.ui.components.Badge
import com.cap0.studio.ui.components.GarmentThumb
import com.cap0.studio.ui.components.Glyph
import com.cap0.studio.ui.components.GlyphIcon
import com.cap0.studio.ui.components.HardwareButton
import com.cap0.studio.ui.components.MonoText
import com.cap0.studio.ui.components.Pill
import com.cap0.studio.ui.components.PillTone
import com.cap0.studio.ui.components.SegmentedToggle
import com.cap0.studio.ui.components.glass
import com.cap0.studio.ui.components.hexColor
import com.cap0.studio.ui.components.tactile
import com.cap0.studio.ui.theme.Cap0
import com.cap0.studio.ui.theme.Motion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PEEK_DP = 146

fun inr(v: Int?): String = if (v == null) "₹—" else "₹" + "%,d".format(v)

@Composable
fun WardrobeDrawer(
    vm: AppViewModel,
    slotFilter: Slot?,
    onSlotFilter: (Slot?) -> Unit,
    expandRequest: Int,
    onSaveFit: () -> Unit,
    collapseRequest: Int = 0,
) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val density = LocalDensity.current
    val garments by vm.garments.collectAsStateWithLifecycle()
    val equipped by vm.equipped.collectAsStateWithLifecycle()
    var source by rememberSaveable { mutableStateOf(2) }      // 0 closet, 1 wishlist, 2 all mix
    var readyOnly by rememberSaveable { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    val screenHdp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    Box(Modifier.fillMaxWidth()) {
        val screenH = with(density) { screenHdp.dp.toPx() }
        val fullPx = screenH * 0.60f
        val peekPx = with(density) { PEEK_DP.dp.toPx() }
        val travel = fullPx - peekPx
        val offset = remember { Animatable(travel) } // travel = collapsed, 0 = expanded

        fun settle(velocity: Float) = scope.launch {
            val target = when {
                velocity < -900f -> 0f
                velocity > 900f -> travel
                offset.value < travel / 2 -> 0f
                else -> travel
            }
            if (target == 0f && offset.value != 0f || target == travel && offset.value != travel) h.tick()
            offset.animateTo(target, spring(dampingRatio = Motion.DAMPING, stiffness = Motion.STIFFNESS), initialVelocity = velocity)
        }
        LaunchedEffect(expandRequest) { if (expandRequest > 0) offset.animateTo(0f, spring(dampingRatio = Motion.DAMPING, stiffness = Motion.STIFFNESS)) }
        LaunchedEffect(collapseRequest) { if (collapseRequest > 0) offset.animateTo(travel, spring(dampingRatio = Motion.DAMPING, stiffness = Motion.STIFFNESS)) }

        val dragState = rememberDraggableState { d -> scope.launch { offset.snapTo((offset.value + d).coerceIn(0f, travel)) } }
        val expanded = offset.value < travel * 0.5f

        Column(
            Modifier
                .fillMaxWidth()
                .height(with(density) { (fullPx - offset.value).toDp() })
                .padding(horizontal = 8.dp)
                .glass(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 8.dp, bottomEnd = 8.dp), strong = expanded),
        ) {
            // ------------------------------------------------ handle + layer stack (drag region)
            Column(
                Modifier.fillMaxWidth()
                    .draggable(dragState, Orientation.Vertical, onDragStopped = { v -> settle(v) })
                    .padding(horizontal = 12.dp),
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.muted.copy(alpha = 0.5f)).tactile { settle(if (expanded) 2000f else -2000f) })
                }
                val cart = equipped.values.filter { it.isWishlist }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LAYER STACK", color = c.text, style = Cap0.type.label)
                    Spacer(Modifier.width(8.dp))
                    MonoText("${equipped.size} EQUIPPED", color = c.muted)
                    Spacer(Modifier.weight(1f))
                    if (cart.isNotEmpty()) {
                        GlyphIcon(Glyph.CART, c.accent, size = 14.dp)
                        Spacer(Modifier.width(4.dp))
                        MonoText("CART ${inr(cart.sumOf { it.priceInr ?: 0 })}", color = c.text)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LayerStack(equipped, onUnequip = { vm.unequip(it) }, onSlot = { onSlotFilter(it); settle(-2000f) })
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HardwareButton("SAVE THIS FIT", glyph = Glyph.BOOKMARK, modifier = Modifier.weight(1f), height = 40.dp, onClick = onSaveFit)
                    Spacer(Modifier.width(8.dp))
                    HardwareButton(if (expanded) "CLOSE" else "WARDROBE", glyph = if (expanded) Glyph.CHEVRON_DOWN else Glyph.HANGER, primary = false, height = 40.dp) {
                        settle(if (expanded) 2000f else -2000f)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // ------------------------------------------------ expanded body
            Column(Modifier.fillMaxWidth().weight(1f).alpha((1f - offset.value / travel).coerceIn(0f, 1f))) {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SegmentedToggle(listOf("MY CLOSET", "WISHLIST", "ALL MIX"), source, Modifier.weight(1.4f), height = 34.dp) { source = it }
                    SegmentedToggle(listOf("READY", "ALL"), if (readyOnly) 0 else 1, Modifier.weight(0.9f), height = 34.dp) { readyOnly = it == 0 }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("ALL", selected = slotFilter == null, height = 30.dp) { onSlotFilter(null) }
                    listOf(Slot.OUTER, Slot.TOP, Slot.BOTTOM, Slot.FOOTWEAR, Slot.HEAD, Slot.EYES, Slot.NECK, Slot.WRIST, Slot.WAIST).forEach { s ->
                        Pill(s.label, selected = slotFilter == s, height = 30.dp) { onSlotFilter(if (slotFilter == s) null else s) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val list = garments.asSequence()
                    .filter { !it.isRetired }
                    .filter { when (source) { 0 -> it.isOwned; 1 -> it.isWishlist; else -> true } }
                    .filter { !readyOnly || !it.inWash }
                    .filter { slotFilter == null || it.category.slot == slotFilter }
                    .sortedWith(compareBy<GarmentEntity> { it.category.group.ordinal }.thenByDescending { it.lastWornAt ?: it.createdAt })
                    .toList()
                if (list.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        MonoText(if (readyOnly) "NOTHING READY HERE // CHECK THE WASH OR SWITCH TO ALL" else "EMPTY // SCAN OR IMPORT A PIECE", color = c.muted)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(list, key = { it.id }) { g ->
                            GarmentCard(
                                g = g,
                                equipped = equipped[g.category.slot]?.id == g.id,
                                onTap = { vm.equip(g) },
                                onWash = { vm.toggleWash(g.id) },
                                onRetire = { vm.retire(listOf(g.id)) },
                                onDelete = { vm.deleteForever(listOf(g.id)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerStack(equipped: Map<Slot, GarmentEntity>, onUnequip: (Slot) -> Unit, onSlot: (Slot) -> Unit) {
    val c = Cap0.colors
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val order = listOf(Slot.OUTER, Slot.TOP, Slot.BOTTOM, Slot.FOOTWEAR, Slot.HEAD, Slot.EYES, Slot.NECK, Slot.WRIST, Slot.WAIST)
        order.forEach { slot ->
            val g = equipped[slot]
            if (g == null && slot.isAccessory) return@forEach
            Row(
                Modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (g != null) c.glassStrong else Color.Transparent)
                    .border(1.dp, if (g != null) c.glassBorder else c.muted.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                    .tactile(onLongClick = { if (g != null) onUnequip(slot) }) { onSlot(slot) }
                    .padding(start = 4.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (g != null) {
                    GarmentThumb(g, Modifier.size(36.dp), showStatus = false)
                    Spacer(Modifier.width(4.dp))
                } else {
                    Box(Modifier.padding(start = 6.dp, end = 6.dp).size(10.dp).clip(CircleShape).border(1.dp, c.muted, CircleShape))
                }
                Column {
                    MonoText(slot.label, color = c.muted)
                    if (g != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.name.take(16), color = c.text, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(4.dp))
                            when {
                                g.isWishlist -> Badge("WISHLIST ${inr(g.priceInr)}", c.accent)
                                g.inWash -> Badge("IN WASH", c.wash)
                                else -> Badge("OWNED", c.muted)
                            }
                        }
                    } else {
                        Text("EMPTY", color = c.muted, style = Cap0.type.caption)
                    }
                }
            }
        }
    }
}

@Composable
fun GarmentCard(
    g: GarmentEntity,
    equipped: Boolean,
    onTap: () -> Unit,
    onWash: () -> Unit,
    onRetire: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Cap0.colors
    val h = Cap0.haptics
    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    var widthPx by remember { mutableStateOf(1f) }
    var actions by remember { mutableStateOf(false) }
    val canWash = g.isOwned && g.washThreshold > 0
    Box(
        modifier.fillMaxWidth().aspectRatio(0.74f)
            .pointerInput(g.id) {
                widthPx = size.width.toFloat()
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val t = dx.value / widthPx
                        scope.launch {
                            when {
                                t > 0.32f && canWash -> { h.confirm(); onWash() }
                                t < -0.32f -> { h.confirm(); onRetire() }
                            }
                            dx.animateTo(0f, spring(dampingRatio = Motion.DAMPING, stiffness = Motion.STIFFNESS))
                        }
                    },
                    onDragCancel = { scope.launch { dx.animateTo(0f) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { dx.snapTo((dx.value + amount).coerceIn(-widthPx * 0.6f, widthPx * 0.6f)) }
                }
            },
    ) {
        // swipe backgrounds
        val t = dx.value / widthPx
        if (abs(t) > 0.02f) {
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                    .background(if (t > 0) c.wash.copy(alpha = 0.22f) else c.accent.copy(alpha = 0.22f)),
                contentAlignment = if (t > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Column(Modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(if (t > 0) Glyph.WASH else Glyph.ARCHIVE, if (t > 0) c.wash else c.accent, size = 22.dp)
                    MonoText(if (t > 0) (if (canWash) (if (g.inWash) "READY" else "WASH") else "—") else "RETIRE", color = c.text)
                }
            }
        }
        Column(
            Modifier.fillMaxSize()
                .offset { IntOffset(dx.value.roundToInt(), 0) }
                .glass(RoundedCornerShape(18.dp), strong = equipped)
                .then(if (equipped) Modifier.border(1.5.dp, c.accent, RoundedCornerShape(18.dp)) else Modifier)
                .tactile(onLongClick = { actions = true }, onClick = onTap)
                .padding(6.dp),
        ) {
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(c.canvas.copy(alpha = 0.35f))) {
                GarmentThumb(g, Modifier.fillMaxSize())
                if (equipped) {
                    Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                        GlyphIcon(Glyph.CHECK, Color.White, size = 12.dp, stroke = 2.4f)
                    }
                }
                if (g.dueForWash) Badge("DUE", c.wash, Modifier.align(Alignment.TopStart).padding(4.dp))
                Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(10.dp).clip(CircleShape).background(hexColor(g.primaryHex)).border(1.dp, c.glassBorder, CircleShape))
            }
            Spacer(Modifier.height(4.dp))
            Text(g.name, color = c.text, style = Cap0.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (g.isWishlist) MonoText(inr(g.priceInr), color = c.accent) else MonoText(g.category.label, color = c.muted)
                Spacer(Modifier.weight(1f))
                if (g.isWishlist) MonoText("WISH", color = c.muted)
            }
        }
        AnimatedVisibility(actions, enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).glass(RoundedCornerShape(18.dp), strong = true).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (canWash) Pill(if (g.inWash) "MARK READY" else "TO WASH", glyph = Glyph.WASH, tone = PillTone.WASH, height = 30.dp) { actions = false; onWash() }
                Pill("RETIRE", glyph = Glyph.ARCHIVE, height = 30.dp) { actions = false; onRetire() }
                Pill("DELETE", glyph = Glyph.TRASH, tone = PillTone.ACCENT, height = 30.dp) { actions = false; onDelete() }
                Pill("", glyph = Glyph.CLOSE, height = 28.dp) { actions = false }
            }
        }
    }
}

@Suppress("unused")
private fun groupLabel(g: CategoryGroup) = g.name

@Suppress("unused")
@Composable
private fun NavSpacer() = Spacer(Modifier.navigationBarsPadding().fillMaxHeight(0f))
