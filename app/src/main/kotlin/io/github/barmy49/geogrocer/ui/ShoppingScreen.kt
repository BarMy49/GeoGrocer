package io.github.barmy49.geogrocer.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.ShoppingUi
import io.github.barmy49.geogrocer.ShoppingViewModel
import io.github.barmy49.geogrocer.core.ItemText
import io.github.barmy49.geogrocer.core.Run
import io.github.barmy49.geogrocer.core.Section
import io.github.barmy49.geogrocer.core.ShoppingItem
import io.github.barmy49.geogrocer.core.Stop
import io.github.barmy49.geogrocer.core.Store
import io.github.barmy49.geogrocer.core.Trip
import io.github.barmy49.geogrocer.core.Unplaced
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest

@Composable
fun ShoppingScreen(
    ui: ShoppingUi,
    viewModel: ShoppingViewModel,
    snackbar: SnackbarHostState,
    onStores: () -> Unit,
    onCreateStore: () -> Unit,
    onImport: () -> Unit,
    onStatistics: () -> Unit,
    onSettings: () -> Unit,
    onSpeedrun: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val store = ui.store
    val trip = ui.trip
    val language = shownLanguage()
    val run = ui.state.run
    val skip = if (run?.speedrun == true) viewModel::skip else null

    Scaffold(
        topBar = {
            Column {
                Header(ui, onStores, onStatistics, onSettings, viewModel::clearBasket, viewModel::clearAll)
                RunBar(ui, onTimer = { viewModel.startRun(speedrun = false) }, onSpeedrun = onSpeedrun, onFinish = viewModel::finishRun)
            }
        },
        bottomBar = {
            val resources = LocalResources.current
            val preview = remember(ui, resources, language) {
                { text: String ->
                    val section = ui.sectionOf(text)?.nameIn(language)
                    when {
                        store == null || ItemText.splitList(text).size != 1 -> null
                        section != null -> resources.getString(R.string.add_preview, section)
                        else -> resources.getString(R.string.add_preview_unknown)
                    }
                }
            }
            AddBar(stringResource(R.string.add_hint), stringResource(R.string.add), preview, viewModel::add) {
                // With nothing typed there is nothing to add, so the button listens instead.
                VoiceButton({ viewModel.addSpoken(it, language) }, viewModel::voiceUnavailable, it)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val sideBySide = maxWidth >= 720.dp && store?.floor != null
            Row {
                if (sideBySide) {
                    Column(
                        Modifier
                            .weight(1.2f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) { MapPanel(store, trip!!, ui.state.frozenLast, viewModel::setFrozenLast) }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (ui.state.sampleList) item(key = "sample") { SampleNote(viewModel::clearAll) }
                    if (store == null || trip == null) {
                        item(key = "no-store") { NoStore(onCreateStore, onImport) }
                        plainList(ui.state.items - ui.state.skipped.toSet(), viewModel::setTicked, skip) { editing = it.id }
                    } else {
                        if (!sideBySide && store.floor != null) {
                            item(key = "map") {
                                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                                    MapPanel(store, trip, ui.state.frozenLast, viewModel::setFrozenLast)
                                }
                            }
                        }
                        if (ui.state.items.isEmpty()) item(key = "empty") { EmptyList(store) }
                        if (trip.unplaced.isNotEmpty()) unplaced(trip.unplaced, viewModel::setTicked, skip) { editing = it.id }
                        for (stop in trip.stops) stop(stop, viewModel::setTicked, skip) { editing = it.id }
                    }
                    if (run != null && ui.state.skipped.isNotEmpty()) skipped(ui.state.skipped, run, viewModel::setTicked, viewModel::unskip)
                    if (trip != null && trip.basket.isNotEmpty()) basket(trip.basket, viewModel::setTicked, viewModel::clearBasket) { editing = it.id }
                }
            }
        }
    }

    ui.state.items.find { it.id == editing }?.let { item ->
        val current = trip?.stops?.find { item in it.items }?.section?.id ?: ui.sectionOf(item.text)?.id
        ItemSheet(
            item = item,
            store = store,
            currentSectionId = current,
            onRename = { viewModel.rename(item.id, it) },
            onPlace = { text, section -> viewModel.place(text, section) },
            onRemove = { viewModel.remove(item) },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun Header(
    ui: ShoppingUi,
    onStores: () -> Unit,
    onStatistics: () -> Unit,
    onSettings: () -> Unit,
    onClearBasket: () -> Unit,
    onClearAll: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = TagYellow, contentColor = TagInk) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier
                        .clickable(onClickLabel = stringResource(R.string.change_store), role = Role.Button, onClick = onStores)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        ui.store?.name ?: stringResource(R.string.no_store),
                        Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 2.dp))
                }
                Text(summary(ui), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
            Box(Modifier.align(Alignment.Top)) {
                IconButton({ menu = true }) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        { Text(stringResource(R.string.statistics)) },
                        {
                            menu = false
                            onStatistics()
                        },
                    )
                    DropdownMenuItem(
                        { Text(stringResource(R.string.settings)) },
                        {
                            menu = false
                            onSettings()
                        },
                    )
                    DropdownMenuItem(
                        { Text(stringResource(R.string.menu_clear_basket)) },
                        {
                            menu = false
                            onClearBasket()
                        },
                        enabled = ui.state.items.any { it.ticked },
                    )
                    DropdownMenuItem(
                        { Text(stringResource(R.string.menu_clear_all)) },
                        {
                            menu = false
                            onClearAll()
                        },
                        enabled = ui.state.items.isNotEmpty(),
                    )
                    val otherLanguage = LocaleListCompat.forLanguageTags(stringResource(R.string.other_language_tag))
                    DropdownMenuItem(
                        { Text(stringResource(R.string.other_language)) },
                        {
                            menu = false
                            AppCompatDelegate.setApplicationLocales(otherLanguage)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun summary(ui: ShoppingUi): String {
    val left = ui.state.open.size
    if (left == 0) return stringResource(R.string.list_empty)
    val stops = ui.trip?.stops?.size ?: 0
    return listOfNotNull(
        pluralStringResource(R.plurals.items, left, left),
        if (stops > 0) pluralStringResource(R.plurals.stops, stops, stops) else null,
        ui.trip?.metres?.let { stringResource(R.string.metres, it) },
    ).joinToString(stringResource(R.string.separator))
}

@Composable
private fun MapPanel(store: Store, trip: Trip, frozenLast: Boolean, onFrozenLast: (Boolean) -> Unit) {
    var tapped by remember(store) { mutableStateOf<Section?>(null) }
    FloorPlanView(store, store.floor ?: return, trip, { tapped = if (tapped == it) null else it })
    tapped?.let {
        val aisle = it.aisle?.let { aisle -> stringResource(R.string.aisle, aisle) }
        Text(listOfNotNull(it.nameIn(shownLanguage()), aisle).joinToString(stringResource(R.string.separator)), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
    }

    val saved = (trip.metresAsWritten ?: 0) - (trip.metres ?: 0)
    if (saved >= 20) {
        Text(stringResource(R.string.shorter, saved), Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    if (frozenLast || trip.hasFrozen && trip.stops.size > 1) {
        FilterChip(frozenLast, { onFrozenLast(!frozenLast) }, { Text(stringResource(R.string.frozen_last)) })
    }
}

private fun LazyListScope.unplaced(items: List<Unplaced>, onTick: (Long, Boolean) -> Unit, onSkip: ((ShoppingItem) -> Unit)?, onEdit: (ShoppingItem) -> Unit) {
    item(key = "unplaced") {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.unplaced_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.unplaced_body), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    items(items, key = { it.item.id }) { (item, category) ->
        ItemRow(item, onTick, note = category?.let { stringResource(R.string.unplaced_category, it.labelIn(shownLanguage())) }) {
            TextButton({ onEdit(item) }) { Text(stringResource(R.string.choose_section)) }
            if (onSkip != null) SkipButton(item, onSkip)
        }
    }
}

private fun LazyListScope.stop(stop: Stop, onTick: (Long, Boolean) -> Unit, onSkip: ((ShoppingItem) -> Unit)?, onEdit: (ShoppingItem) -> Unit) {
    item(key = "stop-${stop.section.id}") {
        val colors = MaterialTheme.colorScheme
        val next = stop.number == 1
        Row(
            Modifier
                .animateItem()
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 2.dp)
                .semantics(mergeDescendants = true) { heading() },
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .background(if (next) colors.tertiary else colors.onSurface, RoundedCornerShape(16.dp)),
                Alignment.Center,
            ) { Text(stop.number.toString(), color = if (next) colors.onTertiary else colors.surface, style = MaterialTheme.typography.titleMedium) }
            Text(stop.section.nameIn(shownLanguage()), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            stop.section.aisle?.let {
                Text(stringResource(R.string.aisle, it), color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    items(stop.items, key = { it.id }) { ItemRow(it, onTick) { SkipOrEdit(it, onSkip, onEdit) } }
}

private fun LazyListScope.basket(items: List<ShoppingItem>, onTick: (Long, Boolean) -> Unit, onClear: () -> Unit, onEdit: (ShoppingItem) -> Unit) {
    item(key = "basket") {
        Column(
            Modifier
                .animateItem()
                .padding(top = 24.dp),
        ) {
            HorizontalDivider()
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.basket),
                    Modifier
                        .weight(1f)
                        .semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClear) { Text(stringResource(R.string.clear)) }
            }
        }
    }
    items(items, key = { it.id }) { ItemRow(it, onTick) { EditButton(it, onEdit) } }
}

/** Without a store there is nothing to sort by, but the list still works. */
private fun LazyListScope.plainList(items: List<ShoppingItem>, onTick: (Long, Boolean) -> Unit, onSkip: ((ShoppingItem) -> Unit)?, onEdit: (ShoppingItem) -> Unit) {
    if (items.isEmpty()) return
    item(key = "plain") {
        Text(stringResource(R.string.your_list), Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge)
    }
    items(items, key = { it.id }) { ItemRow(it, onTick) { SkipOrEdit(it, onSkip, onEdit) } }
}

/** What was given up on in this speedrun, and what that cost. It can still be found or put back. */
private fun LazyListScope.skipped(items: List<ShoppingItem>, run: Run, onTick: (Long, Boolean) -> Unit, onPutBack: (Long) -> Unit) {
    item(key = "skipped") {
        Column(
            Modifier
                .animateItem()
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
        ) {
            Text(stringResource(R.string.skipped), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.skipped_body), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    items(items, key = { it.id }) { item ->
        ItemRow(item, onTick, note = run.skips[item.id]?.let { signedClock(it.penalty) }) {
            TextButton({ onPutBack(item.id) }) { Text(stringResource(R.string.skipped_put_back)) }
        }
    }
}

@Composable
private fun LazyItemScope.ItemRow(item: ShoppingItem, onTick: (Long, Boolean) -> Unit, note: String? = null, action: @Composable () -> Unit) {
    val text = remember(item.text) { ItemText.parse(item.text) }
    val color = if (item.ticked) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
    Row(
        Modifier
            .animateItem()
            .fillMaxWidth()
            .toggleable(item.ticked, role = Role.Checkbox) { onTick(item.id, it) }
            .heightIn(min = 52.dp)
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(item.ticked, onCheckedChange = null)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Text(text.name, color = color, textDecoration = if (item.ticked) TextDecoration.LineThrough else null, style = MaterialTheme.typography.bodyLarge)
            note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
        text.quantity?.let { Text(it, color = color, style = MaterialTheme.typography.titleMedium) }
        action()
    }
}

/** While racing there is no time to edit, but maybe a reason to give up on an item. */
@Composable
private fun SkipOrEdit(item: ShoppingItem, onSkip: ((ShoppingItem) -> Unit)?, onEdit: (ShoppingItem) -> Unit) {
    if (onSkip != null && !item.ticked) SkipButton(item, onSkip) else EditButton(item, onEdit)
}

@Composable
private fun SkipButton(item: ShoppingItem, onSkip: (ShoppingItem) -> Unit) {
    IconButton({ onSkip(item) }) { Icon(painterResource(R.drawable.ic_skip), stringResource(R.string.skip_item, item.text)) }
}

@Composable
private fun EditButton(item: ShoppingItem, onEdit: (ShoppingItem) -> Unit) {
    IconButton({ onEdit(item) }) {
        Icon(
            painterResource(R.drawable.ic_edit),
            stringResource(R.string.edit_item, item.text),
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The field at the bottom that adds to a list. [preview] says what will become of the text typed so far, or nothing.
 * [emptyButton] takes the place of the button while the field is empty.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun AddBar(hint: String, action: String, preview: (String) -> String?, onAdd: (String) -> Unit, emptyButton: @Composable (Modifier) -> Unit) {
    val field = rememberTextFieldState()
    val blank = field.text.isBlank()
    val outcome by produceState<String?>(null, preview) {
        snapshotFlow { field.text.toString() }
            .mapLatest { text -> if (text.isBlank()) null else preview(text) }
            .flowOn(Dispatchers.Default)
            .collect { value = it }
    }
    fun submit() {
        if (field.text.isBlank()) return
        onAdd(field.text.toString())
        field.clearText()
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        ) {
            outcome?.let { Text(it, Modifier.padding(bottom = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    state = field,
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            // Enter on a hardware keyboard.
                            (event.key == Key.Enter && !event.isShiftPressed).also { if (it && event.type == KeyEventType.KeyDown) submit() }
                        },
                    placeholder = { Text(hint) },
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    // Stays open, so the next item can be typed straight away.
                    onKeyboardAction = { submit() },
                )
                val button = Modifier
                    .padding(start = 8.dp)
                    .size(52.dp)
                if (blank) emptyButton(button) else FilledIconButton(::submit, button) { Icon(painterResource(R.drawable.ic_add), action) }
            }
        }
    }
}

@Composable
private fun SampleNote(onClear: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.sample_note), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClear) { Text(stringResource(R.string.sample_clear)) }
    }
}

@Composable
private fun EmptyList(store: Store) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.empty_body, store.name), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NoStore(onCreate: () -> Unit, onImport: () -> Unit) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.empty_no_store), style = MaterialTheme.typography.bodyLarge)
        Button(onCreate) { Text(stringResource(R.string.store_create)) }
        OutlinedButton(onImport) { Text(stringResource(R.string.import_store)) }
    }
}
