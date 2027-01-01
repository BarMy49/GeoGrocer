package io.github.barmy49.geogrocer.core

import java.util.concurrent.ConcurrentHashMap

/**
 * A product named somewhere in a text, from token [start] up to but not including [end].
 *
 * [branded] is for the names of real products, [flavour] for something like a strawberry in the singular.
 */
internal class Mention(val start: Int, val end: Int, val categoryId: String?, val branded: Boolean = false, val flavour: Boolean = false)

/** What an item was recognised as. [sectionId] is set when the store itself says where the product is. */
data class Match(val categoryId: String?, val sectionId: String?)

/** How much a name says about an item that names several things. */
internal enum class Strength {
    /** Often just a flavour: the strawberry in "strawberry yoghurt". */
    INGREDIENT,

    /** Says who made it, and what it probably is if nothing else does. */
    BRAND,
    PRODUCT,
}

/** A name that items can be recognised by. */
internal class Entry(
    val tokens: List<Token>,
    val language: Language?,
    val exact: Boolean,
    val categoryId: String?,
    val sectionId: String?,
    val strength: Strength,
) {
    fun isPartOf(other: Entry) = categoryId != null && categoryId != other.categoryId && other.categoryId in Catalog.lineage(categoryId)
}

/**
 * Finds entries by any form their first word can take. [starting] gives those that begin with certain
 * two letters. It is only asked once such a word turns up, because reading thousands of names takes a while on a phone.
 */
internal class EntryIndex(private val starting: (String) -> List<Entry>) {
    private val known = ConcurrentHashMap<String, Map<String, List<Entry>>>()

    operator fun get(word: String): List<Entry> = known.getOrPut(beginning(word)) {
        starting(beginning(word)).flatMap { entry -> entry.tokens.first().forms.map { it to entry } }.groupBy({ it.first }, { it.second })
    }[word].orEmpty()

    companion object {
        /** The part of a word that is the same in all its forms. */
        fun beginning(word: String): String = word.take(2)
    }
}

internal fun EntryIndex(entries: List<Entry>): EntryIndex {
    val groups = entries.groupBy { EntryIndex.beginning(it.tokens.first().raw) }
    return EntryIndex { beginning -> groups[beginning].orEmpty() }
}

/**
 * Recognises free text such as "2x ser żółty" or "strawberry yoghurt".
 *
 * [products] are the store's own exceptions, product name to section id. They win over the general
 * catalogue whenever both fit the item equally well. [names] are the names and brands of real products.
 */
class ItemMatcher internal constructor(products: Map<String, String>, names: List<EntryIndex>) {
    constructor(products: Map<String, String> = emptyMap()) : this(products, listOf(ProductNames.bundled))

    private val general = listOf(catalogueIndex) + names

    private class Hit(val entry: Entry, val start: Int, val exactness: Int, val afterPreposition: Boolean) {
        val end get() = start + entry.tokens.size
    }

    private val all = general + EntryIndex(
        products.mapNotNull { (name, sectionId) ->
            val tokens = tokenize(ItemText.parse(name).name).ifEmpty { return@mapNotNull null }
            val known = bestHit(tokens, general)?.entry
            Entry(tokens, null, false, known?.categoryId, sectionId, known?.strength ?: Strength.PRODUCT)
        },
    )

    fun match(text: String): Match? {
        val tokens = tokenize(ItemText.parse(text).name)
        return match(tokens) { tokens.map(::correctTypo) }
    }

    internal fun match(tokens: List<Token>, corrected: () -> List<Token>): Match? {
        val hit = bestHit(tokens, all) ?: bestHit(corrected(), all) ?: return null
        return Match(hit.entry.categoryId, hit.entry.sectionId)
    }

    /** Every product named in [tokens], in order. [language] is what the text is in, if that is known. */
    internal fun mentions(tokens: List<Token>, language: Language): List<Mention> {
        val hits = longestHits(tokens, all)
            // A word of the other language has to be spelled exactly like that to count.
            .filter { it.entry.language == language || it.entry.language == null || it.exactness == 2 }
            .sortedWith(compareBy({ it.start }, { -it.entry.tokens.size }, { -it.exactness }))
        val mentions = mutableListOf<Mention>()
        for (hit in hits) if (hit.start >= (mentions.lastOrNull()?.end ?: 0)) {
            val entry = hit.entry
            mentions += Mention(
                hit.start, hit.end, entry.categoryId,
                branded = entry.language == null && entry.sectionId == null && entry.strength != Strength.INGREDIENT,
                flavour = entry.strength == Strength.INGREDIENT && hit.exactness == 2,
            )
        }
        return mentions
    }

    internal companion object {
        private val catalogue: List<Entry> = Catalog.categories.flatMap { category ->
            listOf(Language.EN to category.en, Language.PL to category.pl).flatMap { (language, words) ->
                words.split(',').map(String::trim).map { word ->
                    Entry(tokenize(word.removePrefix("=")), language, word.startsWith("="), category.id, null, if (category.ingredient) Strength.INGREDIENT else Strength.PRODUCT)
                }
            }
        }
        private val catalogueIndex = EntryIndex(catalogue)
        private val vocabulary: List<String> = catalogue.flatMap { entry -> entry.tokens.map { it.raw } }.distinct().filter { it.length >= 4 }
        private val knownForms: Set<String> = catalogue.flatMap { entry -> entry.tokens.flatMap { it.forms } }.toSet()

        /** Whether [tokens] are one name in the catalogue, with nothing left over. */
        fun isInCatalogue(tokens: List<Token>): Boolean =
            tokens.first().forms.flatMap { catalogueIndex[it] }.any { entry -> entry.tokens.size == tokens.size && entry.tokens.indices.all { compare(tokens[it], entry.tokens[it], entry) > 0 } }

        /** 2 for the same word, 1 for another form of it, 0 for a different word. */
        private fun compare(word: Token, known: Token, entry: Entry): Int = when {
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

        private fun longestHits(tokens: List<Token>, names: List<EntryIndex>): List<Hit> {
            val hits = tokens.indices.flatMap { start ->
                val first = tokens[start]
                first.forms.flatMap { form -> names.flatMap { it[form] } }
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

        /** What a sign says when all of [tokens] are one entry, such as "Health & beauty". Null if they are not. */
        fun signReading(tokens: List<Token>, signs: EntryIndex): List<String>? =
            longestHits(tokens, listOf(signs, catalogueIndex)).filter { it.end - it.start == tokens.size }.ifEmpty { return null }.let(::read)

        /** Every category named in [tokens], in order. A sign can name several things, while an item is only one. */
        fun everyCategory(tokens: List<Token>, signs: EntryIndex): List<String> {
            val hits = longestHits(tokens, listOf(signs, catalogueIndex))
            val direct = hits.filter { !it.afterPreposition }.ifEmpty { hits }
            val frozen = direct.filter { it.entry.categoryId?.let(Catalog::isFrozen) ?: false }
            val named = frozen.ifEmpty { direct.filter { it.entry.strength == Strength.PRODUCT } }.ifEmpty { direct }
            return named.groupBy { it.start to it.end }.toList().sortedBy { it.first.first }.flatMap { read(it.second) }
        }

        /** The categories of [hits] on the same words. Signs have no language and can stand for several categories. */
        private fun read(hits: List<Hit>): List<String> {
            val signs = hits.filter { it.entry.language == null }
            val best = (signs.ifEmpty { hits }).let { all -> all.filter { it.exactness == all.maxOf(Hit::exactness) } }
            return (if (signs.isEmpty()) best.take(1) else best).mapNotNull { it.entry.categoryId }.distinct()
        }

        private fun bestHit(tokens: List<Token>, names: List<EntryIndex>): Hit? {
            val longest = longestHits(tokens, names)
            // "beef steak" is beef, not just meat: drop hits that only name a wider category.
            val whole = longest.filter { a -> longest.none { b -> !b.afterPreposition && b.entry.isPartOf(a.entry) } }
            if (whole.isEmpty()) return null

            // English names the product last ("orange juice"), Polish names it first ("sok pomarańczowy").
            fun weight(language: Language) = whole.filter { it.entry.language == language }.sumOf { it.exactness }
            val polish = tokens.any { it.polish } || weight(Language.PL) > weight(Language.EN)
            return whole.maxWith(
                compareBy<Hit> { !it.afterPreposition }
                    .thenBy { it.entry.categoryId?.let(Catalog::isFrozen) ?: false }
                    .thenBy { it.entry.strength }
                    .thenBy { if (polish) -it.start else it.end }
                    .thenBy { it.entry.tokens.size }
                    .thenBy { it.entry.sectionId != null }
                    .thenBy { it.exactness },
            )
        }
    }
}
