package au.cardprice.scanner.data

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

/**
 * Converts EUR (Cardmarket) and AUD (Teroy's Cards) to USD so every store can be compared.
 * Rates are fetched once a day from free exchange-rate services and saved on the phone,
 * so a saved rate is used if the internet is down.
 */
class Rates(context: Context) {
    private val prefs = context.getSharedPreferences("rates", Context.MODE_PRIVATE)

    /** How many units of each currency 1 USD buys, e.g. AUD=1.55. */
    @Volatile private var perUsd: Map<String, Double> = loadSaved()

    private fun loadSaved(): Map<String, Double> = listOf("EUR", "AUD")
        .mapNotNull { c -> prefs.getString(c, null)?.toDoubleOrNull()?.let { c to it } }
        .toMap()

    /** Call from Dispatchers.IO. Refreshes at most once a day. */
    fun ensureFresh() {
        val today = LocalDate.now().toEpochDay()
        if (perUsd.size == 2 && prefs.getLong("day", -1) == today) return
        val fetched = fetch() ?: return
        perUsd = fetched
        prefs.edit().apply {
            fetched.forEach { (k, v) -> putString(k, v.toString()) }
            putLong("day", today)
        }.apply()
    }

    private fun fetch(): Map<String, Double>? {
        val sources = listOf(
            "https://api.frankfurter.dev/v1/latest?base=USD&symbols=EUR,AUD",
            "https://api.frankfurter.app/latest?from=USD&to=EUR,AUD",
            "https://open.er-api.com/v6/latest/USD",
        )
        for (url in sources) {
            try {
                val rates = JSONObject(Http.get(url)).optJSONObject("rates") ?: continue
                val eur = rates.optDouble("EUR")
                val aud = rates.optDouble("AUD")
                if (!eur.isNaN() && !aud.isNaN() && eur > 0 && aud > 0) return mapOf("EUR" to eur, "AUD" to aud)
            } catch (e: Exception) {
                // try the next service
            }
        }
        return null
    }

    /** Amount in [currency] -> USD, or null if no rate is known yet. */
    fun toUsd(amount: Double?, currency: String): Double? {
        if (amount == null) return null
        if (currency == "USD") return amount
        val r = perUsd[currency] ?: return null
        return Math.round(amount / r * 100) / 100.0
    }
}
