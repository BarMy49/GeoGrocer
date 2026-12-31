package io.github.barmy49.geogrocer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.barmy49.geogrocer.core.ItemMatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The real activity in both languages, with the phone's speech recognition played by the test. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class VoiceAndLanguageTest {
    @get:Rule(order = 0)
    val firstLaunch = object : ExternalResource() {
        override fun before() {
            runBlocking { ApplicationProvider.getApplicationContext<Context>().appState.updateData { AppState() } }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)

    private fun items(): List<String> = compose.activity.let { ViewModelProvider(it)[ShoppingViewModel::class.java] }.ui.value!!.state.items.map { it.text }

    private fun waitForItems(vararg expected: String) {
        runCatching { compose.waitUntil(timeoutMillis = 5_000) { items() == expected.toList() } }
        assertEquals(expected.toList(), items())
    }

    /** Presses the microphone and answers the way the phone's speech recognition would. Returns the language it was asked for. */
    private fun say(button: String, heard: String?): String? {
        compose.onNodeWithContentDescription(button).performClick()
        val activity = shadowOf(compose.activity)
        val request = activity.nextStartedActivityForResult
        val answer = heard?.let { Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(it)) }
        compose.runOnUiThread { activity.receiveResult(request.intent, if (heard == null) Activity.RESULT_CANCELED else Activity.RESULT_OK, answer) }
        return request.intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)
    }

    private fun import(json: String) {
        TestFiles.file = File.createTempFile("store", ".json").apply { writeText(json) }
        Robolectric.buildContentProvider(TestFiles::class.java).create("test.files")
        compose.activityRule.scenario.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent(Intent.ACTION_VIEW, Uri.parse("content://test.files/store.json")))
        }
    }

    @Test
    fun `a dictated list is added item by item and can be undone`() {
        waitFor("Start my own list")
        compose.onNodeWithText("Start my own list").performClick()
        waitFor("What do you need?")
        assertEquals("en-US", say("Add by voice", "bread"))
        waitForItems("bread")
        say("Add by voice", "two milks bread and 6 eggs")
        waitForItems("bread", "2 milks", "6 eggs")
        waitFor("Added 2 milks, 6 eggs")
        compose.onNodeWithText("Undo").performClick()
        waitForItems("bread")
    }

    @Test
    fun `undoing a dictated quantity brings the old one back`() {
        waitFor("Start my own list")
        compose.onNodeWithText("Start my own list").performClick()
        waitFor("What do you need?")
        say("Add by voice", "2 bananas")
        waitForItems("2 bananas")
        say("Add by voice", "5 bananas and milk")
        waitForItems("5 bananas", "milk")
        waitFor("Added 5 bananas, milk")
        compose.onNodeWithText("Undo").performClick()
        waitForItems("2 bananas")
    }

    @Test
    fun `dictating during a timed trip keeps the count right, also when it is undone`() {
        waitFor("Start my own list")
        compose.onNodeWithText("Start my own list").performClick()
        waitFor("What do you need?")
        say("Add by voice", "milk and bread")
        waitFor("2 items")
        compose.onNodeWithText("Start timer").performClick()
        waitFor("0 of 2 items")
        compose.onNodeWithText("milk").performClick()
        waitFor("1 of 2 items")
        // Milk is needed again after all.
        say("Add by voice", "two milk and eggs")
        waitFor("0 of 3 items")
        waitFor("Added 2 milk, eggs")
        compose.onNodeWithText("Undo").performClick()
        waitFor("1 of 2 items")
    }

    @Test
    fun `backing out of speech recognition changes nothing`() {
        waitFor("13 items")
        val before = items()
        say("Add by voice", null)
        compose.waitForIdle()
        assertEquals(before, items())
    }

    @Test
    fun `a phone without speech recognition says so`() {
        waitFor("13 items")
        shadowOf(compose.activity.application).checkActivities(true)
        compose.onNodeWithContentDescription("Add by voice").performClick()
        waitFor("This phone has no speech recognition")
    }

    @Test
    fun `typing turns the microphone into the add button`() {
        waitFor("13 items")
        compose.onNode(hasSetTextAction()).performTextInput("tofu")
        compose.onNodeWithContentDescription("Add by voice").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add to list").performClick()
        waitFor("14 items")
        compose.onNodeWithContentDescription("Add by voice").assertExists()
    }

    @Test
    @Config(qualifiers = "pl-w411dp-h2400dp-xhdpi")
    fun `on a Polish phone everything is Polish`() {
        waitFor("13 produktów")
        // Not read off the screen: between tests, view models keep the first application and with it the first language.
        val samples = compose.activity.resources.getStringArray(R.array.sample_list).toList()
        assertEquals(emptyList<String>(), samples.filter { ItemMatcher().match(it) == null })
        assertEquals("Lody", samples.first())
        compose.onNodeWithText("Zacznij własną listę").performClick()
        waitFor("Czego potrzebujesz?")
        assertEquals("pl-PL", say("Dodaj głosem", "dwa mleka chleb i jajka"))
        waitForItems("2 mleka", "chleb", "jajka")
        waitFor("3 produkty")
        waitFor("Dodano: 2 mleka, chleb, jajka")
    }

    @Test
    fun `section names follow the language of the app`() = assertSectionName("Dairy", "No section here stocks “Bread & rolls”")

    @Test
    @Config(qualifiers = "pl-w411dp-h2400dp-xhdpi")
    fun `section names follow the language of the app in Polish`() = assertSectionName("Nabiał", "Żaden dział nie ma tu kategorii „Chleb i bułki”")

    private fun assertSectionName(section: String, unplaced: String) {
        compose.waitUntilAtLeastOneExists(hasContentDescription(": 1", substring = true), 10_000)
        import(
            """{ "format": "geogrocer-store", "name": "Kiosk", "map": ["#D#", "@.$"],
            "sections": [{ "id": "D", "name": "Nabiał", "names": { "en": "Dairy" }, "stocks": ["dairy"] }] }""",
        )
        waitFor("OK")
        compose.onNodeWithText("OK").performClick()
        waitFor(section)
        waitFor(unplaced)
        val plan = compose.onNode(hasContentDescription(": 1 $section", substring = true)).fetchSemanticsNode()
        assertEquals(true, plan.config[SemanticsProperties.ContentDescription].single().contains("Kiosk"))
    }

    @Test
    @Config(qualifiers = "pl-w411dp-h2400dp-xhdpi")
    fun `a broken store file is explained in Polish`() {
        waitFor("13 produktów")
        import("""{ "format": "geogrocer-store", "name": "Kiosk", "sections": [{ "id": "D" }], "map": ["#Q#", "@.."] }""")
        waitFor("Nie udało się zaimportować tego pliku")
        waitFor("Na mapie jest znak „Q” (wiersz 1, kolumna 2)")
        waitFor("Na mapie nie ma kasy")
    }

    @Test
    fun `the language can be switched in the menu`() {
        waitFor("13 items")
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Polski").performClick()
        compose.waitForIdle()
        assertEquals("pl", AppCompatDelegate.getApplicationLocales().toLanguageTags())
    }
}
