package io.github.barmy49.geogrocer.core

/** A checked store, ready to route through. [file] is what it was read from. */
class Store internal constructor(
    val id: String,
    val sections: List<Section>,
    /** Null when the file has no map. Sections are then visited in the order they are listed. */
    val floor: FloorPlan?,
    val file: StoreFile,
) {
    val name: String get() = file.name.orEmpty()

    fun section(id: String): Section? = sections.find { it.id == id }

    /**
     * Where a category is kept: the section naming it most precisely, otherwise a section that has
     * a part of it (generic "meat" goes to the beef counter if that is all there is).
     */
    fun sectionStocking(categoryId: String): Section? =
        Catalog.lineage(categoryId).firstNotNullOfOrNull { category -> sections.find { category in it.stocks } }
            ?: sections.find { section -> section.stocks.any { categoryId in Catalog.lineage(it) } }
}

data class Section(val id: String, val name: String, val aisle: String?, val stocks: List<String>, private val names: Map<String, String> = emptyMap()) {
    /** The name in a language such as "pl", if the store file has it. */
    fun nameIn(language: String): String = names[language] ?: name
}
