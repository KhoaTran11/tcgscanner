package au.cardprice.scanner.data

import org.json.JSONObject

/** A store price found for one printing. [price] is in the store's own currency. */
data class StorePrice(val price: Double, val currency: String, val title: String, val url: String, val inStock: Boolean)

/**
 * Reads prices from a card shop that runs on Shopify, using the shop's public search-suggest
 * feed (the same one its search box uses). Product titles there include the set code and
 * rarity, e.g. "A Hero Lives - RA04-EN087 - 1st Edition - Ultra Rare".
 * Best effort: if the shop changes its site this returns null and the app carries on.
 */
class ShopifyStore(private val site: String, private val currency: String) {

    fun find(setCode: String, rarity: String): StorePrice? {
        if (setCode.isBlank()) return null
        val url = "$site/search/suggest.json?q=${Http.enc(setCode)}" +
            "&resources%5Btype%5D=product&resources%5Blimit%5D=10" +
            "&resources%5Boptions%5D%5Bunavailable_products%5D=last" +
            "&currency=$currency"
        val products = JSONObject(Http.get(url))
            .optJSONObject("resources")?.optJSONObject("results")?.optJSONArray("products")
            ?: return null

        val rarityWords = rarity.lowercase().replace("'", "").split(" ", "-")
            .filter { it.length > 2 && it != "rare" }

        var best: StorePrice? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until products.length()) {
            val p = products.optJSONObject(i) ?: continue
            val title = p.optString("title")
            if (!title.contains(setCode, ignoreCase = true)) continue
            val price = p.optString("price").toDoubleOrNull()
                ?: p.optString("price_min").toDoubleOrNull() ?: continue
            if (price <= 0) continue
            val t = title.lowercase().replace("'", "")
            val hits = rarityWords.count { t.contains(it) }
            // Same rarity matters most; then prefer in stock; then the cheaper copy.
            var score = when {
                rarityWords.isEmpty() -> 2
                hits == rarityWords.size -> 4
                hits > 0 -> 1
                else -> 0
            } * 10
            val available = p.optBoolean("available", true)
            if (available) score += 5
            val path = p.optString("url")
            val candidate = StorePrice(price, currency, title, if (path.startsWith("http")) path else site + path, available)
            if (score > bestScore || (score == bestScore && price < (best?.price ?: Double.MAX_VALUE))) {
                bestScore = score
                best = candidate
            }
        }
        return best
    }

    companion object {
        val TROLL_AND_TOAD = ShopifyStore("https://www.trollandtoad.com", "USD")
        val TEROYS_CARDS = ShopifyStore("https://teroyscards.com.au", "AUD")
    }
}
