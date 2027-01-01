package io.github.barmy49.geogrocer.core

/** The map of a store file while it is being drawn. Every cell is the symbol that stands for it in the file. */
class PlanDrawing private constructor(val width: Int, val height: Int, private val cells: List<String>) {
    operator fun get(x: Int, y: Int): String = cells[y * width + x]

    val rows: List<String> get() = cells.chunked(width) { it.joinToString("") }

    /** The ids of the sections that have a shelf here. */
    val sectionIds: Set<String> by lazy { cells.toSet() - RESERVED }

    private fun map(change: (x: Int, y: Int, symbol: String) -> String) =
        PlanDrawing(width, height, cells.mapIndexed { i, symbol -> change(i % width, i / width, symbol) })

    /** Fills the rectangle between two corners. */
    fun fill(x1: Int, y1: Int, x2: Int, y2: Int, symbol: String): PlanDrawing {
        val columns = minOf(x1, x2)..maxOf(x1, x2)
        val rows = minOf(y1, y2)..maxOf(y1, y2)
        return map { x, y, old -> if (x in columns && y in rows) symbol else old }
    }

    fun replace(old: String, new: String): PlanDrawing = map { _, _, symbol -> if (symbol == old) new else symbol }

    /** The cells of the shelf or door that includes this one, or nothing for floor and walls. */
    fun blockAt(x: Int, y: Int): Set<Int> {
        val symbol = this[x, y]
        if (symbol == FLOOR || symbol == WALL) return emptySet()
        val block = linkedSetOf(y * width + x)
        val queue = ArrayDeque(block)
        while (queue.isNotEmpty()) {
            val cell = queue.removeFirst()
            val (cx, cy) = cell % width to cell / width
            for ((nx, ny) in listOf(cx - 1 to cy, cx + 1 to cy, cx to cy - 1, cx to cy + 1)) {
                if (nx in 0 until width && ny in 0 until height && this[nx, ny] == symbol && block.add(ny * width + nx)) queue += ny * width + nx
            }
        }
        return block
    }

    /**
     * Drags the block at one cell to another cell. A shelf dropped on another shelf changes places with it.
     * Otherwise there has to be room: floor for a shelf, and floor or wall for a door. Null if there is not.
     */
    fun drag(fromX: Int, fromY: Int, toX: Int, toY: Int): PlanDrawing? {
        val block = blockAt(fromX, fromY).ifEmpty { return null }
        val symbol = this[fromX, fromY]
        val door = symbol in RESERVED
        val other = blockAt(toX, toY)
        if (!door && other.isNotEmpty() && other != block && this[toX, toY] !in RESERVED) {
            val theirs = this[toX, toY]
            return map { x, y, old -> if (y * width + x in block) theirs else if (y * width + x in other) symbol else old }
        }
        val moved = block.map { cell ->
            val x = cell % width + toX - fromX
            val y = cell / width + toY - fromY
            if (x !in 0 until width || y !in 0 until height) return null
            val there = this[x, y]
            if (y * width + x !in block && there != FLOOR && !(door && there == WALL)) return null
            y * width + x
        }.toSet()
        return map { x, y, old ->
            when (y * width + x) {
                in moved -> symbol
                in block -> if (x == 0 || y == 0 || x == width - 1 || y == height - 1) WALL else FLOOR
                else -> old
            }
        }
    }

    /** One more column, in the rightmost place where that only makes an aisle or a shelf wider. */
    fun wider(): PlanDrawing? = if ((width + 1) * height > MAX_CELLS) null else turned { it.taller() }

    /** One column less, where it is missed the least. Null when every column matters. */
    fun narrower(): PlanDrawing? = turned { it.shorter() }

    fun taller(): PlanDrawing? {
        if (width * (height + 1) > MAX_CELLS) return null
        val lines = lines()
        val row = spareRow() ?: lines.indices.maxBy { y -> lines[y].count { it == FLOOR } }
        return PlanDrawing(width, height + 1, (lines.take(row) + listOf(lines[row]) + lines.drop(row)).flatten())
    }

    fun shorter(): PlanDrawing? {
        val row = spareRow() ?: return null
        return PlanDrawing(width, height - 1, lines().filterIndexed { y, _ -> y != row }.flatten())
    }

    private fun lines() = cells.chunked(width)

    /** A row just like the one above it, so that one more or less of them keeps the shape. The emptiest one, as low as possible. */
    private fun spareRow(): Int? {
        val lines = lines()
        return (1 until height).filter { lines[it] == lines[it - 1] }.maxWithOrNull(compareBy({ y -> lines[y].count { it == FLOOR } }, { it }))
    }

    private fun turned(change: (PlanDrawing) -> PlanDrawing?): PlanDrawing? = change(transposed())?.transposed()
    private fun transposed() = PlanDrawing(height, width, List(cells.size) { this[it / height, it % height] })

    override fun equals(other: Any?) = other is PlanDrawing && width == other.width && cells == other.cells
    override fun hashCode() = cells.hashCode()

    companion object {
        const val FLOOR = "."
        const val WALL = "#"
        const val ENTRANCE = "@"
        const val CHECKOUT = "$"
        const val MAX_CELLS = 20_000

        /** Symbols that mean something else than a section. */
        val RESERVED = setOf(FLOOR, WALL, ENTRANCE, CHECKOUT, " ")

        /** Cuts the rows of a map into symbols. One can be more than one [Char]. */
        internal fun symbols(rows: List<String>): List<List<String>> = rows.map { row -> row.codePoints().toArray().map { String(Character.toChars(it)) } }

        fun of(rows: List<String>): PlanDrawing {
            val lines = symbols(rows)
            val width = lines.maxOfOrNull { it.size } ?: 0
            return PlanDrawing(width, lines.size, lines.flatMap { line -> List(width) { x -> line.getOrNull(x)?.takeIf { it != " " } ?: WALL } })
        }

        /**
         * A first plan to start from: fresh food along the walls, the rest on shelves in the middle, all in the
         * order of [sections], and the entrance on the left. No real shop is exactly like that, but most are not
         * far from it, and moving a shelf is easier than drawing it.
         */
        fun sketch(sections: List<StoreFile.SectionEntry>): PlanDrawing {
            val fresh = sections.filter { section -> section.stocks.firstOrNull()?.let { Catalog.lineage(it).last() } in alongWalls }
            // More than this on the walls gets too small to hit with a finger.
            val outside = fresh.mapNotNull { it.id }.take(MAX_ALONG_WALLS)
            val inside = sections.mapNotNull { it.id } - outside.toSet()

            val shelvesDown = if (inside.size <= 4) 1 else if (inside.size <= 12) 2 else 3
            val shelvesAcross = ((inside.size + shelvesDown - 1) / shelvesDown).coerceAtLeast(2)
            val shelfLength = listOf(9, 7, 6)[shelvesDown - 1]
            val width = 6 + 4 * shelvesAcross
            val height = 5 + (shelfLength + 2) * shelvesDown + 1
            val cells = Array(height) { y -> Array(width) { x -> if (x == 0 || y == 0 || x == width - 1 || y == height - 1) WALL else FLOOR } }

            // Along the walls from the entrance: up on the left, across the top, down on the right.
            val walls = listOf(
                (height - 4 downTo 2).map { 1 to it },
                (1..width - 2).map { it to 1 },
                (2..height - 4).map { width - 2 to it },
            )
            val length = walls.sumOf { it.size }
            val wallOf = outside.indices.map { i ->
                val start = i * length / outside.size
                if (start < walls[0].size) 0 else if (start < walls[0].size + walls[1].size) 1 else 2
            }
            for ((number, wall) in walls.withIndex()) {
                val here = outside.filterIndexed { i, _ -> wallOf[i] == number }
                for ((i, cell) in wall.withIndex()) if (here.isNotEmpty()) cells[cell.second][cell.first] = here[i * here.size / wall.size]
            }

            // Then up one aisle and down the next.
            for ((i, id) in inside.withIndex()) {
                val across = i / shelvesDown
                val down = (i % shelvesDown).let { if (across % 2 == 0) shelvesDown - 1 - it else it }
                for (y in 0 until shelfLength) for (x in 0..1) cells[4 + down * (shelfLength + 2) + y][4 + across * 4 + x] = id
            }

            for (x in 2..3) cells[height - 1][x] = ENTRANCE
            for (x in width / 2 until width - 2 step 2) cells[height - 1][x] = CHECKOUT
            return PlanDrawing(width, height, cells.flatten())
        }

        private val alongWalls = setOf("produce", "flowers", "bakery", "dairy", "meat", "deli", "ready-meals", "fish")
        private const val MAX_ALONG_WALLS = 12
    }
}
