package au.cardprice.scanner.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Live TCGplayer data, read from the same public services the tcgplayer.com website uses
 * for logged-out visitors (no key needed):
 *  - mp-search-api.tcgplayer.com: product search, which includes each product's Market Price
 *  - infinite-api.tcgplayer.com: the price history behind the chart on a product page
 * These are not an official API, so everything here fails safely (returns null / empty).
 */
object TcgPlayer {
    data class Match(
        val productId: Long,
        val marketPrice: Double?,
        val lowestPrice: Double?,
        val url: String,
    )

    private val webHeaders = mapOf(
        "Origin" to "https://www.tcgplayer.com",
        "Referer" to "https://www.tcgplayer.com/",
    )

    private fun searchBody(size: Int) = JSONObject()
        .put("algorithm", "sales_dismax")
        .put("from", 0)
        .put("size", size)
        .put(
            "filters", JSONObject()
                .put("term", JSONObject().put("productLineName", JSONArray().put("yugioh")))
                .put("range", JSONObject())
                .put("match", JSONObject())
        )
        .put(
            "listingSearch", JSONObject()
                .put("context", JSONObject().put("cart", JSONObject()))
                .put(
                    "filters", JSONObject()
                        .put("term", JSONObject().put("sellerStatus", "Live").put("channelId", 0))
                        .put("range", JSONObject().put("quantity", JSONObject().put("gte", 1)))
                        .put("exclude", JSONObject().put("channelExclusion", 0))
                )
        )
        .put(
            "context", JSONObject()
                .put("cart", JSONObject())
                .put("shippingCountry", "US")
                .put("userProfile", JSONObject())
        )
        .put("settings", JSONObject().put("useFuzzySearch", false).put("didYouMean", JSONObject()))
        .put("sort", JSONObject())
        .toString()

    private fun JSONObject.price(key: String): Double? {
        val v = optDouble(key)
        return if (v.isNaN() || v <= 0) null else v
    }

    /** Finds the TCGplayer product for one printing (set code + rarity). Call from Dispatchers.IO. */
    fun find(setCode: String, rarity: String, cardName: String): Match? {
        val query = setCode.ifBlank { cardName }
        val body = Http.post(
            "https://mp-search-api.tcgplayer.com/v1/search/request?q=${Http.enc(query)}&isList=false",
            searchBody(24), webHeaders,
        )
        val items = JSONObject(body).optJSONArray("results")?.optJSONObject(0)?.optJSONArray("results")
            ?: return null

        val rarityKey = rarity.lowercase().replace("'", "")
        var best: JSONObject? = null
        var bestScore = -1
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            val number = it.optJSONObject("customAttributes")?.optString("number").orEmpty()
            val name = it.optString("productName")
            val itemRarity = it.optString("rarityName").lowercase().replace("'", "")
            var score = 0
            if (setCode.isNotBlank() && number.equals(setCode, ignoreCase = true)) score += 4
            if (setCode.isBlank() && name.startsWith(cardName, ignoreCase = true)) score += 2
            if (itemRarity.isNotBlank() && itemRarity == rarityKey) score += 2
            if (setCode.isNotBlank() && score < 4) continue // must be the same printing
            if (score > bestScore) {
                bestScore = score
                best = it
            }
        }
        val b = best ?: return null
        val id = b.optDouble("productId").takeIf { !it.isNaN() }?.toLong() ?: return null
        return Match(
            productId = id,
            marketPrice = b.price("marketPrice"),
            lowestPrice = b.price("lowestPrice") ?: b.price("lowestPriceWithShipping"),
            url = "https://www.tcgplayer.com/product/$id",
        )
    }

    /**
     * TCGplayer's own market price history for a product (up to a year).
     * Uses the Near Mint condition, and the printing variant with the most sales.
     */
    fun history(productId: Long): List<PricePoint> {
        for (range in listOf("annual", "semi-annual", "quarter")) {
            val points = try {
                parseHistory(
                    Http.get("https://infinite-api.tcgplayer.com/price/history/$productId/detailed?range=$range", webHeaders)
                )
            } catch (e: Exception) {
                emptyList()
            }
            if (points.size >= 2) return points
        }
        return emptyList()
    }

    private fun parseHistory(body: String): List<PricePoint> {
        val root = JSONObject(body)
        val series = root.optJSONArray("result") ?: root.optJSONArray("results") ?: return emptyList()
        var best: JSONArray? = null
        var bestScore = -1.0
        for (i in 0 until series.length()) {
            val s = series.optJSONObject(i) ?: continue
            val buckets = s.optJSONArray("buckets") ?: continue
            val condition = s.optString("condition")
            var score = s.optString("averageDailyQuantitySold").toDoubleOrNull() ?: 0.0
            score += s.optString("totalQuantitySold").toDoubleOrNull() ?: 0.0
            if (condition.contains("Near Mint", ignoreCase = true)) score += 1_000_000
            if (score > bestScore) {
                bestScore = score
                best = buckets
            }
        }
        val buckets = best ?: return emptyList()
        val byDay = HashMap<Long, Double>()
        for (i in 0 until buckets.length()) {
            val b = buckets.optJSONObject(i) ?: continue
            val price = (b.optString("marketPrice").toDoubleOrNull() ?: b.optDouble("marketPrice"))
                .takeIf { !it.isNaN() && it > 0 } ?: continue
            val date = b.optString("bucketStartDate").ifBlank { b.optString("date") }
            if (date.length < 10) continue
            val day = try { LocalDate.parse(date.take(10)).toEpochDay() } catch (e: Exception) { continue }
            byDay[day] = price
        }
        return byDay.map { PricePoint(it.key, it.value) }.sortedBy { it.epochDay }
    }
}
