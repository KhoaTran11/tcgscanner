package au.cardprice.scanner.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

enum class PriceSource(val label: String) { TCGPLAYER("TCGplayer"), TROLL_AND_TOAD("Troll and Toad") }

/** One printing in the user's card list. Prices are USD; null = that store had no price. */
data class ListItem(
    val key: String,
    val cardId: Long,
    val name: String,
    val setCode: String,
    val setName: String,
    val rarity: String,
    val qty: Int,
    val tcgPrice: Double?,
    val ttPrice: Double?,
    val imageUrl: String?,
    val updatedDay: Long,
) {
    fun price(source: PriceSource): Double? =
        if (source == PriceSource.TCGPLAYER) tcgPrice else ttPrice

    fun lineTotal(source: PriceSource): Double? = price(source)?.let { it * qty }

    companion object {
        fun keyOf(cardId: Long, setCode: String, rarity: String) = "$cardId|$setCode|$rarity"
    }
}

/** Saves the card list on the phone. */
class CardListStore(context: Context) {
    private val prefs = context.getSharedPreferences("card_list", Context.MODE_PRIVATE)

    fun load(): List<ListItem> {
        val raw = prefs.getString("items", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.toItem() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(items: List<ListItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    var source: PriceSource
        get() = runCatching { PriceSource.valueOf(prefs.getString("source", null) ?: "") }
            .getOrDefault(PriceSource.TCGPLAYER)
        set(v) = prefs.edit().putString("source", v.name).apply()

    private fun ListItem.toJson() = JSONObject()
        .put("key", key).put("cardId", cardId).put("name", name)
        .put("setCode", setCode).put("setName", setName).put("rarity", rarity)
        .put("qty", qty)
        .put("tcg", tcgPrice ?: JSONObject.NULL)
        .put("tt", ttPrice ?: JSONObject.NULL)
        .put("img", imageUrl ?: JSONObject.NULL)
        .put("day", updatedDay)

    private fun JSONObject.toItem(): ListItem? {
        val key = optString("key").ifBlank { return null }
        fun dbl(k: String): Double? = if (isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
        return ListItem(
            key = key,
            cardId = optLong("cardId"),
            name = optString("name"),
            setCode = optString("setCode"),
            setName = optString("setName"),
            rarity = optString("rarity"),
            qty = optInt("qty", 1).coerceAtLeast(1),
            tcgPrice = dbl("tcg"),
            ttPrice = dbl("tt"),
            imageUrl = if (isNull("img")) null else optString("img").ifBlank { null },
            updatedDay = optLong("day", LocalDate.now().toEpochDay()),
        )
    }
}
