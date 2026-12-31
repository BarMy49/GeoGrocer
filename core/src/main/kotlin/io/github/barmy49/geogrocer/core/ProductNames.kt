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
        EntryIndex(ProductNames::class.java.getResourceAsStream(FILE)!!.bufferedReader().useLines(::read))
    }

    fun read(lines: Sequence<String>): List<Entry> {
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
                else -> {
                    val exact = line.startsWith("=")
                    val tokens = line.substring(if (exact) 1 else 0).split(' ').map { Token(it, polish = false, afterPreposition = false) }
                    Entry(tokens, null, exact, category, null, strength)
                }
            }
        }.toList()
    }

    fun write(entries: List<Entry>): String = entries
        .groupBy { entry -> "[${entry.categoryId} ${entry.strength.name.lowercase()}]" }.toSortedMap()
        .map { (heading, group) -> "$heading\n" + group.map { entry -> (if (entry.exact) "=" else "") + entry.tokens.joinToString(" ") { it.raw } }.distinct().sorted().joinToString("\n") + "\n" }
        .joinToString("\n")
}
