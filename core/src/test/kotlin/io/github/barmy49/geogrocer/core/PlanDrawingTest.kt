package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlanDrawingTest {
    private fun plan(vararg rows: String) = PlanDrawing.of(rows.toList())
    private fun assertPlan(actual: PlanDrawing?, vararg rows: String) = assertEquals(rows.joinToString("\n"), actual?.rows?.joinToString("\n"))

    private val shop = plan(
        "########",
        "#AA..BB#",
        "#AA..BB#",
        "#......#",
        "#......#",
        "##@##$##",
    )

    @Test
    fun `rectangles are filled from any corner`() {
        assertPlan(plan("....", "....", "....").fill(2, 2, 1, 1, "A"), "....", ".AA.", ".AA.")
    }

    @Test
    fun `short rows and spaces are walls`() = assertPlan(plan("A", "..", "@ $"), "A##", "..#", "@#$")

    @Test
    fun `a shelf moves where there is floor`() {
        assertPlan(shop.drag(1, 1, 1, 3), "########", "#....BB#", "#....BB#", "#AA....#", "#AA....#", "##@##$##")
        // It may overlap the place it comes from.
        assertPlan(shop.drag(1, 1, 2, 1), "########", "#.AA.BB#", "#.AA.BB#", "#......#", "#......#", "##@##$##")
        assertNull(shop.drag(1, 1, 4, 1))
        assertNull(shop.drag(1, 1, 0, 1))
        assertNull(shop.drag(3, 3, 3, 4))
    }

    @Test
    fun `a shelf dropped on another one changes places with it`() {
        assertPlan(shop.drag(1, 1, 6, 2), "########", "#BB..AA#", "#BB..AA#", "#......#", "#......#", "##@##$##")
    }

    @Test
    fun `doors move along the wall`() {
        assertPlan(shop.drag(2, 5, 3, 5), "########", "#AA..BB#", "#AA..BB#", "#......#", "#......#", "###@#$##")
        assertNull(shop.drag(2, 5, 5, 5))
        assertNull(shop.drag(2, 5, 1, 1))
    }

    @Test
    fun `making the shop larger widens the aisles`() {
        assertPlan(shop.wider(), "#########", "#AA...BB#", "#AA...BB#", "#.......#", "#.......#", "##@###$##")
        assertPlan(shop.taller(), "########", "#AA..BB#", "#AA..BB#", "#......#", "#......#", "#......#", "##@##$##")
    }

    @Test
    fun `making the shop smaller keeps every shelf`() {
        assertPlan(shop.shorter(), "########", "#AA..BB#", "#AA..BB#", "#......#", "##@##$##")
        assertPlan(shop.shorter()?.shorter(), "########", "#AA..BB#", "#......#", "##@##$##")
        assertNull(shop.shorter()?.shorter()?.shorter())
    }

    @Test
    fun `a sketch puts fresh food along the walls and the rest in the middle`() {
        val draft = listOf("Owoce i warzywa", "Piekarnia", "Nabiał", "Kawa", "Słodycze").fold(StoreDraft()) { draft, name -> draft.add(name, "pl") }
        assertPlan(
            draft.sketched().plan,
            "##############",
            "#PPPPPPPPPPPP#",
            "#O..........N#",
            "#O..........N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..KK..SS..N#",
            "#O..........N#",
            "#............#",
            "#............#",
            "##@@###$#$#$##",
        )
    }
}
