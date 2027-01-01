package io.github.barmy49.geogrocer.core

import java.io.File
import java.text.Normalizer

/** The category tree of Open Food Facts, from the text file it is maintained in. */
internal class Taxonomy(file: File) {
    class Node(val id: String, val parents: List<String>, val names: Map<String, List<String>>)

    private val nodes: Map<String, Node>
    private val aliases = mutableMapOf<String, String>()

    init {
        val parentLine = Regex("""<\s*(\w+):\s*(.+)""")
        val nameLine = Regex("""([a-z]{2}):\s*(.+)""")
        // Blocks are separated by empty lines. The first name in a block is what its tag is made of.
        val blocks = file.readText().split(Regex("""\n\s*\n""")).mapNotNull { block ->
            val names = block.lines().mapNotNull(nameLine::matchEntire)
                .associate { it.groupValues[1] to it.groupValues[2].replace("\\,", " ").split(',').map(String::trim) }
            val (language, words) = names.entries.firstOrNull() ?: return@mapNotNull null
            val parents = block.lines().mapNotNull(parentLine::matchEntire).map { tag(it.groupValues[1], it.groupValues[2]) }
            Node(tag(language, words.first()), parents, names)
        }
        for (node in blocks) for ((language, words) in node.names) for (word in words) aliases.putIfAbsent(tag(language, word), node.id)
        for (node in blocks) aliases[node.id] = node.id
        nodes = blocks.associate { it.id to Node(it.id, it.parents.map(::id), it.names) }
    }

    val all: Collection<Node> get() = nodes.values

    /** The main tag of a category that goes by several. */
    fun id(tag: String): String = aliases[tag] ?: tag
    fun parents(id: String): List<String> = nodes[id]?.parents.orEmpty()

    private val ancestorsOf = mutableMapOf<String, Set<String>>()
    fun ancestors(id: String): Set<String> = ancestorsOf.getOrPut(id) {
        val found = mutableSetOf<String>()
        var level = parents(id)
        while (level.isNotEmpty()) level = level.filter(found::add).flatMap(::parents)
        found
    }

    private fun tag(language: String, name: String): String {
        val lower = name.trim().lowercase()
        val plain = if (language in setOf("en", "fr", "es", "it", "nl", "pt")) Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Regex("""\p{Mn}"""), "") else lower
        return language + ":" + plain.replace(Regex("""[^\p{L}\p{N}]+"""), "-").trim('-')
    }
}

/** Lines up the categories of Open Food Facts with those of the app, as written down in categories.txt. */
internal class CategoryMap(file: File) {
    private val order: List<String>
    private val categoryOf: Map<String, String>

    init {
        val lines = file.readAssignments()
        order = lines.single { it.first == "order" }.second
        val pairs = lines.filter { it.first != "order" }.flatMap { (category, tags) -> tags.map { (if (':' in it) it else "en:$it") to category } }
        categoryOf = pairs.toMap()
        val twice = pairs.groupBy { it.first }.filter { it.value.size > 1 }.keys
        check(twice.isEmpty()) { "In two places: $twice" }
        val unknown = (categoryOf.values + order).filter { it != "-" && Catalog[it] == null }
        check(unknown.isEmpty()) { "Not a category of the app: $unknown" }
        val unordered = categoryOf.values.toSet() - "-" - order.toSet()
        check(unordered.isEmpty()) { "Not in the order: $unordered" }
    }

    private val known = mutableMapOf<Pair<Taxonomy, String>, Set<String>>()

    /** The categories of the nearest tags at or above [tag] that have one. */
    private fun nearest(tag: String, taxonomy: Taxonomy): Set<String> = known.getOrPut(taxonomy to tag) {
        val seen = mutableSetOf(tag)
        var level = listOf(tag)
        while (level.isNotEmpty()) {
            val found = level.mapNotNull(categoryOf::get)
            if (found.isNotEmpty()) return@getOrPut found.toSet() - "-"
            level = level.flatMap(taxonomy::parents).filter(seen::add)
        }
        emptySet()
    }

    /** The category of something with these [tags]. Tags that only repeat what is above another one do not count. */
    fun category(tags: List<String>, taxonomy: Taxonomy): String? {
        val ids = tags.map(taxonomy::id)
        val above = ids.flatMap(taxonomy::ancestors).toSet()
        val found = ids.filter { it !in above }.flatMap { nearest(it, taxonomy) }.toSet()
        return order.firstOrNull { it in found }
    }
}

/** Lines such as "milk: milks, buttermilks". */
internal fun File.readAssignments(): List<Pair<String, List<String>>> =
    readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line -> line.split(": ", limit = 2).let { (key, values) -> key to values.split(", ") } }
