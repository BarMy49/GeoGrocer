package io.github.barmy49.geogrocer.core

/** "2x milk", "flour 500 g" or "1,5 kg ziemniaków" taken apart. */
data class ItemText(val name: String, val quantity: String?) {
    companion object {
        internal const val NUMBER = """(?:\d+(?:[.,/]\d+)?|[½¼¾])"""
        private const val UNIT =
            """(?:kg|kilos?|kilogram(?:s|y|ów|a)?|dag|dkg|dek[oa]|g|gram(?:s|y|ów)?|ml|cl|dl|l|litres?|liters?|litr(?:y|ów|a)?|lbs?|oz|pcs?|pieces?""" +
                """|szt\.?|sztuk[ai]?|packs?|packets?|bottles?|cans?|tins?|jars?|box(?:es)?|bags?|cartons?|loaf|loaves|bunch(?:es)?""" +
                """|opak\.?|opakowa(?:nie|nia|ń)|paczk[aię]|paczek|butelk[aię]|butelek|puszk[aię]|puszek|słoik(?:i|ów)?""" +
                """|karton(?:y|ów)?|work(?:i|ów)|worek|pęcz(?:ek|ki|ków)""" +
                """|bochen(?:ek|ki|ków)|główk[aię]|główek|tablicz(?:k[aię]|ek)|zgrzew(?:k[aię]|ek))"""
        internal const val AMOUNT = """$NUMBER(?:\s*[x×]\s*$NUMBER)?\s*$UNIT"""

        private val leading = Regex("""^($AMOUNT(?=\s)|$NUMBER\s*[x×](?=\s*\p{L})|$NUMBER(?=\s))\s*(?:of\s+)?(?=.*\p{L})""", RegexOption.IGNORE_CASE)
        private val trailing = Regex("""(?<=\S)[\s,]+($AMOUNT|[x×]\s*$NUMBER|$NUMBER\s*[x×]?)$""", RegexOption.IGNORE_CASE)
        private val separators = Regex("""[\n;•]+|,(?!\d)|(?<!\d),""")
        private val bullet = Regex("""^(?:[-*–]\s+|\[[ xX]?\]\s*)+""")

        fun parse(text: String): ItemText {
            var name = text.trim().replace(Regex("""\s+"""), " ")
            val before = mutableListOf<String>()
            val after = mutableListOf<String>()
            leading.find(name)?.let {
                before += it.groupValues[1]
                name = name.substring(it.range.last + 1)
            }
            while (true) {
                val match = trailing.find(name) ?: break
                after.add(0, match.groupValues[1])
                name = name.substring(0, match.range.first)
            }
            val quantity = (before + after).joinToString(" ") { it.trim() }
            return ItemText(name.trim(), quantity.ifEmpty { null })
        }

        /** Splits a typed or pasted list on lines, semicolons and commas, but leaves "1,5 kg" whole. */
        fun splitList(text: String): List<String> =
            text.split(separators).map { it.trim().replace(bullet, "") }.filter { entry -> entry.any(Char::isLetter) }
    }
}
