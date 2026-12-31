package io.github.barmy49.geogrocer.core

/**
 * The shop floor as a grid. Cells are numbered row by row, so cell = y * width + x.
 *
 * Shelves and walls block the way. You collect from a shelf by standing on the floor beside it.
 */
class FloorPlan internal constructor(
    val width: Int,
    val height: Int,
    val metresPerCell: Double?,
    private val cells: Array<Cell>,
) {
    sealed interface Cell {
        data object Floor : Cell
        data object Wall : Cell
        data object Entrance : Cell
        data object Checkout : Cell
        data class Shelf(val sectionId: String) : Cell
    }

    operator fun get(x: Int, y: Int): Cell = if (x in 0 until width && y in 0 until height) cells[y * width + x] else Cell.Wall
    operator fun get(cell: Int): Cell = cells[cell]
    fun x(cell: Int) = cell % width
    fun y(cell: Int) = cell / width

    val entrances: List<Int> = cells.indices.filter { cells[it] == Cell.Entrance }
    val checkouts: List<Int> = cells.indices.filter { cells[it] == Cell.Checkout }

    private val distancesFrom = HashMap<Int, IntArray>()

    /** Steps from [origin] to every cell, or [UNREACHABLE]. A checkout can be reached but not walked through. */
    fun distances(origin: Int): IntArray = synchronized(distancesFrom) {
        distancesFrom.getOrPut(origin) {
            val steps = IntArray(cells.size) { UNREACHABLE }
            val queue = IntArray(cells.size)
            var tail = 0
            steps[origin] = 0
            queue[tail++] = origin
            var head = 0
            while (head < tail) {
                val cell = queue[head++]
                if (cells[cell] == Cell.Checkout && cell != origin) continue
                forEachNeighbour(cell) { next ->
                    if (steps[next] == UNREACHABLE && walkable(next)) {
                        steps[next] = steps[cell] + 1
                        queue[tail++] = next
                    }
                }
            }
            steps
        }
    }

    /** The cells walked from [from] to [to], both included, turning as little as a shortest path allows. */
    fun walk(from: Int, to: Int): List<Int> {
        val steps = distances(from)
        if (steps[to] == UNREACHABLE) return emptyList()
        val path = mutableListOf(to)
        var direction = 0
        while (path.last() != from) {
            val here = path.last()
            val closer = buildList { forEachNeighbour(here) { if (steps[it] == steps[here] - 1 && (it == from || cells[it] != Cell.Checkout)) add(it) } }
            val next = closer.find { it - here == direction } ?: closer.first()
            direction = next - here
            path += next
        }
        return path.asReversed()
    }

    /**
     * Where to stand for each section. Every separate block of shelf offers the floor cells beside
     * its middle, one for each side it can be reached from, and the route uses whichever is handiest.
     */
    val standingPoints: Map<String, List<Int>> by lazy {
        val reachable = entrances.map(::distances)
        blocks().groupBy({ it.first }, { it.second }).mapValues { (_, blocks) ->
            blocks.flatMap { block -> middleOfEachSide(block) { cell -> reachable.any { it[cell] != UNREACHABLE } } }.distinct()
        }
    }

    /** Connected groups of cells that belong to the same section. */
    fun blocks(): List<Pair<String, List<Int>>> {
        val seen = BooleanArray(cells.size)
        return cells.indices.mapNotNull { start ->
            val shelf = cells[start] as? Cell.Shelf ?: return@mapNotNull null
            if (seen[start]) return@mapNotNull null
            seen[start] = true
            val block = mutableListOf(start)
            var next = 0
            while (next < block.size) {
                forEachNeighbour(block[next++]) {
                    if (!seen[it] && cells[it] == shelf) {
                        seen[it] = true
                        block += it
                    }
                }
            }
            shelf.sectionId to block
        }
    }

    private fun middleOfEachSide(block: List<Int>, reachable: (Int) -> Boolean): List<Int> {
        val centreX = block.map(::x).average()
        val centreY = block.map(::y).average()
        fun offCentre(cell: Int) = (x(cell) - centreX).let { it * it } + (y(cell) - centreY).let { it * it }

        val sides = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).mapNotNull { (dx, dy) ->
            block.mapNotNull { cell ->
                val inside = x(cell) + dx in 0 until width && y(cell) + dy in 0 until height
                (cell + dy * width + dx).takeIf { inside && cells[it] != Cell.Checkout && walkable(it) && reachable(it) }
            }.minByOrNull(::offCentre)
        }
        // The short end of a long shelf is much further from its middle than the long sides are. Leave it out.
        val nearest = sides.minOfOrNull(::offCentre) ?: return emptyList()
        return sides.filter { offCentre(it) <= nearest * 2 + 1 }
    }

    private fun walkable(cell: Int) = cells[cell].let { it != Cell.Wall && it !is Cell.Shelf }

    private inline fun forEachNeighbour(cell: Int, action: (Int) -> Unit) {
        val x = x(cell)
        if (cell >= width) action(cell - width)
        if (x > 0) action(cell - 1)
        if (x < width - 1) action(cell + 1)
        if (cell < cells.size - width) action(cell + width)
    }

    companion object {
        const val UNREACHABLE = Int.MAX_VALUE
    }
}
