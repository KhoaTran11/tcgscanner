package au.cardprice.scanner.data

import org.json.JSONObject

/**
 * Troll and Toad has no price API. Their store runs on Shopify, so we use the
 * store's search-suggest feed and pick the product whose title has the set code
 * and best matches the rarity. Best effort: may break if they change their site.
 */
object TrollToad {
    private const val SITE = "https://www.trollandtoad.com"

    fun find(setCode: String, rarity: String): TrollToadPrice? {
        if (setCode.isBlank()) return null
        val url = "$SITE/search/suggest.json?q=${Http.enc(setCode)}" +
            "&resources%5Btype%5D=product&resources%5Blimit%5D=10"
        val products = JSONObject(Http.get(url))
            .optJSONObject("resources")?.optJSONObject("results")?.optJSONArray("products")
            ?: return null

        val rarityWords = rarity.lowercase().split(" ", "'", "-")
            .filter { it.length > 2 && it != "rare" }

        var best: TrollToadPrice? = null
        var bestScore = -1
        for (i in 0 until products.length()) {
            val p = products.getJSONObject(i)
            val title = p.optString("title")
            if (!title.contains(setCode, ignoreCase = true)) continue
            val price = p.optString("price").toDoubleOrNull()
                ?: p.optString("price_min").toDoubleOrNull() ?: continue
            if (price <= 0) continue
            val t = title.lowercase()
            val hits = rarityWords.count { t.contains(it) }
            val score = if (rarityWords.isNotEmpty() && hits == rarityWords.size) 2 else if (hits > 0) 1 else 0
            if (score > bestScore) {
                bestScore = score
                val path = p.optString("url")
                best = TrollToadPrice(price, title, if (path.startsWith("http")) path else SITE + path)
            }
        }
        return best
    }
}
