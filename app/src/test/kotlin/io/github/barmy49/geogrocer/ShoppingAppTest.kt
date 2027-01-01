package io.github.barmy49.geogrocer

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.barmy49.geogrocer.core.StoreFile
import io.github.barmy49.geogrocer.core.StoreImport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Drives the real activity: view model, storage and screens together. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class ShoppingAppTest {
    /** The app keeps one state file per process, so every test starts by emptying it. */
    @get:Rule(order = 0)
    val firstLaunch = object : ExternalResource() {
        override fun before() {
            runBlocking { ApplicationProvider.getApplicationContext<Context>().appState.updateData { AppState() } }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    private fun waitUntilGone(text: String) = compose.waitUntilDoesNotExist(hasText(text, substring = true), 10_000)

    private fun add(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.onNode(hasSetTextAction()).performImeAction()
    }

    private fun startOwnList() {
        waitFor("Start my own list")
        compose.onNodeWithText("Start my own list").performClick()
        waitFor("What do you need?")
    }

    /** The route as the floor plan reads it out: "1 Vegetables, 2 Bakery". */
    private fun route(): String {
        val plan = compose.onNode(hasContentDescription("Floor plan of", substring = true)).fetchSemanticsNode()
        return plan.config[SemanticsProperties.ContentDescription].single().substringAfter("Route: ", "")
    }

    private fun waitForRoute(expected: String) {
        runCatching { compose.waitUntil(timeoutMillis = 5_000) { route() == expected } }
        assertEquals(expected, route())
    }

    /** A file that another app offers through a content provider. */
    private fun sharedFile(content: String): Uri {
        TestFiles.file = File.createTempFile("store", ".json").apply { writeText(content) }
        Robolectric.buildContentProvider(TestFiles::class.java).create("test.files")
        return Uri.parse("content://test.files/store.json")
    }

    private fun import(json: String) {
        val uri = sharedFile(json)
        compose.activityRule.scenario.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent(Intent.ACTION_VIEW, uri))
        }
    }

    @Test
    fun `first launch shows a sorted sample list`() {
        waitFor("Biedronka Trawiasta")
        waitFor("13 items")
        assertTrue(route(), route().startsWith("1 "))
    }

    @Test
    fun `items are sorted by the way through the store as they are added`() {
        startOwnList()
        add("beer, ice cream, carrots, 1,5 kg apples")
        waitForRoute("1 Fruit, 2 Vegetables, 3 Beer, wine & spirits, 4 Freezers")
        waitFor("1,5 kg")
    }

    @Test
    fun `brands go to the shelf of what they are`() {
        startOwnList()
        add("Tyskie, Łaciate 3,2%, Ptasie mleczko, Domestos")
        waitForRoute("1 Dairy & eggs, 2 Sweets & biscuits, 3 Beer, wine & spirits, 4 Cleaning & paper")
    }

    @Test
    fun `the source of the product names is credited`() {
        waitFor("Biedronka Trawiasta")
        compose.onNodeWithText("Biedronka Trawiasta").performClick()
        waitFor("Open Food Facts")
    }

    @Test
    fun `ticking an item moves on to the next stop and it can be unticked again`() {
        startOwnList()
        add("beer, carrots")
        waitForRoute("1 Vegetables, 2 Beer, wine & spirits")
        compose.onNodeWithText("carrots").performClick()
        waitForRoute("1 Beer, wine & spirits")
        waitFor("In the basket")
        compose.onNodeWithText("carrots").assertIsOn().performClick()
        waitUntilGone("In the basket")
    }

    @Test
    fun `an unknown item asks for its section once and is remembered`() {
        startOwnList()
        add("gizmo")
        waitFor("Where are these?")
        compose.onNodeWithText("Choose section").performClick()
        waitFor("Where is it in Biedronka Trawiasta?")
        compose.onNode(hasText("Bakery") and hasClickAction()).performClick()
        waitForRoute("1 Bakery")
        compose.onNodeWithContentDescription("Edit gizmo").performClick()
        compose.onNodeWithText("Remove from list").performClick()
        waitFor("What do you need?")
        add("3 gizmos")
        waitForRoute("1 Bakery")
    }

    @Test
    fun `clearing the list can be undone`() {
        startOwnList()
        waitFor("Undo")
        compose.onNodeWithText("Undo").performClick()
        waitFor("13 items")
    }

    @Test
    fun `another store sorts the same list its own way`() {
        startOwnList()
        add("bread, milk, crisps")
        waitForRoute("1 Dairy & eggs, 2 Bakery, 3 Crisps & nuts")
        compose.onNodeWithText("Biedronka Trawiasta").performClick()
        compose.onNodeWithText("Lidl Poleska").performClick()
        waitForRoute("1 Bakery, 2 Milk & yoghurt, 3 Crisps & nuts")
    }

    @Test
    fun `a store file opened from another app is imported and selected`() {
        waitFor("Biedronka Trawiasta")
        import("""{ "format": "geogrocer-store", "name": "Kiosk", "sections": [{ "id": "D", "stocks": ["dairy"] }], "map": ["#D#", "@.$"] }""")
        waitFor("Kiosk is ready")
        compose.onNodeWithText("OK").performClick()
        waitForRoute("1 D")
    }

    @Test
    fun `a broken store file explains itself and changes nothing`() {
        waitFor("Biedronka Trawiasta")
        import("""{ "format": "geogrocer-store", "name": "Kiosk", "sections": [{ "id": "D" }], "map": ["#D#", "@.."] }""")
        waitFor("This file could not be imported")
        waitFor("The map has no checkout")
        compose.onNodeWithText("OK").performClick()
        waitFor("Biedronka Trawiasta")
    }

    @Test
    fun `an exported store carries what was learned about it`() {
        startOwnList()
        add("gizmo")
        waitFor("Choose section")
        compose.onNodeWithText("Choose section").performClick()
        compose.onNode(hasText("Bakery") and hasClickAction()).performClick()
        waitForRoute("1 Bakery")
        val uri = sharedFile("this is longer than nothing and has to be overwritten")
        compose.activityRule.scenario.onActivity { activity ->
            val viewModel = ViewModelProvider(activity)[ShoppingViewModel::class.java]
            viewModel.exportStore(viewModel.ui.value!!.state.activeStore!!, uri)
        }
        waitFor("Saved Biedronka Trawiasta")
        val exported = StoreFile.read(TestFiles.file.readText()) as StoreImport.Accepted
        assertEquals("B", exported.store.file.products["gizmo"])
    }

    @Test
    fun `without any store the list still works`() {
        waitFor("Biedronka Trawiasta")
        compose.onNodeWithText("Biedronka Trawiasta").performClick()
        repeat(3) { left ->
            compose.onAllNodes(hasContentDescription("More"))[0].performClick()
            compose.onNodeWithText("Remove store").performClick()
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasContentDescription("More")).fetchSemanticsNodes().size == 2 - left }
        }
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Your list")
        compose.onNodeWithText("Bread").performClick()
        waitFor("12 items")
        compose.onNodeWithText("Bread").assertIsOn()
    }
}

class TestFiles : ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    override fun getType(uri: Uri) = "application/json"
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        lateinit var file: File
    }
}
