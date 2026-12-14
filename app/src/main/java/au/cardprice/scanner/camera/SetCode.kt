package au.cardprice.scanner.camera

/**
 * Finds a Yu-Gi-Oh set code such as MACR-EN036, LOB-EN001, LOB-E001, SDY-006 or RA01-EN008
 * in text read by the camera. Fixes common OCR slips in the number part (O->0, I/L->1).
 */
object SetCode {
    private val pattern = Regex("""\b([A-Z0-9]{2,5})-([A-Z]{0,2})([0-9OIL]{3})\b""")
    private val exact = Regex("""^[A-Z0-9]{2,5}-[A-Z]{0,2}[0-9]{3}$""")

    fun find(text: String): String? {
        val found = pattern.findAll(text.uppercase()).map { m ->
            val (set, region, num) = m.destructured
            val digits = num.replace('O', '0').replace('I', '1').replace('L', '1')
            "$set-$region$digits"
        }.filter { code -> code.substringBefore('-').any { it.isLetter() } || code.contains("-EN") }
            .toList()
        return found.firstOrNull { it.contains("-EN") } ?: found.firstOrNull()
    }

    /** True if the typed search text is a set code rather than a card name. */
    fun isSetCode(q: String): Boolean = exact.matches(q.trim().uppercase())
}
