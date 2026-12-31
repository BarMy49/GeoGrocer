package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripPlannerTest {
    private val now = 1_800_000_000_000L
    private fun list(vararg texts: String) = texts.mapIndexed { i, text -> ShoppingItem(i.toLong(), text) }
    private fun List<ShoppingItem>.tick(text: String, at: Long = now) = map { if (it.text == text) it.copy(tickedAt = at) else it }
    private fun Trip.order() = stops.map { it.section.id }

    private val weekly = list("ice cream", "milk", "apples", "2x bread", "spaghetti", "tomatoes", "chicken", "washing up liquid", "coffee", "beer")

    @Test
    fun `the same list is ordered differently in every store`() {
        val here = TripPlanner(supermarket).plan(weekly, false, now)
        val there = TripPlanner(discounter).plan(weekly, false, now)
        assertEquals(10, here.stops.sumOf { it.items.size })
        assertEquals(10, there.stops.sumOf { it.items.size })
        assertNotEquals(here.stops.map { it.section.name }, there.stops.map { it.section.name })
        assertTrue(here.metres!! < here.metresAsWritten!!)
    }

    @Test
    fun `without a map sections are visited in file order`() {
        val trip = TripPlanner(cornerShop).plan(weekly, false, now)
        assertEquals(listOf("door", "bread", "left", "fridge", "freezer", "right"), trip.order())
        assertNull(trip.metres)
        assertEquals("right", TripPlanner(cornerShop).plan(weekly, false, now).order().last())
        assertEquals("freezer", TripPlanner(cornerShop).plan(weekly, true, now).order().last())
    }

    @Test
    fun `frozen food can be left for last`() {
        val items = weekly + ShoppingItem(99, "shampoo")
        assertEquals("Z", TripPlanner(supermarket).plan(items, true, now).order().last())
    }

    @Test
    fun `ticking off in order leaves the rest of the list as it was`() {
        val planner = TripPlanner(supermarket)
        var items = weekly
        var trip = planner.plan(items, false, now)
        var time = now
        while (trip.stops.isNotEmpty()) {
            val expected = trip.order().drop(1)
            for (item in trip.stops.first().items) items = items.tick(item.text, ++time)
            trip = planner.plan(items, false, time, trip)
            assertEquals(expected, trip.order())
        }
        assertEquals(weekly.size, trip.basket.size)
    }

    @Test
    fun `an item added on the way is sorted from where you are`() {
        val planner = TripPlanner(supermarket)
        // Standing at the freezers on the right, the drinks aisle comes before the vegetables on the left.
        val items = list("ice cream", "carrots", "beer").tick("ice cream")
        assertEquals(listOf("A", "V"), planner.plan(items, false, now).order())
        val yesterday = list("ice cream", "carrots", "beer").tick("ice cream", at = now - 24 * 60 * 60 * 1000)
        assertEquals(listOf("V", "A"), planner.plan(yesterday, false, now).order())
    }

    @Test
    fun `a correction moves the item and everything like it`() {
        val planner = TripPlanner(supermarket, mapOf("oat milk" to "K", "gone" to "nowhere"))
        assertEquals("K", planner.sectionFor("2x oat milk")?.id)
        assertEquals("D", planner.sectionFor("milk")?.id)
    }

    @Test
    fun `items without a place are kept apart, with a reason when there is one`() {
        val noPets = store("""{ "id": "D", "stocks": ["dairy"] }""", "#D#", "@.$")
        val trip = TripPlanner(noPets).plan(list("cat food", "gizmo", "milk"), false, now)
        assertEquals(listOf("pet", null), trip.unplaced.map { it.category?.id })
        assertEquals(1, trip.stops.size)
    }

    @Test
    fun `a general item goes to a section stocking part of it`() {
        val beefOnly = store("""{ "id": "B", "stocks": ["beef"] }""", "#B#", "@.$")
        assertEquals("B", TripPlanner(beefOnly).sectionFor("steak")?.id)
    }

    @Test
    fun `ticked items stay in place until their stop is done`() {
        val planner = TripPlanner(supermarket)
        val half = list("milk", "yoghurt", "beer").tick("milk")
        assertEquals(listOf("milk", "yoghurt"), planner.plan(half, false, now).stops.first().items.map { it.text })
        val done = half.tick("yoghurt")
        assertEquals(listOf("milk", "yoghurt"), planner.plan(done, false, now).basket.map { it.text }.sorted())
    }
}
