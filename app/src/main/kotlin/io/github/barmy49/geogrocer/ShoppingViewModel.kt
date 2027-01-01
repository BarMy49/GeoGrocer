package io.github.barmy49.geogrocer

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.barmy49.geogrocer.core.ItemMatcher
import io.github.barmy49.geogrocer.core.ItemText
import io.github.barmy49.geogrocer.core.Run
import io.github.barmy49.geogrocer.core.RunRecord
import io.github.barmy49.geogrocer.core.RunSize
import io.github.barmy49.geogrocer.core.Section
import io.github.barmy49.geogrocer.core.ShoppingItem
import io.github.barmy49.geogrocer.core.Store
import io.github.barmy49.geogrocer.core.StoreDraft
import io.github.barmy49.geogrocer.core.StoreFile
import io.github.barmy49.geogrocer.core.StoreImport
import io.github.barmy49.geogrocer.core.StoreProblem
import io.github.barmy49.geogrocer.core.Trip
import io.github.barmy49.geogrocer.core.TripPlanner
import io.github.barmy49.geogrocer.core.best
import io.github.barmy49.geogrocer.core.splitSpoken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/** What the screens show. [store] and [trip] are null while there is no store. */
data class ShoppingUi(
    val state: AppState,
    val store: Store?,
    val trip: Trip?,
    private val planner: TripPlanner?,
) {
    /** The section an item with this text belongs in. */
    fun sectionOf(text: String): Section? = planner?.sectionFor(text)

    /** How many items the timed trip is about: those collected or skipped since the start and those still to get. */
    val runItems: Int = (state.run?.done ?: 0) + state.open.size

    /** The time to beat in this store with a list of this size. */
    val best: RunRecord? = state.history.best(store?.id, RunSize.of(runItems))

    internal fun finish(run: Run, now: Long, left: Int, language: String): RunRecord = run.finish(now, left, planner, language)

    internal fun next(state: AppState): ShoppingUi {
        // While a store is being edited nothing changes for the list.
        if (state.copy(draft = this.state.draft) == this.state) return copy(state = state)
        val saved = state.activeStore
        val sameStore = saved != null && saved == this.state.activeStore
        val store = if (sameStore) store else (saved?.file?.check() as? StoreImport.Accepted)?.store
        val planner = if (sameStore) planner else store?.let { TripPlanner(it, saved?.corrections.orEmpty()) }
        // A trip through another store says nothing about this one.
        val previous = trip.takeIf { saved?.file == this.state.activeStore?.file }
        return ShoppingUi(state, store, planner?.plan(state.items - state.skipped.toSet(), state.frozenLast, System.currentTimeMillis(), previous), planner)
    }
}

sealed interface Notice {
    data class ItemsChanged(val message: Int, val argument: String?, val before: List<ShoppingItem>) : Notice
    /** What was understood from a dictated list. [replaced] are the items that were on the list before under one of the [ids]. */
    data class ItemsHeard(val texts: List<String>, val ids: Set<Long>, val replaced: List<ShoppingItem>) : Notice
    data class StoreRemoved(val store: SavedStore) : Notice
    data class StoreChanged(val before: SavedStore, val name: String) : Notice
    /** [penalty] in milliseconds. */
    data class ItemSkipped(val id: Long, val name: String, val penalty: Long) : Notice
    data class RunDropped(val message: Int, val run: Run, val result: RunRecord?) : Notice
    data class RecordRemoved(val record: RunRecord) : Notice
    data class Message(val message: Int, val argument: String? = null) : Notice
}

sealed interface ImportReport {
    data class Done(val store: Store, val replaced: Boolean, val warnings: List<StoreProblem>) : ImportReport
    data class Failed(val errors: List<StoreProblem>) : ImportReport
    data class Unreadable(val message: Int) : ImportReport
}

class ShoppingViewModel(private val app: Application) : AndroidViewModel(app) {
    private val data = app.appState

    val ui: StateFlow<ShoppingUi?> = data.data
        .filter { it.welcomed && it.bundledStores >= BUNDLED_VERSION }
        .runningFold(null as ShoppingUi?) { shown, state -> (shown ?: ShoppingUi(AppState(), null, null, null)).next(state) }
        .mapNotNull { it }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)
    val notices = noticeChannel.receiveAsFlow()

    private val importQueue = MutableStateFlow(emptyList<ImportReport>())

    /** One report for each imported file, shown one after the other. */
    val importReports = importQueue.asStateFlow()

    /** The store being made or changed. The editor is open while there is one. */
    var draft: StoreDraft? by mutableStateOf(null)
        private set
    private var draftWriter: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            data.updateData { it.welcome().addBundledStores() }
        }
        viewModelScope.launch {
            val unfinished = data.data.first().draft
            if (draft == null) draft = unfinished
        }
    }

    private fun AppState.welcome(): AppState {
        if (welcomed) return this
        val items = app.resources.getStringArray(R.array.sample_list).mapIndexed { index, text -> ShoppingItem(index + 1L, text) }
        return copy(items = items, nextItemId = items.size + 1L, welcomed = true, sampleList = true)
    }

    /** Puts the stores that come with the app first, in place of the ones an earlier version came with. */
    private fun AppState.addBundledStores(): AppState {
        if (bundledStores >= BUNDLED_VERSION) return this
        val bundled = BUNDLED.map { name ->
            val store = (StoreFile.read(app.assets.open("stores/$name.json").reader().readText()) as StoreImport.Accepted).store
            stores.find { it.file.id == store.id }.let { if (it?.custom == true) it else it.replacedBy(store) }
        }
        val gone = RETIRED + bundled.map { it.file.id }
        val all = bundled + stores.filterNot { it.file.id in gone }
        val active = all.find { it.file.id == activeStoreId } ?: all.first()
        return copy(stores = all, activeStoreId = active.file.id, bundledStores = BUNDLED_VERSION)
    }

    /** The new version of a store, with the corrections that still make sense in it. */
    private fun SavedStore?.replacedBy(store: Store) =
        SavedStore(store.file, this?.corrections.orEmpty().filterValues { store.section(it) != null })

    private fun update(change: (AppState) -> AppState) {
        viewModelScope.launch { data.updateData(change) }
    }

    private fun updateItems(change: (List<ShoppingItem>) -> List<ShoppingItem>) = update { it.copy(items = change(it.items)) }

    /** Adds one item or a whole pasted list. */
    fun add(text: String) {
        val entries = ItemText.splitList(text).ifEmpty { listOf(text.trim()).filter { it.isNotEmpty() } }
        viewModelScope.launch {
            putOnList(entries).duplicates.firstOrNull()?.let { noticeChannel.send(Notice.Message(R.string.already_listed, it)) }
        }
    }

    /** Adds a dictated list and says what was understood, so that a mistake can be undone. */
    fun addSpoken(text: String, language: String) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.Default) {
                val store = ui.value?.state?.activeStore
                ItemMatcher(store?.run { file.products + corrections }.orEmpty()).splitSpoken(text, language)
            }
            val change = putOnList(entries)
            noticeChannel.send(
                when {
                    change.added.isNotEmpty() -> Notice.ItemsHeard(change.added.map { it.text }, change.added.map { it.id }.toSet(), change.replaced)
                    change.duplicates.isNotEmpty() -> Notice.Message(R.string.already_listed, change.duplicates.joinToString())
                    else -> Notice.Message(R.string.voice_nothing)
                },
            )
        }
    }

    fun voiceUnavailable() {
        noticeChannel.trySend(Notice.Message(R.string.voice_unavailable))
    }

    private class ListChange(val added: List<ShoppingItem>, val replaced: List<ShoppingItem>, val duplicates: List<String>)

    /** Something already on the list is not added twice. */
    private suspend fun putOnList(entries: List<String>): ListChange {
        lateinit var change: ListChange
        data.updateData { state ->
            val items = state.items.toMutableList()
            val duplicates = mutableListOf<String>()
            var id = state.nextItemId
            for (entry in entries) {
                val new = ItemText.parse(entry)
                val index = items.indexOfFirst { ItemText.parse(it.text).name.equals(new.name, ignoreCase = true) }
                when {
                    index < 0 -> items += ShoppingItem(id++, entry)
                    // Needed again, or needed in a new quantity.
                    items[index].ticked || new.quantity != null -> items[index] = ShoppingItem(items[index].id, entry)
                    else -> duplicates += new.name
                }
            }
            change = ListChange(items - state.items.toSet(), state.items - items.toSet(), duplicates)
            state.copy(items = items, nextItemId = id, run = state.run?.follow(state.items, items))
        }
        return change
    }

    fun setTicked(id: Long, ticked: Boolean) {
        val now = System.currentTimeMillis()
        update { state ->
            val items = state.items.map { if (it.id == id) it.copy(tickedAt = if (ticked) now else null) else it }
            val next = state.copy(items = items, run = state.run?.follow(state.items, items))
            // The last item in the basket stops the clock.
            if (ticked && next.open.isEmpty()) next.finished(now) else next
        }
    }

    /** Leaves an item out of the speedrun, for a price. Skipping the last one stops the clock, unless the basket is empty. */
    fun skip(item: ShoppingItem) {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            var penalty = 0L
            val state = data.updateData { state ->
                val run = state.run?.takeIf { it.speedrun } ?: return@updateData state
                penalty = state.skipPenalty * 1000L
                val next = state.copy(run = run.skip(item, now, penalty))
                if (next.open.isEmpty() && next.run?.picks?.isNotEmpty() == true) next.finished(now) else next
            }
            // The victory screen lists what was skipped.
            if (state.run != null && state.result == null) noticeChannel.send(Notice.ItemSkipped(item.id, ItemText.parse(item.text).name, penalty))
        }
    }

    fun unskip(id: Long) = update { it.copy(run = it.run?.unskip(id)) }

    fun setSkipPenalty(seconds: Int) = update { it.copy(skipPenalty = seconds) }

    private fun AppState.finished(now: Long): AppState {
        if (run == null || result != null) return this
        // Up to Android 12, the application itself does not know about a language chosen in the menu.
        val language = ContextCompat.getString(app, R.string.language_tag).substringBefore('-')
        return copy(result = ui.value?.finish(run, now, open.size, language))
    }

    fun startRun(speedrun: Boolean) {
        val now = System.currentTimeMillis()
        update { if (it.run == null) it.copy(run = Run(now, speedrun)) else it }
    }

    /** Stops the clock with items left on the list. With nothing in the basket there is no result to show. */
    fun finishRun() {
        val now = System.currentTimeMillis()
        if (ui.value?.state?.run?.picks?.isEmpty() == true) dropRun(R.string.run_stopped) else update { it.finished(now) }
    }

    /** The clock was never really stopped, so it also counts the time spent looking at the result. */
    fun resumeRun() = update { it.copy(result = null) }

    fun saveResult() = update { it.copy(run = null, result = null, history = it.history + listOfNotNull(it.result)) }

    fun discardResult() = dropRun(R.string.run_discarded)

    private fun dropRun(message: Int) {
        viewModelScope.launch {
            var before: AppState? = null
            data.updateData { state ->
                before = state
                state.copy(run = null, result = null)
            }
            before?.run?.let { noticeChannel.send(Notice.RunDropped(message, it, before.result)) }
        }
    }

    fun removeRecord(record: RunRecord) {
        update { it.copy(history = it.history - record) }
        noticeChannel.trySend(Notice.RecordRemoved(record))
    }

    fun rename(id: Long, text: String) {
        if (text.isNotBlank()) updateItems { items -> items.map { if (it.id == id) it.copy(text = text.trim()) else it } }
    }

    /** Puts an item in a section of this store, now and whenever it is on the list again. */
    fun place(itemText: String, sectionId: String) = update { state ->
        val name = ItemText.parse(itemText).name.lowercase()
        state.copy(stores = state.stores.map { if (it == state.activeStore) it.copy(corrections = it.corrections + (name to sectionId)) else it })
    }

    fun remove(item: ShoppingItem) = dropItems(R.string.removed, ItemText.parse(item.text).name) { it.id == item.id }
    fun clearBasket() = dropItems(R.string.basket_cleared) { it.ticked }
    fun clearAll() = dropItems(R.string.cleared) { true }

    private fun dropItems(message: Int, argument: String? = null, drop: (ShoppingItem) -> Boolean) {
        viewModelScope.launch {
            var before = emptyList<ShoppingItem>()
            data.updateData { state ->
                before = state.items
                state.items.filterNot(drop).let { state.copy(items = it, sampleList = state.sampleList && it.isNotEmpty()) }
            }
            noticeChannel.send(Notice.ItemsChanged(message, argument, before))
        }
    }

    /** Brings back what was dropped, without losing anything added since. */
    fun undo(notice: Notice) = update { state ->
        when (notice) {
            is Notice.ItemsChanged -> {
                val now = state.items.associateBy { it.id }
                state.copy(items = (notice.before.map { now[it.id] ?: it } + state.items).distinctBy { it.id })
            }
            is Notice.ItemsHeard -> {
                val replaced = notice.replaced.associateBy { it.id }
                val items = state.items.mapNotNull { if (it.id in notice.ids) replaced[it.id] else it }
                state.copy(items = items, run = state.run?.follow(state.items, items))
            }
            is Notice.StoreRemoved -> state.copy(stores = state.stores + notice.store, activeStoreId = notice.store.file.id)
            is Notice.StoreChanged -> state.copy(stores = state.stores.map { if (it.file.id == notice.before.file.id) notice.before else it })
            is Notice.ItemSkipped -> state.copy(run = state.run?.unskip(notice.id))
            is Notice.RunDropped -> if (state.run == null) state.copy(run = notice.run, result = notice.result) else state
            is Notice.RecordRemoved -> state.copy(history = (state.history + notice.record).sortedBy { it.startedAt })
            is Notice.Message -> state
        }
    }

    fun setFrozenLast(on: Boolean) = update { it.copy(frozenLast = on) }

    fun selectStore(id: String) = update { it.copy(activeStoreId = id) }

    fun removeStore(store: SavedStore) {
        update { it.copy(stores = it.stores.filterNot { saved -> saved.file.id == store.file.id }) }
        noticeChannel.trySend(Notice.StoreRemoved(store))
    }

    fun createStore() = edit(StoreDraft())
    fun editStore(store: SavedStore) = edit(StoreDraft.of(store.file, store.corrections))

    fun copyStore(store: SavedStore) {
        val copy = StoreDraft.of(store.file, store.corrections)
        edit(StoreDraft(copy.file.copy(id = null, name = ContextCompat.getString(app, R.string.store_copy_name).format(store.file.name))))
    }

    fun updateDraft(change: (StoreDraft) -> StoreDraft) {
        draft?.let { edit(change(it)) }
    }

    private fun edit(new: StoreDraft) {
        draft = new
        draftWriter?.cancel()
        draftWriter = viewModelScope.launch(Dispatchers.Default) {
            // Not for every letter that is typed.
            delay(300)
            data.updateData { it.copy(draft = new) }
        }
    }

    /** Whether closing the editor would lose something. */
    fun isDraftChanged(): Boolean {
        val original = ui.value?.state?.stores?.find { it.file.id == draft?.replaces }
        return draft != (original?.let { StoreDraft.of(it.file, it.corrections) } ?: StoreDraft())
    }

    fun discardDraft() {
        draftWriter?.cancel()
        draft = null
        update { it.copy(draft = null) }
    }

    /** Puts the finished store among the others. A new one is selected. Does nothing while something is missing. */
    fun saveDraft() {
        val taken = ui.value?.state?.stores.orEmpty().mapNotNull { it.file.id }.toSet()
        val store = draft?.finish(taken) ?: return
        draftWriter?.cancel()
        draft = null
        viewModelScope.launch {
            val new = SavedStore(store.file, custom = true)
            var before: SavedStore? = null
            data.updateData { state ->
                before = state.stores.find { it.file.id == store.id }
                if (before == null) {
                    state.copy(stores = state.stores + new, activeStoreId = store.id, draft = null)
                } else {
                    state.copy(stores = state.stores.map { if (it == before) new else it }, draft = null)
                }
            }
            noticeChannel.send(before?.let { Notice.StoreChanged(it, store.name) } ?: Notice.Message(R.string.store_saved, store.name))
        }
    }

    fun importStores(uris: List<Uri>) {
        viewModelScope.launch {
            for (uri in uris) import(uri).let { report -> importQueue.update { it + report } }
        }
    }

    fun dismissImportReport() {
        importQueue.update { it.drop(1) }
    }

    private suspend fun import(uri: Uri): ImportReport {
        val bytes = withContext(Dispatchers.IO) {
            try {
                app.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(MAX_FILE_BYTES + 1) }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        } ?: return ImportReport.Unreadable(R.string.import_unreadable)
        if (bytes.size > MAX_FILE_BYTES) return ImportReport.Unreadable(R.string.import_too_big)

        return when (val result = withContext(Dispatchers.Default) { StoreFile.read(bytes.decodeToString()) }) {
            is StoreImport.Rejected -> ImportReport.Failed(result.errors)
            is StoreImport.Accepted -> {
                var replaced = false
                data.updateData { state ->
                    val old = state.stores.find { it.file.id == result.store.id }
                    replaced = old != null
                    val new = old.replacedBy(result.store).copy(custom = true)
                    state.copy(
                        stores = if (old == null) state.stores + new else state.stores.map { if (it == old) new else it },
                        activeStoreId = result.store.id,
                    )
                }
                ImportReport.Done(result.store, replaced, result.warnings)
            }
        }
    }

    /** Writes the store with everything learned about it, ready to share. */
    fun exportStore(store: SavedStore, uri: Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    val text = store.file.copy(products = store.file.products + store.corrections).write()
                    app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) } != null
                } catch (_: IOException) {
                    false
                }
            }
            noticeChannel.send(if (saved) Notice.Message(R.string.store_saved, store.file.name) else Notice.Message(R.string.store_save_failed))
        }
    }

    private companion object {
        const val MAX_FILE_BYTES = 1_000_000
        val BUNDLED = listOf("biedronka-bialystok-trawiasta", "auchan-bialystok-hetmanska", "lidl-bialystok-poleska")

        /** Raise this whenever a bundled store changes, so that installed apps read the files again. */
        const val BUNDLED_VERSION = 2

        /** Stores that earlier versions came with. */
        val RETIRED = setOf("example-supermarket", "example-discounter", "example-corner-shop")
    }
}

private fun InputStream.readNBytesCompat(limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var size = 0
    while (size < limit) {
        val read = read(buffer, size, limit - size)
        if (read < 0) break
        size += read
    }
    return buffer.copyOf(size)
}
