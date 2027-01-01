package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SectionNamesTest {
    private fun assertStocks(vararg expected: Pair<String, String>) {
        val wrong = expected.mapNotNull { (name, stocks) ->
            val found = SectionNames.stocks(name).joinToString(" ")
            if (found == stocks) null else "$name: expected $stocks, found $found"
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `a name says what a section stocks`() = assertStocks(
        "Beers" to "beer",
        "beer" to "beer",
        "Nabiał" to "dairy",
        "nabial" to "dairy",
        "Piwa" to "beer",
        "Alkohole" to "beer wine spirits",
        "Alcohol" to "beer wine spirits",
        "Mrożonki" to "frozen",
        "Freezers" to "frozen",
        "Chemia" to "household",
        "Kosmetyki" to "personal-care",
        "Dla zwierząt" to "pet",
        "Dzieci" to "baby",
        "Słodycze" to "sweets",
        "Przekąski" to "snacks",
        "Napoje" to "drinks",
        "Przyprawy" to "spices",
        "Pieczywo" to "bakery",
        "Wędliny" to "deli",
        "Garmażerka" to "ready-meals",
        "Lodówki" to "dairy deli ready-meals",
        "Tins" to "canned",
        "Baking" to "baking",
        "Owoce i warzywa" to "produce",
        "Fruit & veg" to "produce",
    )

    @Test
    fun `a name can list several things`() = assertStocks(
        "Kawa, herbata" to "coffee tea",
        "Kawa herbata" to "coffee tea",
        "Mleko i jogurty" to "milk yoghurt",
        "Nabiał i jajka" to "dairy",
        "Mięso i ryby" to "meat fish",
        "Baby & pets" to "baby pet",
        "Cereal, jam & honey" to "cereal spreads",
        "Piwo/wino" to "beer wine",
        "Chemia i kosmetyki" to "household personal-care",
    )

    @Test
    fun `words that only describe something do not count`() = assertStocks(
        "Mrożone warzywa i owoce" to "frozen-vegetables",
        "Frozen fruit & veg" to "frozen-vegetables",
        "Fruit juices" to "juice",
        "Sosy do makaronu" to "sauces",
        "Karma dla kota" to "pet",
        "Papier do pieczenia" to "kitchenware",
        "Cat food" to "pet",
        "Zdrowa żywność" to "",
        "Zabawki" to "",
    )

    @Test
    fun `typos are forgiven`() = assertStocks("Przypravy" to "spices", "Vegtables" to "vegetables", "Kosmetyky" to "personal-care")

    @Test
    fun `a name that says nothing gives nothing`() = assertStocks("Alejka 3" to "", "Aisle 5" to "", "" to "", "Inne" to "", "Promocje" to "", "Papierosy i tytoń" to "")

    @Test
    fun `what categories are called leads back to them`() {
        val wrong = Catalog.categories.flatMap { category ->
            listOf("en", "pl").map(category::labelIn).filter { SectionNames.stocks(it) != listOf(category.id) }.map { "$it: ${category.id}, ${SectionNames.stocks(it)}" }
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `the name of a category comes with its translation`() {
        assertEquals(mapOf("en" to "Dairy"), SectionNames.translations("nabiał", "pl"))
        assertEquals(mapOf("pl" to "Mrożonki"), SectionNames.translations("Frozen food", "en"))
        assertEquals(emptyMap(), SectionNames.translations("Nabiał i jajka", "pl"))
        // Someone who types a Polish name in the English app wants to read exactly that.
        assertEquals(emptyMap(), SectionNames.translations("Nabiał", "en"))
    }

    /** The names of the sections alone are nearly enough to sort items like in the stores that were made by hand. */
    @Test
    fun `the bundled stores can be rebuilt from their section names`() {
        val parents = Catalog.categories.flatMap { Catalog.lineage(it.id).drop(1) }.toSet()
        for (file in bundledFiles) for (language in listOf("en", "pl")) {
            val store = read(file.readText())
            val draft = store.sections.fold(StoreDraft(StoreFile(StoreFile.FORMAT, name = "Copy"))) { draft, section -> draft.add(section.nameIn(language), language) }
            val rebuilt = draft.finish(emptySet())!!
            val categories = Catalog.categories.map { it.id }.filter { it !in parents }
            val wrong = categories.filter { category -> rebuilt.sectionStocking(category)?.let { it.name != store.sectionStocking(category)?.nameIn(language) } ?: false }
            assertEquals(emptyList(), wrong, "${store.name}, $language")
            // No name mentions these, so the app asks about them.
            val open = categories.filter { rebuilt.sectionStocking(it) == null }
            assertEquals(emptySet(), open.toSet() - setOf("herbs", "flowers", "butter", "cream", "laundry"), "${store.name}, $language")
            assertEquals(open, draft.missing().map { it.id })
        }
    }
}
