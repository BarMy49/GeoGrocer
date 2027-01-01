package io.github.barmy49.geogrocer.core

import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.math.absoluteValue
import kotlin.math.log2
import kotlin.math.roundToInt

/*
 * Makes the list of product names that comes with the app. docs/open-food-facts.md explains how to run it.
 */

/** The four sister databases. [fallback] is what everything in them is, unless a tag says more. */
private enum class Source(val export: String, val taxonomy: String, val fallback: String?) {
    FOOD("openfoodfacts", "food", null),
    BEAUTY("openbeautyfacts", "beauty", "personal-care"),
    PETS("openpetfoodfacts", "petfood", "pet"),
    PRODUCTS("openproductsfacts", "product", null),
}

/** A product sold in Poland. [category] is null when its tags do not say what it is. */
private class Product(val name: String, val brands: List<String>, val category: String?)

/** What a brand makes: category to number of products. */
private typealias Range = Map<String, Int>

/** Stands for things that no section sells. */
private const val NOWHERE = "-"

/** Tags about the database instead of the product. */
private val meaningless = listOf("open-products-facts", "open-food-facts", "open-beauty-facts", "open-pet-food-facts", "non-food-products", "non-open-products-facts", "incorrect-product-type", "poland")
    .map { "en:$it" }.toSet()

/** The terms in these are mostly about ovens and shelves, not about what a grocer has. */
private val withoutTerms = setOf("kitchenware", "household")

private const val SETTINGS = "tools/openfoodfacts"
private const val TARGET = "core/src/main/resources/io/github/barmy49/geogrocer/core/${ProductNames.FILE}"

private class Exports(private val folder: File) {
    private val mapping = File(SETTINGS, "categories.txt")
    private val categories = CategoryMap(mapping)
    private val taxonomies = Source.entries.associateWith { Taxonomy(File(folder, "taxonomies/${it.taxonomy}.txt")) }

    private fun category(tags: List<String>, source: Source): String? = categories.category(tags, taxonomies.getValue(source))

    /** Reads an export, or what was kept of it the last time, because that takes minutes. */
    private fun digest(source: Source, name: String, inputs: List<File>, read: (rows: Iterator<String>, columns: (String) -> Int) -> String): List<String> {
        val export = File(folder, "en.${source.export}.org.products.csv.gz")
        val kept = File(folder, "${source.export}.$name.tsv")
        if (kept.lastModified() < (inputs + export).maxOf { it.lastModified() }) {
            println("Reading ${export.name}")
            GZIPInputStream(export.inputStream().buffered(1 shl 20), 1 shl 16).bufferedReader().useLines { lines ->
                val rows = lines.iterator()
                val header = rows.next().split('\t')
                kept.writeText(read(rows) { column -> header.indexOf(column).takeIf { it >= 0 } ?: header.indexOf("${column}_en") })
            }
        }
        return kept.readLines()
    }

    val products: List<Product> = Source.entries.flatMap { source ->
        val rows = digest(source, "poland", emptyList()) { rows, column ->
            val countries = column("countries_tags")
            val wanted = listOf("product_name", "brands", "categories_tags").map(column)
            rows.asSequence().filter { "en:poland" in it }.map { it.split('\t') }.filter { "en:poland" in it.getOrElse(countries) { "" } }
                .joinToString("") { cells -> wanted.joinToString("\t", postfix = "\n") { cells[it] } }
        }
        rows.map { it.split('\t') }.map { (name, brands, tags) ->
            Product(name.trim(), brands.split(',').map(String::trim).filter { it.isNotEmpty() }, category(tags.split(',').filter { it.isNotBlank() }, source) ?: source.fallback)
        }
    }

    /** The brands that are sold in Poland. */
    val polishBrands: Set<String> = products.flatMap { it.brands }.map { tokenize(it).key() }.toSet() - ""

    /** What brands make anywhere in the world. A "?" marks what is only assumed because of the database it is in. */
    val brands: Map<String, Range> = Source.entries.flatMap { source ->
        val lines = digest(source, "brands", listOf(mapping)) { rows, column -> readBrands(source, rows, column) }
        lines.map { line ->
            val (brand, range) = line.split('\t')
            brand to range.split(',').map { it.split('=') }.associate { (category, count) -> category to count.toInt() }
        }
    }.groupBy({ it.first }, { it.second }).mapValues { (_, ranges) -> ranges.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() } }

    private fun readBrands(source: Source, rows: Iterator<String>, column: (String) -> Int): String {
        val ranges = HashMap<String, HashMap<String, Int>>()
        val countries = HashMap<String, HashSet<String>>()
        val (brandColumn, tagColumn, countryColumn) = listOf("brands", "categories_tags", "countries_tags").map(column)
        for (row in rows) {
            val cells = row.split('\t', limit = countryColumn + 2)
            if (cells.size <= countryColumn || cells[brandColumn].isBlank()) continue
            val brands = cells[brandColumn].split(',').map { tokenize(it).key() }.filter { it.isNotEmpty() && (source != Source.FOOD || it in polishBrands) }.distinct()
            if (brands.isEmpty()) continue
            val tags = cells[tagColumn].split(',').filter { it.isNotBlank() && it !in meaningless }
            val category = category(tags, source) ?: if (source == Source.PRODUCTS && tags.isNotEmpty()) NOWHERE else source.fallback?.let { "$it?" } ?: continue
            for (brand in brands) {
                ranges.getOrPut(brand, ::HashMap).merge(category, 1, Int::plus)
                countries.getOrPut(brand, ::HashSet) += cells[countryColumn].split(',')
            }
        }
        // The smaller databases rarely know what is sold in Poland. What is sold in several countries probably is.
        return ranges.filterKeys { brand -> brand in polishBrands || countries.getValue(brand).let { "en:poland" in it || it.size >= 4 } }.toSortedMap().entries
            .joinToString("") { (brand, range) -> "$brand\t" + range.toSortedMap().entries.joinToString(",", postfix = "\n") { "${it.key}=${it.value}" } }
    }

    /** The Polish and English words for every category, such as "orecchiette". */
    val terms: List<Example> = Source.entries.flatMap { source ->
        taxonomies.getValue(source).all.flatMap { node ->
            val category = category(listOf(node.id), source)?.takeIf { it !in withoutTerms } ?: return@flatMap emptyList()
            listOf("pl", "en").flatMap { node.names[it].orEmpty() }.map { Example(it, category) }
        }
    }.filter { it.tokens.size in 1..3 && it.text.none(Char::isDigit) }.distinctBy { it.tokens.key() }
}

/** Stands in for the products of a brand: a few examples in the same proportions. */
private fun sample(brand: String, range: Range): List<Example> {
    val certain = range.filterKeys { it != NOWHERE && !it.endsWith("?") }
    val counts = if (certain.values.sum() >= 2) certain.entries.map { it.toPair() } else (range - NOWHERE).map { (category, count) -> category.removeSuffix("?") to count }
    val total = counts.sumOf { it.second }
    if (total == 0 || range.getOrDefault(NOWHERE, 0) > total) return emptyList()
    val size = minOf(total, (3 * log2(total + 1.0)).toInt())
    return counts.sortedByDescending { it.second }
        .flatMap { (category, count) -> List((count.toDouble() * size / total).roundToInt()) { category } }
        .take(size).map { Example(brand, it, 0.5) }
}

private fun Map<String, Range>.without(products: List<Product>): Map<String, Range> {
    val left = mapValues { it.value.toMutableMap() }
    for (product in products) for (brand in product.brands.map { tokenize(it).key() }.distinct()) {
        val range = left[brand] ?: continue
        val category = listOf(product.category, "${product.category}?").find { it in range } ?: continue
        range.computeIfPresent(category!!) { _, count -> (count - 1).takeIf { it > 0 } }
    }
    return left
}

private fun List<Product>.names(): List<Example> =
    filter { it.category != null }.groupBy { tokenize(ItemText.parse(it.name).name).key() }.filterKeys { it.isNotEmpty() }
        .map { (_, same) -> Example(same.first().name, same.groupingBy { it.category!! }.eachCount().maxBy { it.value }.key) }

private fun List<Product>.namesWithBrand(weight: Double = 1.0): List<Example> =
    filter { it.category != null && it.brands.isNotEmpty() && fold(it.brands.first()) !in fold(it.name) }
        .map { Example("${it.name} ${it.brands.first()}", it.category!!, weight) }.distinctBy { it.tokens.key() }

private fun List<Product>.brandsAlone(weight: Double = 1.0): List<Example> =
    filter { it.category != null }.flatMap { product -> product.brands.map { Example(it, product.category!!, weight) } }.filter { it.tokens.isNotEmpty() }

private fun report(title: String, examples: List<Example>, matcher: ItemMatcher, judge: Judge) {
    val clear = examples.filter { it.category !in Judge.VAGUE }
    val found = clear.map { it.recognise(matcher) to it.category }
    val right = found.sumOf { (found, really) -> judge.rightShelf(found, really) }
    val unknown = found.count { it.first == null }.toDouble()
    fun percent(count: Double) = "%5.1f %%".format(100 * count / clear.size)
    println("%-24s %5d  right shelf %s  wrong shelf %s  not recognised %s".format(title, clear.size, percent(right), percent(clear.size - right - unknown), percent(unknown)))
}

fun main(args: Array<String>) {
    val exports = Exports(File(args.single()))
    val products = exports.products
    println("${products.size} products, ${products.count { it.category != null }} of them with a category, and ${exports.brands.size} brands")
    val judge = Judge(File("app/src/main/assets/stores").listFiles()!!.sorted().map { (StoreFile.read(it.readText()) as StoreImport.Accepted).store })
    val brandsByHand = File(SETTINGS, "brands.txt").readAssignments().flatMap { (category, names) -> names.map { Example(it, category) } }

    fun learn(products: List<Product>, brands: Map<String, Range>): NameLearner {
        val examples = products.names() + products.namesWithBrand(0.5) + products.brandsAlone(0.5) + brands.flatMap { (brand, range) -> sample(brand, range) }
        return NameLearner(judge, examples, exports.polishBrands + brands.keys).apply {
            learnBrands(brandsByHand)
            learnTerms(exports.terms)
            learnFromExamples(enough = 1.6)
        }
    }

    // One in five is kept aside, to see how well this works for products that nothing was learned from.
    val (aside, used) = products.partition { fold(it.name).hashCode().absoluteValue % 5 == 0 }
    val tests = listOf("name" to aside.names(), "name and brand" to aside.namesWithBrand(), "brand" to aside.brandsAlone())
    for ((title, test) in tests) report("Catalogue only: $title", test, ItemMatcher(emptyMap(), emptyList()), judge)
    val tried = learn(used, exports.brands.without(aside)).matcher
    for ((title, test) in tests) report("With names: $title", test, tried, judge)

    val learned = learn(products, exports.brands).learned
    File(TARGET).writeText(
        """
        # Names of products and brands, and the category of the app that each one belongs in.
        #
        # Made from Open Food Facts (https://world.openfoodfacts.org) and its sister projects Open Beauty Facts,
        # Open Pet Food Facts and Open Products Facts. docs/open-food-facts.md says how. Do not edit this file by hand.
        #
        # This list is made available under the Open Database License: https://opendatacommons.org/licenses/odbl/1.0/
        # Any rights in individual contents of the database are licensed under the Database Contents License:
        # https://opendatacommons.org/licenses/dbcl/1.0/
        """.trimIndent() + "\n\n" + ProductNames.write(learned),
    )
    println("Wrote ${learned.size} names to $TARGET")
}
