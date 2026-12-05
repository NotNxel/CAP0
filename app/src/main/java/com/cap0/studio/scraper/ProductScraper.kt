package com.cap0.studio.scraper

import android.graphics.Bitmap
import android.util.Log
import com.cap0.studio.data.model.Category
import com.cap0.studio.vision.ImageIO
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

data class ScrapedProduct(
    val url: String,
    val title: String,
    val brand: String,
    val priceInr: Int?,
    val category: Category,
    val images: List<String>,
    val store: String,
    val method: String,
)

/**
 * Storefront link importer (OkHttp + Jsoup). Strategy cascade per page:
 * Myntra `window.__myx` pdpData -> JSON-LD Product -> OpenGraph / meta -> URL slug.
 * Always returns something usable: when a store blocks bots we still parse the slug.
 */
class ProductScraper(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = http.newBuilder()
        .followRedirects(true)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun scrape(raw: String, log: (String) -> Unit = {}): ScrapedProduct = withContext(Dispatchers.IO) {
        val url = normalize(raw)
        val store = storeOf(url)
        log("FETCH  // $store")
        val slug = fromSlug(url, store)
        var html = runCatching { fetch(url, MOBILE_UA) }.getOrNull()
        if (html.isNullOrBlank() || looksBlocked(html)) {
            log("FETCH  // RETRY DESKTOP PROFILE")
            html = runCatching { fetch(url, DESKTOP_UA) }.onFailure { log("FETCH  // BLOCKED (${it.message?.take(40)})") }.getOrNull()
        }
        if (html.isNullOrBlank() || looksBlocked(html)) {
            log("PARSE  // STORE BLOCKED BOTS → URL SLUG")
            return@withContext slug
        }
        val doc = Jsoup.parse(html, url)
        var title: String? = null
        var brand: String? = null
        var price: Int? = null
        val images = mutableListOf<String>()
        var catHint = ""
        var method = "OPENGRAPH"

        myx(html)?.let { pdp ->
            method = "MYNTRA PDP DATA"
            title = pdp.str("name")
            brand = (pdp["brand"] as? JsonObject)?.str("name")
            val p = pdp["price"] as? JsonObject
            price = p?.num("discounted") ?: p?.num("mrp") ?: pdp.num("mrp")
            catHint = (pdp["analytics"] as? JsonObject)?.str("articleType") ?: ""
            val albums = (pdp["media"] as? JsonObject)?.get("albums") as? JsonArray
            albums?.forEach { album ->
                ((album as? JsonObject)?.get("images") as? JsonArray)?.forEach { im ->
                    val io = im as? JsonObject
                    (io?.str("imageURL") ?: io?.str("src"))?.let { images += myntraImage(it) }
                }
            }
        }

        if (title == null || images.isEmpty()) jsonLdProduct(doc)?.let { prod ->
            if (method != "MYNTRA PDP DATA") method = "JSON-LD"
            title = title ?: prod.str("name")
            brand = brand ?: when (val b = prod["brand"]) {
                is JsonObject -> b.str("name")
                is JsonPrimitive -> b.contentOrNull
                else -> null
            }
            if (images.isEmpty()) images += imagesFrom(prod["image"])
            if (price == null) {
                val offers = prod["offers"]
                val o = when (offers) {
                    is JsonArray -> offers.firstOrNull() as? JsonObject
                    is JsonObject -> offers
                    else -> null
                }
                price = o?.num("price") ?: o?.num("lowPrice")
            }
            catHint += " " + (prod.str("category") ?: "")
        }

        title = title ?: meta(doc, "og:title") ?: doc.title()
        brand = brand ?: meta(doc, "product:brand") ?: meta(doc, "og:site_name")
        if (images.isEmpty()) {
            images += doc.select("meta[property=og:image], meta[name=og:image], meta[property=og:image:secure_url]")
                .mapNotNull { it.attr("content").takeIf { c -> c.startsWith("http") } }
        }
        if (price == null) {
            price = (meta(doc, "product:price:amount") ?: meta(doc, "og:price:amount")
                ?: doc.selectFirst("[itemprop=price]")?.let { it.attr("content").ifBlank { it.text() } })
                ?.let { parsePrice(it) }
        }
        if (price == null) {
            price = Regex("""(?:₹|Rs\.?|INR)\s?([0-9][0-9,]{2,})""").find(html)?.groupValues?.get(1)?.let { parsePrice(it) }
        }
        if (method == "OPENGRAPH" && price == null && images.isEmpty()) {
            log("PARSE  // NO PRODUCT SIGNALS → URL SLUG")
            return@withContext slug
        }
        val cleanTitle = cleanTitle(title ?: slug.title, brand).let { if (BLOCK_TITLE.containsMatchIn(it)) slug.title else it }
        val category = inferCategory("$catHint $cleanTitle ${url.lowercase()}") ?: slug.category
        log("PARSE  // $method")
        ScrapedProduct(
            url = url,
            title = cleanTitle.ifBlank { slug.title },
            brand = (brand ?: slug.brand).trim().take(40),
            priceInr = price ?: slug.priceInr,
            category = category,
            images = images.map { it.replace("http://", "https://") }.distinct().take(6),
            store = store,
            method = method,
        )
    }

    private fun looksBlocked(html: String): Boolean {
        val head = html.take(6000)
        val t = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(head)?.groupValues?.get(1).orEmpty()
        return BLOCK_TITLE.containsMatchIn(t) || head.contains("captcha", ignoreCase = true) && !html.contains("ld+json")
    }

    private fun fetch(url: String, ua: String): String {
        val req = Request.Builder().url(url)
            .header("User-Agent", ua)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-IN,en;q=0.9")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return resp.body?.string().orEmpty()
        }
    }

    suspend fun downloadImage(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                .header("Referer", url)
                .build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) null else r.body?.bytes()?.let { ImageIO.decodeBytes(it, 1400) }
            }
        }.onFailure { Log.w("CAP0.Scraper", "image $url failed: ${it.message}") }.getOrNull()
    }

    // ------------------------------------------------------------------------------------------
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.num(k: String): Int? = (this[k] as? JsonPrimitive)?.contentOrNull?.let { parsePrice(it) }

    private fun meta(doc: Document, key: String): String? =
        (doc.selectFirst("meta[property=$key]") ?: doc.selectFirst("meta[name=$key]"))?.attr("content")?.takeIf { it.isNotBlank() }

    private fun myx(html: String): JsonObject? {
        val i = html.indexOf("window.__myx")
        if (i < 0) return null
        val start = html.indexOf('{', i)
        if (start < 0) return null
        val end = matchBrace(html, start) ?: return null
        return runCatching {
            val root = json.parseToJsonElement(html.substring(start, end + 1)).jsonObject
            root["pdpData"]?.jsonObject
        }.getOrNull()
    }

    private fun matchBrace(s: String, start: Int): Int? {
        var depth = 0
        var inStr = false
        var esc = false
        var i = start
        while (i < s.length) {
            val ch = s[i]
            if (inStr) {
                if (esc) esc = false
                else if (ch == '\\') esc = true
                else if (ch == '"') inStr = false
            } else {
                when (ch) {
                    '"' -> inStr = true
                    '{' -> depth++
                    '}' -> { depth--; if (depth == 0) return i }
                }
            }
            i++
        }
        return null
    }

    private fun jsonLdProduct(doc: Document): JsonObject? {
        for (el in doc.select("script[type=application/ld+json]")) {
            val parsed = runCatching { json.parseToJsonElement(el.data()) }.getOrNull() ?: continue
            findProduct(parsed)?.let { return it }
        }
        return null
    }

    private fun findProduct(e: JsonElement): JsonObject? = when (e) {
        is JsonObject -> {
            val type = e["@type"]
            val isProduct = when (type) {
                is JsonPrimitive -> type.contentOrNull.equals("Product", true) || type.contentOrNull.equals("ProductGroup", true)
                is JsonArray -> type.any { (it as? JsonPrimitive)?.contentOrNull.equals("Product", true) }
                else -> false
            }
            if (isProduct) e else (e["@graph"]?.let { findProduct(it) } ?: e["mainEntity"]?.let { findProduct(it) })
        }
        is JsonArray -> e.firstNotNullOfOrNull { findProduct(it) }
        else -> null
    }

    private fun imagesFrom(e: JsonElement?): List<String> = when (e) {
        is JsonPrimitive -> listOfNotNull(e.contentOrNull)
        is JsonArray -> e.flatMap { imagesFrom(it) }
        is JsonObject -> listOfNotNull((e["url"] as? JsonPrimitive)?.contentOrNull ?: (e["contentUrl"] as? JsonPrimitive)?.contentOrNull)
        else -> emptyList()
    }

    private fun myntraImage(src: String): String = src
        .replace("(\$height)", "1440").replace("(\$qualityPercentage)", "90").replace("(\$width)", "1080")
        .replace("h_\$height", "h_1440").replace("q_\$qualityPercentage", "q_90").replace("w_\$width", "w_1080")
        .replace("http://", "https://")

    companion object {
        private const val MOBILE_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
        private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        val BLOCK_TITLE = Regex("site maintenance|access denied|attention required|just a moment|are you a robot|captcha|forbidden|page not found|404", RegexOption.IGNORE_CASE)

        /** Best-effort colour from a product name when no image is available ("Men Black Solid Tee"). */
        fun colorFromTitle(t: String): String? {
            val s = t.lowercase(Locale.ROOT)
            val table = listOf(
                "off white" to "#EDE8DD", "off-white" to "#EDE8DD", "cream" to "#EFE6D2", "beige" to "#D9C7A7", "khaki" to "#B4A27A",
                "olive" to "#5E6447", "navy" to "#1F2A44", "black" to "#141416", "charcoal" to "#36373B", "grey" to "#8E9096",
                "gray" to "#8E9096", "white" to "#F2F2EF", "blue" to "#3B5A8C", "green" to "#3E6B4E", "red" to "#B3261E",
                "maroon" to "#5E1A22", "brown" to "#6B4A33", "tan" to "#B08A60", "mustard" to "#C99A2E", "yellow" to "#E3C33B",
                "pink" to "#E3A0B0", "purple" to "#5D3F7A", "lavender" to "#B7A6D6", "orange" to "#E2692B", "teal" to "#2C7A7B",
                "rust" to "#A4472B", "gold" to "#C9A55A", "silver" to "#C8CBD0", "indigo" to "#26345A", "denim" to "#4A6587",
            )
            return table.firstOrNull { (k, _) -> Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(s) }?.second
        }

        private val urlRegex = Regex("""https?://[^\s"'<>]+""")

        fun extractUrl(text: String?): String? =
            text?.let { urlRegex.find(it)?.value?.trimEnd('.', ',', ')', ']', '!', '?') }

        fun normalize(raw: String): String {
            val u = extractUrl(raw) ?: raw.trim()
            return if (u.startsWith("http")) u else "https://$u"
        }

        fun storeOf(url: String): String {
            val h = url.lowercase(Locale.ROOT)
            return when {
                "myntra" in h || "myntr.it" in h -> "MYNTRA"
                "ajio" in h -> "AJIO"
                "zara" in h -> "ZARA"
                "hm.com" in h || "h&m" in h || "www2.hm" in h -> "H&M"
                "uniqlo" in h -> "UNIQLO"
                "nykaa" in h -> "NYKAA FASHION"
                "tatacliq" in h -> "TATA CLiQ"
                "amazon" in h || "amzn" in h -> "AMAZON"
                "flipkart" in h -> "FLIPKART"
                else -> runCatching { java.net.URI(url).host.removePrefix("www.").substringBefore('.').uppercase(Locale.ROOT) }.getOrDefault("STORE")
            }
        }

        fun parsePrice(s: String): Int? {
            val digits = s.replace(",", "").let { Regex("""\d+(\.\d+)?""").find(it)?.value } ?: return null
            return digits.toDoubleOrNull()?.toInt()?.takeIf { it in 50..2_000_000 }
        }

        fun cleanTitle(t: String, brand: String?): String {
            var s = t.substringBefore(" | ").substringBefore(" - Buy").substringBefore(" Online").trim()
            s = s.removePrefix("Buy ").trim()
            if (brand != null && s.startsWith(brand, ignoreCase = true) && s.length > brand.length + 3) s = s.substring(brand.length).trim()
            return s.replace(Regex("\\s+"), " ").take(80)
        }

        fun inferCategory(text: String): Category? {
            val t = text.lowercase(Locale.ROOT)
            fun has(vararg k: String) = k.any { t.contains(it) }
            return when {
                has("sunglass", "eyewear", "aviator", "wayfarer") -> Category.SUNGLASSES
                has("watch") -> Category.WATCH
                has("bracelet", "kada", "cuff bangle") -> Category.BRACELET
                has("pendant") -> Category.PENDANT
                has("chain", "necklace") -> Category.CHAIN
                has("belt") && !has("belted") -> Category.BELT
                has("beanie") -> Category.BEANIE
                has(" cap", "caps", "baseball", "snapback", "-cap") -> Category.CAP
                has("sling", "crossbody", "messenger", "waist bag", "bag") -> Category.BAG
                has("boot", "chelsea") -> Category.BOOTS
                has("sneaker", "shoes", "trainer", "casual-shoes", "sports-shoes", "running shoe") -> Category.SNEAKERS
                has("hoodie", "hooded") -> Category.HOODIE
                has("overshirt", "shacket") -> Category.OVERSHIRT
                has("jacket", "bomber", "blazer", "gilet", "windcheater") -> Category.JACKET
                has("coat", "trench", "parka", "overcoat") -> Category.COAT
                has("sweatshirt", "crewneck", "crew neck", "pullover") -> Category.CREWNECK
                has("sweater", "cardigan", "knit", "jumper") -> Category.KNIT
                has("shorts") -> Category.SHORTS
                has("cargo") -> Category.CARGOS
                has("jeans", "denim") -> Category.JEANS
                has("trouser", "pants", "chino", "jogger", "track-pants", "trackpants") -> Category.PANTS
                has("t-shirt", "tshirt", "tee", "polo") -> Category.TEE
                has("shirt") -> Category.SHIRT
                else -> null
            }
        }

        fun fromSlug(url: String, store: String): ScrapedProduct {
            val segs = runCatching { java.net.URI(url).path.split('/').filter { it.isNotBlank() } }.getOrDefault(emptyList())
            val isMyntra = store == "MYNTRA" && segs.size >= 3
            val brand = if (isMyntra) segs[1] else ""
            val slugSeg = if (isMyntra) segs[2] else segs.filterNot { it.all(Char::isDigit) || it == "buy" || it.length < 3 }.maxByOrNull { it.length } ?: "imported-piece"
            val words = slugSeg.removeSuffix(".html").split('-', '_').filter { it.isNotBlank() && !it.all(Char::isDigit) }
            val brandWords = brand.split('-').filter { it.isNotBlank() }
            val title = words.dropWhile { w -> brandWords.any { it.equals(w, true) } }
                .joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
                .ifBlank { "Imported Piece" }
            val cat = inferCategory("${segs.firstOrNull().orEmpty()} $slugSeg") ?: Category.TEE
            return ScrapedProduct(
                url = url,
                title = title.take(80),
                brand = brandWords.joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }.ifBlank { store.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) } },
                priceInr = null,
                category = cat,
                images = emptyList(),
                store = store,
                method = "URL SLUG",
            )
        }
    }
}

@Suppress("unused")
private fun JsonElement.asArrayOrNull(): JsonArray? = runCatching { jsonArray }.getOrNull()

@Suppress("unused")
private fun JsonElement.primitiveOrNull(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull()
