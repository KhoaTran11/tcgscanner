package au.cardprice.scanner.data

/** One printing of a card: a set code + rarity (+ edition), with its TCGplayer price in USD. */
data class Printing(
    val setName: String,
    val setCode: String,
    val rarity: String,
    val edition: String?,
    val tcgPrice: Double?,
    val tcgUrl: String?,
)

data class CardInfo(
    val id: Long,
    val name: String,
    val imageUrl: String?,
    val printings: List<Printing>,
    /** Cardmarket price in EUR for the card overall (not per printing). */
    val cardmarketEur: Double? = null,
)

data class SearchHit(val id: Long, val name: String)

/** A price on one day. epochDay = days since 1970-01-01. */
data class PricePoint(val epochDay: Long, val price: Double)

