package io.github.barmy49.geogrocer.core

/**
 * Takes a dictated list apart, for example "add milk two bananas and toilet paper".
 *
 * Speech recognition writes no commas and spells out some numbers, so the list is cut at words like
 * "and", at quantities, and wherever one known product follows another. [language] is the language
 * it was spoken in, such as "pl".
 */
fun ItemMatcher.splitSpoken(text: String, language: String): List<String> {
    val spoken = if (language == "pl") Language.PL else Language.EN
    return ItemText.splitList(text)
        .flatMap { splitAtConnectors(words(withDigits(it, spoken)), spoken) }
        .flatMap(::splitAtQuantities)
        .flatMap { splitBetweenProducts(it, spoken) }
        .map { it.joinToString(" ").replace(article, "") }
        .filter { it.any(Char::isLetter) }
}

private fun words(text: String) = text.split(' ').filter { it.isNotEmpty() }

private fun wholeWord(pattern: String) = Regex("""(?<!\S)(?:$pattern)(?!\S)""", RegexOption.IGNORE_CASE)

private val article = Regex("""^(?:an?|the|some)\s+(?=\S)""", RegexOption.IGNORE_CASE)
private val request = Regex("""^(?:please\s+)?(?:add|buy|get|(?:i|we)\s+need|dodaj|kup|kupić|potrzebuj[ęe](?:my)?|proszę|poproszę)\s+(?=\S)""", RegexOption.IGNORE_CASE)

private val numbers: Map<Language, List<Pair<Regex, String>>> = mapOf(
    Language.EN to listOf(
        "half a dozen" to "6", "(?:a )?dozen" to "12", "half(?: an?)?" to "½", "one" to "1", "two" to "2", "three" to "3", "four" to "4",
        "five" to "5", "six" to "6", "seven(?! up)" to "7", "eight" to "8", "nine" to "9", "ten" to "10", "eleven" to "11", "twelve" to "12",
        "fifteen" to "15", "twenty" to "20",
        "an?(?= (?:kilo|kilogram|litre|liter|bottle|pack|packet|can|tin|jar|box|bag|carton|loaf|bunch) )" to "1",
    ),
    Language.PL to listOf(
        "tuzin" to "12", "pół" to "½", "ćwierć" to "¼", "półtora|półtorej" to "1,5", "jeden|jedn[aoą]" to "1", "dwa|dwie" to "2", "trzy" to "3",
        "cztery" to "4", "pięć" to "5", "sześć" to "6", "siedem" to "7", "osiem" to "8", "dziewięć" to "9", "dziesięć" to "10",
        "jedenaście" to "11", "dwanaście" to "12", "piętnaście" to "15", "dwadzieścia" to "20", "trzydzieści" to "30", "sto" to "100",
        "dwieście" to "200", "trzysta" to "300", "pięćset" to "500",
    ),
).mapValues { (_, words) -> words.map { (word, digits) -> wholeWord(word) to digits } }

/** The place in front of "litr mleka", where the number was left out. */
private val leftOutOne = Regex(
    """(?<!\S)(?<![\d½¼] )(?=(?:kilo|kilogram|litr|butelk[aę]|paczk[aę]|puszk[aę]|słoik|karton|opakowanie|worek|pęczek|bochenek|główk[aę]|tabliczk[aę]|zgrzewk[aę]) )""",
    RegexOption.IGNORE_CASE,
)

/** Writes number words as digits, the way [ItemText] reads them. */
private fun withDigits(text: String, language: Language): String {
    val plain = words(text).joinToString(" ").replace(request, "")
    val counted = numbers.getValue(language).fold(plain) { result, (word, digits) -> result.replace(word, digits) }.replace(times, "$1x")
    return if (language == Language.PL) counted.replace(leftOutOne, "1 ") else counted
}

private val times = Regex("""(?<!\S)(\d+) (?:razy|times)(?!\S)""", RegexOption.IGNORE_CASE)
private val connectors = setOf("and", "plus", "then", "also", "i", "oraz", "potem", "jeszcze", "także", "też", "&")
private val quantity = Regex("""(?<!\S)(?:${ItemText.AMOUNT}|${ItemText.NUMBER}(?:\s*[x×])?)(?!\S)(?!\s+(?:%|percent|procent))""", RegexOption.IGNORE_CASE)

/** "kostka masła" starts a product, although it is no quantity: "kostka rosołowa" is a product itself. */
private val block = Regex("""(?<!\S)kostk[aę] (?!rosoł|do )(?=\S)""", RegexOption.IGNORE_CASE)

/** Tokens of a run of words, with the word each one came from. */
private class Phrase(val words: List<String>) {
    private val origin = mutableListOf<Int>()
    val tokens = words.flatMapIndexed { index, word -> tokenize(word).onEach { origin += index } }
    fun firstWord(mention: Mention) = origin[mention.start]
    fun lastWord(mention: Mention) = origin[mention.end - 1]
}

/** Cuts a list before each of [starts]. */
private fun List<String>.cutBefore(starts: Collection<Int>): List<List<String>> =
    (listOf(0) + starts.filter { it in 1 until size }.distinct().sorted() + size).zipWithNext { from, to -> subList(from, to) }

private fun ItemMatcher.splitAtConnectors(words: List<String>, language: Language): List<List<String>> {
    val phrase = Phrase(words)
    val mentions = mentions(phrase.tokens, language).map { phrase.firstWord(it)..phrase.lastWord(it) }
    val parts = mutableListOf(mutableListOf<String>())
    var known = false
    words.forEachIndexed { index, word ->
        val connects = word.lowercase() in connectors && mentions.none { index in it }
        // Two unknown names around an "and" are probably one brand, such as "Ben and Jerry's".
        val nextConnector = (index + 1 until words.size).firstOrNull { words[it].lowercase() in connectors } ?: words.size
        if (connects && (parts.last().isEmpty() || known || mentions.any { it.first in index..nextConnector })) {
            parts += mutableListOf<String>()
            known = false
        } else {
            parts.last() += word
            known = known || mentions.any { index in it }
        }
    }
    return parts.filter { it.isNotEmpty() }
}

/** "2 mleka 3 bułki" names the quantity first, "mleko 2 litry chleb 1" names it last. Whichever ends the list decides. */
private fun splitAtQuantities(words: List<String>): List<List<String>> {
    val starts = words.runningFold(0) { at, word -> at + word.length + 1 }
    val text = words.joinToString(" ")
    val found = quantity.findAll(text).toList()
    val blocks = block.findAll(text).map { it.range.first }.toList()
    val quantityLast = found.isNotEmpty() && found.last().range.last == text.lastIndex && found.first().range.first != 0
    val cuts = blocks + if (quantityLast) found.map { it.range.last + 2 } else found.map { it.range.first }
    return words.cutBefore(cuts.map { starts.indexOf(it) })
}

private fun ItemMatcher.splitBetweenProducts(words: List<String>, language: Language): List<List<String>> {
    val phrase = Phrase(words)
    val folded = words.map(::fold)
    val cuts = mutableListOf<Int>()
    var previous: Mention? = null
    // The "loaf" in "1 loaf of bread" is not a product of its own.
    val amount = quantity.matchAt(words.joinToString(" "), 0)?.value?.split(' ')?.size ?: 0
    val mentions = mentions(phrase.tokens, language).filter { phrase.firstWord(it) >= amount }
    mentions.forEachIndexed { index, mention ->
        val before = previous
        previous = mention
        if (before == null) return@forEachIndexed
        val from = phrase.lastWord(before) + 1
        val to = phrase.firstWord(mention)
        if (from > to) return@forEachIndexed
        val next = mentions.getOrNull(index + 1)
        val adjacent = from == to
        val belongTogether = when {
            // "coffee with milk": whatever follows a preposition only describes the product.
            describes(folded.subList(from, to), language) -> {
                previous = before.upTo(mention)
                true
            }
            !adjacent -> false
            before.isFrozenWord() -> true
            mention.isFrozenWord() -> next == null || phrase.firstWord(next) != phrase.lastWord(mention) + 1
            isBrandOf(before, mention) || isBrandOf(mention, before) || isFlavourOf(mention, before) -> {
                // The brand has its product now, so it does not take the next one as well.
                previous = Mention(before.start, mention.end, (if (mention.flavour || mention.branded) before else mention).categoryId)
                true
            }
            before.categoryId == mention.categoryId && isKind(folded[from - 1], folded[to], language) -> true
            language == Language.EN -> before.isFlavourOf(stemEnglish(folded[phrase.lastWord(mention)]), folded[from - 1])
            else -> false
        }
        if (!belongTogether) cuts += if (language == Language.PL) polishCut(folded, from, to) else englishCut(folded, from, to)
    }
    return words.cutBefore(cuts)
}

/** Whether a product after these words belongs to a preposition among them: "with", "z suszonymi". */
private fun describes(between: List<String>, language: Language): Boolean = when {
    between.lastOrNull() in prepositions -> true
    between.dropLast(1).lastOrNull() !in prepositions -> false
    language == Language.PL -> polishCaseEndings.any(between.last()::endsWith)
    else -> true
}

private val polishCaseEndings = listOf("ymi", "imi", "ym", "im", "ych", "ich", "ej")

private fun Mention.upTo(other: Mention) = Mention(start, other.end, null)
private fun Mention.isFrozenWord() = categoryId == "frozen"

/** "mleko łaciate" is one thing, "chleb łaciate" is not. */
private fun isBrandOf(name: Mention, product: Mention): Boolean {
    val (made, asked) = listOf(name, product).map { it.categoryId ?: return false }
    return name.branded && !product.branded && (made in Catalog.lineage(asked) || asked in Catalog.lineage(made))
}

/** "kubuś jabłko" is one thing, "kubuś jabłka" is not. */
private fun isFlavourOf(flavour: Mention, name: Mention): Boolean =
    name.branded && flavour.flavour && name.categoryId?.let(Catalog::lineage).orEmpty().any { it in flavouredKinds }

private val flavouredKinds = setOf("dairy", "drinks", "snacks", "ice-cream", "cereal", "baby")

/** Words that name a whole kind, so that the word beside them only says which one: "makaron penne", "cheddar cheese". */
private fun isKind(first: String, second: String, language: Language) = when (language) {
    Language.EN -> second in setOf("cheese", "pasta", "rice", "noodles") && first != second
    Language.PL -> first in setOf("ser", "makaron", "ryz", "kasza") && first != second && second !in setOf("ryz", "kasza")
}

/** What takes its flavour from the word before it, with the categories that flavour comes from: "tomato soup" is one thing, "bread soup" is not. */
private val flavours: Map<String, Set<String>> = listOf(
    "juice, smoothie, jam, syrup, yoghurt, yogurt, milkshake, sorbet, cream, pudding, dessert, candy, sweet" to "fruit, sweets, nuts, coffee",
    "pie, cake, cheesecake, muffin, tart, pastry, croissant, cookie, biscuit, bar, granola, muesli, cereal, bun" to "fruit, sweets, nuts",
    "soup, broth, stock, sauce, paste, puree, salad, sandwich, pizza, nugget, dip, noodle, powder" to "vegetables, herbs, meat, fish, cheese, eggs, deli",
    "crisp, chip, cracker, seasoning, dressing" to "vegetables, herbs, cheese",
    "steak, mince, burger, sausage, food" to "meat, fish",
    "tea" to "fruit, herbs",
    "oil, vinegar, butter, spread" to "nuts, wine",
    "bread, roll, bun" to "bread",
    "vinegar" to "oil",
).flatMap { (heads, sources) -> heads.split(", ").map { stemEnglish(it) to sources.split(", ") } }
    .groupBy({ it.first }, { it.second }).mapValues { it.value.flatten().toSet() }

private fun Mention.isFlavourOf(head: String, word: String) =
    stemEnglish(word) == word && categoryId != null && Catalog.lineage(categoryId).any { it in flavours[head].orEmpty() }

/** The words between two products: which of them still describe the first? In English, adjectives stand before the product. */
private fun englishCut(words: List<String>, from: Int, to: Int): Int {
    val described = afterPrepositions(words, from, to)
    return ((described until to).lastOrNull { stemEnglish(words[it]) != words[it] || words[it] in partNames } ?: (described - 1)) + 1
}

private val partNames = setOf("breast", "fillet", "powder", "paste", "spray", "mix", "slice", "stick")

/** In Polish most adjectives come after the product, unless their ending only fits the next one: "mleko zielona herbata". */
private fun polishCut(words: List<String>, from: Int, to: Int): Int {
    var cut = to
    fun fitsOnlyNext(word: String) = agree(word, words[to]) && (word.startsWith("swiez") || !agree(word, words[from - 1]))
    while (cut > afterPrepositions(words, from, to) && fitsOnlyNext(words[cut - 1])) cut--
    return cut
}

private fun afterPrepositions(words: List<String>, from: Int, to: Int): Int =
    (from until to).lastOrNull { words[it] in prepositions }?.let { minOf(it + 2, to) } ?: from

private fun agree(adjective: String, noun: String): Boolean = when (adjective.last()) {
    'a' -> noun.last() == 'a'
    'e' -> noun.last() in "oeiya"
    'y', 'i' -> noun.last() !in "aeiouy"
    else -> false
}
