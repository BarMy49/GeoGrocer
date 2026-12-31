package io.github.barmy49.geogrocer.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ItemMatcherTest {
    private val matcher = ItemMatcher()

    @Test
    fun `recognises everyday items`() {
        val misses = EVERYDAY.trim().lines().flatMap { line ->
            val (category, items) = line.trim().split(": ", limit = 2)
            items.split(", ").mapNotNull { item ->
                val found = matcher.match(item)?.categoryId
                if (found == category) null else "$item: expected $category, found $found"
            }
        }
        assertEquals(emptyList(), misses)
    }

    @Test
    fun `leaves unknown things unrecognised instead of guessing`() {
        for (item in listOf("xyzzy", "drill bits", "śrubokręt", "2", "")) assertNull(matcher.match(item), item)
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

    private companion object {
        const val EVERYDAY = """
            fruit: apples, 4 kiwis, 6 bananas, lemons, strawberries, jabłka, 1 kg jabłek, bananów, cytryny, pomarańcze, truskawek
            vegetables: tomatoes, 2 kg potatoes, red onions, peppers, sweet potatoes, green beans, brocolli, tomatos, ziemniaki, 1,5 kg ziemniaków, ogórki, 3 ogórków, ogórek, cebule, marchewki, pomidory, papryka czerwona, pieczarki, czosnek
            salad: lettuce, baby spinach, sałata lodowa, rukola
            herbs: fresh basil, bunch of parsley, natka pietruszki, koperek
            bread: sourdough bread, burger buns, garlic bread, bread rolls, chleb, chleb z ziarnami, bułki, 5 bułek, chleb tostowy, bagietka
            tortillas: tortilla wraps, tortille
            pastries: chocolate muffins, apple pie, croissants, pączki, sernik
            milk: milk, 2x milk, skimmed milk, milk 3.2%, milk for coffee, lactose free milk, mleko, 2 litry mleka, mleko 3,2%, mleko do kawy
            plant-milk: oat milk, almond milk, mleko owsiane
            yoghurt: strawberry yoghurt, yoghurt strawberry, greek yogurt, jogurty, jogurt naturalny, jogurt truskawkowy, 4 jogurty owocowe
            butter: butter, unsalted butter, masło, masła, kostka masła
            cream: double cream, sour cream, śmietana 18%, śmietanka do kawy
            cheese: cheddar, cream cheese, grated mozzarella, cheese slices, feta cheese, ser żółty, żółty ser, ser kozi, twaróg, ser do pizzy
            eggs: eggs, 10 eggs, free range eggs, jajka, 10 jajek, tuzin jaj
            poultry: chicken, chicken breast, chicken thighs, kurczak, pierś z kurczaka, filet z indyka
            beef: beef steak, wołowina
            mince: beef mince, mięso mielone, mielone wołowe
            deli: ham, bacon, sausages, szynka, kiełbasa, parówki, 200 g szynki, plasterki szynki
            fish: salmon fillet, smoked salmon, łosoś wędzony, filet z łososia, krewetki
            ready-meals: hummus, pierogi, pierogi ruskie, ciasto francuskie
            frozen-vegetables: frozen peas, mrożone warzywa
            frozen: frozen strawberries
            frozen-meals: frozen pizza, pizza, fish fingers, frytki
            ice-cream: ice cream, vanilla ice cream, chocolate ice cream, lody waniliowe, ice cubes
            pasta: pasta, spaghetti, egg noodles, makaron, makaronu, makaron pełnoziarnisty
            rice: basmati rice, ryż, kasza gryczana, red lentils
            baking: flour, brown sugar, baking powder, mąka, mąka pszenna, cukier, proszek do pieczenia, drożdże
            oil: olive oil, extra virgin olive oil, olive oil extra virgin, oliwa z oliwek, olej rzepakowy, balsamic vinegar
            sauces: ketchup, soy sauce, tomato sauce, bbq sauce, mayo, sos sojowy, majonez, sos pomidorowy
            spices: salt, black pepper, ground cinnamon, sól, pieprz, papryka słodka, stock cubes
            canned: tinned tomatoes, tuna in oil, tin of tuna, baked beans, coconut milk, tomato soup, chicken soup, zupa pomidorowa, pomidory w puszce, tuńczyk w oleju, koncentrat pomidorowy, ogórki kiszone, oliwki, can of chickpeas
            cereal: porridge oats, granola, płatki owsiane, chocolate cereal
            spreads: strawberry jam, honey, peanut butter, dżem truskawkowy, miód, masło orzechowe
            crisps: crisps, salt and vinegar crisps, tortilla chips, cheese crackers, chipsy, chipsy paprykowe
            nuts: almonds, salted peanuts, raisins, orzechy włoskie, migdały
            sweets: chocolate, milk chocolate, dark chocolate, czekolada mleczna, gorzka czekolada, żelki, chewing gum
            biscuits: chocolate biscuits, peanut butter cookies, ciastka, herbatniki
            water: water, sparkling water, 6 bottles of water, woda, woda gazowana, 6x woda niegazowana
            juice: orange juice, apple juice, sok jabłkowy, sok pomarańczowy, 2 soki
            soft-drinks: coke, coca cola, pepsi max, lemonade, cola zero
            coffee: coffee, ground coffee, coffee with milk, kawa, kawa ziarnista
            tea: green tea, tea bags, mint tea, herbata, zielona herbata, herbata miętowa
            beer: beer, 4x beer, craft beer, piwo, 6 piw, piwo bezalkoholowe
            wine: red wine, wino, wino czerwone
            cleaning: washing up liquid, dishwasher tablets, bin bags, sponges, płyn do naczyń, worki na śmieci, płyn do mycia naczyń
            laundry: laundry detergent, fabric softener, proszek do prania
            paper: toilet paper, toilett paper, kitchen roll, papier toaletowy, ręczniki papierowe, chusteczki higieniczne
            kitchenware: tin foil, aluminium foil, baking paper, papier do pieczenia, AA batteries, baterie
            personal-care: shampoo, toothpaste, hand soap, pasta do zębów, szampon, mydło, żel pod prysznic
            baby: nappies, baby wipes, pieluchy, pampersy
            pet: cat food, chicken cat food, dog food, cat litter, karma dla kota, żwirek dla kota
        """
    }
}
