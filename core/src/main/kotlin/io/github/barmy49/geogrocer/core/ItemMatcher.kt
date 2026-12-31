package io.github.barmy49.geogrocer.core

/** A product named somewhere in a text, from token [start] up to but not including [end]. */
internal class Mention(val start: Int, val end: Int, val categoryId: String?)

/** What an item was recognised as. [sectionId] is set when the store itself says where the product is. */
data class Match(val categoryId: String?, val sectionId: String?)

/**
 * Recognises free text such as "2x ser żółty" or "strawberry yoghurt".
 *
 * [products] are the store's own exceptions, product name to section id. They win over the general
 * catalogue whenever both fit the item equally well.
 */
class ItemMatcher(products: Map<String, String> = emptyMap()) {

    private class Entry(
        val tokens: List<Token>,
        val language: Language?,
        val exact: Boolean,
        val categoryId: String?,
        val sectionId: String?,
        val ingredient: Boolean,
    ) {
        fun isPartOf(other: Entry) = categoryId != null && categoryId != other.categoryId && other.categoryId in Catalog.lineage(categoryId)
    }

    private class Hit(val entry: Entry, val start: Int, val exactness: Int, val afterPreposition: Boolean) {
        val end get() = start + entry.tokens.size
    }

    private val productIndex: Map<String, List<Entry>> = index(
        products.mapNotNull { (name, sectionId) ->
            val tokens = tokenize(ItemText.parse(name).name).ifEmpty { return@mapNotNull null }
            val general = bestHit(tokens, emptyMap())?.entry
            Entry(tokens, null, false, general?.categoryId, sectionId, general?.ingredient ?: false)
        },
    )

    fun match(text: String): Match? {
        val tokens = tokenize(ItemText.parse(text).name)
        val hit = bestHit(tokens, productIndex) ?: bestHit(tokens.map(::correctTypo), productIndex) ?: return null
        return Match(hit.entry.categoryId, hit.entry.sectionId)
    }

    /** Every product named in [tokens], in order. [language] is what the text is in, if that is known. */
    internal fun mentions(tokens: List<Token>, language: Language): List<Mention> {
        val hits = longestHits(tokens, productIndex)
            // A word of the other language has to be spelled exactly like that to count.
            .filter { it.entry.language == language || it.entry.language == null || it.exactness == 2 }
            .sortedWith(compareBy({ it.start }, { -it.entry.tokens.size }, { -it.exactness }))
        val mentions = mutableListOf<Mention>()
        for (hit in hits) if (hit.start >= (mentions.lastOrNull()?.end ?: 0)) mentions += Mention(hit.start, hit.end, hit.entry.categoryId)
        return mentions
    }

    private companion object {
        val catalogue: List<Entry> = Catalog.categories.flatMap { category ->
            listOf(Language.EN to category.en, Language.PL to category.pl).flatMap { (language, words) ->
                words.split(',').map(String::trim).map { word ->
                    Entry(tokenize(word.removePrefix("=")), language, word.startsWith("="), category.id, null, category.ingredient)
                }
            }
        }
        val catalogueIndex = index(catalogue)
        val vocabulary: List<String> = catalogue.flatMap { entry -> entry.tokens.map { it.raw } }.distinct().filter { it.length >= 4 }
        val knownForms: Set<String> = catalogue.flatMap { entry -> entry.tokens.flatMap { listOf(it.raw, it.en, it.pl) } }.toSet()

        /** Entries under every form their first word can take. */
        fun index(entries: List<Entry>): Map<String, List<Entry>> =
            entries.flatMap { entry -> entry.tokens.first().let { setOf(it.raw, it.en, it.pl) }.map { it to entry } }
                .groupBy({ it.first }, { it.second })

        /** 2 for the same word, 1 for another form of it, 0 for a different word. */
        fun compare(word: Token, known: Token, entry: Entry): Int = when {
            word.raw == known.raw -> 2
            entry.exact -> 0
            entry.language != Language.PL && word.en == known.en -> 1
            entry.language != Language.EN && word.pl == known.pl -> 1
            else -> 0
        }

        fun correctTypo(token: Token): Token {
            if (token.raw.length < 6 || token.raw in knownForms || token.en in knownForms || token.pl in knownForms) return token
            val limit = if (token.raw.length >= 8) 2 else 1
            val closest = vocabulary.map { it to typoDistance(token.raw, it, limit) }.filter { it.second <= limit }.minByOrNull { it.second }
            return closest?.let { Token(it.first, token.polish, token.afterPreposition) } ?: token
        }

        fun longestHits(tokens: List<Token>, products: Map<String, List<Entry>>): List<Hit> {
            val hits = tokens.indices.flatMap { start ->
                val first = tokens[start]
                setOf(first.raw, first.en, first.pl)
                    .flatMap { catalogueIndex[it].orEmpty() + products[it].orEmpty() }
                    .distinct()
                    .mapNotNull { entry ->
                        if (start + entry.tokens.size > tokens.size) return@mapNotNull null
                        val scores = entry.tokens.mapIndexed { i, known -> compare(tokens[start + i], known, entry) }
                        if (0 in scores) null else Hit(entry, start, scores.min(), first.afterPreposition)
                    }
            }
            // "peanut butter" is not butter: drop hits that sit inside a longer one.
            return hits.filter { a -> hits.none { b -> b.start <= a.start && a.end <= b.end && b.entry.tokens.size > a.entry.tokens.size } }
        }

        fun bestHit(tokens: List<Token>, products: Map<String, List<Entry>>): Hit? {
            val longest = longestHits(tokens, products)
            // "beef steak" is beef, not just meat: drop hits that only name a wider category.
            val whole = longest.filter { a -> longest.none { b -> !b.afterPreposition && b.entry.isPartOf(a.entry) } }
            if (whole.isEmpty()) return null

            // English names the product last ("orange juice"), Polish names it first ("sok pomarańczowy").
            fun weight(language: Language) = whole.filter { it.entry.language == language }.sumOf { it.exactness }
            val polish = tokens.any { it.polish } || weight(Language.PL) > weight(Language.EN)
            return whole.maxWith(
                compareBy<Hit> { !it.afterPreposition }
                    .thenBy { it.entry.categoryId?.let(Catalog::isFrozen) ?: false }
                    .thenBy { !it.entry.ingredient }
                    .thenBy { if (polish) -it.start else it.end }
                    .thenBy { it.entry.tokens.size }
                    .thenBy { it.entry.sectionId != null }
                    .thenBy { it.exactness },
            )
        }
    }
}
