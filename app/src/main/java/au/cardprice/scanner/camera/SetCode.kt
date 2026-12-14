package au.cardprice.scanner.camera

import com.google.mlkit.vision.text.Text

/**
 * Finds a Yu-Gi-Oh set code in text read by the camera, e.g. MACR-EN036, LOB-E001,
 * SDY-006, RA01-EN008 and newer codes with a letter in the number like L26D-ENM15.
 * Fixes common OCR slips in the number part (O->0, I/L->1).
 */
object SetCode {
    private val pattern = Regex("""\b([A-Z0-9]{2,5})-([A-Z]{1,2})?([A-Z0-9]{3})\b""")

    private fun fixNumber(n: String): String =
        n.first().toString().replace('O', '0') +
            n.drop(1).replace('O', '0').replace('I', '1').replace('L', '1')

    fun find(text: String): String? {
        val found = pattern.findAll(text.uppercase()).mapNotNull { m ->
            val set = m.groupValues[1]
            val region = m.groupValues[2]
            val num = fixNumber(m.groupValues[3])
            if (num.none { it.isDigit() }) return@mapNotNull null
            if (set.none { it.isLetter() } && region != "EN") return@mapNotNull null
            "$set-$region$num"
        }.toList()
        return found.firstOrNull { it.contains("-EN") } ?: found.firstOrNull()
    }

    /** True if the typed search text is a set code rather than a card name. */
    fun isSetCode(q: String): Boolean {
        val t = q.trim().uppercase()
        return !t.contains(' ') && find(t) == t
    }
}

/** Picks the card's name: the highest line of mostly-letters text on the card. */
object CardName {
    private val skip = listOf("SPELL CARD", "TRAP CARD", "EDITION", "KONAMI", "LIMITED")

    fun find(t: Text): String? {
        val lines = t.textBlocks.flatMap { it.lines }.filter { l ->
            val s = l.text.trim()
            val letters = s.count { it.isLetter() }
            s.length in 4..45 &&
                letters >= s.length * 0.75 &&
                !s.contains('[') &&
                skip.none { s.uppercase().contains(it) } &&
                SetCode.find(s) == null &&
                s.split(' ').any { it.length >= 3 }
        }
        val top = lines.minByOrNull { it.boundingBox?.top ?: Int.MAX_VALUE } ?: return null
        return top.text
            .replace(Regex("""[^A-Za-z0-9 '\-&,.:!]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .takeIf { it.length >= 4 }
    }
}

/** What the camera read: a set code and/or a card name. */
data class ScanRead(val code: String?, val name: String?)

fun Text.toScanRead() = ScanRead(SetCode.find(text), CardName.find(this))
