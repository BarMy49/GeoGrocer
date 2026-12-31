package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.FloorPlan
import io.github.barmy49.geogrocer.core.Section
import io.github.barmy49.geogrocer.core.Store
import io.github.barmy49.geogrocer.core.Trip
import kotlin.math.abs
import kotlin.math.round

/** The shop from above: shelves to visit light up, numbered in the order of the list. */
@Composable
fun FloorPlanView(store: Store, floor: FloorPlan, trip: Trip, onSectionTapped: (Section) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val numberStyle = MaterialTheme.typography.titleSmall
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val entrance = stringResource(R.string.map_entrance)
    val checkout = stringResource(R.string.map_checkout)
    val blocks = remember(floor) { floor.blocks() }
    val tapped by rememberUpdatedState(onSectionTapped)

    val language = shownLanguage()
    val route = trip.stops.joinToString { "${it.number} ${it.section.nameIn(language)}" }
    val description = stringResource(R.string.map_description, store.name) +
        if (route.isEmpty()) "" else ". " + stringResource(R.string.map_route, route)

    // One extra row above and below the map holds the entrance and checkout labels.
    val rows = floor.height + 2 * LABEL_ROWS
    Spacer(
        modifier
            .fillMaxWidth()
            .aspectRatio(floor.width / rows)
            .semantics { contentDescription = description }
            .pointerInput(floor) {
                detectTapGestures { at ->
                    val cell = size.width.toFloat() / floor.width
                    val x = (at.x / cell).toInt()
                    val y = (at.y / cell - LABEL_ROWS).toInt()
                    // Shelves are thin, so a near miss counts too.
                    val near = listOf(0 to 0, -1 to 0, 1 to 0, 0 to -1, 0 to 1)
                    val shelf = near.firstNotNullOfOrNull { (dx, dy) -> floor[x + dx, y + dy] as? FloorPlan.Cell.Shelf }
                    shelf?.let { store.section(it.sectionId) }?.let { tapped(it) }
                }
            }
            .drawWithCache {
                val cell = size.width / floor.width
                val top = LABEL_ROWS * cell
                fun centre(index: Int) = Offset((floor.x(index) + 0.5f) * cell, top + (floor.y(index) + 0.5f) * cell)
                // Whole pixels, so that no seams show between the cells of one shelf.
                fun corner(x: Int, y: Int) = Offset(round(x * cell), round(top + y * cell))
                fun area(cells: Iterable<Int>) = Path().apply {
                    for (index in cells) addRect(Rect(corner(floor.x(index), floor.y(index)), corner(floor.x(index) + 1, floor.y(index) + 1)))
                }

                val ground = Rect(0f, top, size.width, top + floor.height * cell)
                val walls = area((0 until floor.width * floor.height).filter { floor[it] == FloorPlan.Cell.Wall })
                val checkouts = area(floor.checkouts)
                val labels = listOfNotNull(
                    label(floor, floor.entrances, measurer.measure(entrance, labelStyle), cell, size),
                    label(floor, floor.checkouts, measurer.measure(checkout, labelStyle), cell, size),
                )

                val wanted = trip.stops.map { it.section.id }.toSet()
                val shelves = blocks.map { (sectionId, cells) -> area(cells) to if (sectionId in wanted) TagYellow else colors.outlineVariant }
                // A hairline in the colour of the floor tells neighbouring sections apart.
                val hairline = Stroke(min(cell.toDp() * 0.16f, 2.dp).toPx())
                val edges = edges(floor, cell, top)

                val route = Path()
                trip.path.forEachIndexed { i, index -> centre(index).let { if (i == 0) route.moveTo(it.x, it.y) else route.lineTo(it.x, it.y) } }
                val width = max(2.5.dp, cell.toDp() * 0.22f).toPx()
                val rounded = PathEffect.cornerPathEffect(cell * 0.6f)
                val line = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = rounded)
                val halo = Stroke(width * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = rounded)

                val radius = max(10.dp, cell.toDp() * 0.8f)
                val number = numberStyle.copy(fontSize = radius.toSp() * 1.25f, lineHeight = radius.toSp() * 1.25f)
                val badges = trip.stops.mapNotNull { stop ->
                    val standing = trip.standing[stop.section.id] ?: return@mapNotNull null
                    // On the shelf, right beside where the route stops.
                    val spot = blocks.filter { it.first == stop.section.id }.flatMap { it.second }.minBy { floor.steps(it, standing) }
                    val next = stop.number == 1
                    val ink = if (next) colors.onTertiary else colors.surface
                    Badge(centre(spot), if (next) colors.tertiary else colors.onSurface, measurer.measure(stop.number.toString(), number.copy(color = ink)))
                }

                onDrawBehind {
                    drawRect(colors.surfaceContainer, ground.topLeft, ground.size)
                    drawPath(walls, colors.surfaceVariant)
                    for ((shelf, fill) in shelves) drawPath(shelf, fill)
                    drawPath(edges, colors.surfaceContainer, style = hairline)
                    drawPath(checkouts, colors.onSurface)
                    for ((text, at) in labels) drawText(text, topLeft = at)
                    trip.path.firstOrNull()?.let { start ->
                        drawPath(route, colors.surfaceContainer, style = halo)
                        drawPath(route, colors.tertiary, style = line)
                        drawCircle(colors.surfaceContainer, width * 2.2f, centre(start))
                        drawCircle(colors.tertiary, width * 1.6f, centre(start))
                    }
                    for (badge in badges.asReversed()) {
                        drawCircle(badge.fill, radius.toPx(), badge.at)
                        drawText(badge.number, topLeft = badge.at - Offset(badge.number.size.width / 2f, badge.number.size.height / 2f))
                    }
                }
            },
    )
}

private const val LABEL_ROWS = 1.6f

private class Badge(val at: Offset, val fill: Color, val number: TextLayoutResult)

private fun FloorPlan.steps(a: Int, b: Int) = abs(x(a) - x(b)) + abs(y(a) - y(b))

/** The lines where one section's shelf ends and something else begins. */
private fun edges(floor: FloorPlan, cell: Float, top: Float) = Path().apply {
    for (y in 0 until floor.height) for (x in 0 until floor.width) {
        val here = floor[x, y]
        val right = floor[x + 1, y]
        val below = floor[x, y + 1]
        if (here != right && (here is FloorPlan.Cell.Shelf || right is FloorPlan.Cell.Shelf)) {
            moveTo((x + 1) * cell, top + y * cell)
            lineTo((x + 1) * cell, top + (y + 1) * cell)
        }
        if (here != below && (here is FloorPlan.Cell.Shelf || below is FloorPlan.Cell.Shelf)) {
            moveTo(x * cell, top + (y + 1) * cell)
            lineTo((x + 1) * cell, top + (y + 1) * cell)
        }
    }
}

/** Places [text] just outside the map, next to the doors it names. Doors inside the map stay unlabelled. */
private fun Density.label(floor: FloorPlan, doors: List<Int>, text: TextLayoutResult, cell: Float, size: Size): Pair<TextLayoutResult, Offset>? {
    val y = when {
        doors.all { floor.y(it) == floor.height - 1 } -> size.height - LABEL_ROWS * cell + (LABEL_ROWS * cell - text.size.height).coerceAtMost(2.dp.toPx())
        doors.all { floor.y(it) == 0 } -> LABEL_ROWS * cell - text.size.height - 2.dp.toPx()
        else -> return null
    }
    val centre = (doors.minOf(floor::x) + doors.maxOf(floor::x) + 1) * cell / 2
    val x = (centre - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
    return text to Offset(x, y)
}
