package io.github.barmy49.geogrocer.core

/** Sections in the order to visit them, and the [points] to stand at: start, one per section, checkout. */
data class Route(val sectionIds: List<String>, val points: List<Int>, val steps: Int)

/**
 * Finds the shortest walk from the start, past every wanted section, to the nearest checkout.
 *
 * Up to [exactLimit] sections the answer is the true optimum (Held-Karp dynamic programming).
 * Longer lists use cheapest insertion improved by moving and reversing stretches of the route.
 */
class RoutePlanner(private val floor: FloorPlan, private val exactLimit: Int = EXACT_LIMIT) {

    /**
     * @param start cells the walk may begin at
     * @param last sections to visit only after all others, for frozen food
     * @param previous an earlier order. It is kept when it is as short as any other, so that the list
     *   does not reshuffle under the shopper's thumb for no gain.
     */
    fun plan(sectionIds: Collection<String>, start: List<Int>, last: Set<String> = emptySet(), previous: List<String> = emptyList()): Route {
        val (later, first) = sectionIds.distinct().partition { it in last }
        val best = if (first.size + later.size <= exactLimit) exact(first, later, start) else approximate(first, later, start)
        val kept = previous.filter { it in first } + previous.filter { it in later }
        return if (kept.size == best.size && cost(kept, start) <= cost(best, start)) route(kept, start) else route(best, start)
    }

    /** The walk that visits [order] exactly as given, standing at the handiest side of every section. */
    fun route(order: List<String>, start: List<Int>): Route {
        val layers = listOf(start) + order.map(::points) + listOf(floor.checkouts)
        // came[i][j]: which point of layer i-1 leads most cheaply to point j of layer i.
        val came = mutableListOf<IntArray>()
        val total = cheapest(layers) { came += it }
        var at = total.indices.minBy { total[it] }
        val points = MutableList(layers.size) { 0 }
        for (i in layers.indices.reversed()) {
            points[i] = layers[i][at]
            if (i > 0) at = came[i - 1][at]
        }
        return Route(order, points, total.min())
    }

    private fun points(sectionId: String) = floor.standingPoints.getValue(sectionId)

    private fun cost(order: List<String>, start: List<Int>): Int =
        cheapest(listOf(start) + order.map(::points) + listOf(floor.checkouts)) {}.min()

    private inline fun cheapest(layers: List<List<Int>>, remember: (IntArray) -> Unit): IntArray {
        var total = IntArray(layers[0].size)
        for (i in 1 until layers.size) {
            val from = layers[i - 1]
            val to = layers[i]
            val next = IntArray(to.size) { FAR }
            val best = IntArray(to.size)
            for (a in from.indices) {
                val steps = floor.distances(from[a])
                for (b in to.indices) {
                    val through = total[a] + steps[to[b]].coerceAtMost(FAR)
                    if (through < next[b]) {
                        next[b] = through
                        best[b] = a
                    }
                }
            }
            remember(best)
            total = next
        }
        return total
    }

    private fun exact(first: List<String>, later: List<String>, start: List<Int>): List<String> {
        val sections = first + later
        if (sections.isEmpty()) return sections
        val firstMask = (1 shl first.size) - 1
        val points = sections.flatMapIndexed { section, id -> points(id).map { section to it } }
        val owner = IntArray(points.size) { points[it].first }
        val cell = IntArray(points.size) { points[it].second }
        val steps = Array(points.size) { a -> floor.distances(cell[a]).let { d -> IntArray(points.size) { d[cell[it]] } } }
        val full = (1 shl sections.size) - 1

        // best[mask * points + p]: fewest steps to have visited the sections in mask, standing at p.
        val best = IntArray((full + 1) * points.size) { FAR }
        val came = IntArray(best.size) { -1 }
        for (p in points.indices) {
            if (owner[p] < first.size || first.isEmpty()) best[(1 shl owner[p]) * points.size + p] = start.minOf { floor.distances(it)[cell[p]] }
        }
        for (mask in 1..full) for (p in points.indices) {
            val here = best[mask * points.size + p]
            if (here >= FAR) continue
            for (q in points.indices) {
                val bit = 1 shl owner[q]
                if (mask and bit != 0 || (owner[q] >= first.size && mask and firstMask != firstMask)) continue
                val slot = (mask or bit) * points.size + q
                if (here + steps[p][q] < best[slot]) {
                    best[slot] = here + steps[p][q]
                    came[slot] = p
                }
            }
        }
        var p = points.indices.minBy { best[full * points.size + it] + toCheckout(cell[it]) }
        var mask = full
        val order = mutableListOf<String>()
        while (p >= 0) {
            order += sections[owner[p]]
            val before = came[mask * points.size + p]
            mask = mask xor (1 shl owner[p])
            p = before
        }
        return order.asReversed()
    }

    private fun toCheckout(cell: Int) = floor.distances(cell).let { steps -> floor.checkouts.minOf { steps[it] } }

    private fun approximate(first: List<String>, later: List<String>, start: List<Int>): List<String> {
        fun insertAll(ids: List<String>, before: List<String>): List<String> {
            val left = ids.toMutableList()
            var order = before
            while (left.isNotEmpty()) {
                val (id, longer) = left.flatMap { id -> (before.size..order.size).map { id to order.take(it) + id + order.drop(it) } }
                    .minBy { cost(it.second, start) }
                left -= id
                order = longer
            }
            return order
        }

        var order = insertAll(later, insertAll(first, emptyList()))
        var length = cost(order, start)
        while (true) {
            val better = neighbours(order, first.size).map { it to cost(it, start) }.minByOrNull { it.second } ?: break
            if (better.second >= length) break
            order = better.first
            length = better.second
        }
        return order
    }

    /** Every order one step away: a stretch reversed in place, or up to three stops moved elsewhere. */
    private fun neighbours(order: List<String>, border: Int): Sequence<List<String>> = sequence {
        for (part in listOf(0 until border, border until order.size)) {
            for (i in part) for (j in i + 1..part.last) {
                yield(order.take(i) + order.subList(i, j + 1).asReversed() + order.drop(j + 1))
            }
            for (size in 1..3) for (i in part) {
                if (i + size - 1 > part.last) continue
                val moved = order.subList(i, i + size)
                val rest = order.take(i) + order.drop(i + size)
                for (target in part.first..part.last - size + 1) {
                    if (target == i) continue
                    yield(rest.take(target) + moved + rest.drop(target))
                    if (size > 1) yield(rest.take(target) + moved.asReversed() + rest.drop(target))
                }
            }
        }
    }

    private companion object {
        const val EXACT_LIMIT = 12
        const val FAR = Int.MAX_VALUE / 4
    }
}
