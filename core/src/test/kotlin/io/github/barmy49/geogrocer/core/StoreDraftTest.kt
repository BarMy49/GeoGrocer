package io.github.barmy49.geogrocer.core

import io.github.barmy49.geogrocer.core.StoreProblem.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoreDraftTest {
    private fun draft(vararg sections: String) = sections.fold(StoreDraft(StoreFile(StoreFile.FORMAT, name = "Kiosk"))) { draft, name -> draft.add(name, "pl") }
    private fun StoreDraft.stocks() = sections.associate { it.name!! to it.stocks.joinToString(" ") }
    private fun StoreDraft.rename(index: Int, name: String) = put(named(sections[index], name, "pl"))

    @Test
    fun `a store made from a few names sorts a list`() {
        val store = assertNotNull(draft("Owoce i warzywa", "Nabiał", "Piwa").finish(emptySet()))
        assertEquals("kiosk", store.id)
        val planner = TripPlanner(store)
        assertEquals(listOf("Nabiał", "Piwa", "Owoce i warzywa"), listOf("2x mleko", "Żubr", "jabłka").map { planner.sectionFor(it)?.name })
    }

    @Test
    fun `a section for something takes it from a section for more`() {
        assertEquals(mapOf("Alkohole" to "wine spirits", "Piwo" to "beer"), draft("Alkohole", "Piwo").stocks())
        assertEquals(mapOf("Piwo" to "beer", "Alkohole" to "wine spirits"), draft("Piwo", "Alkohole").stocks())
        // The cheese goes to its own section anyway, because that names it more precisely.
        assertEquals(mapOf("Nabiał" to "dairy", "Sery" to "cheese"), draft("Nabiał", "Sery").stocks())
    }

    @Test
    fun `a section shows what is really in it`() {
        val draft = draft("Napoje", "Kawa i herbata", "Alkohole")
        fun contents(name: String) = draft.sections.single { it.name == name }.let { section -> draft.contents(section.stocks, section.id).map { it.id } }
        assertEquals(listOf("water", "juice", "soft-drinks"), contents("Napoje"))
        assertEquals(listOf("beer", "wine", "spirits"), contents("Alkohole"))
    }

    @Test
    fun `no section loses everything to another one`() {
        val draft = draft("Piwo", "Piwa kraftowe")
        assertEquals(mapOf("Piwo" to "beer", "Piwa kraftowe" to "beer"), draft.stocks())
        assertEquals(listOf("Piwo"), draft.alsoStocking("beer", draft.sections[1].id).map { it.name })
    }

    @Test
    fun `what a section stocks follows its name until someone chooses`() {
        val draft = draft("Nabiał", "Alejka 3")
        assertEquals(mapOf("Nabiał" to "dairy", "Kawa" to "coffee"), draft.rename(1, "Kawa").stocks())
        val chosen = draft.put(draft.sections[1].copy(stocks = listOf("tea")))
        assertEquals(mapOf("Nabiał" to "dairy", "Kawa" to "tea"), chosen.rename(1, "Kawa").stocks())
    }

    @Test
    fun `a new name replaces the old one in every language`() {
        val biedronka = StoreDraft.of(read(bundledFiles.single { "biedronka" in it.name }.readText()).file, emptyMap())
        val index = biedronka.sections.indexOfFirst { it.name == "Wędliny" }
        assertEquals(mapOf("en" to "Cold cuts"), biedronka.sections[index].names)
        assertEquals(emptyMap(), biedronka.rename(index, "Szynki").sections[index].names)
        assertEquals(mapOf("en" to "Cheese"), biedronka.rename(index, "Sery").sections[index].names)
    }

    @Test
    fun `single products belong to one section and go with it`() {
        val two = draft("Nabiał", "Piwo").run { put(sections[0], listOf("hummus", "tofu")) }.run { put(sections[1], listOf("tofu")) }
        assertEquals(listOf(listOf("hummus"), listOf("tofu")), two.sections.map { two.productsIn(it.id!!) })
        assertEquals(mapOf("tofu" to two.sections[1].id), two.remove(two.sections[0].id!!).file.products)
    }

    @Test
    fun `sections can be put in another order`() {
        assertEquals(listOf("Piwo", "Nabiał", "Chleb"), draft("Nabiał", "Chleb", "Piwo").move(2, 0).sections.map { it.name })
    }

    @Test
    fun `changes keep the id of the store, and a new store never replaces another one`() {
        val changed = StoreDraft.of(draft("Nabiał").finish(emptySet())!!.file, mapOf("hummus" to "N"))
        val store = changed.copy(file = changed.file.copy(name = "Żabka")).finish(setOf("kiosk"))!!
        assertEquals("kiosk" to "Żabka", store.id to store.name)
        assertEquals(mapOf("hummus" to "N"), store.file.products)
        assertEquals("kiosk-3", draft("Nabiał").finish(setOf("kiosk", "kiosk-2"))!!.id)
    }

    @Test
    fun `what is missing is listed until nothing is`() {
        assertEquals(listOf(Kind.NO_NAME, Kind.NO_SECTIONS), StoreDraft().problems().map { it.kind })
        assertNull(StoreDraft().finish(emptySet()))
        val sketched = draft("Nabiał", "Piwo").sketched()
        assertEquals(emptyList(), sketched.problems())
        val added = sketched.add("Kawa", "pl")
        assertEquals(listOf(StoreProblem(Kind.SECTION_NOT_ON_MAP, "Kawa", "K")), added.problems())
        assertNull(added.finish(emptySet()))
        assertEquals(emptyList(), added.withPlan(null).problems())
    }

    @Test
    fun `a removed section leaves floor behind`() {
        val sketched = draft("Nabiał", "Piwo").sketched()
        val rest = sketched.remove("P")
        assertEquals(setOf("N"), rest.plan!!.sectionIds)
        assertEquals(emptyList(), rest.problems())
    }

    @Test
    fun `every sketch is a plan that works`() {
        val names = Catalog.categories.map { it.labelIn("pl") }
        for (count in 1..names.size) {
            val draft = draft(*names.take(count).toTypedArray()).sketched()
            assertEquals(emptyList(), draft.problems(), "$count sections\n" + draft.file.map!!.joinToString("\n"))
        }
        for (file in bundledFiles) assertEquals(emptyList(), StoreDraft.of(read(file.readText()).file, emptyMap()).sketched().problems(), file.name)
    }

    @Test
    fun `a plan gives long section ids a single character`() {
        val corner = StoreDraft.of(cornerShop.file, mapOf("gizmo" to cornerShop.sections.last().id)).sketched()
        assertTrue(corner.sections.all { it.id!!.length == 1 })
        assertEquals(corner.sections.last().id, corner.file.products["gizmo"])
        assertEquals(emptyList(), corner.problems())
    }

    @Test
    fun `a store that was made in the app survives being exported and imported again`() {
        val store = draft("Owoce i warzywa", "Nabiał", "Piwo & cydr", "Kawa \"extra\"").sketched().finish(emptySet())!!
        assertEquals(store.file, assertIs<StoreImport.Accepted>(StoreFile.read(store.file.write())).store.file)
    }

    @Test
    fun `categories are added and removed whole or in part`() {
        assertEquals(listOf("beer", "dairy"), listOf("milk", "beer", "cheese").adding("dairy"))
        assertEquals(listOf("dairy"), listOf("dairy").adding("milk"))
        assertEquals(listOf("milk", "yoghurt", "butter", "cream", "cheese"), listOf("dairy").removing("eggs"))
        assertEquals(listOf("beer"), listOf("milk", "beer", "cheese").removing("dairy"))
        // There is no name for a pharmacy counter without its medicine.
        assertEquals(listOf("personal-care"), listOf("personal-care").removing("medicine"))
    }

    @Test
    fun `missing categories are named as widely as possible`() {
        val missing = missingFrom(listOf(listOf("dairy", "bread"), listOf("medicine"))).map { it.id }
        assertTrue("pastries" in missing && "personal-care" in missing && "frozen" in missing)
        assertTrue(missing.none { it in listOf("dairy", "milk", "bakery", "bread", "tortillas", "medicine", "ice-cream") }, missing.toString())
    }
}
