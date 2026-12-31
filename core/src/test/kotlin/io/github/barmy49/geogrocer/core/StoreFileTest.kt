package io.github.barmy49.geogrocer.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoreFileTest {
    private fun errors(text: String) = assertIs<StoreImport.Rejected>(StoreFile.read(text)).errors
    private fun accepted(text: String) = assertIs<StoreImport.Accepted>(StoreFile.read(text))

    private fun file(sections: String, map: String? = null, extra: String = "") =
        """{ "format": "geogrocer-store", "name": "Test", "sections": [$sections]${map?.let { ", \"map\": [$it]" }.orEmpty()} $extra }"""

    private val dairy = """{ "id": "D", "name": "Dairy", "stocks": ["dairy"] }"""

    @Test
    fun `the bundled stores import without a single remark`() {
        assertTrue(bundledFiles.size >= 3)
        for (file in bundledFiles) assertEquals(emptyList(), accepted(file.readText()).warnings, file.name)
    }

    @Test
    fun `the bundled stores have a place for every category`() {
        for (file in bundledFiles) {
            val stocked = accepted(file.readText()).store.sections.flatMap { it.stocks }.toSet()
            val parents = Catalog.categories.flatMap { Catalog.lineage(it.id).drop(1) }.toSet()
            val homeless = Catalog.categories.map { it.id }.filter { it !in parents && Catalog.lineage(it).none(stocked::contains) }
            assertEquals(emptyList(), homeless, file.name)
        }
    }

    @Test
    fun `a store survives being exported and imported again`() {
        for (file in bundledFiles) {
            val store = accepted(file.readText()).store
            assertEquals(store.file, accepted(store.file.write()).store.file)
        }
    }

    @Test
    fun `every example in the documentation is a valid store`() {
        val examples = Regex("```json\n(.*?)```", RegexOption.DOT_MATCHES_ALL).findAll(File("../docs/store-format.md").readText()).map { it.groupValues[1] }.toList()
        assertTrue(examples.isNotEmpty())
        for (example in examples) assertEquals(emptyList(), accepted(example).warnings, example)
    }

    @Test
    fun `the documentation lists every category`() {
        val documented = Regex("""^\s*- `([a-z-]+)`""", RegexOption.MULTILINE).findAll(File("../docs/store-format.md").readText()).map { it.groupValues[1] }.toSet()
        assertEquals(Catalog.categories.map { it.id }.toSet(), documented)
    }

    @Test
    fun `comments, trailing commas and a missing id are fine`() {
        val store = accepted(
            """
            {
              // Drawn from memory
              "format": "geogrocer-store",
              "name": "Żabka, ul. Długa",
              "sections": [ $dairy, ],
            }
            """,
        ).store
        assertEquals("zabka-ul-dluga", store.id)
        assertNull(store.floor)
    }

    @Test
    fun `mistakes are all reported at once, with their position`() {
        val errors = errors(file("$dairy, $dairy, { \"name\": \"Nameless\" }", """"#@..#", "#.Q.#" """))
        assertEquals(
            listOf(
                "Section 2 (Dairy) repeats the id \"D\".",
                "Section 3 (Nameless) has no \"id\".",
                "The map uses \"Q\" (row 2, column 3), but no section has that id.",
                "The map has no checkout. Mark it with \"$\".",
            ),
            errors,
        )
    }

    @Test
    fun `sections that cannot be reached are refused`() {
        assertEquals(listOf("\"Dairy\" (D) cannot be reached from the entrance."), errors(file(dairy, """"@.$", "###", "D##" """)))
        assertEquals(listOf("\"Dairy\" (D) is not on the map."), errors(file(dairy, """"@.$" """)))
        assertEquals(listOf("There is no way to walk from the entrance to a checkout."), errors(file(dairy, """"@.#$", "D.#." """)))
    }

    @Test
    fun `misspelt categories and stray products are warnings`() {
        val result = accepted(file("""{ "id": "D", "stocks": ["diary", "milk"] }""", extra = """, "products": { "tofu": "X" }, "opening": "8-22" """))
        assertEquals(listOf("milk"), result.store.sections.single().stocks)
        assertEquals(3, result.warnings.size)
        assertContains(result.warnings[1], "Did you mean \"dairy\"?")
    }

    @Test
    fun `other files are refused politely`() {
        assertContains(errors("hello").single(), "JSON")
        assertContains(errors("[1, 2]").single(), "one JSON object")
        assertContains(errors("""{ "name": "package" }""").single(), "not a store file")
        assertContains(errors("""{ "format": "geogrocer-store", "version": 2 }""").single(), "newer version")
        assertContains(errors("""{ "format": "geogrocer-store", "sections": "none" }""").single(), "\"sections\" has the wrong type")
        assertContains(errors("{\n\"format\": \"geogrocer-store\",\n\"name\" \"Shop\"\n}").single(), "line 3")
    }
}
