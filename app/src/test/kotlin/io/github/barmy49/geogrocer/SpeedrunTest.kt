package io.github.barmy49.geogrocer

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.barmy49.geogrocer.core.Pick
import io.github.barmy49.geogrocer.core.Run
import io.github.barmy49.geogrocer.core.RunRecord
import io.github.barmy49.geogrocer.core.ShoppingItem
import io.github.barmy49.geogrocer.core.StoreFile
import io.github.barmy49.geogrocer.core.StoreImport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the timer, the speedrun, the victory screen and the statistics in the real activity. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xhdpi")
class SpeedrunTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Context>()
    private var activity: ActivityScenario<MainActivity>? = null

    private val kiosk = StoreFile.read(
        """{ "format": "geogrocer-store", "id": "kiosk", "name": "Kiosk", "metresPerCell": 2,
            "sections": [{ "id": "D", "name": "Dairy", "stocks": ["dairy"] }, { "id": "B", "name": "Bakery", "stocks": ["bakery"] }],
            "map": ["#DD..BB#", "#......#", "@......$"] }""",
    ) as StoreImport.Accepted

    private val shopping = AppState(
        stores = listOf(SavedStore(kiosk.store.file)),
        activeStoreId = "kiosk",
        items = listOf(ShoppingItem(1, "milk"), ShoppingItem(2, "bread")),
        nextItemId = 3,
        welcomed = true,
        // Keeps the stores that come with the app out of the way.
        bundledStores = Int.MAX_VALUE,
    )

    private fun record(millis: Long, startedAt: Long = 1_800_000_000_000) =
        RunRecord(startedAt, millis, true, "kiosk", "Kiosk", listOf(Pick("milk", millis / 2, "Dairy"), Pick("bread", millis, "Bakery")), metres = 14)

    /** The app keeps one state file per process, so every test says what is in it. */
    private fun launch(state: AppState) {
        runBlocking { app.appState.updateData { state } }
        activity = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun close() {
        activity?.close()
    }

    private fun state() = runBlocking { app.appState.data.first() }
    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    private fun waitUntilGone(text: String) = compose.waitUntilDoesNotExist(hasText(text, substring = true), 10_000)
    private fun tap(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).performClick()
    }

    @Test
    fun `a timed trip ends with the last item and is saved`() {
        launch(shopping)
        tap("Start timer")
        waitFor("0 of 2 items")
        tap("bread")
        waitFor("1 of 2 items")
        tap("milk")
        waitFor("First time set!")
        waitFor("Stop by stop")
        assertEquals(emptyList<RunRecord>(), state().history)
        tap("Save result")
        waitFor("Nothing left to get")

        val saved = state().history.single()
        assertEquals(listOf("Bakery", "Dairy"), saved.splits.map { it.section })
        assertEquals("kiosk", saved.storeId)
        assertTrue(saved.complete && !saved.speedrun && saved.metres!! > 0)
        assertNull(state().run)
    }

    @Test
    fun `a speedrun counts down and beats the best time`() {
        launch(shopping.copy(history = listOf(record(600_000))))
        waitFor("Best 10:00")
        tap("Speedrun")
        waitFor("Time to beat")
        waitFor("0 of 2 items")
        tap("bread")
        tap("milk")
        waitFor("New best time!")
        waitFor("faster than your old best of 10:00.0")
        tap("Save result")
        waitFor("In the basket")
        assertEquals(listOf(false, true), state().history.map { it.millis < 600_000 })
        assertTrue(state().history.last().speedrun)
    }

    @Test
    fun `the countdown can be cancelled`() {
        launch(shopping)
        tap("Speedrun")
        waitFor("No best time yet")
        tap("Cancel")
        waitFor("Start timer")
        assertNull(state().run)
    }

    @Test
    fun `a speedrun shows how far behind the best time it is`() {
        val now = System.currentTimeMillis()
        launch(shopping.copy(run = Run(now - 90_000, speedrun = true), history = listOf(record(60_000))))
        // The first of two items was due after 30 seconds.
        waitFor("+1:0")
        compose.onNode(hasContentDescription("behind your best time", substring = true)).assertExists()
    }

    @Test
    fun `finishing early is not a best time and can be taken back`() {
        launch(shopping.copy(history = listOf(record(600_000))))
        tap("Start timer")
        tap("milk")
        waitFor("1 of 2 items")
        tap("Finish")
        waitFor("Shopping finished")
        waitFor("1 item is still on the list")
        tap("Keep shopping")
        waitFor("1 of 2 items")
        compose.onNodeWithText("milk").performClick()
        waitFor("0 of 2 items")
    }

    @Test
    fun `a slower time shows what it missed the best by`() {
        launch(shopping.copy(run = Run(0, true), result = record(75_500), history = listOf(record(60_000))))
        waitFor("All in the basket!")
        waitFor("0:15.5 behind your best of 1:00.0")
        tap("Don’t save")
        waitFor("Result not saved")
        assertNull(state().result)
        tap("Undo")
        waitFor("All in the basket!")
    }

    @Test
    fun `finishing with an empty basket records nothing`() {
        launch(shopping)
        tap("Start timer")
        tap("Finish")
        waitFor("Timer stopped with nothing in the basket")
        waitFor("Start timer")
        assertEquals(emptyList<RunRecord>(), state().history)
    }

    private fun startSpeedrun() {
        tap("Speedrun")
        waitFor("0 of 2 items")
    }

    private fun skip(item: String) = compose.onNodeWithContentDescription("Skip $item").performClick()

    @Test
    fun `a skipped item costs time but the run still counts`() {
        launch(shopping.copy(skipPenalty = 45))
        waitFor("milk")
        compose.onNodeWithContentDescription("Skip milk").assertDoesNotExist()
        tap("Speedrun")
        waitFor("Each item you skip: +0:45")
        waitFor("0 of 2 items")
        skip("milk")
        waitFor("Skipped milk, +0:45")
        waitFor("0 of 2 items, 1 skipped")
        waitFor("1 item, 1 stop")
        tap("bread")
        waitFor("First time set!")
        waitFor("Includes 0:45 for 1 skipped item.")
        tap("Save result")
        // It was not bought, so it is still to get.
        waitFor("Start timer")
        waitFor("1 item, 1 stop")

        val saved = state().history.single()
        assertEquals(listOf("milk"), saved.skips.map { it.name })
        assertEquals(45_000L, saved.millis - saved.millisInStore)
        assertTrue(saved.complete)
    }

    @Test
    fun `a skipped item can be put back or found after all`() {
        launch(shopping)
        startSpeedrun()
        skip("milk")
        tap("Undo")
        waitUntilGone("1 skipped")
        skip("milk")
        waitFor("1 skipped")
        tap("Put back")
        waitUntilGone("1 skipped")
        skip("bread")
        waitFor("1 skipped")
        tap("bread")
        waitFor("1 of 2 items")
        waitUntilGone("1 skipped")
        assertEquals(setOf(2L), state().run!!.picks.keys)
    }

    @Test
    fun `skipping the last item ends the run, but not with an empty basket`() {
        launch(shopping)
        startSpeedrun()
        skip("milk")
        waitFor("1 skipped")
        skip("bread")
        waitFor("2 skipped")
        waitFor("Finish")
        compose.onAllNodes(hasText("Put back"))[0].performClick()
        waitFor("0 of 2 items, 1 skipped")
        tap("milk")
        waitFor("First time set!")
        tap("Keep shopping")
        waitFor("1 of 2 items")
        tap("Put back")
        waitUntilGone("1 skipped")
        skip("bread")
        waitFor("Includes 0:30")
    }

    @Test
    fun `the time for a skipped item is set in the settings`() {
        launch(shopping)
        waitFor("Kiosk")
        compose.onNodeWithContentDescription("More").performClick()
        tap("Settings")
        waitFor("+0:30")
        compose.onNodeWithContentDescription("5 seconds more").performClick()
        waitFor("+0:35")
        compose.onNodeWithContentDescription("Time for a skipped item").performSemanticsAction(SemanticsActions.SetProgress) { it(120f) }
        waitFor("+2:00")
        compose.onNodeWithContentDescription("5 seconds less").performClick()
        waitFor("+1:55")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Start timer")
        assertEquals(115, state().skipPenalty)
    }

    @Test
    fun `statistics list every trip and one can be removed`() {
        launch(shopping.copy(history = listOf(record(60_000, startedAt = 1_800_000_000_000), record(90_000, startedAt = 1_800_100_000_000))))
        waitFor("Kiosk")
        compose.onNodeWithContentDescription("More").performClick()
        tap("Statistics")
        waitFor("Best times")
        waitFor("28 m")
        compose.onNodeWithContentDescription("1:00.0").assertExists()
        compose.onAllNodes(hasContentDescription("More"))[1].performClick()
        tap("Remove trip")
        waitFor("Trip removed")
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasContentDescription("1:30.0")).fetchSemanticsNodes().size == 1 }
        assertEquals(listOf(90_000L), state().history.map { it.millis })
        tap("Undo")
        waitFor("2×")
        assertEquals(2, state().history.size)
    }

    @Test
    fun `statistics start out empty`() {
        launch(shopping)
        waitFor("Kiosk")
        compose.onNodeWithContentDescription("More").performClick()
        tap("Statistics")
        waitFor("Nothing timed yet")
    }
}
