package com.cap0.studio.ai

import android.util.Log
import com.cap0.studio.data.db.GarmentEntity
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.FitType
import com.cap0.studio.data.model.Slot
import com.cap0.studio.domain.ColorMath
import com.cap0.studio.domain.OutfitSuggestion
import com.cap0.studio.domain.StyleContext
import com.cap0.studio.domain.StyleEngine
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.generationConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
private data class AiOutfit(
    val title: String = "",
    val itemIds: List<Long> = emptyList(),
    val proportionScore: Int = 80,
    val harmonyScore: Int = 80,
    val cohesionNotes: List<String> = emptyList(),
    val critique: String = "",
    val tucked: Boolean = false,
    val fit: String = "REGULAR",
    val zipped: Boolean = false,
    val cuffed: Boolean = false,
)

@Serializable
private data class AiResponse(val outfits: List<AiOutfit> = emptyList())

/**
 * Gemini stylist (Google AI Android SDK, structured JSON output). If the SDK call fails we retry
 * once over REST; callers fall back to the offline [StyleEngine] on any error.
 */
class GeminiStylist(http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = http.newBuilder().callTimeout(45, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).build()

    suspend fun suggest(apiKey: String, model: String, all: List<GarmentEntity>, ctx: StyleContext): List<OutfitSuggestion> {
        val pool = all.filter { it.isWearable || (ctx.includeWishlist && it.isWishlist && !it.isRetired) }
            .filter { it.isOwned || ctx.includeWishlist }
        val prompt = buildPrompt(pool, ctx)
        val text = runCatching { viaSdk(apiKey, model, prompt) }
            .onFailure { Log.w(TAG, "SDK call failed, trying REST: ${it.message}") }
            .getOrNull() ?: viaRest(apiKey, model, prompt)
        val parsed = json.decodeFromString(AiResponse.serializer(), extractJson(text))
        val byId = pool.associateBy { it.id }
        val occ = StyleEngine.parseOccasion(ctx.prompt, ctx.condition)
        val temp = StyleEngine.parseTemp(ctx.prompt) ?: ctx.tempC ?: 26
        val offline by lazy { StyleEngine.suggest(all, ctx, 3) }
        return parsed.outfits.take(3).mapIndexedNotNull { idx, o ->
            val items = LinkedHashMap<Slot, GarmentEntity>()
            o.itemIds.mapNotNull { byId[it] }.forEach { g -> if (!items.containsKey(g.category.slot)) items[g.category.slot] = g }
            // guarantee a complete, wearable core
            for (s in listOf(Slot.TOP, Slot.BOTTOM, Slot.FOOTWEAR)) {
                if (items[s] == null) offline.getOrNull(idx)?.items?.get(s)?.let { items[s] = it }
            }
            if (items[Slot.TOP] == null || items[Slot.BOTTOM] == null) return@mapIndexedNotNull null
            val base = StyleEngine.build(items, occ, temp, o.harmonyScore / 100f * 0.6f + o.proportionScore / 100f * 0.4f,
                o.harmonyScore / 100f, o.proportionScore / 100f, idx, "GEMINI // ${model.uppercase()}")
            base.copy(
                title = o.title.ifBlank { base.title }.uppercase().take(40),
                notes = o.cohesionNotes.ifEmpty { base.notes }.take(5),
                critique = o.critique.ifBlank { base.critique },
                fit = FitState(
                    tucked = o.tucked,
                    fitType = runCatching { FitType.valueOf(o.fit.uppercase()) }.getOrDefault(base.fit.fitType),
                    zipped = o.zipped && items[Slot.OUTER] != null,
                    cuffed = o.cuffed,
                ),
            )
        }
    }

    suspend fun ping(apiKey: String, model: String): String = withContext(Dispatchers.IO) {
        val t = runCatching { viaSdk(apiKey, model, "Reply with the JSON {\"ok\":true}") }.getOrNull() ?: viaRest(apiKey, model, "Reply with the JSON {\"ok\":true}")
        if (t.contains("ok")) "LINK OK // ${model.uppercase()}" else "UNEXPECTED REPLY"
    }

    private suspend fun viaSdk(apiKey: String, model: String, prompt: String): String {
        val gm = GenerativeModel(
            modelName = model,
            apiKey = apiKey,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                temperature = 0.75f
            },
        )
        return withTimeout(40_000) { gm.generateContent(prompt).text } ?: error("empty response")
    }

    private suspend fun viaRest(apiKey: String, model: String, prompt: String): String = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) }) })
            })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
                put("temperature", 0.75)
            })
        }.toString()
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("Gemini HTTP ${r.code}: ${raw.take(160)}")
            val root = json.parseToJsonElement(raw).jsonObject
            val cand = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val parts = cand?.get("content")?.jsonObject?.get("parts")?.jsonArray
            parts?.joinToString("") { (it.jsonObject["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
                ?.takeIf { it.isNotBlank() } ?: error("no candidates")
        }
    }

    private fun extractJson(t: String): String {
        val s = t.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        return if (a >= 0 && b > a) s.substring(a, b + 1) else s
    }

    private fun buildPrompt(pool: List<GarmentEntity>, ctx: StyleContext): String {
        val items = buildJsonArray {
            pool.forEach { g ->
                add(buildJsonObject {
                    put("id", g.id)
                    put("name", g.name)
                    put("brand", g.brand)
                    put("category", g.category.name)
                    put("slot", g.category.slot.name)
                    put("color", "${g.primaryHex} (${ColorMath.colorName(ColorMath.parse(g.primaryHex))})")
                    g.secondaryHex?.let { put("secondary", it) }
                    put("pattern", g.pattern.name)
                    put("silhouette", g.silhouette.name)
                    put("source", g.source.name)
                    g.priceInr?.let { put("priceInr", it) }
                    put("wearsSinceWash", g.wearsSinceLastWash)
                })
            }
        }
        val focus = ctx.focusItemId?.let { id -> pool.firstOrNull { it.id == id } }
        return """
You are OUTSMART, the stylist inside CAP0 — a 3D digital-twin wardrobe. Think like an editorial
menswear/unisex stylist with a minimalist, architectural taste (Teenage Engineering x Milanese atelier).

Context:
- Request: "${ctx.prompt}"
- Temperature: ${StyleEngine.parseTemp(ctx.prompt) ?: ctx.tempC ?: "unknown"} °C, conditions: ${ctx.condition ?: "unknown"}
- Use wishlist items: ${ctx.includeWishlist}
${if (focus != null) "- The outfits MUST feature item id ${focus.id} (${focus.name})." else ""}

Wardrobe (only these items are clean and available — never invent items, use ids exactly):
$items

Return JSON only, shaped exactly as:
{"outfits":[{"title":"SHORT UPPERCASE NAME // 01","itemIds":[ids],"proportionScore":0-100,"harmonyScore":0-100,
"cohesionNotes":["max 5 short, specific notes about colour harmony, proportion, hardware/accessory cohesion, weather"],
"critique":"2-3 sentence editorial critique","tucked":true|false,"fit":"SLIM|REGULAR|OVERSIZED","zipped":true|false,"cuffed":true|false}]}
Give 3 distinct outfits. Each needs exactly one TOP, one BOTTOM, one FOOTWEAR, optional OUTER and up to one item per
accessory slot (HEAD, EYES, NECK, WRIST, WAIST).
        """.trimIndent()
    }

    companion object {
        private const val TAG = "CAP0.Gemini"
    }
}

@Suppress("unused")
private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
