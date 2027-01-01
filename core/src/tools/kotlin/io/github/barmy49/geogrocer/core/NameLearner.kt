package io.github.barmy49.geogrocer.core

import java.util.PriorityQueue

/** Something to look up, and what it should be recognised as. */
internal class Example(val text: String, val category: String, val weight: Double = 1.0) {
    val tokens = tokenize(ItemText.parse(text).name)
    private val corrected by lazy { tokens.map(ItemMatcher::correctTypo) }
    fun recognise(matcher: ItemMatcher): String? = matcher.match(tokens) { corrected }?.categoryId
}

internal fun List<Token>.key() = joinToString(" ") { it.raw }

/** Knows how much good it does to recognise an item as something. */
internal class Judge(private val stores: List<Store>) {
    private val sections = Catalog.categories.associate { category -> category.id to stores.map { it.sectionStocking(category.id)?.id } }

    /** In how many of the [stores] someone ends up at the right shelf, from 0 to 1. */
    fun rightShelf(found: String?, really: String): Double =
        if (found == null) 0.0 else sections.getValue(found).zip(sections.getValue(really)).count { (a, b) -> a == b } / stores.size.toDouble()

    /** Being sent to the wrong shelf is worse than being asked. */
    fun score(found: String?, really: String): Double = when {
        found == null -> 0.0
        // "Dairy" could be anything from milk to cheese, so it only speaks against what is no dairy at all.
        really in VAGUE -> if (really in Catalog.lineage(found)) 0.2 else -1.0
        else -> rightShelf(found, really).let { it - (1 - it) } + if (found == really) 0.1 else 0.0
    }

    companion object {
        /** What products are filed under when nobody looked closely. */
        val VAGUE = setOf("dairy", "snacks", "drinks", "frozen", "household", "meat")
    }
}

/** A name that could be worth knowing, and the categories it could stand for. */
internal class Candidate(val tokens: List<Token>, val categories: List<String>, val brand: Boolean)

/** Collects names for as long as each brings more of the [examples] to the right shelf than it leads astray. */
internal class NameLearner(private val judge: Judge, private val examples: List<Example>, private val brands: Set<String>) {
    val learned = mutableListOf<Entry>()
    var matcher = ItemMatcher(emptyMap(), emptyList())
        private set

    // Making an index of everything for each new name would be slow, so the latest ones have their own.
    private var settled = EntryIndex(emptyList())
    private val recent = mutableListOf<Entry>()

    private val containing: Map<String, List<Example>> =
        examples.flatMap { example -> example.tokens.flatMap { it.forms }.distinct().map { it to example } }.groupBy({ it.first }, { it.second })
    private val scores = HashMap<Example, Double>()

    /** The examples that could be recognised differently with a name made of these [tokens]. */
    private fun affected(tokens: List<Token>): List<Example> = tokens.map { token -> token.forms.flatMap { containing[it].orEmpty() }.distinct() }.minBy { it.size }

    private fun score(example: Example, by: ItemMatcher) = example.weight * judge.score(example.recognise(by), example.category)

    private fun gain(entry: Entry): Double {
        val trial = ItemMatcher(emptyMap(), listOf(settled, EntryIndex(recent + entry)))
        return affected(entry.tokens).sumOf { example -> score(example, trial) - (scores[example] ?: score(example, matcher)) }
    }

    private fun learn(entry: Entry) {
        learned += entry
        recent += entry
        if (recent.size > 50) {
            settled = EntryIndex(learned.toList())
            recent.clear()
        }
        matcher = ItemMatcher(emptyMap(), listOf(settled, EntryIndex(recent.toList())))
        affected(entry.tokens).forEach { scores[it] = score(it, matcher) }
    }

    fun learnBrands(brands: List<Example>) {
        for (brand in brands) learn(Entry(brand.tokens, null, false, brand.category, null, Strength.BRAND))
    }

    /** Adds the words for whole categories, wherever they are not understood yet. Short ones first, because they often settle the longer ones. */
    fun learnTerms(terms: List<Example>) {
        for (term in terms.sortedBy { it.tokens.size }) {
            if (judge.rightShelf(term.recognise(matcher), term.category) > 0.5 || ItemMatcher.isInCatalogue(term.tokens)) continue
            val entry = Entry(term.tokens, null, false, term.category, null, strengths(false, term.category).first())
            if (gain(entry) >= 0) learn(entry)
        }
    }

    /** Adds what is typical of the names of products, the most useful first, until the next one would help with less than [enough] of them. */
    fun learnFromExamples(enough: Double) {
        class Rated(val candidate: Candidate, val entry: Entry, val gain: Double)
        fun rate(candidate: Candidate) = readings(candidate).map { Rated(candidate, it, gain(it)) }.maxBy { it.gain }

        val byHand = learned.filter { it.strength == Strength.BRAND }.map { it.tokens.key() }.toSet()
        val candidates = candidates().filter { it.tokens.key() !in byHand }
        val queue = PriorityQueue<Rated>(compareBy({ -it.gain }, { it.candidate.tokens.key() }))
        queue += candidates.parallelStream().map(::rate).toList().filter { it.gain >= enough }
        while (true) {
            // What was learned since may have made this one less useful, or even more.
            val top = rate((queue.poll() ?: break).candidate)
            if (top.gain < enough) continue
            if (queue.isNotEmpty() && top.gain < queue.peek().gain) queue += top else learn(top.entry)
        }
    }

    private fun strengths(brand: Boolean, category: String): List<Strength> = when {
        brand -> listOf(Strength.BRAND, Strength.PRODUCT)
        Catalog[category]!!.ingredient -> listOf(Strength.INGREDIENT, Strength.PRODUCT, Strength.BRAND)
        else -> listOf(Strength.PRODUCT, Strength.BRAND)
    }

    private fun readings(candidate: Candidate): List<Entry> = candidate.categories.flatMap { category ->
        strengths(candidate.brand, category).flatMap { strength ->
            // Another form of a brand may be an ordinary word: "Danio" is no "danie".
            (if (candidate.brand) listOf(false, true) else listOf(false)).map { exact -> Entry(candidate.tokens, null, exact, category, null, strength) }
        }
    }

    /** Runs of up to three words that say what a product is in most of the examples they appear in. */
    private fun candidates(): List<Candidate> {
        class Run(val tokens: List<Token>) {
            val categories = mutableListOf<String>()
        }

        // All forms of a word count as one, but a brand has only one name.
        fun identity(tokens: List<Token>) = tokens.key().let { key -> if (key in brands) "=$key" else tokens.joinToString(" ") { it.pl } }
        val runs = HashMap<String, Run>()
        for (example in examples) {
            (1..3).flatMap { size -> example.tokens.windowed(size) }.associateBy(::identity)
                .forEach { (identity, tokens) -> runs.getOrPut(identity) { Run(tokens) }.categories += example.category }
        }
        return runs.values.mapNotNull { run ->
            val brand = run.tokens.key() in brands
            val (support, purity) = if (brand) 3 to 0.45 else if (run.tokens.size == 1) 5 to 0.8 else 4 to 0.75
            if (run.categories.size < support || !isWorthwhile(run.tokens, brand)) return@mapNotNull null
            val lineages = run.categories.map(Catalog::lineage)
            val fitting = Catalog.categories.map { it.id }.filter { id ->
                // A vague category does not count against a more precise one.
                val precise = lineages.filter { it.first() !in Catalog.lineage(id).drop(1) }
                precise.size >= support * 0.6 && precise.count { id in it } >= purity * precise.size
            }
            if (fitting.isEmpty()) null else Candidate(run.tokens, fitting, brand)
        }
    }

    private fun isWorthwhile(tokens: List<Token>, brand: Boolean): Boolean {
        val words = tokens.map { it.raw }
        return words.any { it.length >= 3 } && words.none { word -> word.any { it > LAST_LATIN_LETTER } } && (brand || words.none { it.any(Char::isDigit) }) &&
            // The hand-written catalogue knows better. "Jabłko banan" is a juice on a label, but two things on a shopping list.
            !ItemMatcher.isInCatalogue(tokens) && !(tokens.size > 1 && tokens.all { ItemMatcher.isInCatalogue(listOf(it)) })
    }

    private companion object {
        const val LAST_LATIN_LETTER = '\u024F'
    }
}
