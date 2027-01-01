package io.github.barmy49.geogrocer

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import io.github.barmy49.geogrocer.core.Run
import io.github.barmy49.geogrocer.core.RunRecord
import io.github.barmy49.geogrocer.core.ShoppingItem
import io.github.barmy49.geogrocer.core.StoreDraft
import io.github.barmy49.geogrocer.core.StoreFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

/** Everything the app remembers. */
@Serializable
data class AppState(
    val stores: List<SavedStore> = emptyList(),
    val activeStoreId: String? = null,
    val items: List<ShoppingItem> = emptyList(),
    val nextItemId: Long = 1,
    val frozenLast: Boolean = false,
    /** False until the sample list was added on first launch. */
    val welcomed: Boolean = false,
    /** Which version of the bundled stores is among [stores]. 0 is before there were real ones. */
    val bundledStores: Int = 0,
    val sampleList: Boolean = false,
    /** The trip being timed. It stays until its [result] is saved, so that the shopper can carry on after all. */
    val run: Run? = null,
    /** Set while the victory screen is showing. */
    val result: RunRecord? = null,
    /** Every saved trip, oldest first. */
    val history: List<RunRecord> = emptyList(),
    /** Seconds that a skipped item adds to a speedrun. */
    val skipPenalty: Int = 30,
    /** The store being made or changed, so that it is still there when the phone closes the app in the middle of it. */
    val draft: StoreDraft? = null,
) {
    /** The items given up on in this speedrun. They are still on the list when it is over. */
    val skipped: List<ShoppingItem> get() = items.filter { it.id in run?.skips.orEmpty() }

    /** The items still to get. */
    val open: List<ShoppingItem> get() = items.filter { !it.ticked && it.id !in run?.skips.orEmpty() }

    val activeStore: SavedStore? get() = stores.find { it.file.id == activeStoreId } ?: stores.firstOrNull()
}

/**
 * [corrections] are the sections the shopper chose by hand, item name to section id.
 *
 * [custom] is for stores that the shopper imported, made or changed. An update of the app leaves those alone,
 * even if they have the id of a store that it comes with.
 */
@Serializable
data class SavedStore(val file: StoreFile, val corrections: Map<String, String> = emptyMap(), val custom: Boolean = false)

private object AppStateSerializer : Serializer<AppState> {
    private val json = Json { ignoreUnknownKeys = true }
    override val defaultValue = AppState()

    override suspend fun readFrom(input: InputStream): AppState = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        throw CorruptionException("The saved state is unreadable", e)
    }

    override suspend fun writeTo(t: AppState, output: OutputStream) = output.write(json.encodeToString(t).encodeToByteArray())
}

val Context.appState: DataStore<AppState> by dataStore(
    fileName = "state.json",
    serializer = AppStateSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { AppState() },
)
