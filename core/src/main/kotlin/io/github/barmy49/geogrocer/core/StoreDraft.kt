package io.github.barmy49.geogrocer.core

import io.github.barmy49.geogrocer.core.PlanDrawing.Companion.FLOOR
import io.github.barmy49.geogrocer.core.StoreFile.SectionEntry
import io.github.barmy49.geogrocer.core.StoreProblem.Kind
import kotlinx.serialization.Serializable

/**
 * A store while someone is making or changing it. Unlike a [Store] it can still have things missing.
 *
 * [replaces] is the id of the store that is being changed, or null for a new one.
 */
@Serializable
data class StoreDraft(val file: StoreFile = StoreFile(StoreFile.FORMAT, StoreFile.VERSION), val replaces: String? = null) {
    val sections: List<SectionEntry> get() = file.sections
    val plan: PlanDrawing? get() = file.map?.let(PlanDrawing::of)

    fun section(id: String): SectionEntry? = sections.find { it.id == id }

    /** The products that the store keeps in this section whatever their category says. */
    fun productsIn(id: String): List<String> = file.products.filterValues { it == id }.keys.toList()

    /** A new section at the end, stocked with what its name suggests. [language] is the one the app is shown in. */
    fun add(name: String, language: String): StoreDraft = put(named(SectionEntry(freeId(name)), name.trim(), language))

    /**
     * Gives a section a name. What it stocks follows the name, unless someone already chose something else.
     * The new name holds for every language, because a translation of the old one would be wrong.
     */
    fun named(section: SectionEntry, name: String, language: String): SectionEntry {
        val follows = section.stocks.toSet() == suggestions(section.name.orEmpty(), section.id).toSet()
        return section.copy(
            name = name,
            names = SectionNames.translations(name, language),
            stocks = if (follows) suggestions(name, section.id) else section.stocks,
        )
    }

    /** What a section with this name probably stocks, without what other sections are there for. */
    fun suggestions(name: String, id: String?): List<String> {
        val stocks = SectionNames.stocks(name)
        val elsewhere = sections.filter { it.id != id }.flatMap { it.stocks }.toSet()
        return stocks.filter { it !in elsewhere }.ifEmpty { stocks }
    }

    /**
     * Adds a section or puts in a new version of it. What it stocks now moves out of the other sections,
     * unless that would leave one of them with nothing: "Beers" takes the beer from "Alcohol".
     */
    fun put(section: SectionEntry, products: List<String> = productsIn(section.id.orEmpty())): StoreDraft {
        val id = section.id.orEmpty()
        val new = section.stocks - section(id)?.stocks.orEmpty().toSet()
        val others = sections.map { if (it.id == id) section else it.copy(stocks = (it.stocks - new.toSet()).ifEmpty { it.stocks }) }
        return copy(
            file = file.copy(
                sections = if (section(id) == null) others + section else others,
                products = file.products.filterValues { it != id } + products.associateWith { id },
            ),
        )
    }

    fun remove(id: String): StoreDraft = copy(
        file = file.copy(
            sections = sections.filter { it.id != id },
            products = file.products.filterValues { it != id },
            map = plan?.replace(id, FLOOR)?.rows,
        ),
    )

    fun move(from: Int, to: Int): StoreDraft = copy(file = file.copy(sections = sections.toMutableList().apply { add(to, removeAt(from)) }))

    /** The other sections that stock the same category. Items go to the first of them all. */
    fun alsoStocking(categoryId: String, id: String?): List<SectionEntry> = sections.filter { it.id != id && categoryId in it.stocks }

    /**
     * What a section that stocks this really has, with groups such as drinks spelled out. Parts of a group
     * that have a section of their own are not in there: no coffee among the drinks if there is a coffee aisle.
     */
    fun contents(stocks: List<String>, id: String?): List<Category> {
        val elsewhere = sections.filter { it.id != id }.flatMap { it.stocks }.toSet()
        return stocks.mapNotNull(Catalog::get).flatMap { category ->
            val parts = Catalog.children(category.id)
            if (parts.size < 2) listOf(category) else parts.filter { it.id !in elsewhere }.ifEmpty { listOf(category) }
        }
    }

    /** What a shopper could ask for and not find here. */
    fun missing(): List<Category> = missingFrom(sections.map { it.stocks })

    fun withPlan(plan: PlanDrawing?): StoreDraft = copy(file = file.copy(map = plan?.rows, metresPerCell = file.metresPerCell.takeIf { plan != null }))

    /** Draws a first plan with every section on it. */
    fun sketched(): StoreDraft = withShortIds().run { withPlan(PlanDrawing.sketch(sections)) }

    /** On a map every section is one character. Files without a map can have longer ids. */
    private fun withShortIds(): StoreDraft = sections.fold(this) { draft, section ->
        val id = section.id.orEmpty()
        if (id.codePointCount(0, id.length) == 1 && id !in PlanDrawing.RESERVED) return@fold draft
        val short = draft.freeId(section.name ?: id)
        draft.copy(
            file = draft.file.copy(
                sections = draft.sections.map { if (it.id == id) it.copy(id = short) else it },
                products = draft.file.products.mapValues { if (it.value == id) short else it.value },
            ),
        )
    }

    private fun freeId(name: String): String {
        val used = sections.map { it.id }.toSet() + PlanDrawing.RESERVED
        val letters = fold(name).filter { it in 'a'..'z' }
        // The first letter if possible, which makes the map in the file easier to read.
        val wanted = letters.take(1).uppercase() + letters.take(1) + letters.uppercase()
        val others = ('A'..'Z') + ('a'..'z') + ('0'..'9') + ('À'..'ſ').filter { it.isLetter() } + ('Ѐ'..'ӿ').filter { it.isLetter() }
        return (wanted.toList() + others).map(Char::toString).first { it !in used }
    }

    /** What is left to do before the store can be used. */
    fun problems(): List<StoreProblem> {
        // The name has nothing to do with the plan, so problems with both are found at once.
        val rest = file.copy(name = "-").check() as? StoreImport.Rejected
        return listOfNotNull(StoreProblem(Kind.NO_NAME).takeIf { file.name.isNullOrBlank() }) + rest?.errors.orEmpty()
    }

    /** The finished store, or null while there are [problems]. A new one gets an id that none of [taken] has. */
    fun finish(taken: Set<String>): Store? {
        val store = (file.copy(id = replaces).check() as? StoreImport.Accepted)?.store ?: return null
        if (replaces != null || store.id !in taken) return store
        val id = generateSequence(2) { it + 1 }.map { "${store.id}-$it" }.first { it !in taken }
        return (file.copy(id = id).check() as StoreImport.Accepted).store
    }

    companion object {
        /** To change a store that is already there, with the [corrections] the shopper made while using it. */
        fun of(file: StoreFile, corrections: Map<String, String>): StoreDraft =
            StoreDraft(file.copy(products = file.products + corrections), file.id)
    }
}
