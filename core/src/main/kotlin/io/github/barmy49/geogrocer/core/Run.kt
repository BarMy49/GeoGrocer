package io.github.barmy49.geogrocer.core

import kotlinx.serialization.Serializable

/** An item going into the basket, [at] milliseconds after the start. [section] is filled in when the run is finished. */
@Serializable
data class Pick(val name: String, val at: Long, val section: String? = null)

/** A shopping trip while the clock is running. [picks] are the items collected so far, by item id. */
@Serializable
data class Run(val startedAt: Long, val speedrun: Boolean, val picks: Map<Long, Pick> = emptyMap()) {

    /** Never negative, even when the phone's clock was set back. */
    fun elapsed(now: Long): Long = (now - startedAt).coerceAtLeast(0)

    /**
     * The run after the list changed. Items ticked since [before] were collected, unticked ones were put back.
     * Clearing the basket changes nothing, and neither does undoing that or bringing back an item from before the start.
     */
    fun follow(before: List<ShoppingItem>, after: List<ShoppingItem>): Run {
        val old = before.associateBy { it.id }
        var picks = picks
        for (item in after) {
            val was = old[item.id] ?: continue
            val tickedAt = item.tickedAt
            if (tickedAt == null) {
                picks = picks - item.id
            } else if (!was.ticked && tickedAt >= startedAt) {
                picks = picks - item.id + (item.id to Pick(ItemText.parse(item.text).name, elapsed(tickedAt)))
            }
        }
        return copy(picks = picks)
    }

    /**
     * Stops the clock.
     *
     * @param left how many items are still on the list
     * @param planner of the store shopped in, null without a store
     * @param language to name the sections in
     */
    fun finish(now: Long, left: Int, planner: TripPlanner?, language: String): RunRecord {
        val collected = picks.values.sortedBy { it.at }
        val sections = collected.map { planner?.sectionFor(it.name) }
        return RunRecord(
            startedAt = startedAt,
            millis = elapsed(now),
            speedrun = speedrun,
            storeId = planner?.store?.id,
            storeName = planner?.store?.name,
            picks = collected.zip(sections) { pick, section -> pick.copy(section = section?.nameIn(language)) },
            left = left,
            metres = planner?.metres(sections.mapNotNull { it?.id }),
        )
    }
}

/** A finished run. [left] is how many items were still on the list, [metres] the walk past the shelves in the order visited. */
@Serializable
data class RunRecord(
    val startedAt: Long,
    val millis: Long,
    val speedrun: Boolean,
    val storeId: String?,
    val storeName: String?,
    val picks: List<Pick>,
    val left: Int = 0,
    val metres: Int? = null,
) {
    /** Only a run with everything in the basket can be a best time. */
    val complete: Boolean get() = left == 0 && picks.isNotEmpty()
    val size: RunSize get() = RunSize.of(picks.size)

    /** The items in the order they were collected, one entry for each time a section was visited. */
    val splits: List<Split>
        get() = buildList {
            for (pick in picks) {
                val last = lastOrNull()
                if (last != null && last.section == pick.section) {
                    set(lastIndex, last.copy(items = last.items + 1, at = pick.at))
                } else {
                    add(Split(pick.section, 1, pick.at))
                }
            }
        }

    /** When the item number [count] went into the basket. The last one stops the clock. */
    private fun reached(count: Int): Long = when (count) {
        0 -> 0
        picks.size -> millis
        else -> picks[count - 1].at
    }

    /** How far along this run was after [elapsed] milliseconds, from 0 to 1. */
    fun progressAt(elapsed: Long): Float {
        if (elapsed >= millis || picks.isEmpty()) return 1f
        val count = picks.indices.last { reached(it) <= elapsed }
        val from = reached(count)
        val to = reached(count + 1)
        return (count + (elapsed - from).toFloat() / (to - from).coerceAtLeast(1)) / picks.size
    }

    /** How long this run took to get as far as [progress], from 0 to 1. */
    fun timeAt(progress: Float): Long {
        val at = progress.coerceIn(0f, 1f) * picks.size
        val count = at.toInt()
        if (count >= picks.size) return millis
        return reached(count) + ((reached(count + 1) - reached(count)) * (at - count)).toLong()
    }

    /**
     * How far a [run] of [total] items is behind this one after [elapsed] milliseconds. Negative when it is ahead,
     * null while it is too early to tell. It changes with every item, and grows as soon as the next one is late.
     */
    fun gap(run: Run, total: Int, elapsed: Long): Long? {
        val done = run.picks.size
        if (total == 0 || picks.isEmpty()) return null
        val last = run.picks.values.maxOfOrNull { it.at }?.let { it - timeAt(done.toFloat() / total) }
        val late = (elapsed - timeAt((done + 1f) / total)).takeIf { it > 0 }
        return listOfNotNull(last, late).maxOrNull()
    }
}

/** A visit to one section, done [at] milliseconds after the start. */
data class Split(val section: String?, val items: Int, val at: Long)

/** Three items are always faster than thirty, so times are only compared within a size. */
enum class RunSize(val items: IntRange) {
    SMALL(1..5),
    MEDIUM(6..15),
    LARGE(16..Int.MAX_VALUE),
    ;

    companion object {
        fun of(items: Int): RunSize = entries.find { items in it.items } ?: SMALL
    }
}

/** The fastest complete run in this store with a list of this size. */
fun List<RunRecord>.best(storeId: String?, size: RunSize): RunRecord? =
    filter { it.complete && it.storeId == storeId && it.size == size }.minByOrNull { it.millis }

/** What all finished runs add up to. */
class Statistics(records: List<RunRecord>) {
    val trips: Int = records.size
    val items: Int = records.sumOf { it.picks.size }
    val millis: Long = records.sumOf { it.millis }
    val millisPerItem: Long? = if (items > 0) millis / items else null

    /** Null when no store so far had a floor plan to scale. */
    val metres: Int? = records.mapNotNull { it.metres }.ifEmpty { null }?.sum()

    /** One for each store and size, stores with the latest trip first. */
    val bestTimes: List<RunRecord> = records.sortedByDescending { it.startedAt }.map { it.storeId }.distinct()
        .flatMap { store -> RunSize.entries.mapNotNull { records.best(store, it) } }

    /** What was bought more than once, most often first. */
    val favourites: List<Pair<String, Int>> = records.sortedByDescending { it.startedAt }.flatMap { it.picks }.groupBy { it.name.lowercase() }.values
        .filter { it.size > 1 }.sortedByDescending { it.size }.take(FAVOURITES).map { it.first().name to it.size }

    private companion object {
        const val FAVOURITES = 5
    }
}
