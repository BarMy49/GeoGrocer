package io.github.barmy49.geogrocer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.PlanDrawing
import io.github.barmy49.geogrocer.core.PlanDrawing.Companion.CHECKOUT
import io.github.barmy49.geogrocer.core.PlanDrawing.Companion.ENTRANCE
import io.github.barmy49.geogrocer.core.PlanDrawing.Companion.FLOOR
import io.github.barmy49.geogrocer.core.PlanDrawing.Companion.WALL
import io.github.barmy49.geogrocer.core.StoreDraft

/** The tool that drags shelves around. Every other tool is the symbol it draws. */
private const val MOVE = ""

/** Draws the floor plan of a store: pick what to draw, then tap or drag across the plan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanEditor(
    draft: StoreDraft,
    plan: PlanDrawing,
    onChange: (PlanDrawing) -> Unit,
    onSketch: () -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    val language = shownLanguage()
    val before = remember { mutableStateListOf<PlanDrawing>() }
    // A section that was added later still needs its place, so start with that.
    var tool by rememberSaveable { mutableStateOf(draft.sections.find { it.id !in plan.sectionIds }?.id ?: MOVE) }
    var touched by remember { mutableStateOf<String?>(null) }
    val change = { new: PlanDrawing? ->
        if (new != null && new != plan) {
            before += plan
            onChange(new)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.plan), style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                actions = {
                    IconButton({ onChange(before.removeAt(before.lastIndex)) }, enabled = before.isNotEmpty()) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo)) }
                    PlanMenu(
                        onSketch = {
                            before += plan
                            onSketch()
                        },
                        onRemove,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TagYellow,
                    titleContentColor = TagInk,
                    navigationIconContentColor = TagInk,
                    actionIconContentColor = TagInk,
                ),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val tools = @Composable { modifier: Modifier -> Tools(draft, plan, tool, language, { tool = it }, change, modifier) }
        BoxWithConstraints {
            val sideBySide = maxWidth > maxHeight
            Row {
                Column(Modifier.weight(1f)) {
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(top = padding.calculateTopPadding(), bottom = if (sideBySide) padding.calculateBottomPadding() else 0.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            val section = draft.section(tool)?.nameIn(language)
                            val hint = when {
                                tool == MOVE -> touched?.let { draft.section(it)?.nameIn(language) } ?: stringResource(R.string.plan_hint_move)
                                section != null -> stringResource(R.string.plan_hint_section, section)
                                else -> stringResource(R.string.plan_hint_draw)
                            }
                            Text(hint, style = MaterialTheme.typography.labelLarge)
                            for (line in explain(draft, planOnly = true)) Text(line, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        Canvas(plan, tool, { draft.section(it)?.nameIn(language) }, if (tool == MOVE) touched else tool, { touched = it }, change, Modifier.weight(1f))
                    }
                    if (!sideBySide) tools(Modifier.fillMaxWidth().heightIn(max = 290.dp))
                }
                if (sideBySide) {
                    tools(
                        Modifier
                            .width(360.dp)
                            .fillMaxHeight()
                            .padding(top = padding.calculateTopPadding()),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanMenu(onSketch: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                { Text(stringResource(R.string.plan_sketch)) },
                {
                    menu = false
                    onSketch()
                },
            )
            DropdownMenuItem(
                { Text(stringResource(R.string.plan_remove)) },
                {
                    menu = false
                    onRemove()
                },
            )
        }
    }
}

/** One finger draws, and the plan shows at once what comes of it. Two fingers zoom and move the view. */
@Composable
private fun Canvas(
    plan: PlanDrawing,
    tool: String,
    name: (String) -> String?,
    highlighted: String?,
    onTouch: (String?) -> Unit,
    onChange: (PlanDrawing?) -> Unit,
    modifier: Modifier,
) {
    var preview by remember { mutableStateOf<PlanDrawing?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var centre by remember { mutableStateOf(PlanView.MIDDLE) }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clipToBounds()
            .systemGestureExclusion(),
    ) {
        val space = with(LocalDensity.current) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        val latest by rememberUpdatedState(plan to tool)
        val touch by rememberUpdatedState(onTouch)
        val finish by rememberUpdatedState(onChange)
        PlanPicture(
            preview ?: plan,
            name,
            Modifier
                .fillMaxSize()
                .testTag("plan")
                .pointerInput(Unit) {
                    fun view(plan: PlanDrawing) = PlanView.of(plan, size.toSize(), zoom, centre)
                    awaitEachGesture {
                        val down = awaitFirstDown().position
                        // Not before the finger is down, because the tool can change until then.
                        val (old, drawn) = latest
                        val start = view(old)
                        val (x, y) = start.x(down) to start.y(down)
                        val inside = x in 0 until old.width && y in 0 until old.height
                        fun draw(at: Offset) {
                            if (!inside) return
                            val toX = start.x(at).coerceIn(0, old.width - 1)
                            val toY = start.y(at).coerceIn(0, old.height - 1)
                            // A shelf stays where it last fitted while the finger is somewhere it does not.
                            preview = if (drawn == MOVE) old.drag(x, y, toX, toY) ?: preview else old.fill(x, y, toX, toY, drawn)
                        }
                        if (inside) touch(old[x, y])
                        draw(down)
                        var zooming = false
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            if (fingers > 1) {
                                zooming = true
                                preview = null
                                val shown = view(old)
                                val larger = (zoom * event.calculateZoom()).coerceIn(1f, 6f)
                                // The spot that was between the fingers stays between them.
                                val spot = (event.calculateCentroid(useCurrent = false) - shown.origin) / shown.cell
                                val cell = shown.cell * larger / zoom
                                val middle = spot + (size.center.toOffset() - event.calculateCentroid()) / cell
                                zoom = larger
                                centre = Offset((middle.x / old.width).coerceIn(0f, 1f), (middle.y / old.height).coerceIn(0f, 1f))
                            } else if (fingers == 1 && !zooming) {
                                draw(event.changes.first { it.pressed }.position)
                            }
                            event.changes.forEach { it.consume() }
                        } while (fingers > 0)
                        finish(preview)
                        preview = null
                    }
                },
            highlighted = highlighted,
            grid = true,
            view = PlanView.of(plan, space, zoom, centre),
        )
    }
}

@Composable
private fun Tools(
    draft: StoreDraft,
    plan: PlanDrawing,
    tool: String,
    language: String,
    onTool: (String) -> Unit,
    onPlan: (PlanDrawing?) -> Unit,
    modifier: Modifier,
) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(vertical = 8.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                Arrangement.SpaceBetween,
            ) {
                Side(stringResource(R.string.plan_width), plan.width, { onPlan(plan.narrower()) }, { onPlan(plan.wider()) })
                Side(stringResource(R.string.plan_height), plan.height, { onPlan(plan.shorter()) }, { onPlan(plan.taller()) })
            }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(tool == MOVE, { onTool(MOVE) }, { Text(stringResource(R.string.plan_move)) })
                for ((symbol, label) in listOf(FLOOR to R.string.plan_floor, WALL to R.string.plan_wall, ENTRANCE to R.string.map_entrance, CHECKOUT to R.string.map_checkout)) {
                    FilterChip(tool == symbol, { onTool(symbol) }, { Text(stringResource(label)) }, leadingIcon = { Swatch(symbol) })
                }
            }
            FlowRow(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                // What is not on the plan yet comes first.
                for (section in draft.sections.sortedBy { it.id in plan.sectionIds }) {
                    val id = section.id.orEmpty()
                    val label = section.nameIn(language)
                    FilterChip(tool == id, { onTool(id) }, { Text(if (id in plan.sectionIds) label else stringResource(R.string.plan_unplaced, label)) })
                }
            }
        }
    }
}

@Composable
private fun Side(label: String, value: Int, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        IconButton(onLess) { Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.plan_less, label)) }
        Text(value.toString(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        IconButton(onMore) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.plan_more, label)) }
    }
}

@Composable
private fun Swatch(symbol: String) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier
            .size(16.dp)
            .background(planColor(symbol), shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape),
    )
}
