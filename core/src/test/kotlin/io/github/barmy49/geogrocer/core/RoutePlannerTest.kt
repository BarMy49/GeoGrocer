package io.github.barmy49.geogrocer.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoutePlannerTest {
    private fun permutations(items: List<String>): List<List<String>> =
        if (items.size <= 1) listOf(items) else items.flatMap { first -> permutations(items - first).map { listOf(first) + it } }

    @Test
    fun `short lists get the shortest possible route`() {
        val random = Random(1)
        for (store in listOf(supermarket, discounter)) {
            val floor = store.floor!!
            val planner = RoutePlanner(floor)
            repeat(25) {
                val wanted = store.sections.map { it.id }.shuffled(random).take(6)
                val shortest = permutations(wanted).minOf { planner.route(it, floor.entrances).steps }
                val route = planner.plan(wanted, floor.entrances)
                assertEquals(shortest, route.steps)
                assertEquals(wanted.toSet(), route.sectionIds.toSet())
            }
        }
    }

    @Test
    fun `long lists stay close to the shortest route`() {
        val random = Random(2)
        val floor = supermarket.floor!!
        val gaps = List(20) {
            val wanted = supermarket.sections.map { it.id }.shuffled(random).take(12)
            val best = RoutePlanner(floor).plan(wanted, floor.entrances).steps
            val quick = RoutePlanner(floor, exactLimit = 0).plan(wanted, floor.entrances).steps
            quick.toDouble() / best - 1
        }
        println("Approximate routes are on average ${gaps.average() * 100} % and at most ${gaps.max() * 100} % longer than the shortest")
        assertTrue(gaps.min() >= 0)
        assertTrue(gaps.average() < 0.02 && gaps.max() < 0.08, gaps.toString())
    }

    @Test
    fun `the whole shop is planned quickly`() {
        val floor = supermarket.floor!!
        val started = System.nanoTime()
        val route = RoutePlanner(floor).plan(supermarket.sections.map { it.id }, floor.entrances)
        val millis = (System.nanoTime() - started) / 1_000_000
        println("All ${supermarket.sections.size} sections: ${route.steps} steps, planned in $millis ms")
        assertEquals(supermarket.sections.size, route.sectionIds.size)
        assertTrue(millis < 3000)
    }

    @Test
    fun `sections kept for last come last`() {
        val floor = supermarket.floor!!
        for (limit in listOf(0, 12)) {
            val route = RoutePlanner(floor, limit).plan(listOf("Z", "V", "D", "A", "L"), floor.entrances, last = setOf("Z"))
            assertEquals("Z", route.sectionIds.last())
        }
    }

    @Test
    fun `an equally short earlier order is kept`() {
        val floor = store("""{ "id": "A" }, { "id": "B" }""", "#A#", "@.$", "#B#").floor!!
        val planner = RoutePlanner(floor)
        assertEquals(listOf("A", "B"), planner.plan(listOf("A", "B"), floor.entrances, previous = listOf("A", "B")).sectionIds)
        assertEquals(listOf("B", "A"), planner.plan(listOf("A", "B"), floor.entrances, previous = listOf("B", "A")).sectionIds)
    }

    @Test
    fun `a section in two places is collected from the handier one`() {
        val floor = store("""{ "id": "A" }, { "id": "B" }""", "###A######A#", "@..........$", "##########B#").floor!!
        val route = RoutePlanner(floor).plan(listOf("A", "B"), floor.entrances)
        assertEquals(11, route.steps)
    }

    @Test
    fun `the walk never crosses shelves, walls or checkouts`() {
        val floor = supermarket.floor!!
        val route = RoutePlanner(floor).plan(listOf("V", "D", "K", "Z", "U"), floor.entrances)
        val walked = route.points.zipWithNext { a, b -> floor.walk(a, b) }
        assertEquals(route.steps, walked.sumOf { it.size - 1 })
        val cells = walked.flatten()
        assertTrue(cells.dropLast(1).all { floor[it] == FloorPlan.Cell.Floor || floor[it] == FloorPlan.Cell.Entrance })
        assertEquals(FloorPlan.Cell.Checkout, floor[cells.last()])
        assertTrue(cells.zipWithNext().all { (a, b) -> kotlin.math.abs(floor.x(a) - floor.x(b)) + kotlin.math.abs(floor.y(a) - floor.y(b)) <= 1 })
    }
}
