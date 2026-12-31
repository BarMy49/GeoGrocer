package io.github.barmy49.geogrocer.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** An item going into the basket, [at] milliseconds after the start. [section] is filled in when the run is finished. */
@Serializable
data class Pick(val name: String, val at: Long, val section: String? = null)

/** An item given up on in a speedrun, [at] milliseconds after the start. That added [penalty] milliseconds to the time. */
@Serializable
data class Skip(val name: String, val at: Long, val penalty: Long)

/** A shopping trip while the clock is running. [picks] are the items collected so far and [skips] those given up on, by item id. */
@Serializable
data class Run(val startedAt: Long, val speedrun: Boolean, val picks: Map<Long, Pick> = emptyMap(), val skips: Map<Long, Skip> = emptyMap()) {
    /** How many items are dealt with, one way or the other. */
    val done: Int get() = picks.size + skips.size

    /** What the clock showed when the last of them was dealt with, null before the first. */
    val lastAt: Long? get() = (picks.values.map { it.at } + skips.values.map { it.at }).maxOrNull()?.let(::withPenalties)

    /** Never negative, even when the phone's clock was set back. */
    private fun elapsed(now: Long): Long = (now - startedAt).coerceAtLeast(0)

    /** What the clock shows: the time since the start, and the penalty for everything skipped so far. */
    fun clock(now: Long): Long = withPenalties(elapsed(now))

    private fun withPenalties(elapsed: Long): Long = elapsed + skips.values.filter { it.at <= elapsed }.sumOf { it.penalty }

    fun skip(item: ShoppingItem, now: Long, penalty: Long): Run =
        copy(picks = picks - item.id, skips = skips + (item.id to Skip(ItemText.parse(item.text).name, elapsed(now), penalty)))

    fun unskip(itemId: Long): Run = copy(skips = skips - itemId)

    /**
     * The run after the list changed. Items ticked since [before] were collected, unticked ones were put back.
     * Clearing the basket changes nothing, and neither does undoing that or bringing back an item from before the start.
     * A skipped item that is found or asked for again is not skipped any more, and its penalty is gone.
     */
    fun follow(before: List<ShoppingItem>, after: List<ShoppingItem>): Run {
        val old = before.associateBy { it.id }
        var picks = picks
        var skips = skips
        for (item in after) {
            val was = old[item.id] ?: continue
            if (item != was) skips = skips - item.id
            val tickedAt = item.tickedAt
            if (tickedAt == null) {
                picks = picks - item.id
            } else if (!was.ticked && tickedAt >= startedAt) {
                picks = picks - item.id + (item.id to Pick(ItemText.parse(item.text).name, elapsed(tickedAt)))
            }
        }
        return copy(picks = picks, skips = skips)
    }

    /**
     * Stops the clock.
     *
     * @param left how many items are still to get
     * @param planner of the store shopped in, null without a store
     * @param language to name the sections in
     */
    fun finish(now: Long, left: Int, planner: TripPlanner?, language: String): RunRecord {
        val collected = picks.values.sortedBy { it.at }
        val sections = collected.map { planner?.sectionFor(it.name) }
        return RunRecord(
            startedAt = startedAt,
            millis = clock(now),
            speedrun = speedrun,
            storeId = planner?.store?.id,
            storeName = planner?.store?.name,
            picks = collected.zip(sections) { pick, section -> pick.copy(at = withPenalties(pick.at), section = section?.nameIn(language)) },
            left = left,
            metres = planner?.metres(sections.mapNotNull { it?.id }),
            skips = skips.values.sortedBy { it.at }.map { it.copy(at = withPenalties(it.at)) },
        )
    }
}

/**
 * A finished run. All its times include the penalties for [skips].
 *
 * @property left how many items were neither collected nor skipped
 * @property metres the walk past the shelves in the order visited
 */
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
    val skips: List<Skip> = emptyList(),
) {
    /** Only a run through the whole list can be a best time. Skipped items have been paid for. */
    val complete: Boolean get() = left == 0 && picks.isNotEmpty()

    /** By the length of the list, so that skipping does not move a run to a shorter one. */
    val size: RunSize get() = RunSize.of(picks.size + skips.size)
    val penalty: Long get() = skips.sumOf { it.penalty }

    /** How long the trip really took. */
    val millisInStore: Long get() = millis - penalty

    /** When each item was dealt with, collected or skipped. */
    @Transient
    private val steps: List<Long> = (picks.map { it.at } + skips.map { it.at }).sorted()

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

    /** When the item number [count] was dealt with. The last one stops the clock. */
    private fun reached(count: Int): Long = when (count) {
        0 -> 0
        steps.size -> millis
        else -> steps[count - 1]
    }

    /** How far along this run was after [elapsed] milliseconds, from 0 to 1. */
    fun progressAt(elapsed: Long): Float {
        if (elapsed >= millis || steps.isEmpty()) return 1f
        val count = steps.indices.last { reached(it) <= elapsed }
        val from = reached(count)
        val to = reached(count + 1)
        return (count + (elapsed - from).toFloat() / (to - from).coerceAtLeast(1)) / steps.size
    }

    /** How long this run took to get as far as [progress], from 0 to 1. */
    fun timeAt(progress: Float): Long {
        val at = progress.coerceIn(0f, 1f) * steps.size
        val count = at.toInt()
        if (count >= steps.size) return millis
        return reached(count) + ((reached(count + 1) - reached(count)) * (at - count)).toLong()
    }

    /**
     * How far a [run] of [total] items is behind this one after [elapsed] milliseconds. Negative when it is ahead,
     * null while it is too early to tell. It changes with every item, and grows as soon as the next one is late.
     */
    fun gap(run: Run, total: Int, elapsed: Long): Long? {
        if (total == 0 || steps.isEmpty()) return null
        val last = run.lastAt?.let { it - timeAt(run.done.toFloat() / total) }
        val late = (elapsed - timeAt((run.done + 1f) / total)).takeIf { it > 0 }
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
    val skipped: Int = records.sumOf { it.skips.size }

    /** The time really spent, without penalties. */
    val millis: Long = records.sumOf { it.millisInStore }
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
