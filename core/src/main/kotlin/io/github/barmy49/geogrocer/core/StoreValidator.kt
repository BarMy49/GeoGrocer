package io.github.barmy49.geogrocer.core

import io.github.barmy49.geogrocer.core.StoreProblem.Kind

/** Turns a [StoreFile] into a [Store], or explains everything that is wrong with it. */
internal class StoreValidator(private val file: StoreFile) {
    private val errors = mutableListOf<StoreProblem>()
    private val warnings = mutableListOf<StoreProblem>()

    fun validate(earlierWarnings: List<StoreProblem>): StoreImport {
        if (file.format != StoreFile.FORMAT) {
            return StoreImport.Rejected(listOf(StoreProblem(Kind.NOT_A_STORE, StoreFile.FORMAT)))
        }
        if ((file.version ?: 1) > StoreFile.VERSION) {
            return StoreImport.Rejected(listOf(StoreProblem(Kind.NEWER_VERSION)))
        }
        if (file.name.isNullOrBlank()) errors += StoreProblem(Kind.NO_NAME)
        if (file.metresPerCell != null && !(file.metresPerCell > 0 && file.metresPerCell <= 100)) errors += StoreProblem(Kind.BAD_SCALE)

        val sections = checkSections()
        val floor = file.map?.let { checkMap(it, sections) }
        val products = checkProducts(sections)
        if (errors.isNotEmpty()) return StoreImport.Rejected(errors)

        val name = file.name!!.trim()
        val id = file.id?.takeIf { it.isNotBlank() } ?: fold(name).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { name }
        val checked = file.copy(version = StoreFile.VERSION, id = id, name = name, products = products)
        return StoreImport.Accepted(Store(id, sections, floor, checked), earlierWarnings + warnings)
    }

    private fun checkSections(): List<Section> {
        if (file.sections.isEmpty()) errors += StoreProblem(Kind.NO_SECTIONS)
        val seen = mutableSetOf<String>()
        return file.sections.mapIndexedNotNull { index, entry ->
            val id = entry.id?.takeIf { it.isNotBlank() }
            val where = "${index + 1}" + (entry.name ?: id)?.let { " ($it)" }.orEmpty()
            when {
                id == null -> errors += StoreProblem(Kind.SECTION_WITHOUT_ID, where)
                !seen.add(id) -> errors += StoreProblem(Kind.SECTION_ID_REPEATED, where, id)
                file.map != null && id in RESERVED -> errors += StoreProblem(Kind.SECTION_ID_RESERVED, where, id)
                file.map != null && id.codePointCount(0, id.length) != 1 -> errors += StoreProblem(Kind.SECTION_ID_TOO_LONG, where)
            }
            for (category in entry.stocks.filter { Catalog[it] == null }) {
                val suggestion = suggestion(category)
                warnings += if (suggestion == null) StoreProblem(Kind.UNKNOWN_CATEGORY, where, category) else StoreProblem(Kind.MISSPELT_CATEGORY, where, category, suggestion)
            }
            id?.let {
                Section(
                    id = it,
                    name = entry.name?.trim()?.ifEmpty { null } ?: it,
                    aisle = entry.aisle?.trim()?.ifEmpty { null },
                    stocks = entry.stocks.filter { c -> Catalog[c] != null },
                    names = entry.names.mapValues { (_, name) -> name.trim() }.filterValues(String::isNotEmpty),
                )
            }
        }
    }

    private fun suggestion(category: String): String? {
        val wanted = category.lowercase().replace(Regex("[ _]"), "-")
        val closest = Catalog.categories.minBy { typoDistance(wanted, it.id, 3) }.id
        return closest.takeIf { typoDistance(wanted, it, 3) <= 3 }
    }

    private fun checkMap(rows: List<String>, sections: List<Section>): FloorPlan? {
        val symbols = rows.map { row -> row.codePoints().toArray().map { String(Character.toChars(it)) } }
        val width = symbols.maxOfOrNull { it.size } ?: 0
        if (width == 0) {
            errors += StoreProblem(Kind.MAP_EMPTY)
            return null
        }
        if (width.toLong() * rows.size > MAX_CELLS) {
            errors += StoreProblem(Kind.MAP_TOO_BIG, width.toLong() * rows.size, MAX_CELLS)
            return null
        }
        val ids = sections.map { it.id }.toSet()
        val unknown = linkedMapOf<String, StoreProblem>()
        val cells = Array(width * rows.size) { i ->
            val (y, x) = i / width to i % width
            when (val symbol = symbols[y].getOrElse(x) { " " }) {
                FLOOR -> FloorPlan.Cell.Floor
                WALL, " " -> FloorPlan.Cell.Wall
                ENTRANCE -> FloorPlan.Cell.Entrance
                CHECKOUT -> FloorPlan.Cell.Checkout
                in ids -> FloorPlan.Cell.Shelf(symbol)
                else -> FloorPlan.Cell.Wall.also { unknown.getOrPut(symbol) { StoreProblem(Kind.MAP_UNKNOWN_SYMBOL, symbol, y + 1, x + 1) } }
            }
        }
        errors += unknown.values

        val floor = FloorPlan(width, rows.size, file.metresPerCell, cells)
        if (floor.entrances.isEmpty()) errors += StoreProblem(Kind.MAP_WITHOUT_ENTRANCE, ENTRANCE)
        if (floor.checkouts.isEmpty()) errors += StoreProblem(Kind.MAP_WITHOUT_CHECKOUT, CHECKOUT)
        if (errors.isNotEmpty()) return null

        if (floor.entrances.any { from -> floor.checkouts.none { floor.distances(from)[it] != FloorPlan.UNREACHABLE } }) {
            errors += StoreProblem(Kind.NO_WAY_THROUGH)
            return null
        }
        for (section in sections) {
            val points = floor.standingPoints[section.id]
            if (points == null) {
                errors += StoreProblem(Kind.SECTION_NOT_ON_MAP, section.name, section.id)
            } else if (points.isEmpty()) {
                errors += StoreProblem(Kind.SECTION_UNREACHABLE, section.name, section.id)
            }
        }
        return floor
    }

    private fun checkProducts(sections: List<Section>): Map<String, String> {
        val ids = sections.map { it.id }.toSet()
        return file.products.filter { (product, sectionId) ->
            (sectionId in ids).also { if (!it) warnings += StoreProblem(Kind.UNKNOWN_PRODUCT_SECTION, product, sectionId) }
        }
    }

    private companion object {
        const val FLOOR = "."
        const val WALL = "#"
        const val ENTRANCE = "@"
        const val CHECKOUT = "$"
        const val MAX_CELLS = 20_000L
        val RESERVED = setOf(FLOOR, WALL, ENTRANCE, CHECKOUT, " ")
    }
}
