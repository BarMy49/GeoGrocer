package io.github.barmy49.geogrocer.core

/**
 * What real products and brands are called, from Open Food Facts. docs/open-food-facts.md says how
 * the list is made.
 *
 * It has one name per line, in lower case without accents, below headings that say what the names
 * stand for: "[milk brand]". A leading "=" matches that exact form only.
 */
internal object ProductNames {
    const val FILE = "product-names.txt"

    val bundled: EntryIndex by lazy {
        val names = ProductNames::class.java.getResourceAsStream(FILE)!!.bufferedReader().useLines(::read).groupBy { EntryIndex.beginning(it.text) }
        EntryIndex { beginning -> names[beginning].orEmpty().map(Name::toEntry) }
    }

    private class Name(val text: String, val exact: Boolean, val category: String, val strength: Strength) {
        fun toEntry() = Entry(text.split(' ').map { Token(it, polish = false, afterPreposition = false) }, null, exact, category, null, strength)
    }

    private fun read(lines: Sequence<String>): List<Name> {
        var category = ""
        var strength = Strength.PRODUCT
        return lines.mapNotNull { line ->
            when {
                line.isEmpty() || line.startsWith("#") -> null
                line.startsWith("[") -> {
                    category = line.substring(1).substringBefore(' ')
                    strength = Strength.valueOf(line.substringAfter(' ').dropLast(1).uppercase())
                    null
                }
                else -> Name(line.removePrefix("="), line.startsWith("="), category, strength)
            }
        }.toList()
    }

    fun write(entries: List<Entry>): String = entries
        .groupBy { entry -> "[${entry.categoryId} ${entry.strength.name.lowercase()}]" }.toSortedMap()
        .map { (heading, group) -> "$heading\n" + group.map { entry -> (if (entry.exact) "=" else "") + entry.tokens.joinToString(" ") { it.raw } }.distinct().sorted().joinToString("\n") + "\n" }
        .joinToString("\n")
}
