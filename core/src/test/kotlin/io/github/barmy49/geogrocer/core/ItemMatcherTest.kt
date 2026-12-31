package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ItemMatcherTest {
    private val matcher = ItemMatcher()

    @Test
    fun `recognises everyday items`() = assertRecognised(EverydayItems.byCategory)

    @Test
    fun `recognises brands and less common products`() = assertRecognised(BrandedItems.byCategory)

    private fun assertRecognised(byCategory: Map<String, List<String>>) {
        val misses = byCategory.flatMap { (category, items) ->
            items.mapNotNull { item ->
                val found = matcher.match(item)?.categoryId
                if (found == category) null else "$item: expected $category, found $found"
            }
        }
        assertEquals(emptyList(), misses)
    }

    @Test
    fun `leaves unknown things unrecognised instead of guessing`() {
        val unknown = listOf(
            "xyzzy", "drill bits", "śrubokręt", "2", "", "gwoździe", "długopis", "zeszyt", "ładowarka", "skarpetki", "karta podarunkowa",
            "prezent dla mamy", "coś na obiad", "screws", "umbrella", "charger",
        )
        for (item in unknown) assertNull(matcher.match(item), item)
    }

    @Test
    fun `the store's own products win over the catalogue`() {
        val matcher = ItemMatcher(mapOf("hummus" to "Q", "oat milk" to "R", "milk" to "S"))
        assertEquals("Q", matcher.match("2x hummus classic")?.sectionId)
        assertEquals("R", matcher.match("oat milk 1l")?.sectionId)
        assertEquals("S", matcher.match("skimmed milk")?.sectionId)
        assertNull(matcher.match("milk chocolate")?.sectionId)
        assertNull(matcher.match("coconut milk")?.sectionId)
    }

    @Test
    fun `every word in the catalogue leads back to its own category`() {
        val wrong = Catalog.categories.flatMap { category ->
            (category.en + ", " + category.pl).split(", ").map { it.removePrefix("=") }.mapNotNull { word ->
                val found = matcher.match(word)?.categoryId
                if (found == category.id) null else "$word: listed under ${category.id}, found $found"
            }
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `every form of a word begins with the letters it is looked up by`() {
        val names = ProductNames::class.java.getResourceAsStream(ProductNames.FILE)!!.bufferedReader().readLines().filter { !it.startsWith("#") }
        val words = (names + Catalog.categories.flatMap { listOf(it.en, it.pl) }).flatMap(::tokenize)
        assertEquals(emptyList(), words.filter { word -> word.forms.any { EntryIndex.beginning(it) != EntryIndex.beginning(word.raw) } }.map { it.raw })
    }
}
