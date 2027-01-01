package io.github.barmy49.geogrocer

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.barmy49.geogrocer.core.ShoppingItem
import io.github.barmy49.geogrocer.core.StoreFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Starts the app with what an earlier version of it saved. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class BundledStoresTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun saved(id: String, name: String, corrections: Map<String, String> = emptyMap()) =
        SavedStore(StoreFile(StoreFile.FORMAT, StoreFile.VERSION, id, name, sections = listOf(StoreFile.SectionEntry("D", stocks = listOf("dairy")))), corrections)

    @get:Rule(order = 0)
    val earlierVersion = object : ExternalResource() {
        override fun before() {
            val stores = listOf(
                saved("example-supermarket", "Example Supermarket"),
                saved("kiosk", "Kiosk", mapOf("gizmo" to "D")),
                saved("lidl-bialystok-poleska", "Lidl", mapOf("gizmo" to "B", "gadget" to "gone")),
                saved("auchan-bialystok-hetmanska", "My Auchan").copy(custom = true),
            )
            val state = AppState(stores, "example-supermarket", listOf(ShoppingItem(1, "milk")), nextItemId = 2, welcomed = true)
            runBlocking { context.appState.updateData { state } }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `an update brings the new stores and keeps the list and the stores of the shopper`() {
        compose.waitUntilAtLeastOneExists(hasText("Biedronka Trawiasta", substring = true), 10_000)
        compose.waitUntilAtLeastOneExists(hasText("milk"), 10_000)
        val stores = runBlocking { context.appState.data.first() }.stores
        assertEquals(listOf("Biedronka Trawiasta", "My Auchan", "Lidl Poleska", "Kiosk"), stores.map { it.file.name })
        assertEquals(listOf(emptyMap(), emptyMap(), mapOf("gizmo" to "B"), mapOf("gizmo" to "D")), stores.map { it.corrections })
    }
}
