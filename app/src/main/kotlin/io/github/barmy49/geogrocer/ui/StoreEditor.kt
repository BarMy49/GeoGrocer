package io.github.barmy49.geogrocer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.ShoppingViewModel
import io.github.barmy49.geogrocer.core.Category
import io.github.barmy49.geogrocer.core.StoreDraft
import io.github.barmy49.geogrocer.core.StoreFile.SectionEntry
import io.github.barmy49.geogrocer.core.StoreProblem
import io.github.barmy49.geogrocer.core.StoreProblem.Kind

/** Makes a store or changes one. Whatever is typed is kept until it is saved or thrown away. */
@Composable
fun StoreEditor(viewModel: ShoppingViewModel, snackbar: SnackbarHostState) {
    val draft = viewModel.draft ?: return
    var drawing by rememberSaveable { mutableStateOf(false) }
    var sectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var unfinished by rememberSaveable { mutableStateOf(false) }

    val plan = remember(draft.file.map) { draft.plan }
    if (drawing && plan != null) {
        BackHandler { drawing = false }
        PlanEditor(
            draft,
            plan,
            onChange = { new -> viewModel.updateDraft { it.withPlan(new) } },
            onSketch = { viewModel.updateDraft(StoreDraft::sketched) },
            onRemove = {
                drawing = false
                viewModel.updateDraft { it.withPlan(null) }
            },
            onBack = { drawing = false },
        )
        return
    }

    val back = { if (viewModel.isDraftChanged()) leaving = true else viewModel.discardDraft() }
    val save = { if (draft.problems().isEmpty()) viewModel.saveDraft() else unfinished = true }
    BackHandler(onBack = back)
    EditorScreen(
        draft,
        snackbar,
        onBack = back,
        onSave = save,
        onChange = viewModel::updateDraft,
        onDraw = {
            if (plan == null) viewModel.updateDraft(StoreDraft::sketched)
            drawing = true
        },
        onSection = { sectionId = it },
    )

    draft.sections.find { it.id == sectionId }?.let { section ->
        SectionSheet(
            draft,
            section,
            onChange = { changed, products -> viewModel.updateDraft { it.put(changed, products) } },
            onRemove = { viewModel.updateDraft { it.remove(section.id.orEmpty()) } },
            onDismiss = { sectionId = null },
        )
    }
    if (unfinished) {
        AlertDialog(
            onDismissRequest = { unfinished = false },
            confirmButton = { TextButton({ unfinished = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.editor_unfinished)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (line in explain(draft)) Text(line) } },
        )
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            confirmButton = {
                TextButton(
                    {
                        leaving = false
                        save()
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(
                    {
                        leaving = false
                        viewModel.discardDraft()
                    },
                ) { Text(stringResource(R.string.editor_discard), color = MaterialTheme.colorScheme.error) }
            },
            title = { Text(stringResource(R.string.editor_leave)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(
    draft: StoreDraft,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onChange: ((StoreDraft) -> StoreDraft) -> Unit,
    onDraw: () -> Unit,
    onSection: (String) -> Unit,
) {
    val language = shownLanguage()
    val resources = LocalResources.current
    val list = rememberLazyListState()
    val reordering = remember(list) { Reordering(list) }
    val count = draft.sections.size
    var shown by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        // Show what was just added. The sections come after the fields, and after the plan if there is one.
        if (count > shown) list.animateScrollToItem(count + if (draft.file.map != null) 2 else 1)
        shown = count
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (draft.replaces == null) R.string.editor_new else R.string.editor_change), style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                actions = {
                    TextButton(onSave, colors = ButtonDefaults.textButtonColors(contentColor = TagInk)) {
                        Text(stringResource(R.string.save), style = MaterialTheme.typography.titleLarge)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TagYellow, titleContentColor = TagInk, navigationIconContentColor = TagInk),
            )
        },
        bottomBar = {
            val preview = remember(draft, resources, language) {
                { text: String ->
                    val stocks = draft.suggestions(text, null)
                    if (stocks.isEmpty()) resources.getString(R.string.section_preview_unknown) else resources.getString(R.string.section_preview, draft.contents(stocks, null).joinToString { it.labelIn(language) })
                }
            }
            val add = stringResource(R.string.section_add)
            AddBar(stringResource(R.string.section_hint), add, preview, { text -> onChange { text.lines().filter(String::isNotBlank).fold(it) { draft, name -> draft.add(name, language) } } }) {
                FilledIconButton({}, it, enabled = false) { Icon(painterResource(R.drawable.ic_add), add) }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(Modifier.padding(padding), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "fields") { Fields(draft, onChange) }
            if (draft.file.map != null) item(key = "plan") { PlanCard(draft, onChange, onDraw) }
            item(key = "sections") {
                SectionTitle(
                    stringResource(R.string.editor_sections),
                    when {
                        draft.sections.isEmpty() -> stringResource(R.string.editor_sections_empty)
                        draft.file.map == null -> stringResource(R.string.editor_sections_order)
                        else -> null
                    },
                )
            }
            sections(draft, language, reordering, onChange, onSection)
            val missing = draft.missing()
            if (missing.isNotEmpty()) item(key = "missing") { Missing(missing, language, draft.sections.isEmpty()) { category -> onChange { it.add(category.labelIn(language), language) } } }
            if (draft.file.map == null && draft.sections.isNotEmpty()) item(key = "no-plan") { NoPlan(onDraw) }
        }
    }
}

@Composable
private fun Fields(draft: StoreDraft, onChange: ((StoreDraft) -> StoreDraft) -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), Arrangement.spacedBy(8.dp)) {
        val keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
        OutlinedTextField(
            draft.file.name.orEmpty(),
            { name -> onChange { it.copy(file = it.file.copy(name = name)) } },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.editor_name)) },
            singleLine = true,
            keyboardOptions = keyboard,
        )
        OutlinedTextField(
            draft.file.address.orEmpty(),
            { address -> onChange { it.copy(file = it.file.copy(address = address.ifBlank { null })) } },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.editor_address)) },
            singleLine = true,
            keyboardOptions = keyboard,
        )
    }
}

@Composable
private fun PlanCard(draft: StoreDraft, onChange: ((StoreDraft) -> StoreDraft) -> Unit, onDraw: () -> Unit) {
    val language = shownLanguage()
    Column(Modifier.padding(bottom = 4.dp)) {
        SectionTitle(stringResource(R.string.plan))
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp)) {
            val problems = explain(draft, planOnly = true)
            for (line in problems) Text(line, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            PlanPicture(
                remember(draft.file.map) { draft.plan } ?: return@Column,
                { draft.section(it)?.nameIn(language) },
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = stringResource(R.string.plan_change), onClick = onDraw),
            )
            Button(onDraw) { Text(stringResource(R.string.plan_change)) }
            Scale(draft.file.metresPerCell) { metres -> onChange { it.copy(file = it.file.copy(metresPerCell = metres)) } }
        }
    }
}

/** How large a square of the plan is. Without a number that makes sense, the store has no scale. */
@Composable
private fun Scale(saved: Double?, onChange: (Double?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(saved?.toString()?.removeSuffix(".0").orEmpty()) }
    fun metres() = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 100 }
    OutlinedTextField(
        text,
        {
            text = it
            onChange(metres())
        },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.plan_scale)) },
        supportingText = { Text(stringResource(R.string.plan_scale_body)) },
        isError = text.isNotBlank() && metres() == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
    )
}

@Composable
private fun NoPlan(onDraw: () -> Unit) {
    SectionTitle(stringResource(R.string.plan), stringResource(R.string.plan_none))
    Button(onDraw, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Text(stringResource(R.string.plan_draw)) }
}

/** What no section stocks yet. One tap adds a section for it. */
@Composable
private fun Missing(categories: List<Category>, language: String, first: Boolean, onAdd: (Category) -> Unit) {
    Column {
        if (!first) SectionTitle(stringResource(R.string.editor_missing), stringResource(R.string.editor_missing_body))
        FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (category in categories) {
                AssistChip({ onAdd(category) }, { Text(category.labelIn(language)) }, leadingIcon = { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.section_add), Modifier.size(18.dp)) })
            }
        }
    }
}

private fun LazyListScope.sections(
    draft: StoreDraft,
    language: String,
    reordering: Reordering,
    onChange: ((StoreDraft) -> StoreDraft) -> Unit,
    onSection: (String) -> Unit,
) = itemsIndexed(draft.sections, key = { _, section -> Reordering.key(section) }) { index, section ->
    val key = Reordering.key(section)
    val dragged = reordering.key == key
    val move = { to: Int -> onChange { it.move(index, to) } }
    // With a floor plan the order follows from that.
    val movable = draft.file.map == null && draft.sections.size > 1
    val actions = listOfNotNull(
        CustomAccessibilityAction(stringResource(R.string.section_up)) { move(index - 1).let { true } }.takeIf { movable && index > 0 },
        CustomAccessibilityAction(stringResource(R.string.section_down)) { move(index + 1).let { true } }.takeIf { movable && index < draft.sections.lastIndex },
    )
    Row(
        (if (dragged) Modifier.zIndex(1f).graphicsLayer { translationY = reordering.offset }.alpha(0.8f) else Modifier.animateItem())
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.section_change)) { onSection(section.id.orEmpty()) }
            .semantics { customActions = actions }
            .heightIn(min = 60.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
        ) {
            Text(section.nameIn(language), style = MaterialTheme.typography.titleLarge)
            val contents = draft.contents(section.stocks, section.id).map { it.labelIn(language) } + draft.productsIn(section.id.orEmpty())
            Text(
                contents.joinToString().ifEmpty { stringResource(R.string.section_nothing) },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        section.aisle?.let { Text(stringResource(R.string.aisle, it), Modifier.padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium) }
        if (movable) {
            val change by rememberUpdatedState(onChange)
            Icon(
                painterResource(R.drawable.ic_drag),
                null,
                Modifier
                    .pointerInput(key) {
                        detectVerticalDragGestures(
                            onDragStart = { reordering.start(key) },
                            onDragEnd = reordering::stop,
                            onDragCancel = reordering::stop,
                        ) { pointer, distance ->
                            pointer.consume()
                            reordering.drag(distance) { target -> change { it.move(Reordering.indexOf(key, it), Reordering.indexOf(target, it)) } }
                        }
                    }
                    .padding(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Dragging one row of the list past the others. */
private class Reordering(private val list: LazyListState) {
    var key by mutableStateOf<String?>(null)
        private set

    /** How far the row is from its place in the list. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** What the list looked like before the last move. Until it is laid out again, nobody knows where the rows are. */
    private var outdated: LazyListLayoutInfo? = null

    fun start(key: String) {
        this.key = key
        offset = 0f
    }

    fun stop() {
        key = null
        offset = 0f
    }

    /** [onMove] gets the key of the row whose place the dragged one takes. */
    fun drag(distance: Float, onMove: (String) -> Unit) {
        offset += distance
        val layout = list.layoutInfo
        if (layout === outdated) return
        val rows = layout.visibleItemsInfo
        val row = rows.find { it.key == key } ?: return
        val middle = row.offset + row.size / 2 + offset
        val target = rows.find { it.key != key && isSection(it.key) && middle >= it.offset && middle < it.offset + it.size }
        // Only once it is past the middle of the other row, or rows of different heights would keep trading places.
        val past = target != null && if (target.offset > row.offset) middle > target.offset + target.size / 2 else middle < target.offset + target.size / 2
        if (target != null && past) {
            offset += if (target.offset > row.offset) -target.size else target.size
            // The list would otherwise scroll along with its first row.
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
            outdated = layout
            onMove(target.key.toString())
        }
        // Near the edge, bring more of the list into view.
        val edge = row.size
        val end = layout.viewportEndOffset
        if (middle < edge && distance < 0 || middle > end - edge && distance > 0) offset += list.dispatchRawDelta(distance)
    }

    companion object {
        private const val PREFIX = "section-"
        private fun isSection(key: Any) = key.toString().startsWith(PREFIX)
        fun key(section: SectionEntry) = PREFIX + section.id
        fun indexOf(key: String, draft: StoreDraft) = draft.sections.indexOfFirst { key(it) == key }
    }
}

/** What is still to do, in the words of the editor instead of those of the file format. */
@Composable
internal fun explain(draft: StoreDraft, planOnly: Boolean = false): List<String> {
    val problems = remember(draft.sections, draft.file.map, draft.file.name.isNullOrBlank()) { draft.problems() }
    val language = shownLanguage()
    fun names(kind: Kind) = problems.filter { it.kind == kind }.joinToString { draft.section(it.args[1].toString())?.nameIn(language).orEmpty() }
    return problems.distinctBy(StoreProblem::kind).mapNotNull {
        when (it.kind) {
            Kind.NO_NAME -> if (planOnly) null else stringResource(R.string.todo_name)
            Kind.NO_SECTIONS -> if (planOnly) null else stringResource(R.string.todo_sections)
            Kind.MAP_WITHOUT_ENTRANCE -> stringResource(R.string.todo_entrance)
            Kind.MAP_WITHOUT_CHECKOUT -> stringResource(R.string.todo_checkout)
            Kind.SECTION_NOT_ON_MAP -> stringResource(R.string.todo_place, names(it.kind))
            Kind.SECTION_UNREACHABLE -> stringResource(R.string.todo_reach, names(it.kind))
            else -> it.text()
        }
    }
}
