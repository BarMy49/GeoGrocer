package io.github.barmy49.geogrocer.core

/**
 * Guesses what a section stocks from the name on its sign: "Beers" is beer and "Nabiał" is dairy.
 *
 * A sign often says something that nobody writes on a shopping list, such as "Freezers" or "Kosmetyki".
 * Those are in [signs]. For the rest the words in [Catalog] do.
 */
object SectionNames {
    /** Words on signs and the categories they stand for. Those with nothing after the "=" would be mistaken for something else. */
    private val signs = """
        fresh produce, greengrocer, greens, warzywniak, zieleniak, stragan = produce
        garden, plants, florist, ogród, ogrodnicze, rośliny, kwiaciarnia = flowers
        bread and pastries, bakery products, pieczywo i ciasta = bakery
        patisserie, cukiernia, ciasta = pastries
        dairy products, produkty mleczne, mleczne = dairy
        fridge, fridges, chilled, refrigerated, lodówka, lodówki, chłodnia, chłodnie = dairy deli ready-meals
        butcher, butchers, rzeźnik, masarnia, mięsny, mięsne, lada mięsna, stoisko mięsne = meat
        fishmonger, rybny, rybne, stoisko rybne = fish
        cold meats, charcuterie, wędliniarnia = deli
        convenience, lunch, lunches, food to go, take away, garmażerka, garmażeria, garmażeryjne, na wynos = ready-meals
        freezer, freezers, zamrażarka, zamrażarki, mrożonki = frozen
        grocery, groceries, food cupboard, dry food, spożywcze, artykuły spożywcze, sypkie = pantry
        tins, cans, jars, przetwory, słoiki, puszki, konserwy, kiszonki, pickles = canned
        condiments = sauces
        world food, world foods, international, asian, kuchnia świata, kuchnie świata, kuchnia azjatycka, orientalne = sauces tortillas
        breakfast, śniadanie, śniadaniowe, produkty śniadaniowe = cereal spreads
        baking ingredients, home baking, dodatki do ciast = baking
        confectionery, słodkie = sweets biscuits
        salty snacks, savoury snacks, słone przekąski = crisps nuts
        alcohol, alcoholic drinks, off licence, liquor, liquor store, booze, alkohole, napoje alkoholowe, monopolowy, stoisko monopolowe, trunki = beer wine spirits
        wine cellar, winiarnia = wine
        cleaning products, cleaning supplies, środki czyszczące, sprzątanie = cleaning
        paper, paper products, papier, papierowe, ręczniki = paper
        home, house, kitchen, homeware, housewares, special buys, middle aisle, new this week, dom, kuchnia, domowe, artykuły domowe, przemysłowe, artykuły przemysłowe, nowe w tym tygodniu = kitchenware
        health, beauty, hygiene, toiletries, cosmetics, bathroom, drogeria, higiena, higieniczne, uroda, pielęgnacja, kosmetyki, apteczka, łazienka = personal-care
        pharmacy, drugstore, supplements, apteka, suplementy = medicine
        baby, babies, kids, children, toddlers, dziecko, dzieci, dziecięce, niemowlę, niemowlęta = baby
        pet, pets, animals, dogs, cats, zwierzęta, zwierząt, zwierzaki, zoologiczny, zoologiczne, psy, psa, psów, koty = pet
        books, papers, press, prasa, książki, kiosk = magazines
        by the tills, tills, checkout, przy kasach, kasa, kasy = medicine magazines
        health food, toys, electronics, clothes, clothing, stationery, seasonal, cigarettes, tobacco =
        zdrowa żywność, zabawki, elektronika, ubrania, odzież, papiernicze, artykuły papiernicze, sezonowe, papierosy, tytoń =
    """

    private val index: EntryIndex by lazy {
        val written = signs.lines().filter { it.isNotBlank() }.flatMap { line ->
            val categories = line.substringAfter('=').split(' ').filter { it.isNotEmpty() }.ifEmpty { listOf(null) }
            line.substringBefore('=').split(',').flatMap { words -> categories.map { entry(words, it, Strength.PRODUCT) } }
        }
        val labels = Catalog.categories.flatMap { category ->
            val strength = if (category.ingredient) Strength.INGREDIENT else Strength.PRODUCT
            languages.map { entry(category.labelIn(it), category.id, strength) }
        }
        EntryIndex(written + labels)
    }

    private fun entry(words: String, categoryId: String?, strength: Strength) = Entry(tokenize(words), null, false, categoryId, null, strength)

    private val languages = listOf("en", "pl")
    private val separator = Regex("""\s*[,;/&+|]\s*|\s+(?:and|i|oraz|-|–)\s+""", RegexOption.IGNORE_CASE)
    private val frozen = setOf("frozen", "mrozone", "mrozony")

    /** The categories that a section with this name probably stocks, or nothing if the name does not say. */
    fun stocks(name: String): List<String> {
        val whole = tokenize(name)
        // "Frozen fruit & veg" is all frozen, while "Meat & fish" is two things.
        val parts = if (whole.any { it.raw in frozen }) listOf(whole) else name.split(separator).map(::tokenize)
        val found = ItemMatcher.signReading(whole, index) ?: parts.flatMap { part ->
            ItemMatcher.signReading(part, index) ?: ItemMatcher.everyCategory(part, index).ifEmpty { ItemMatcher.everyCategory(part.map(ItemMatcher::correctTypo), index) }
        }
        return found.distinct().withoutRepeats()
    }

    /** The name in the other language, by language code, if it is simply what a category is called in [language]: "Nabiał" is "Dairy". */
    fun translations(name: String, language: String): Map<String, String> {
        val category = Catalog.categories.find { fold(it.labelIn(language)) == fold(name.trim()) } ?: return emptyMap()
        return (languages - language).associateWith(category::labelIn)
    }
}
