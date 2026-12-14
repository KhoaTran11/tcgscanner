package au.cardprice.scanner.data

import org.json.JSONObject

/**
 * YGOPRODeck free API (no key). Limit: 20 requests per second, so we keep
 * calls to a minimum and cache cards in memory.
 * With tcgplayer_data=true each card_sets entry carries TCGplayer's price for that printing.
 */
object YgoApi {
    private const val BASE = "https://db.ygoprodeck.com/api/v7"
    private val cache = HashMap<Long, CardInfo>()

    /** Set code -> (card id, rarity) or null if not found. */
    fun findBySetCode(code: String): Pair<Long, String?>? {
        val body = try {
            Http.get("$BASE/cardsetsinfo.php?setcode=${Http.enc(code)}")
        } catch (e: HttpException) {
            if (e.code == 400 || e.code == 404) return null else throw e
        }
        val o = JSONObject(body)
        if (o.has("error")) return null
        val id = o.optLong("id", -1)
        if (id <= 0) return null
        return id to o.optString("set_rarity").ifBlank { null }
    }

    fun cardById(id: Long): CardInfo {
        cache[id]?.let { return it }
        val root = JSONObject(Http.get("$BASE/cardinfo.php?id=$id&tcgplayer_data=true"))
        val o = root.getJSONArray("data").getJSONObject(0)
        val name = o.optString("name")
        val image = o.optJSONArray("card_images")?.optJSONObject(0)?.optString("image_url_small")
        val cardTcg = o.optJSONArray("card_prices")?.optJSONObject(0)
            ?.optString("tcgplayer_price")?.toDoubleOrNull()

        val printings = mutableListOf<Printing>()
        val sets = o.optJSONArray("card_sets")
        if (sets != null) {
            for (i in 0 until sets.length()) {
                val s = sets.getJSONObject(i)
                printings += Printing(
                    setName = s.optString("set_name"),
                    setCode = s.optString("set_code"),
                    rarity = s.optString("set_rarity"),
                    edition = s.optString("set_edition").ifBlank { null },
                    tcgPrice = s.optString("set_price").toDoubleOrNull()?.takeIf { it > 0 },
                    tcgUrl = s.optString("set_url").ifBlank { null },
                )
            }
        }
        if (printings.isEmpty()) {
            printings += Printing("Any printing", "", "Lowest price", null, cardTcg, null)
        }
        val card = CardInfo(id, name, image, printings)
        cache[id] = card
        return card
    }

    fun searchByName(q: String): List<SearchHit> {
        val body = try {
            Http.get("$BASE/cardinfo.php?fname=${Http.enc(q)}&num=30&offset=0")
        } catch (e: HttpException) {
            if (e.code == 400) return emptyList() else throw e // 400 = no match
        }
        val arr = JSONObject(body).optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).map {
            val c = arr.getJSONObject(it)
            SearchHit(c.optLong("id"), c.optString("name"))
        }
    }
}
