package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SpokenListTest {
    private val matcher = ItemMatcher()

    /** Each line is a dictated list, with "|" where it has to be cut. */
    private fun check(language: String, lines: String) {
        val wrong = lines.trim().lines().mapNotNull { line ->
            val expected = line.trim().split(" | ")
            val spoken = expected.joinToString(" ")
            val found = matcher.splitSpoken(spoken, language)
            if (found == expected) null else "$spoken: ${found.joinToString(" | ")}"
        }
        assertEquals(emptyList(), wrong)
    }

    private fun check(language: String, spoken: String, vararg items: String) = assertEquals(items.toList(), matcher.splitSpoken(spoken, language), spoken)

    @Test
    fun `products said one after the other are cut apart in English`() = check(
        "en",
        """
        milk | bread | eggs
        bread | butter | orange juice | ham
        apples | bananas | tomatoes | cucumber
        tomatoes | tomato soup | milk
        brown bread | skimmed milk | free range eggs
        chicken breast | rice | olive oil
        cheese slices | milk | tea bags | sugar
        chocolate ice cream | strawberry yoghurt | peanut butter
        coffee with milk | bread
        spaghetti pasta | cheddar cheese | ham
        frozen peas | frozen pizza | beer
        toilet paper | washing up liquid | shampoo
        salt and vinegar crisps | cola
        broccoli | milk | potatoes
        """,
    )

    @Test
    fun `products said one after the other are cut apart in Polish`() = check(
        "pl",
        """
        mleko | chleb | masło | jajka
        chleb razowy | ser żółty | szynka
        mleko | zielona herbata | cukier
        mleko bez laktozy | chleb | bułki
        ser mozzarella | makaron penne | sos pomidorowy
        pomidory | sałata | ogórki | papryka czerwona
        jabłka | banany | sok pomarańczowy
        filet z kurczaka | ryż | kasza gryczana
        papier toaletowy | płyn do naczyń | pasta do zębów | szampon
        mrożone truskawki | lody waniliowe | frytki
        kawa mielona | herbata | mleko do kawy | cukier
        woda gazowana | piwo | chipsy paprykowe
        truskawki mrożone
        masło orzechowe | dżem truskawkowy | bułki
        masło | świeże bułki | czerwone wino
        """,
    )

    @Test
    fun `brands stay with their product`() = check(
        "pl",
        """
        mleko łaciate | chleb | masło delma
        piwo tyskie | chipsy lays | szampon
        kubuś | chleb | jajka
        kubuś jabłko | chleb
        activia truskawka | szynka krakus | bułki
        kawa jacobs | herbata lipton | cukier
        majonez winiary | ketchup heinz | parówki berlinki
        prince polo | haribo | mleko
        """,
    )

    @Test
    fun `little words between products disappear`() {
        check("en", "add milk and bread and then some eggs", "milk", "bread", "eggs")
        check("en", "we need a cucumber plus toilet paper", "cucumber", "toilet paper")
        check("pl", "dodaj mleko i chleb oraz jajka", "mleko", "chleb", "jajka")
        check("pl", "kup masło potem jeszcze ser", "masło", "ser")
        check("en", "Milk, bread and butter", "Milk", "bread", "butter")
        check("en", "Ben and Jerry's", "Ben and Jerry's")
        check("pl", "warzywa i owoce", "warzywa i owoce")
    }

    @Test
    fun `quantities stay with their product`() {
        check("en", "two milks six eggs and a loaf of bread", "2 milks", "6 eggs", "1 loaf of bread")
        check("en", "half a kilo of apples a dozen eggs", "½ kilo of apples", "12 eggs")
        check("en", "2 bottles of water 500 g flour salt", "2 bottles of water", "500 g flour", "salt")
        check("pl", "dwa mleka sześć jajek chleb", "2 mleka", "6 jajek", "chleb")
        check("pl", "kilogram ziemniaków litr mleka pół kilo szynki", "1 kilogram ziemniaków", "1 litr mleka", "½ kilo szynki")
        check("pl", "mleko 2 litry jajka 10 sztuk", "mleko 2 litry", "jajka 10 sztuk")
        check("pl", "mleko 2 procent chleb", "mleko 2 procent", "chleb")
        check("pl", "2 kostki rosołowe kostka masła chleb", "2 kostki rosołowe", "kostka masła", "chleb")
        check("pl", "3 razy woda niegazowana 1,5 kg ziemniaków", "3x woda niegazowana", "1,5 kg ziemniaków")
        check("en", "seven up", "seven up")
    }

    @Test
    fun `unknown words are kept`() {
        check("en", "gizmo", "gizmo")
        check("en", "gizmo and milk", "gizmo", "milk")
        check("pl", "śrubokręt i mleko", "śrubokręt", "mleko")
        assertEquals(emptyList(), matcher.splitSpoken(" ", "en"))
    }

    @Test
    fun `a single everyday item is never cut`() {
        // The items are in both languages, so each has to stay whole in one of them. Nobody says "yoghurt strawberry".
        val cut = (EverydayItems.byCategory.values.flatten() - "yoghurt strawberry").filter { item -> listOf("en", "pl").all { matcher.splitSpoken(item, it).size != 1 } }
        assertEquals(emptyList(), cut)
    }
}
