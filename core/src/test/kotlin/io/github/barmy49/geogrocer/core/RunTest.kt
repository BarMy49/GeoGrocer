package io.github.barmy49.geogrocer.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RunTest {
    private val start = 1_800_000_000_000L
    private val store = store("""{ "id": "D", "name": "Dairy", "names": { "pl": "Nabiał" }, "stocks": ["dairy"] }, { "id": "B", "name": "Bakery", "stocks": ["bakery"] }""", "#D..B#", "@....$")
    private val planner = TripPlanner(store)

    private fun list(vararg texts: String) = texts.mapIndexed { i, text -> ShoppingItem(i + 1L, text) }
    private fun List<ShoppingItem>.tick(id: Long, at: Long?) = map { if (it.id == id) it.copy(tickedAt = at?.let(start::plus)) else it }

    /** A complete run through the shop "lidl" that took each item at these times. */
    private fun record(vararg at: Long, storeId: String? = "lidl", left: Int = 0, day: Int = 0, name: String = "milk") = RunRecord(
        startedAt = start + day * 86_400_000L,
        millis = at.lastOrNull() ?: 0,
        speedrun = true,
        storeId = storeId,
        storeName = storeId,
        picks = at.map { Pick(name, it) },
        left = left,
    )

    @Test
    fun `a run collects what is ticked and gives back what is unticked`() {
        val list = list("2x milk", "bread", "eggs")
        val both = list.tick(1, 5_000).tick(2, 9_000)
        val run = Run(start, true).follow(list, both)
        assertEquals(listOf(Pick("milk", 5_000), Pick("bread", 9_000)), run.picks.values.toList())
        assertEquals(setOf(2L), run.follow(both, both.tick(1, null)).picks.keys)
    }

    @Test
    fun `what was in the basket before the start does not count`() {
        val list = list("milk", "bread").tick(1, -60_000)
        assertEquals(setOf(2L), Run(start, false).follow(list, list.tick(2, 1_000)).picks.keys)
    }

    @Test
    fun `clearing the basket and undoing it leaves the run alone`() {
        val list = list("milk", "bread").tick(1, -60_000)
        val ticked = list.tick(2, 1_000)
        val run = Run(start, false).follow(list, ticked)
        val cleared = run.follow(ticked, emptyList())
        assertEquals(run, cleared)
        assertEquals(run, cleared.follow(emptyList(), ticked))
    }

    @Test
    fun `an item that returns ticked counts only if it was collected after the start`() {
        val list = list("milk", "bread")
        val ticked = list.tick(1, -60_000).tick(2, 1_000)
        assertEquals(mapOf(2L to Pick("bread", 1_000)), Run(start, false).follow(list, ticked).picks)
    }

    @Test
    fun `a finished run knows the sections visited and the way walked`() {
        val list = list("milk", "bread", "yoghurt")
        val run = Run(start, true).follow(list, list.tick(2, 4_000).tick(1, 6_000).tick(3, 7_000))
        val record = run.finish(start + 7_000, 0, planner, "en")
        assertEquals(listOf(Split("Bakery", 1, 4_000), Split("Dairy", 2, 7_000)), record.splits)
        assertEquals("Nabiał", run.finish(start + 7_000, 0, planner, "pl").splits.last().section)
        assertEquals("Test", record.storeName)
        assertEquals(7_000, record.millis)
        // Past the dairy to the bakery, back to the dairy, then to the checkout.
        assertEquals(planner.metres(listOf("B", "D")), record.metres)
        assertTrue(record.metres!! > planner.metres(listOf("D", "B"))!!)
        assertTrue(record.complete)
    }

    @Test
    fun `a run works without a store and with unknown items`() {
        val list = list("gizmo")
        val run = Run(start, false).follow(list, list.tick(1, 1_000))
        assertEquals(listOf(Split(null, 1, 1_000)), run.finish(start + 1_000, 0, planner, "en").splits)
        assertNull(run.finish(start + 1_000, 0, null, "en").storeId)
        assertNull(run.finish(start + 1_000, 0, null, "en").metres)
    }

    @Test
    fun `the best time is the fastest complete run of the same size in the same store`() {
        val best = record(1_000, 9_000)
        val records = listOf(record(1_000, 12_000), best, record(1_000, 2_000, left = 1), record(100, storeId = "auchan"), record(*LongArray(8) { it * 100L + 100 }))
        assertEquals(best, records.best("lidl", RunSize.SMALL))
        assertEquals(800, records.best("lidl", RunSize.MEDIUM)?.millis)
        assertNull(records.best("lidl", RunSize.LARGE))
        assertFalse(record().complete)
    }

    @Test
    fun `list sizes have no gaps`() {
        assertEquals(listOf(RunSize.SMALL, RunSize.SMALL, RunSize.MEDIUM, RunSize.MEDIUM, RunSize.LARGE), listOf(1, 5, 6, 15, 16).map(RunSize::of))
    }

    @Test
    fun `the best run can be replayed as a ghost`() {
        val ghost = record(10_000, 20_000, 60_000, 80_000)
        assertEquals(0f, ghost.progressAt(0))
        assertEquals(0.125f, ghost.progressAt(5_000))
        assertEquals(0.625f, ghost.progressAt(40_000))
        assertEquals(1f, ghost.progressAt(90_000))
        assertEquals(40_000, ghost.timeAt(0.625f))
        assertEquals(80_000, ghost.timeAt(1f))
    }

    @Test
    fun `the gap to the best run follows every item`() {
        val ghost = record(10_000, 20_000, 60_000, 80_000)
        // Eight items against four: every second item is one of the ghost's.
        fun run(vararg at: Long) = Run(start, true, at.withIndex().associate { it.index.toLong() to Pick("milk", it.value) })
        assertNull(ghost.gap(run(), 8, 4_000))
        assertEquals(1_000, ghost.gap(run(), 8, 6_000))
        assertEquals(-3_000, ghost.gap(run(1_000, 7_000), 8, 8_000))
        // The third item was due at 15 seconds.
        assertEquals(2_000, ghost.gap(run(1_000, 7_000), 8, 17_000))
        assertNull(ghost.gap(run(), 0, 6_000))
    }

    @Test
    fun `a skipped item adds its penalty to the clock from then on`() {
        val list = list("milk", "2x bread", "eggs")
        val one = list.tick(1, 5_000)
        val run = Run(start, true).follow(list, one).skip(list[1], start + 8_000, 30_000)
        assertEquals(5_000, Run(start, true).clock(start + 5_000))
        assertEquals(7_000, run.clock(start + 7_000))
        assertEquals(38_000, run.clock(start + 8_000))
        assertEquals(2, run.done)
        assertEquals(38_000, run.lastAt)

        val record = run.follow(one, one.tick(3, 10_000)).finish(start + 10_000, 0, planner, "en")
        assertEquals(40_000, record.millis)
        assertEquals(10_000, record.millisInStore)
        assertEquals(listOf(5_000L, 40_000L), record.picks.map { it.at })
        assertEquals(listOf(Skip("bread", 38_000, 30_000)), record.skips)
        assertTrue(record.complete)
    }

    @Test
    fun `a skipped item that is put back, found or asked for again costs nothing`() {
        val list = list("milk", "bread")
        val run = Run(start, true).skip(list[0], start + 1_000, 30_000)
        assertEquals(2_000, run.unskip(1).clock(start + 2_000))
        val found = run.follow(list, list.tick(1, 2_000))
        assertEquals(emptyMap(), found.skips)
        assertEquals(setOf(1L), found.picks.keys)
        assertEquals(emptyMap(), run.follow(list, list.map { if (it.id == 1L) it.copy(text = "2x milk") else it }).skips)
        // Something else in the basket leaves it skipped.
        assertEquals(setOf(1L), run.follow(list, list.tick(2, 2_000)).skips.keys)
    }

    @Test
    fun `skipping does not move a run to a shorter list`() {
        val five = record(1_000, 2_000, 3_000, 4_000, 5_000)
        assertEquals(RunSize.SMALL, five.size)
        assertEquals(RunSize.MEDIUM, five.copy(skips = listOf(Skip("eggs", 4_500, 500))).size)
    }

    @Test
    fun `a ghost that skipped something can be raced`() {
        val ghost = record(10_000, 60_000).copy(skips = listOf(Skip("eggs", 40_000, 30_000)))
        assertEquals(40_000, ghost.timeAt(2f / 3))
        assertEquals(0.5f, ghost.progressAt(25_000))
        val list = list("milk", "bread", "eggs")
        val run = Run(start, true).skip(list[0], start + 5_000, 15_000)
        assertEquals(10_000, ghost.gap(run, 3, 20_000))
    }

    @Test
    fun `runs saved before there was skipping can still be read`() {
        val old = """{"startedAt":1,"millis":2000,"speedrun":true,"storeId":"lidl","storeName":"Lidl","picks":[{"name":"milk","at":1000},{"name":"bread","at":2000}]}"""
        val record = Json.decodeFromString<RunRecord>(old)
        assertEquals(emptyList(), record.skips)
        assertEquals(1_000, record.timeAt(0.5f))
        assertEquals(record, Json.decodeFromString<RunRecord>(Json.encodeToString(record)))
    }

    @Test
    fun `statistics add everything up`() {
        val records = listOf(
            record(10_000, 20_000, day = 1),
            record(40_000, day = 2, storeId = "auchan", name = "Milk"),
            record(5_000, left = 3, day = 3, name = "bread").copy(metres = 120),
        )
        val statistics = Statistics(records)
        assertEquals(3, statistics.trips)
        assertEquals(4, statistics.items)
        assertEquals(65_000, statistics.millis)
        assertEquals(16_250, statistics.millisPerItem)
        assertEquals(120, statistics.metres)
        assertEquals(0, statistics.skipped)
        assertEquals(listOf("lidl" to 20_000L, "auchan" to 40_000L), statistics.bestTimes.map { it.storeId to it.millis })
        assertEquals(listOf("Milk" to 3), statistics.favourites)
        val skipped = Statistics(listOf(record(10_000, 50_000).copy(skips = listOf(Skip("eggs", 45_000, 30_000)))))
        assertEquals(1, skipped.skipped)
        assertEquals(20_000, skipped.millis)
        assertEquals(10_000, skipped.millisPerItem)
        assertNull(Statistics(emptyList()).millisPerItem)
        assertNull(Statistics(emptyList()).metres)
    }
}
