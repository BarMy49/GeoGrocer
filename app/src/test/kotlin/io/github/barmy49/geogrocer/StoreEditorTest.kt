package io.github.barmy49.geogrocer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.barmy49.geogrocer.core.StoreDraft
import io.github.barmy49.geogrocer.core.StoreFile
import io.github.barmy49.geogrocer.core.StoreImport
import kotlinx.coroutines.flow.first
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

/** Makes and changes stores through the screens, the way a shopper would. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class StoreEditorTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @get:Rule(order = 0)
    val firstLaunch = object : ExternalResource() {
        override fun before() {
            runBlocking { context.appState.updateData { AppState() } }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    private fun waitUntilGone(text: String) = compose.waitUntilDoesNotExist(hasText(text, substring = true), 10_000)
    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()
    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))
    private fun state() = runBlocking { context.appState.data.first() }
    private fun store(name: String) = state().stores.single { it.file.name == name }

    private fun waitForState(condition: (AppState) -> Boolean) = compose.waitUntil(timeoutMillis = 10_000) {
        // Saving needs the main thread, which is this one.
        compose.waitForIdle()
        condition(state())
    }

    private fun openStores() {
        waitFor("Biedronka Trawiasta")
        compose.onNodeWithText("Biedronka Trawiasta").performClick()
        waitFor("Create a store")
    }

    /** From the menu of the store at [position] in the list. */
    private fun menu(position: Int, entry: String) {
        compose.onAllNodes(hasContentDescription("More"))[position].performClick()
        tap(entry)
    }

    private fun newStore(name: String) {
        openStores()
        tap("Create a store")
        waitFor("New store")
        field("Name of the store").performTextInput(name)
    }

    private fun addSection(name: String) {
        val bar = compose.onNode(hasSetTextAction() and hasText("Add a section, such as Dairy…"))
        bar.performTextInput(name)
        compose.onNode(hasSetTextAction() and hasText(name)).performImeAction()
    }

    private fun sharedFile(content: String): Uri {
        TestFiles.file = File.createTempFile("store", ".json").apply { writeText(content) }
        Robolectric.buildContentProvider(TestFiles::class.java).create("test.files")
        return Uri.parse("content://test.files/store.json")
    }

    /** Drags on the plan from the middle of one square to the middle of another. */
    private fun drag(fromX: Int, fromY: Int, toX: Int, toY: Int, width: Int, height: Int) {
        compose.onNodeWithTag("plan").performTouchInput {
            val cell = minOf(this.width / width.toFloat(), this.height / height.toFloat())
            val left = (this.width - cell * width) / 2
            val top = (this.height - cell * height) / 2
            fun at(x: Int, y: Int) = Offset(left + (x + 0.5f) * cell, top + (y + 0.5f) * cell)
            down(at(fromX, fromY))
            moveTo(at((fromX + toX) / 2, (fromY + toY) / 2))
            moveTo(at(toX, toY))
            up()
        }
    }

    @Test
    fun `a store made from a few names sorts the list`() {
        newStore("Kiosk")
        compose.onNode(hasSetTextAction() and hasText("Add a section, such as Dairy…")).performTextInput("Beers")
        waitFor("Inside: Beer & cider")
        compose.onNode(hasSetTextAction() and hasText("Beers")).performImeAction()
        addSection("Nabiał")
        waitFor("Milk, Yoghurt, Butter & margarine")
        // What is missing is one tap away.
        tap("Frozen food")
        waitFor("Frozen fruit & veg")
        tap("Save")
        waitFor("Saved Kiosk")
        assertEquals(listOf(listOf("beer"), listOf("dairy"), listOf("frozen")), store("Kiosk").file.sections.map { it.stocks })
        assertEquals("kiosk", state().activeStoreId)
        compose.onNodeWithContentDescription("Back").performClick()
        // Without a plan the stops come in the order of the sections.
        waitFor("Nabiał")
        compose.onNode(hasText("Nabiał")).assertIsDisplayed()
    }

    @Test
    fun `saving says what is missing`() {
        openStores()
        tap("Create a store")
        waitFor("New store")
        tap("Save")
        waitFor("Give the store a name.")
        waitFor("Add at least one section.")
        tap("OK")
        compose.onNodeWithContentDescription("Back").performClick()
        // Nothing was typed, so there is nothing to ask about.
        waitFor("Import store file")
    }

    @Test
    fun `a bundled store can be changed and changed back`() {
        openStores()
        val before = store("Biedronka Trawiasta")
        menu(0, "Edit")
        waitFor("Edit store")
        compose.onNode(hasText("Juice") and hasClickAction()).performClick()
        waitFor("What is here")
        field("Name of the section").performTextReplacement("Coffee corner")
        compose.onNode(hasText("Coffee") and hasContentDescription("Take out")).assertExists()
        field("Single product, such as hummus").performTextInput("Oat drink")
        compose.onNodeWithContentDescription("Add product").performClick()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
        waitFor("Coffee corner")
        tap("Save")
        waitFor("Saved Biedronka Trawiasta")
        val after = store("Biedronka Trawiasta")
        assertEquals(listOf("coffee"), after.file.sections.single { it.id == "J" }.stocks)
        // The coffee left the shelf where it was, and the tea stayed.
        assertEquals(listOf("tea"), after.file.sections.single { it.id == "T" }.stocks)
        assertEquals(mapOf("oat drink" to "J"), after.file.products)
        assertEquals(before.file.map, after.file.map)
        assertTrue(after.custom)
        compose.onNodeWithText("Undo").performClick()
        waitForState { state -> state.stores.any { it == before } }
    }

    @Test
    fun `a plan is sketched from the sections and changed by hand`() {
        newStore("Kiosk")
        addSection("Owoce i warzywa")
        addSection("Kawa")
        tap("Draw a floor plan")
        waitFor("Drag each shelf to where it is")
        compose.waitForIdle()
        // ##############
        // #OOOOOOOOOOOO#   The sketch: fruit & veg on the left and across the top, coffee on a shelf in the middle.
        val (width, height) = 14 to 17
        drag(4, 6, 8, 6, width, height)
        waitForState { it.draft?.plan?.get(8, 6) == "K" && it.draft.plan?.get(4, 6) == "." }
        compose.onNodeWithContentDescription("Undo").performClick()
        waitForState { it.draft?.plan?.get(4, 6) == "K" }
        tap("Wall")
        drag(7, 5, 10, 6, width, height)
        waitForState { it.draft?.plan?.get(10, 6) == "#" && it.draft.plan?.get(7, 5) == "#" }
        compose.onNodeWithContentDescription("Width: one more").performClick()
        waitForState { it.draft?.plan?.width == width + 1 }
        compose.onNodeWithContentDescription("Back").performClick()
        // A section that comes later needs its place before the store can be saved.
        addSection("Piwo")
        waitFor("Not on the plan yet: Piwo.")
        tap("Save")
        waitFor("Something is missing")
        tap("OK")
        tap("Change the plan")
        waitFor("Tap or drag across the plan where “Piwo” is.")
        drag(7, 9, 8, 12, width + 1, height)
        waitUntilGone("Not on the plan yet")
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Save")
        waitFor("Saved Kiosk")
        assertEquals(8, store("Kiosk").file.map!!.sumOf { row -> row.count { it == 'P' } })
    }

    @Test
    fun `sections can be put in another order without a plan`() {
        newStore("Kiosk")
        for (name in listOf("Nabiał", "Kawa", "Piwo")) addSection(name)
        waitFor("Drag one to move it")
        val move = compose.onNode(hasText("Piwo") and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Move up" }
        compose.runOnUiThread { move.action() }
        waitForState { state -> state.draft?.sections?.map { it.name } == listOf("Nabiał", "Piwo", "Kawa") }

        // And with a finger, by the handle on the right, past both of the others.
        val row = compose.onNode(hasText("Kawa") and hasClickAction())
        row.performTouchInput { down(centerRight - Offset(24.dp.toPx(), 0f)) }
        repeat(30) { compose.onRoot().performTouchInput { moveBy(Offset(0f, -60.dp.toPx() * 2.5f / 30)) } }
        compose.onRoot().performTouchInput { up() }
        waitForState { state -> state.draft?.sections?.map { it.name } == listOf("Kawa", "Nabiał", "Piwo") }
    }

    @Test
    fun `two fingers zoom the plan without drawing on it`() {
        newStore("Kiosk")
        addSection("Owoce i warzywa")
        tap("Draw a floor plan")
        waitFor("Drag each shelf to where it is")
        tap("Wall")
        compose.onNodeWithTag("plan").performTouchInput {
            pinch(center - Offset(50f, 0f), center - Offset(150f, 0f), center + Offset(50f, 0f), center + Offset(150f, 0f))
        }
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        // Three times as large, a finger has to go three times as far from the middle for the same square.
        compose.onNodeWithTag("plan").performTouchInput {
            val cell = minOf(width / 14f, height / 17f)
            click(center + Offset(3 * 1.5f * cell, 3 * 2f * cell))
        }
        waitForState { it.draft?.plan?.get(8, 10) == "#" }
        assertEquals(1, state().draft!!.plan!!.rows.subList(1, 16).sumOf { row -> row.drop(1).dropLast(1).count { it == '#' } })
    }

    @Test
    fun `a store made in the app can be saved as a file and imported again`() {
        newStore("Kiosk")
        addSection("Nabiał")
        addSection("Piwo")
        tap("Draw a floor plan")
        waitFor("Drag each shelf to where it is")
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Save")
        waitFor("Saved Kiosk")
        val made = store("Kiosk")
        val uri = sharedFile("")
        compose.activityRule.scenario.onActivity { ViewModelProvider(it)[ShoppingViewModel::class.java].exportStore(made, uri) }
        compose.waitUntil(timeoutMillis = 10_000) { TestFiles.file.length() > 0 }
        assertEquals(made.file, (StoreFile.read(TestFiles.file.readText()) as StoreImport.Accepted).store.file)

        menu(3, "Remove store")
        waitForState { it.stores.size == 3 }
        compose.activityRule.scenario.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent(Intent.ACTION_VIEW, uri))
        }
        waitFor("Kiosk is ready")
        assertEquals(made, store("Kiosk"))
    }

    @Test
    fun `a copy is a store of its own`() {
        openStores()
        menu(2, "Make a copy")
        waitFor("New store")
        tap("Save")
        waitFor("Saved Lidl Poleska (copy)")
        assertEquals(listOf("lidl-bialystok-poleska", "lidl-poleska-copy"), state().stores.map { it.file.id }.filter { "lidl" in it!! })
    }

    @Test
    fun `an unfinished store is kept until it is thrown away`() {
        newStore("Kiosk")
        addSection("Piwo")
        waitForState { it.draft?.sections?.size == 1 }
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Save your changes?")
        tap("Don’t save")
        waitFor("Import store file")
        waitForState { it.draft == null }
        assertEquals(3, state().stores.size)
    }
}

/** Starts the app after the phone closed it in the middle of making a store. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class UnfinishedStoreTest {
    @get:Rule(order = 0)
    val interrupted = object : ExternalResource() {
        override fun before() {
            val draft = StoreDraft(StoreFile(StoreFile.FORMAT, name = "Kiosk")).add("Piwo", "en")
            runBlocking { ApplicationProvider.getApplicationContext<Context>().appState.updateData { AppState(draft = draft) } }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `the editor opens where it was left`() {
        compose.waitUntilAtLeastOneExists(hasText("New store"), 10_000)
        compose.onNode(hasSetTextAction() and hasText("Kiosk")).assertExists()
        compose.onNode(hasText("Piwo") and hasClickAction()).assertExists()
    }
}
