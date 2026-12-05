package com.cap0.studio.domain

import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.Category
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.FitType
import com.cap0.studio.data.model.Silhouette
import com.cap0.studio.data.model.Slot
import kotlin.math.abs
import kotlin.math.roundToInt

data class StyleContext(
    val prompt: String,
    val tempC: Int?,
    val condition: String? = null,
    val includeWishlist: Boolean,
    val focusItemId: Long? = null,
)

data class OutfitSuggestion(
    val title: String,
    val occasion: String,
    val items: Map<Slot, GarmentEntity>,
    val proportionScore: Int,
    val harmonyScore: Int,
    val overall: Int,
    val palette: List<String>,
    val notes: List<String>,
    val critique: String,
    val fit: FitState,
    val engine: String,
    val tempC: Int,
)

data class Synergy(
    val unlocks: Int,
    val paletteMatch: Int,
    val bestPairings: List<GarmentEntity>,
)

data class Occasion(
    val label: String,
    val formality: Float,
    val night: Boolean,
    val minimal: Boolean,
    val active: Boolean,
    val rain: Boolean,
    val travel: Boolean,
)

/**
 * Deterministic, offline stylist: colour harmony + silhouette proportion + weather + freshness.
 * Also the fallback when Gemini is not configured or unreachable.
 */
object StyleEngine {

    private val tempRegex = Regex("""(-?\d{1,2})\s*°?\s*[cC]\b""")

    fun parseTemp(prompt: String): Int? = tempRegex.find(prompt)?.groupValues?.get(1)?.toIntOrNull()

    fun parseOccasion(prompt: String, condition: String?): Occasion {
        val p = prompt.lowercase()
        fun has(vararg k: String) = k.any { p.contains(it) }
        val rain = has("rain", "monsoon", "drizzle") || (condition?.contains("RAIN") == true)
        return when {
            has("wedding", "formal", "black tie", "reception", "sangeet") -> Occasion("FORMAL EVENING", 0.86f, true, false, false, rain, false)
            has("interview", "office", "work", "meeting", "client", "presentation") -> Occasion("OFFICE", 0.68f, false, true, false, rain, false)
            has("gym", "run", "workout", "training", "sport", "hike") -> Occasion("ACTIVE", 0.08f, false, false, true, rain, false)
            has("gallery", "minimal", "museum", "exhibition", "architect") -> Occasion("GALLERY", 0.5f, false, true, false, rain, false)
            has("dinner", "date", "night", "club", "party", "bar", "cocktail", "late") -> Occasion("LATE DINNER", 0.56f, true, false, false, rain, false)
            has("airport", "travel", "flight", "train", "road trip") -> Occasion("TRANSIT", 0.32f, false, false, false, rain, true)
            has("brunch", "coffee", "weekend", "casual", "errand", "market") -> Occasion("WEEKEND", 0.3f, false, false, false, rain, false)
            else -> Occasion("DAILY", 0.42f, false, false, false, rain, false)
        }
    }

    private fun color(g: GarmentEntity) = ColorMath.parse(g.primaryHex)

    fun proportion(top: GarmentEntity?, bottom: GarmentEntity?, outer: GarmentEntity?): Float {
        if (top == null || bottom == null) return 0.7f
        val t = outer?.silhouette ?: top.silhouette
        val b = bottom.silhouette
        var p = when (t to b) {
            Silhouette.RELAXED to Silhouette.SLIM -> 0.97f
            Silhouette.RELAXED to Silhouette.REGULAR -> 0.92f
            Silhouette.REGULAR to Silhouette.SLIM -> 0.9f
            Silhouette.REGULAR to Silhouette.REGULAR -> 0.86f
            Silhouette.SLIM to Silhouette.RELAXED -> 0.9f
            Silhouette.REGULAR to Silhouette.RELAXED -> 0.84f
            Silhouette.SLIM to Silhouette.REGULAR -> 0.85f
            Silhouette.RELAXED to Silhouette.RELAXED -> 0.78f
            else -> 0.8f
        }
        if (bottom.category == Category.SHORTS && t == Silhouette.RELAXED) p += 0.02f
        if (outer != null && outer.category == Category.COAT && bottom.category == Category.SHORTS) p -= 0.25f
        return p.coerceIn(0f, 1f)
    }

    private fun freshness(items: List<GarmentEntity>, now: Long): Float {
        if (items.isEmpty()) return 1f
        return items.map { g ->
            var f = 1f
            if (g.washThreshold > 0) f -= 0.45f * (g.wearsSinceLastWash.toFloat() / g.washThreshold).coerceAtMost(1.2f)
            val last = g.lastWornAt
            if (last != null && now - last < 2L * 86_400_000) f -= 0.12f
            f
        }.average().toFloat().coerceIn(0f, 1f)
    }

    private fun weatherFit(top: GarmentEntity, bottom: GarmentEntity, foot: GarmentEntity, outer: GarmentEntity?, temp: Int, rain: Boolean): Float {
        val needed = ((26f - temp) / 14f).coerceIn(0f, 1f)
        val warmth = top.category.warmth + (outer?.category?.warmth ?: 0f) * 0.9f + bottom.category.warmth * 0.3f
        var w = 1f - abs(warmth - needed * 1.25f) * 0.55f
        if (bottom.category == Category.SHORTS && temp < 21) w -= 0.35f
        if (foot.category == Category.BOOTS && temp > 31) w -= 0.2f
        if (outer != null && temp > 29) w -= 0.3f
        if (top.category == Category.KNIT && temp > 28) w -= 0.25f
        if (rain && foot.category == Category.BOOTS) w += 0.08f
        if (rain && bottom.category == Category.SHORTS) w -= 0.1f
        return w.coerceIn(0f, 1f)
    }

    fun scoreCore(
        top: GarmentEntity, bottom: GarmentEntity, foot: GarmentEntity, outer: GarmentEntity?,
        occ: Occasion, temp: Int, now: Long,
    ): Triple<Float, Float, Float> {
        val colors = listOfNotNull(outer, top, bottom, foot).map(::color)
        var h = ColorMath.outfitHarmony(colors)
        if (occ.minimal) {
            val neutrals = colors.count { ColorMath.isNeutral(it) || ColorMath.isDenim(it) }
            h += 0.04f * neutrals - 0.08f * (colors.size - neutrals)
        }
        val forms = listOfNotNull(outer, top, bottom, foot).map { it.category.formality }
        var f = 1f - abs(forms.average().toFloat() - occ.formality) * 1.6f
        if (occ.active && (foot.category == Category.BOOTS || top.category == Category.SHIRT)) f -= 0.35f
        if ((top.category == Category.HOODIE || top.category == Category.CREWNECK) && occ.formality > 0.6f) f -= if (top.category == Category.HOODIE) 0.3f else 0.2f
        if (top.pattern == com.cap0.studio.data.model.FabricPattern.GRAPHIC && occ.formality > 0.6f) f -= 0.25f
        val w = weatherFit(top, bottom, foot, outer, temp, occ.rain)
        val p = proportion(top, bottom, outer)
        val r = freshness(listOfNotNull(outer, top, bottom, foot), now)
        val overall = 0.34f * h.coerceIn(0f, 1f) + 0.22f * f.coerceIn(0f, 1f) + 0.18f * w + 0.16f * p + 0.10f * r
        return Triple(overall, h.coerceIn(0f, 1f), p)
    }

    fun suggest(all: List<GarmentEntity>, ctx: StyleContext, count: Int = 3): List<OutfitSuggestion> {
        val now = System.currentTimeMillis()
        val pool = all.filter { it.isWearable || (ctx.includeWishlist && it.isWishlist && !it.isRetired) }
            .filter { it.isOwned || ctx.includeWishlist }
        val occ = parseOccasion(ctx.prompt, ctx.condition)
        val temp = parseTemp(ctx.prompt) ?: ctx.tempC ?: 26
        val focus = ctx.focusItemId?.let { id -> pool.firstOrNull { it.id == id } }

        fun bySlot(s: Slot) = pool.filter { it.category.slot == s }
        fun shortlist(s: Slot, n: Int): List<GarmentEntity> {
            val list = bySlot(s)
            val ranked = list.sortedByDescending { g ->
                1f - abs(g.category.formality - occ.formality) + (if (g.id == focus?.id) 5f else 0f) -
                    (if (g.washThreshold > 0) g.wearsSinceLastWash.toFloat() / g.washThreshold * 0.3f else 0f)
            }
            return ranked.take(n)
        }

        val tops = shortlist(Slot.TOP, 9)
        val bottoms = shortlist(Slot.BOTTOM, 8)
        val feet = shortlist(Slot.FOOTWEAR, 6)
        val outers: List<GarmentEntity?> = listOf<GarmentEntity?>(null) + shortlist(Slot.OUTER, 6)
        if (tops.isEmpty() || bottoms.isEmpty() || feet.isEmpty()) return emptyList()

        data class Combo(val top: GarmentEntity, val bottom: GarmentEntity, val foot: GarmentEntity, val outer: GarmentEntity?, val score: Float, val h: Float, val p: Float)

        val combos = ArrayList<Combo>()
        for (t in tops) for (b in bottoms) for (f in feet) for (o in outers) {
            if (focus != null && listOf(t, b, f, o).none { it?.id == focus.id } && !focus.category.slot.isAccessory) continue
            val (s, h, p) = scoreCore(t, b, f, o, occ, temp, now)
            val outerBias = when {
                o == null && temp <= 18 -> -0.08f
                o != null && temp in 19..25 && (occ.night || occ.formality > 0.6f) -> 0.03f
                else -> 0f
            }
            val wishBias = listOf(t, b, f, o).count { it?.isWishlist == true } * (if (ctx.includeWishlist) 0.015f else -1f)
            combos += Combo(t, b, f, o, s + outerBias + wishBias, h, p)
        }
        combos.sortByDescending { it.score }

        val picked = ArrayList<Combo>()
        for (c in combos) {
            if (picked.size >= count) break
            val distinct = picked.all { p ->
                listOf(p.top.id != c.top.id, p.bottom.id != c.bottom.id, p.foot.id != c.foot.id, p.outer?.id != c.outer?.id).count { it } >= 2
            }
            if (distinct) picked += c
        }
        return picked.mapIndexed { idx, c ->
            val items = LinkedHashMap<Slot, GarmentEntity>()
            c.outer?.let { items[Slot.OUTER] = it }
            items[Slot.TOP] = c.top; items[Slot.BOTTOM] = c.bottom; items[Slot.FOOTWEAR] = c.foot
            pickAccessories(pool, items, occ, temp, focus).forEach { (s, g) -> items[s] = g }
            build(items, occ, temp, c.score, c.h, c.p, idx, "OFFLINE HARMONY ENGINE")
        }
    }

    private fun pickAccessories(pool: List<GarmentEntity>, items: Map<Slot, GarmentEntity>, occ: Occasion, temp: Int, focus: GarmentEntity?): Map<Slot, GarmentEntity> {
        val out = LinkedHashMap<Slot, GarmentEntity>()
        val anchor = items[Slot.TOP]?.let(::color) ?: return out
        fun best(cands: List<GarmentEntity>): GarmentEntity? =
            cands.maxByOrNull { ColorMath.pairHarmony(color(it), anchor) + (if (it.id == focus?.id) 5f else 0f) }

        val metals = pool.filter { it.category.isMetalHardware }
        val watch = best(metals.filter { it.category.slot == Slot.WRIST })
        val wantsWatch = occ.formality >= 0.35f || focus?.category?.slot == Slot.WRIST
        if (watch != null && wantsWatch) out[Slot.WRIST] = watch
        val gold = watch?.let { ColorMath.isGoldTone(color(it)) }
        val neck = pool.filter { it.category.slot == Slot.NECK }
            .sortedByDescending { (if (gold == null || ColorMath.isGoldTone(color(it)) == gold) 1f else 0f) + (if (it.id == focus?.id) 5f else 0f) }
            .firstOrNull()
        val topCat = items[Slot.TOP]?.category
        if (neck != null && (occ.night || topCat == Category.TEE || focus?.id == neck.id) && occ.formality < 0.8f && !occ.active) out[Slot.NECK] = neck
        val head = pool.filter { it.category.slot == Slot.HEAD }
        val beanie = head.firstOrNull { it.category == Category.BEANIE }
        val cap = head.firstOrNull { it.category == Category.CAP }
        when {
            focus != null && focus.category.slot == Slot.HEAD -> out[Slot.HEAD] = focus
            temp <= 17 && beanie != null && occ.formality < 0.6f -> out[Slot.HEAD] = beanie
            cap != null && (occ.active || occ.travel || (occ.formality < 0.35f && !occ.night)) -> out[Slot.HEAD] = cap
        }
        val shades = pool.firstOrNull { it.category == Category.SUNGLASSES }
        if (shades != null && (!occ.night && !occ.rain && (occ.minimal || occ.formality < 0.5f) || focus?.id == shades.id)) out[Slot.EYES] = shades
        val bottomCat = items[Slot.BOTTOM]?.category
        val belt = pool.firstOrNull { it.category == Category.BELT }
        val bag = pool.firstOrNull { it.category == Category.BAG }
        when {
            focus != null && focus.category.slot == Slot.WAIST -> out[Slot.WAIST] = focus
            bag != null && occ.travel -> out[Slot.WAIST] = bag
            belt != null && (bottomCat == Category.PANTS || bottomCat == Category.JEANS) && (topCat == Category.SHIRT || occ.formality >= 0.55f) -> out[Slot.WAIST] = belt
        }
        return out
    }

    fun defaultFit(items: Map<Slot, GarmentEntity>, occ: Occasion, temp: Int): FitState {
        val top = items[Slot.TOP]
        val bottom = items[Slot.BOTTOM]
        val tucked = top?.category == Category.SHIRT && (occ.formality >= 0.5f) || (top?.category == Category.TEE && bottom?.silhouette == Silhouette.RELAXED && occ.minimal)
        val fitType = when (top?.silhouette) {
            Silhouette.RELAXED -> FitType.OVERSIZED
            Silhouette.SLIM -> FitType.SLIM
            else -> FitType.REGULAR
        }
        return FitState(
            tucked = tucked,
            fitType = fitType,
            zipped = temp <= 18 && items[Slot.OUTER] != null,
            cuffed = bottom?.category == Category.JEANS && items[Slot.FOOTWEAR]?.category == Category.BOOTS,
        )
    }

    fun build(
        items: Map<Slot, GarmentEntity>, occ: Occasion, temp: Int, score: Float, harmony: Float, prop: Float, idx: Int, engine: String,
    ): OutfitSuggestion {
        val palette = items.values.filter { !it.category.slot.isAccessory }.map { it.primaryHex } +
            items.values.filter { it.category.slot.isAccessory }.take(2).map { it.primaryHex }
        val notes = ArrayList<String>()
        val core = listOfNotNull(items[Slot.OUTER], items[Slot.TOP], items[Slot.BOTTOM], items[Slot.FOOTWEAR])
        val neutral = core.firstOrNull { ColorMath.isNeutral(color(it)) }
        val accent = core.firstOrNull { !ColorMath.isNeutral(color(it)) && it.id != neutral?.id }
        if (neutral != null && accent != null) {
            notes += "Tonal anchor: the ${ColorMath.colorName(color(neutral))} ${neutral.category.label.lowercase()} grounds the ${ColorMath.colorName(color(accent))} ${accent.category.label.lowercase()}."
        } else if (neutral != null) {
            notes += "Monochrome column: ${core.joinToString(" / ") { ColorMath.colorName(color(it)) }} reads long and deliberate."
        } else if (accent != null) {
            notes += "Colour-forward: ${core.joinToString(" + ") { ColorMath.colorName(color(it)) }} — keep accessories quiet."
        }
        val metals = items.values.filter { it.category.isMetalHardware }
        if (metals.size >= 2) {
            val tones = metals.map { if (ColorMath.isGoldTone(color(it))) "gold" else "steel" }.distinct()
            notes += if (tones.size == 1) "Hardware aligned: ${metals.joinToString(" + ") { it.category.label.lowercase() }} share one ${tones.first()} tone."
            else "Mixed metals: ${tones.joinToString(" / ")} — intentional, but keep it to two pieces."
        } else if (metals.size == 1) {
            notes += "Single hardware point: the ${metals.first().name.lowercase()} carries the detail."
        }
        val top = items[Slot.TOP]; val bottom = items[Slot.BOTTOM]; val outer = items[Slot.OUTER]
        if (top != null && bottom != null) {
            notes += when ((outer ?: top).silhouette to bottom.silhouette) {
                Silhouette.RELAXED to Silhouette.SLIM -> "Proportion: relaxed volume up top over a slim leg keeps the line sharp."
                Silhouette.RELAXED to Silhouette.RELAXED -> "Proportion: full volume head-to-toe — a tuck or cuff restores the waist."
                Silhouette.SLIM to Silhouette.RELAXED -> "Proportion: fitted top, wide leg — an editorial inverted triangle."
                else -> "Proportion: balanced regular lines — quiet and repeatable."
            }
        }
        notes += when {
            outer != null && temp <= 18 -> "Weather: ${temp}°C calls for the ${outer.category.label.lowercase()} — zip it after sundown."
            outer != null -> "Weather: ${temp}°C — the ${outer.category.label.lowercase()} stays open as a light layer."
            temp >= 30 -> "Weather: ${temp}°C — single layer, breathable fabrics only."
            else -> "Weather: ${temp}°C — no outer layer needed."
        }
        val wish = items.values.filter { it.isWishlist }
        if (wish.isNotEmpty()) notes += "Wishlist in play: ${wish.joinToString { it.name }} (₹${wish.sumOf { it.priceInr ?: 0 }})."

        val fit = defaultFit(items, occ, temp)
        val pScore = (prop * 100).roundToInt().coerceIn(40, 99)
        val hScore = (harmony * 100).roundToInt().coerceIn(30, 99)
        val overall = (score * 100).roundToInt().coerceIn(35, 99)
        val title = "${occ.label} // %02d".format(idx + 1)
        val critique = buildString {
            append(if (overall >= 85) "Strong, wearable look. " else if (overall >= 72) "Solid foundation. " else "Workable, with caveats. ")
            if (top != null) append("The ${ColorMath.colorName(color(top))} ${top.category.label.lowercase()} sets the tone")
            if (bottom != null) append(" against ${ColorMath.colorName(color(bottom))} ${bottom.category.label.lowercase()}")
            append(". ")
            append(if (fit.tucked) "Wear it tucked to define the waist" else "Leave it untucked for an easy drape")
            append(if (fit.cuffed) " and cuff the hem over the boots." else ".")
        }
        return OutfitSuggestion(title, occ.label, items, pScore, hScore, overall, palette, notes.take(5), critique, fit, engine, temp)
    }

    /** "Closet Unlock Metric" for a wishlist piece. */
    fun synergy(item: GarmentEntity, all: List<GarmentEntity>): Synergy {
        val closet = all.filter { it.isOwned && !it.isRetired && it.id != item.id }
        val now = System.currentTimeMillis()
        val occ = Occasion("DAILY", 0.45f, false, false, false, false, false)
        val tops = closet.filter { it.category.slot == Slot.TOP }
        val bottoms = closet.filter { it.category.slot == Slot.BOTTOM }
        val feet = closet.filter { it.category.slot == Slot.FOOTWEAR }
        val outers = closet.filter { it.category.slot == Slot.OUTER }
        val threshold = 0.66f
        var unlocks = 0
        fun ok(t: GarmentEntity, b: GarmentEntity, f: GarmentEntity, o: GarmentEntity?) =
            scoreCore(t, b, f, o, occ, 24, now).first >= threshold
        when (item.category.slot) {
            Slot.TOP -> for (b in bottoms) for (f in feet) {
                if (ok(item, b, f, null)) unlocks++
                for (o in outers) if (ok(item, b, f, o)) unlocks++
            }
            Slot.BOTTOM -> for (t in tops) for (f in feet) {
                if (ok(t, item, f, null)) unlocks++
                for (o in outers) if (ok(t, item, f, o)) unlocks++
            }
            Slot.FOOTWEAR -> for (t in tops) for (b in bottoms) if (ok(t, b, item, null)) unlocks++
            Slot.OUTER -> for (t in tops) for (b in bottoms) for (f in feet) if (ok(t, b, f, item)) unlocks++
            else -> for (t in tops) for (b in bottoms) {
                val h = (ColorMath.pairHarmony(color(item), color(t)) + ColorMath.pairHarmony(color(item), color(b))) / 2f
                if (h >= 0.72f) unlocks++
            }
        }
        val pairs = closet.map { it to ColorMath.pairHarmony(color(item), color(it)) }.sortedByDescending { it.second }
        val topShare = pairs.take((pairs.size * 0.6f).roundToInt().coerceAtLeast(1))
        val match = if (topShare.isEmpty()) 0 else (topShare.map { it.second }.average() * 100).roundToInt().coerceIn(0, 99)
        val best = pairs.filter { it.first.category.slot != item.category.slot }
            .distinctBy { it.first.category.slot }
            .let { firstPerSlot -> firstPerSlot + pairs.filter { p -> p.first.category.slot != item.category.slot && firstPerSlot.none { it.first.id == p.first.id } } }
            .take(6).map { it.first }
        return Synergy(unlocks, match, best)
    }
}
