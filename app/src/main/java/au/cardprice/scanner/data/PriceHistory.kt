package au.cardprice.scanner.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Price history comes from two places:
 *  1. yugiohprices.com's free API (if it is still updated), and
 *  2. prices this phone saved each day you looked the card up.
 */
class PriceHistory(context: Context) {
    private val prefs = context.getSharedPreferences("price_history", Context.MODE_PRIVATE)

    private fun key(p: Printing) = "${p.setCode}|${p.rarity}|${p.edition ?: ""}"

    /** Save today's TCGplayer price for this printing (one point per day). */
    fun record(p: Printing, price: Double?) {
        if (price == null || price <= 0) return
        val today = LocalDate.now().toEpochDay()
        val list = local(p).filter { it.epochDay != today } + PricePoint(today, price)
        val arr = JSONArray()
        list.sortedBy { it.epochDay }.takeLast(800).forEach {
            arr.put(JSONObject().put("d", it.epochDay).put("p", it.price))
        }
        prefs.edit().putString(key(p), arr.toString()).apply()
    }

    fun local(p: Printing): List<PricePoint> {
        val raw = prefs.getString(key(p), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                PricePoint(o.getLong("d"), o.getDouble("p"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** yugiohprices.com history. Call from Dispatchers.IO. Empty list if unavailable. */
    fun remote(p: Printing): List<PricePoint> {
        if (p.setCode.isBlank()) return emptyList()
        val url = "https://yugiohprices.com/api/price_history/${Http.enc(p.setCode)}" +
            "?rarity=${Http.enc(p.rarity)}"
        val o = JSONObject(Http.get(url))
        if (o.optString("status") != "success") return emptyList()
        val arr = o.optJSONArray("data") ?: return emptyList()
        val byDay = HashMap<Long, Double>()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val price = listOf("price_average", "average_price", "average")
                .map { e.optDouble(it) }.firstOrNull { !it.isNaN() && it > 0 } ?: continue
            val dateText = e.optString("created_at").ifBlank { e.optString("updated_at") }
            if (dateText.length < 10) continue
            val day = try { LocalDate.parse(dateText.take(10)).toEpochDay() } catch (x: Exception) { continue }
            byDay[day] = price
        }
        return byDay.map { PricePoint(it.key, it.value) }.sortedBy { it.epochDay }
    }
}
