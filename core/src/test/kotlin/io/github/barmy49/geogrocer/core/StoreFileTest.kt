package io.github.barmy49.geogrocer.core

import io.github.barmy49.geogrocer.core.StoreProblem.Kind
import java.io.File
import kotlin.test.Test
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
    fun `the bundled stores name every section in both languages`() {
        for (file in bundledFiles) {
            assertEquals(emptyList(), accepted(file.readText()).store.file.sections.filter { it.name == null || "en" !in it.names }.map { it.id }, file.name)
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
                StoreProblem(Kind.SECTION_ID_REPEATED, "2 (Dairy)", "D"),
                StoreProblem(Kind.SECTION_WITHOUT_ID, "3 (Nameless)"),
                StoreProblem(Kind.MAP_UNKNOWN_SYMBOL, "Q", 2, 3),
                StoreProblem(Kind.MAP_WITHOUT_CHECKOUT, "$"),
            ),
            errors,
        )
    }

    @Test
    fun `sections that cannot be reached are refused`() {
        assertEquals(listOf(StoreProblem(Kind.SECTION_UNREACHABLE, "Dairy", "D")), errors(file(dairy, """"@.$", "###", "D##" """)))
        assertEquals(listOf(StoreProblem(Kind.SECTION_NOT_ON_MAP, "Dairy", "D")), errors(file(dairy, """"@.$" """)))
        assertEquals(listOf(StoreProblem(Kind.NO_WAY_THROUGH)), errors(file(dairy, """"@.#$", "D.#." """)))
    }

    @Test
    fun `misspelt categories and stray products are warnings`() {
        val result = accepted(file("""{ "id": "D", "stocks": ["diary", "milk"] }""", extra = """, "products": { "tofu": "X" }, "opening": "8-22" """))
        assertEquals(listOf("milk"), result.store.sections.single().stocks)
        assertEquals(
            listOf(
                StoreProblem(Kind.UNKNOWN_FIELD, "opening"),
                StoreProblem(Kind.MISSPELT_CATEGORY, "1 (D)", "diary", "dairy"),
                StoreProblem(Kind.UNKNOWN_PRODUCT_SECTION, "tofu", "X"),
            ),
            result.warnings,
        )
    }

    @Test
    fun `other files are refused politely`() {
        assertEquals(Kind.NOT_AN_OBJECT, errors("hello").single().kind)
        assertEquals(Kind.NOT_AN_OBJECT, errors("[1, 2]").single().kind)
        assertEquals(StoreProblem(Kind.NOT_A_STORE, "geogrocer-store"), errors("""{ "name": "package" }""").single())
        assertEquals(StoreProblem(Kind.NEWER_VERSION), errors("""{ "format": "geogrocer-store", "version": 2 }""").single())
        assertEquals(StoreProblem(Kind.WRONG_TYPE_AT, "sections"), errors("""{ "format": "geogrocer-store", "sections": "none" }""").single())
        assertEquals(StoreProblem(Kind.NOT_JSON_NEAR, 3), errors("{\n\"format\": \"geogrocer-store\",\n\"name\" \"Shop\"\n}").single())
    }

    @Test
    fun `sections can be named in several languages`() {
        val store = accepted(file("""{ "id": "D", "name": "Nabiał", "names": { "en": "Dairy", "de": " " } }""")).store
        assertEquals(listOf("Dairy", "Nabiał", "Nabiał"), listOf("en", "pl", "de").map(store.sections.single()::nameIn))
        assertEquals(store.sections, accepted(store.file.write()).store.sections)
    }
}
