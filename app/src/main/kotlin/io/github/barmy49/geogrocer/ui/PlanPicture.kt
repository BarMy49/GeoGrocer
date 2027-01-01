package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.PlanDrawing
import kotlin.math.floor
import kotlin.math.round

/** Which part of a plan shows, and how large. [cell] is the size of one square in pixels, [origin] is where the first one is. */
internal data class PlanView(val cell: Float, val origin: Offset) {
    fun x(at: Offset) = floor((at.x - origin.x) / cell).toInt()
    fun y(at: Offset) = floor((at.y - origin.y) / cell).toInt()

    companion object {
        /** [centre] is the spot of the plan that is in the middle, from 0 to 1 in both directions. With a [zoom] of 1 the whole plan fits. */
        fun of(plan: PlanDrawing, size: Size, zoom: Float = 1f, centre: Offset = MIDDLE): PlanView {
            val cell = minOf(size.width / plan.width, size.height / plan.height) * zoom
            val spot = if (zoom > 1f) centre else MIDDLE
            return PlanView(cell, Offset(size.width / 2 - spot.x * cell * plan.width, size.height / 2 - spot.y * cell * plan.height))
        }

        val MIDDLE = Offset(0.5f, 0.5f)
    }
}

/** What the symbols of a plan look like, also beside the tools that draw them. */
@Composable
internal fun planColor(symbol: String): Color = when (symbol) {
    PlanDrawing.FLOOR -> MaterialTheme.colorScheme.surfaceContainer
    PlanDrawing.WALL -> MaterialTheme.colorScheme.outline
    PlanDrawing.ENTRANCE -> MaterialTheme.colorScheme.tertiary
    PlanDrawing.CHECKOUT -> MaterialTheme.colorScheme.onSurface
    else -> MaterialTheme.colorScheme.outlineVariant
}

/** A plan with the name of its section on every shelf. The shelves of section [highlighted] are yellow. */
@Composable
internal fun PlanPicture(
    plan: PlanDrawing,
    name: (String) -> String?,
    modifier: Modifier = Modifier,
    highlighted: String? = null,
    grid: Boolean = false,
    view: PlanView? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val colors = PlanDrawing.RESERVED.associateWith { planColor(it) }
    val shelf = planColor("")
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelSmall
    val line = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val blocks = remember(plan) { plan.blocks() }
    val description = stringResource(R.string.plan)
    Spacer(
        modifier
            .then(if (view == null) Modifier.aspectRatio(plan.width / plan.height.toFloat()) else Modifier)
            .semantics { contentDescription = description }
            .drawWithCache {
                val (cell, origin) = view ?: PlanView.of(plan, size)
                // Whole pixels, so that no seams show between the cells of one shelf.
                fun edge(from: Float, cells: Int) = round(from + cells * cell)
                fun area(x1: Int, y1: Int, x2: Int, y2: Int) = Rect(edge(origin.x, x1), edge(origin.y, y1), edge(origin.x, x2), edge(origin.y, y2))

                val paths = linkedMapOf<Color, Path>()
                for (y in 0 until plan.height) for (x in 0 until plan.width) {
                    val symbol = plan[x, y]
                    val color = if (symbol == highlighted && symbol !in colors) TagYellow else colors[symbol] ?: shelf
                    paths.getOrPut(color, ::Path).addRect(area(x, y, x + 1, y + 1))
                }
                val edges = Path()
                for (y in 0 until plan.height) for (x in 0 until plan.width) {
                    if (x + 1 < plan.width && plan[x, y] != plan[x + 1, y]) area(x, y, x + 1, y + 1).let { edges.moveTo(it.right, it.top); edges.lineTo(it.right, it.bottom) }
                    if (y + 1 < plan.height && plan[x, y] != plan[x, y + 1]) area(x, y, x + 1, y + 1).let { edges.moveTo(it.left, it.bottom); edges.lineTo(it.right, it.bottom) }
                }
                val hairline = Stroke((cell * 0.12f).coerceAtMost(2.dp.toPx()))
                val ground = colors.getValue(PlanDrawing.FLOOR)

                val labels = blocks.mapNotNull { block ->
                    val text = name(block.symbol) ?: return@mapNotNull null
                    val area = area(block.left, block.top, block.right + 1, block.bottom + 1)
                    val upright = area.height > area.width * 1.3f
                    val length = (if (upright) area.height else area.width) - 4.dp.toPx()
                    val fontSize = ((if (upright) area.width else area.height) * 0.72f).toSp().value.coerceAtMost(15f)
                    // Smaller than this is only dirt on the screen.
                    if (fontSize < 6f || length < 8.dp.toPx()) return@mapNotNull null
                    val color = if (block.symbol == highlighted) TagInk else ink
                    fun layout(size: Float) = measurer.measure(
                        text,
                        style.copy(fontSize = size.sp, lineHeight = size.sp, color = color),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        constraints = Constraints(maxWidth = length.toInt()),
                    )
                    // A long name rather gets a little smaller than cut off.
                    val sizes = listOf(fontSize, fontSize * 0.8f, fontSize * 0.65f).filter { it == fontSize || it >= 8f }
                    Label(sizes.firstNotNullOfOrNull { size -> layout(size).takeUnless { it.isLineEllipsized(0) } } ?: layout(sizes.last()), area.center, upright)
                }

                onDrawBehind {
                    for ((color, path) in paths) drawPath(path, color)
                    if (grid && cell > 5.dp.toPx()) {
                        for (x in 1 until plan.width) edge(origin.x, x).let { drawLine(line, Offset(it, edge(origin.y, 0)), Offset(it, edge(origin.y, plan.height))) }
                        for (y in 1 until plan.height) edge(origin.y, y).let { drawLine(line, Offset(edge(origin.x, 0), it), Offset(edge(origin.x, plan.width), it)) }
                    }
                    drawPath(edges, ground, style = hairline)
                    for (label in labels) {
                        rotate(if (label.upright) -90f else 0f, label.centre) {
                            translate(label.centre.x - label.text.size.width / 2f, label.centre.y - label.text.size.height / 2f) { drawText(label.text) }
                        }
                    }
                }
            },
    )
}

private class Label(val text: TextLayoutResult, val centre: Offset, val upright: Boolean)

/** The shelves of one section that touch each other, and the rectangle around them. */
private class Block(val symbol: String, cells: Set<Int>, width: Int) {
    val left = cells.minOf { it % width }
    val right = cells.maxOf { it % width }
    val top = cells.minOf { it / width }
    val bottom = cells.maxOf { it / width }
}

private fun PlanDrawing.blocks(): List<Block> {
    val seen = mutableSetOf<Int>()
    return (0 until width * height).mapNotNull { cell ->
        val symbol = this[cell % width, cell / width]
        if (symbol in PlanDrawing.RESERVED || cell in seen) null else Block(symbol, blockAt(cell % width, cell / width).also { seen += it }, width)
    }
}
