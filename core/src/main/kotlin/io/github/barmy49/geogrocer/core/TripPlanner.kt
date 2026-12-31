package io.github.barmy49.geogrocer.core

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** One line of the shopping list. [tickedAt] is when it went into the basket, in epoch milliseconds. */
@Serializable
data class ShoppingItem(val id: Long, val text: String, val tickedAt: Long? = null) {
    val ticked: Boolean get() = tickedAt != null
}

data class Stop(val number: Int, val section: Section, val items: List<ShoppingItem>)

/** An item with no known place in this store. [category] is set when it was at least recognised. */
data class Unplaced(val item: ShoppingItem, val category: Category?)

/** The shopping list, laid out for one store. */
data class Trip(
    val unplaced: List<Unplaced>,
    val stops: List<Stop>,
    val basket: List<ShoppingItem>,
    /** Floor cells walked, from the shopper to the checkout. Empty when the store has no map. */
    val path: List<Int>,
    val metres: Int?,
    /** What the same shop would take in the order the items were written down. */
    val metresAsWritten: Int?,
    /** Whether there is frozen food still to collect. */
    val hasFrozen: Boolean,
    /** The cell where each section visited so far, or still to come, is collected from. */
    val standing: Map<String, Int>,
)

/** Sorts shopping lists for one store. */
class TripPlanner(val store: Store, corrections: Map<String, String> = emptyMap()) {
    private val matcher = ItemMatcher(store.file.products + corrections.filterValues { store.section(it) != null })
    private val routes = store.floor?.let(::RoutePlanner)

    fun sectionFor(text: String): Section? = matcher.match(text)?.let(::sectionOf)

    private fun sectionOf(match: Match): Section? =
        match.sectionId?.let(store::section) ?: match.categoryId?.let(store::sectionStocking)

    /**
     * @param previous the trip shown until now. With it, the list only reshuffles when that shortens the walk.
     */
    fun plan(items: List<ShoppingItem>, frozenLast: Boolean, now: Long, previous: Trip? = null): Trip {
        val matches = items.associate { it.id to matcher.match(it.text) }
        val sections = items.associate { it.id to matches[it.id]?.let(::sectionOf) }
        fun sectionId(item: ShoppingItem) = sections[item.id]?.id

        val open = items.filter { !it.ticked }
        val wanted = open.mapNotNull(::sectionId).distinct()
        fun isFrozen(item: ShoppingItem) = matches[item.id]?.categoryId?.let(Catalog::isFrozen) ?: false
        val frozen = if (frozenLast) wanted.filter { id -> open.all { sectionId(it) != id || isFrozen(it) } }.toSet() else emptySet()

        val here = items.filter { it.tickedAt != null && now - it.tickedAt in 0..TRIP_MILLIS && sectionId(it) != null }.maxByOrNull { it.tickedAt!! }?.let(::sectionId)
        val start = store.floor?.let { floor ->
            if (here == null) floor.entrances else previous?.standing?.get(here)?.let(::listOf) ?: floor.standingPoints.getValue(here)
        }.orEmpty()
        val route = routes?.takeIf { wanted.isNotEmpty() }?.plan(wanted, start, frozen, previous?.stops.orEmpty().map { it.section.id })
        val order = route?.sectionIds ?: store.sections.map { it.id }.filter { it in wanted }.sortedBy { it in frozen }

        val stops = order.mapIndexed { index, id ->
            val section = store.section(id)!!
            // Along a section, follow the order its file lists what it stocks.
            val inSection = items.filter { sectionId(it) == id }.sortedBy { item ->
                val lineage = matches[item.id]?.categoryId?.let(Catalog::lineage).orEmpty()
                section.stocks.indexOfFirst { it in lineage }.let { if (it < 0) Int.MAX_VALUE else it }
            }
            Stop(index + 1, section, inSection)
        }
        return Trip(
            unplaced = open.filter { sectionId(it) == null }.map { Unplaced(it, matches[it.id]?.categoryId?.let(Catalog::get)) },
            stops = stops,
            basket = items.filter { it.ticked && sectionId(it) !in order }.sortedByDescending { it.tickedAt },
            path = store.floor?.let { floor -> route?.points?.zipWithNext(floor::walk)?.flatten() }.orEmpty(),
            metres = route?.let(::metres),
            metresAsWritten = route?.let { metres(routes.route(wanted, start)) },
            hasFrozen = open.any(::isFrozen),
            standing = previous?.standing.orEmpty() + route?.let { it.sectionIds.zip(it.points.drop(1)) }.orEmpty(),
        )
    }

    private fun metres(route: Route): Int? = store.floor?.metresPerCell?.let { (route.steps * it).roundToInt() }

    /** The walk from the entrance past these sections, in exactly this order, to the checkout. Null when the store has no map to scale. */
    fun metres(sectionIds: List<String>): Int? = store.floor?.let { floor -> routes?.route(sectionIds, floor.entrances)?.let(::metres) }

    private companion object {
        /** After this long, a ticked item says nothing about where the shopper is now. */
        const val TRIP_MILLIS = 3 * 60 * 60 * 1000L
    }
}
