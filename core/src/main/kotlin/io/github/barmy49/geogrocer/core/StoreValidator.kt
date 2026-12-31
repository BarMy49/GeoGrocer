package io.github.barmy49.geogrocer.core

/** Turns a [StoreFile] into a [Store], or explains everything that is wrong with it. */
internal class StoreValidator(private val file: StoreFile) {
    private val errors = mutableListOf<String>()
    private val warnings = mutableListOf<String>()

    fun validate(earlierWarnings: List<String>): StoreImport {
        if (file.format != StoreFile.FORMAT) {
            return StoreImport.Rejected(listOf("This is not a store file: it needs \"format\": \"${StoreFile.FORMAT}\"."))
        }
        if ((file.version ?: 1) > StoreFile.VERSION) {
            return StoreImport.Rejected(listOf("This store file was made for a newer version of GeoGrocer. Update the app to import it."))
        }
        if (file.name.isNullOrBlank()) errors += "The store has no \"name\"."
        if (file.metresPerCell != null && !(file.metresPerCell > 0 && file.metresPerCell <= 100)) errors += "\"metresPerCell\" has to be between 0 and 100."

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
        if (file.sections.isEmpty()) errors += "The store has no \"sections\"."
        val seen = mutableSetOf<String>()
        return file.sections.mapIndexedNotNull { index, entry ->
            val id = entry.id?.takeIf { it.isNotBlank() }
            val where = "Section ${index + 1}" + (entry.name ?: id)?.let { " ($it)" }.orEmpty()
            when {
                id == null -> errors += "$where has no \"id\"."
                !seen.add(id) -> errors += "$where repeats the id \"$id\"."
                file.map != null && id in RESERVED -> errors += "$where uses \"$id\", which means something else on the map."
                file.map != null && id.codePointCount(0, id.length) != 1 -> errors += "$where needs a one-character id, because that character draws it on the map."
            }
            for (category in entry.stocks.filter { Catalog[it] == null }) {
                warnings += "$where stocks \"$category\", which is not a known category." + suggestion(category)
            }
            id?.let { Section(it, entry.name?.trim()?.ifEmpty { null } ?: it, entry.aisle?.trim()?.ifEmpty { null }, entry.stocks.filter { c -> Catalog[c] != null }) }
        }
    }

    private fun suggestion(category: String): String {
        val wanted = category.lowercase().replace(Regex("[ _]"), "-")
        val closest = Catalog.categories.minBy { typoDistance(wanted, it.id, 3) }.id
        return if (typoDistance(wanted, closest, 3) <= 3) " Did you mean \"$closest\"?" else ""
    }

    private fun checkMap(rows: List<String>, sections: List<Section>): FloorPlan? {
        val symbols = rows.map { row -> row.codePoints().toArray().map { String(Character.toChars(it)) } }
        val width = symbols.maxOfOrNull { it.size } ?: 0
        if (width == 0) {
            errors += "The \"map\" is empty. Draw it, or leave it out."
            return null
        }
        if (width.toLong() * rows.size > MAX_CELLS) {
            errors += "The map has ${width.toLong() * rows.size} characters. The most is $MAX_CELLS, so let each one stand for a larger square."
            return null
        }
        val ids = sections.map { it.id }.toSet()
        val unknown = linkedMapOf<String, String>()
        val cells = Array(width * rows.size) { i ->
            val (y, x) = i / width to i % width
            when (val symbol = symbols[y].getOrElse(x) { " " }) {
                FLOOR -> FloorPlan.Cell.Floor
                WALL, " " -> FloorPlan.Cell.Wall
                ENTRANCE -> FloorPlan.Cell.Entrance
                CHECKOUT -> FloorPlan.Cell.Checkout
                in ids -> FloorPlan.Cell.Shelf(symbol)
                else -> FloorPlan.Cell.Wall.also { unknown.getOrPut(symbol) { "row ${y + 1}, column ${x + 1}" } }
            }
        }
        unknown.forEach { (symbol, where) -> errors += "The map uses \"$symbol\" ($where), but no section has that id." }

        val floor = FloorPlan(width, rows.size, file.metresPerCell, cells)
        if (floor.entrances.isEmpty()) errors += "The map has no entrance. Mark it with \"$ENTRANCE\"."
        if (floor.checkouts.isEmpty()) errors += "The map has no checkout. Mark it with \"$CHECKOUT\"."
        if (errors.isNotEmpty()) return null

        if (floor.entrances.any { from -> floor.checkouts.none { floor.distances(from)[it] != FloorPlan.UNREACHABLE } }) {
            errors += "There is no way to walk from the entrance to a checkout."
            return null
        }
        for (section in sections) {
            val points = floor.standingPoints[section.id]
            val name = "\"${section.name}\" (${section.id})"
            if (points == null) errors += "$name is not on the map." else if (points.isEmpty()) errors += "$name cannot be reached from the entrance."
        }
        return floor
    }

    private fun checkProducts(sections: List<Section>): Map<String, String> {
        val ids = sections.map { it.id }.toSet()
        return file.products.filter { (product, sectionId) ->
            (sectionId in ids).also { if (!it) warnings += "The product \"$product\" points to section \"$sectionId\", which does not exist." }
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
