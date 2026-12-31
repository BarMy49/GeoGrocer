package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ItemTextTest {
    private fun check(text: String, name: String, quantity: String?) = assertEquals(ItemText(name, quantity), ItemText.parse(text), text)

    @Test
    fun `quantity is separated from the name wherever it is written`() {
        check("milk", "milk", null)
        check("2x milk", "milk", "2x")
        check("2 milk", "milk", "2")
        check("milk x2", "milk", "x2")
        check("6 eggs", "eggs", "6")
        check("500g flour", "flour", "500g")
        check("flour 500 g", "flour", "500 g")
        check("1,5 kg ziemniaków", "ziemniaków", "1,5 kg")
        check("2 bottles of water", "water", "2 bottles")
        check("2 x 500 g pasta", "pasta", "2 x 500 g")
        check("cola 0.5l x 4", "cola", "0.5l x 4")
        check("3 puszki pomidorów", "pomidorów", "3 puszki")
        check("½ kg szynki", "szynki", "½ kg")
    }

    @Test
    fun `numbers that belong to the product stay in the name`() {
        check("milk 3.2%", "milk 3.2%", null)
        check("7up", "7up", null)
        check("milk 2% 1l", "milk 2%", "1l")
        check("500", "500", null)
    }

    @Test
    fun `a pasted list splits on lines and commas but not inside decimals`() {
        assertEquals(
            listOf("milk", "1,5 kg potatoes", "bread", "2 eggs"),
            ItemText.splitList("- milk, 1,5 kg potatoes\n\n• bread;\n[ ] 2 eggs\n"),
        )
    }
}
