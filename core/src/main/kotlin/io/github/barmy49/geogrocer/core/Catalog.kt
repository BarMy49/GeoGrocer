package io.github.barmy49.geogrocer.core

/**
 * What kind of product something is, independent of any shop.
 *
 * A store file lists which categories each section stocks. A section that stocks a parent
 * ("dairy") also takes its children ("milk").
 *
 * [en] and [pl] are comma-separated words and phrases. [ItemMatcher] deals with plurals, Polish case
 * endings, accents and typos, so one form is enough unless the stem itself changes. A leading "="
 * matches that exact form only ("=peppers" are vegetables, "pepper" is a spice).
 *
 * This is what comes first. What it does not have, such as brands, is looked up in [ProductNames].
 *
 * An [ingredient] loses to any other product named in the same item, so "strawberry yoghurt" is
 * yoghurt and "zupa pomidorowa" is soup.
 */
class Category internal constructor(
    val id: String,
    val parent: String?,
    private val labelEn: String,
    private val labelPl: String,
    internal val en: String,
    internal val pl: String,
    internal val ingredient: Boolean = false,
) {
    /** What to call it in a language such as "pl". English unless there is something better. */
    fun labelIn(language: String): String = if (language == "pl") labelPl else labelEn

    /** A few things that belong here, for someone who wonders what the label means. */
    fun examplesIn(language: String): List<String> {
        // Other forms of the same word, or of the label, would be no help.
        fun start(word: String) = fold(word).take(4)
        val label = labelIn(language).split(' ').map(::start).toSet()
        return (if (language == "pl") pl else en).split(", ").map { it.removePrefix("=") }.distinctBy(::start).filter { start(it) !in label }.take(4)
    }
}

object Catalog {
    val categories: List<Category> = listOf(
        Category("produce", null, "Fruit & vegetables", "Owoce i warzywa", "greengrocery, fruit and veg", "warzywa i owoce, owoce i warzywa", ingredient = true),
        Category(
            "fruit", "produce", "Fruit", "Owoce",
            "fruit, apple, banana, orange, lemon, lime, pear, grape, grapefruit, strawberry, raspberry, blueberry, blackberry, cranberry, cherry, plum, peach, nectarine, apricot, melon, watermelon, pineapple, mango, kiwi, avocado, pomegranate, fig, papaya, passion fruit, clementine, mandarin, tangerine, satsuma, berry, rhubarb, coconut, currant",
            "owoc, jabłko, banan, pomarańcza, cytryna, limonka, gruszka, winogrono, grejpfrut, truskawka, malina, borówka, jagoda, jeżyna, żurawina, wiśnia, czereśnia, śliwka, brzoskwinia, nektarynka, morela, arbuz, ananas, awokado, granat, figa, klementynka, mandarynka, rabarbar, kokos, porzeczka, agrest, marakuja, liczi, pomelo, pitaja, kaki, melon, kiwi, mango",
            ingredient = true,
        ),
        Category(
            "vegetables", "produce", "Vegetables", "Warzywa",
            "vegetable, veg, veggies, tomato, cherry tomato, potato, spud, onion, shallot, spring onion, garlic, carrot, cucumber, =peppers, bell pepper, red pepper, green pepper, yellow pepper, chilli, chili pepper, jalapeno, broccoli, cauliflower, cabbage, kale, sprout, courgette, zucchini, aubergine, eggplant, mushroom, celery, celeriac, leek, beetroot, beet, radish, turnip, parsnip, swede, pumpkin, squash, sweet potato, asparagus, green beans, pea, corn on the cob, fennel, ginger, artichoke, okra, pak choi, bok choy",
            "warzywo, włoszczyzna, czerwona papryka, czerwona cebula, pomidor, pomidorki, ziemniak, kartofel, kartofli, cebula, cebulka, szalotka, szczypiorek, czosnek, czosnku, marchew, marchewka, marchwi, ogórek, papryka, papryczka, brokuł, kalafior, kapusta, jarmuż, brukselka, cukinia, bakłażan, pieczarka, grzyb, boczniak, kurka, seler, por, burak, rzodkiewka, rzepa, korzeń pietruszki, dynia, batat, szparag, fasolka szparagowa, bób, imbir, karczoch, botwinka, fenkuł, koper włoski, kalarepa, pasternak, kiełki, rzeżucha",
            ingredient = true,
        ),
        Category("salad", "vegetables", "Salad leaves", "Sałaty", "salad, lettuce, rocket, arugula, spinach, iceberg, romaine, watercress, coleslaw", "sałata, sałatka, rukola, szpinak, roszponka, surówka, mieszanka sałat", ingredient = true),
        Category("herbs", "produce", "Fresh herbs", "Świeże zioła", "herb, basil, parsley, coriander, cilantro, mint, dill, chives, rosemary, thyme", "zioła, bazylia, pietruszka, natka, natka pietruszki, kolendra, mięta, koperek, koper, rozmaryn, tymianek", ingredient = true),
        Category("flowers", null, "Flowers & plants", "Kwiaty i rośliny", "flower, bouquet, tulip, houseplant, potting soil", "kwiaty, kwiatek, bukiet, tulipan, doniczka, ziemia do kwiatów"),

        Category("bakery", null, "Bakery", "Pieczywo i ciasta", "bakery", "pieczywo, piekarnia"),
        Category(
            "bread", "bakery", "Bread & rolls", "Chleb i bułki",
            "bread, loaf, loaves, toast, bread roll, garlic bread, banana bread, sourdough, baguette, roll, bun, bagel, pitta, pita, naan, ciabatta, focaccia, english muffin, crumpet",
            "chleb, chlebek, bułka, bułeczka, bagietka, kajzerka, grahamka, rogal, tost, bajgiel, chałka, pumpernikiel, lawasz, sucharki",
        ),
        Category("tortillas", "bread", "Wraps & tortillas", "Tortille", "tortilla, wrap, taco", "tortilla"),
        Category(
            "pastries", "bakery", "Cakes & pastries", "Ciasta i drożdżówki",
            "pastry, croissant, cake, muffin, doughnut, donut, cupcake, brownie, danish, pain au chocolat, pie, cheesecake, swiss roll, cinnamon bun, scone, pancake",
            "ciasto, drożdżówka, pączek, babeczka, tort, sernik, szarlotka, makowiec, rogalik, naleśnik, eklerka, brioszka, faworki, strucla, babka",
        ),

        Category("dairy", null, "Dairy", "Nabiał", "dairy", "nabiał"),
        Category("milk", "dairy", "Milk", "Mleko", "milk, buttermilk, milkshake, chocolate milk", "mleko, maślanka"),
        Category("plant-milk", "milk", "Plant milk", "Napoje roślinne", "oat milk, almond milk, soy milk, soya milk, rice milk, oat drink, plant milk", "mleko owsiane, mleko migdałowe, mleko sojowe, mleko ryżowe, mleko roślinne, napój owsiany, napój migdałowy, napój sojowy"),
        Category("yoghurt", "dairy", "Yoghurt", "Jogurty i kefiry", "yoghurt, yogurt, vanilla yoghurt, yogourt, skyr, kefir, fromage frais", "jogurt, kefir, skyr, zsiadłe mleko"),
        Category("butter", "dairy", "Butter & margarine", "Masło i margaryna", "butter, margarine, ghee", "masło, margaryna, smalec"),
        Category("cream", "dairy", "Cream & desserts", "Śmietana i desery", "cream, creme fraiche, custard, pudding, dessert", "śmietana, śmietanka, kwaśna śmietana, budyń, deser, serek homogenizowany, panna cotta"),
        Category(
            "cheese", "dairy", "Cheese", "Sery",
            "cheese, cheddar, mozzarella, parmesan, feta, brie, camembert, gouda, edam, halloumi, ricotta, mascarpone, cream cheese, gorgonzola, emmental, gruyere",
            "ser, serek, żółty ser, biały ser, twaróg, twarogu, twarożek, parmezan, oscypek, kaszkawał, bryndza, serek wiejski",
        ),
        Category("eggs", "dairy", "Eggs", "Jajka", "egg", "jajko, jajo"),

        Category("meat", null, "Meat", "Mięso", "meat, steak, lamb, veal, duck, turkey, venison, rib, burger, beefburger, meatball, kebab", "mięso, stek, jagnięcina, cielęcina, kaczka, indyk, żeberka, burger, klopsik, wątróbka, golonka, flaki, ozorki, podroby, królik", ingredient = true),
        Category("poultry", "meat", "Poultry", "Drób", "chicken, poultry, turkey breast, turkey mince, drumstick", "kurczak, drób, filet z kurczaka, pierś z kurczaka, udko, uda, skrzydełka, filet z indyka, pierś z indyka", ingredient = true),
        Category("beef", "meat", "Beef", "Wołowina", "beef, sirloin, ribeye, brisket", "wołowina, rostbef, antrykot, gulasz, polędwica wołowa", ingredient = true),
        Category("pork", "meat", "Pork", "Wieprzowina", "pork, tenderloin", "wieprzowina, schab, karkówka, łopatka, polędwiczka", ingredient = true),
        Category("mince", "meat", "Mince", "Mięso mielone", "mince, minced meat, ground beef, ground meat, minced beef", "mielone, mięso mielone", ingredient = true),
        Category(
            "deli", null, "Deli & cold cuts", "Wędliny",
            "deli, ham, salami, bacon, sausage, chorizo, prosciutto, pepperoni, cold cuts, pate, hot dog, frankfurter, pancetta, pastrami, sliced turkey",
            "wędlina, szynka, salami, boczek, kiełbasa, kiełbaska, parówka, kabanos, pasztet, kaszanka, polędwica sopocka, baleron, frankfurterka, mortadela, salceson, mielonka, metka, wątrobianka, pasztetowa, kindziuk, schab pieczony",
        ),
        Category("ready-meals", null, "Chilled ready meals", "Dania gotowe", "ready meal, sandwich, hummus, houmous, guacamole, tzatziki, sushi, fresh pasta, fresh soup, tofu, tempeh, falafel, pizza dough, puff pastry", "danie gotowe, dania gotowe, kanapka, hummus, sushi, tofu, tempeh, falafel, pierogi, gnocchi, kopytka, uszka, ciasto francuskie, ciasto na pizzę, sałatka jarzynowa, pasta jajeczna, pasta warzywna, sałatka grecka, zapiekanka makaronowa, krokiety"),
        Category("fish", null, "Fish & seafood", "Ryby i owoce morza", "fish, salmon, cod, haddock, trout, mackerel, sea bass, prawn, shrimp, mussel, squid, crab, seafood, herring, fresh tuna, tuna steak, =sole", "ryba, łosoś, łososia, dorsz, pstrąg, makrela, krewetka, małże, śledź, śledzia, owoce morza, karp, halibut, mintaj, dorada, matias, matjas, tilapia, sandacz, szczupak, flądra, węgorz, kalmary, ośmiornica, paluszki krabowe, stek z tuńczyka, stek z łososia, tatar z łososia", ingredient = true),

        Category("frozen", null, "Frozen food", "Mrożonki", "frozen", "mrożonka, mrożone, mrożony"),
        Category("frozen-vegetables", "frozen", "Frozen fruit & veg", "Mrożone owoce i warzywa", "frozen vegetables, frozen peas, frozen spinach, frozen berries, frozen fruit, frozen corn, petits pois", "mrożone warzywa, mrożony groszek, mrożony szpinak, mrożone owoce, mrożone truskawki, warzywa na patelnię, bukiet warzyw, mieszanka chińska"),
        Category("frozen-meals", "frozen", "Frozen pizza & meals", "Mrożona pizza i dania", "pizza, fish finger, nuggets, oven chips, fries, frozen chips, hash brown, frozen fish", "pizza, paluszki rybne, nuggetsy, frytki, mrożona ryba, zapiekanka"),
        Category("ice-cream", "frozen", "Ice cream & ice", "Lody i lód", "ice cream, ice lolly, vanilla ice cream, ice lollies, popsicle, sorbet, gelato, ice cube, =ice", "lody, lód, sorbet, kostki lodu"),

        Category("pantry", null, "Pantry", "Produkty sypkie i przetwory", "pantry, dry goods", "produkty sypkie"),
        Category("pasta", "pantry", "Pasta & noodles", "Makarony", "pasta, spaghetti, penne, fusilli, macaroni, lasagne, lasagna, tagliatelle, noodle, linguine, farfalle, orzo, ramen", "makaron, spaghetti, penne, świderki, lasagne, zupka chińska"),
        Category("rice", "pantry", "Rice & grains", "Ryż i kasze", "rice, basmati, couscous, quinoa, bulgur, buckwheat, lentil, barley, polenta", "ryż, kasza, kaszka manna, kuskus, komosa, soczewica, pęczak, bulgur"),
        Category(
            "baking", "pantry", "Baking", "Do pieczenia",
            "flour, sugar, yeast, baking powder, baking soda, bicarbonate of soda, vanilla, vanilla extract, cocoa, cocoa powder, breadcrumb, cornflour, cornstarch, chocolate chip, sprinkles, gelatine, sweetener",
            "mąka, cukier, cukru, drożdże, drożdży, proszek do pieczenia, soda oczyszczona, wanilia, kakao, bułka tarta, skrobia, żelatyna, galaretka, słodzik, mak",
        ),
        Category("oil", "pantry", "Oil & vinegar", "Oleje i ocet", "oil, olive oil, vinegar, balsamic", "olej, oliwa, oliwa z oliwek, ocet, octu"),
        Category(
            "sauces", "pantry", "Sauces & condiments", "Sosy i dodatki",
            "sauce, ketchup, mayonnaise, mayo, mustard, pesto, tabasco, sriracha, dressing, salad dressing, salsa, gravy, curry paste, horseradish, dip, tahini",
            "sos, ketchup, majonez, musztarda, pesto, chrzan, dressing, ćwikła, pasta curry, tahini, ajwar",
        ),
        Category(
            "spices", "pantry", "Herbs & spices", "Przyprawy",
            "spice, salt, pepper, black pepper, ground pepper, white pepper, paprika, cinnamon, oregano, cumin, turmeric, curry powder, nutmeg, bay leaf, bay leaves, dried herbs, dried basil, stock, stock cube, bouillon, garlic powder, onion powder, chilli powder, chilli flakes, seasoning",
            "przyprawa, sól, pieprz, papryka słodka, papryka ostra, papryka mielona, papryka wędzona, cynamon, oregano, kminek, kurkuma, gałka muszkatołowa, liść laurowy, liście laurowe, ziele angielskie, kostka rosołowa, bulion, majeranek, vegeta, czosnek granulowany",
            ingredient = true,
        ),
        Category(
            "canned", "pantry", "Tins & jars", "Konserwy i słoiki",
            "canned, tinned, tuna, chopped tomatoes, tomato paste, tomato puree, passata, bean, butter beans, chickpea, sweetcorn, corn, olive, pickle, gherkin, sauerkraut, coconut milk, coconut cream, sardine, anchovy, caper, sun dried tomatoes, soup, chicken noodle soup, broth",
            "konserwa, tuńczyk, ananas w puszce, brzoskwinie w puszce, pomidory w puszce, pomidory krojone, koncentrat, koncentrat pomidorowy, przecier, passata, fasola, fasolka, fasolka po bretońsku, ciecierzyca, groszek, kukurydza, oliwki, ogórki konserwowe, ogórki kiszone, kapusta kiszona, mleko kokosowe, sardynki, kapary, suszone pomidory, zupa, barszcz, zupa krem, żurek, gołąbki, papryka konserwowa",
        ),
        Category("cereal", "pantry", "Breakfast cereal", "Płatki śniadaniowe", "cereal, oat, oatmeal, porridge, muesli, granola, cornflakes, corn flakes, bran flakes, cereal bar", "płatki, musli, granola, owsianka, otręby"),
        Category("spreads", "pantry", "Jam, honey & spreads", "Dżemy, miód i kremy", "jam, honey, marmalade, peanut butter, almond butter, nutella, chocolate spread, syrup, marmite", "dżem, miód, miodu, powidła, konfitura, marmolada, masło orzechowe, nutella, krem czekoladowy, krem orzechowy, syrop"),

        Category("snacks", null, "Snacks", "Przekąski", "snack", "przekąska"),
        Category("crisps", "snacks", "Crisps & salty snacks", "Chipsy i słone przekąski", "crisps, chips, popcorn, pretzel, cracker, tortilla chips, salt and vinegar crisps, cheese and onion crisps, nachos, rice cakes, crispbread, breadstick", "chipsy, czipsy, popcorn, precelki, krakersy, paluszki, nachosy, chrupki, wafle ryżowe, pieczywo chrupkie"),
        Category(
            "nuts", "snacks", "Nuts & dried fruit", "Orzechy i bakalie",
            "nut, almond, cashew, peanut, walnut, hazelnut, pistachio, pecan, raisin, sultana, =dates, dried fruit, dried apricots, prune, sunflower seeds, pumpkin seeds, chia seeds, trail mix",
            "orzech, orzeszki, migdał, nerkowiec, pistacja, rodzynki, daktyle, suszone owoce, suszone śliwki, suszone morele, bakalie, pestki, pestki dyni, słonecznik, siemię lniane, nasiona chia",
            ingredient = true,
        ),
        Category("sweets", "snacks", "Chocolate & sweets", "Czekolada i słodycze", "chocolate, =sweets, milk chocolate, candy, candies, gum, gummy, gummies, lollipop, marshmallow, fudge, liquorice, snickers, kitkat", "czekolada, słodycze, gorzka czekolada, mleczna czekolada, biała czekolada, cukierki, guma do żucia, żelki, baton, batonik, lizak, ptasie mleczko, pianki, bombonierka, chałwa, krówki"),
        Category("biscuits", "snacks", "Biscuits", "Ciastka", "biscuit, cookie, digestives, oreo, shortbread, wafer, gingerbread", "ciastka, ciasteczka, herbatniki, wafelki, wafle, pierniki, delicje, biszkopty"),

        Category("drinks", null, "Drinks", "Napoje", "drink, beverage", "napój, napoje"),
        Category("water", "drinks", "Water", "Woda", "water", "woda"),
        Category("juice", "drinks", "Juice", "Soki", "juice, tomato juice, carrot juice, smoothie, cordial, nectar", "sok, nektar, smoothie, kompot, syrop malinowy, mus owocowy"),
        Category("soft-drinks", "drinks", "Soft drinks", "Napoje gazowane", "soda, cola, coke, pepsi, lemonade, fanta, sprite, energy drink, red bull, iced tea, ice tea, ginger ale, ginger beer, tonic, tonic water, fizzy drink, soft drink, kombucha", "cola, pepsi, lemoniada, oranżada, fanta, sprite, energetyk, napój gazowany, napój energetyczny, mrożona herbata, tonik"),
        Category("coffee", "drinks", "Coffee", "Kawa", "coffee, coffee beans, espresso, decaf", "kawa, kapsułki do kawy, kapsułki do ekspresu, kawa mielona, filtry do kawy, mrożona kawa"),
        Category("tea", "drinks", "Tea & hot chocolate", "Herbata i gorąca czekolada", "tea, camomile, chamomile, hot chocolate, earl grey", "herbata, herbatka, zielona herbata, czarna herbata, rumianek, melisa, gorąca czekolada, pokrzywa, rooibos, yerba mate"),
        Category("beer", "drinks", "Beer & cider", "Piwo i cydr", "beer, lager, =ale, ipa, cider, stout", "piwo, cydr, radler"),
        Category("wine", "drinks", "Wine", "Wino", "wine, prosecco, champagne", "wino, prosecco, szampan, czerwone wino, białe wino, różowe wino, chardonnay, merlot, cabernet, riesling"),
        Category("spirits", "drinks", "Spirits", "Mocne alkohole", "vodka, whisky, whiskey, gin, rum, tequila, brandy, liqueur, =spirits, alcohol", "wódka, whisky, gin, rum, likier, nalewka, alkohol, brandy, koniak"),

        Category("household", null, "Household", "Dom i chemia", "household", "chemia"),
        Category(
            "cleaning", "household", "Cleaning", "Środki czystości",
            "washing up liquid, dish soap, dishwasher tablets, dishwasher salt, bleach, cleaner, sponge, bin bags, bin liner, trash bags, garbage bags, cleaning cloth, descaler, rubber gloves, mop, disinfectant, air freshener",
            "płyn do naczyń, płyn do mycia naczyń, płyn do mycia okien, domestos, tabletki do zmywarki, kapsułki do zmywarki, sól do zmywarki, wybielacz, płyn do podłóg, płyn do szyb, gąbka, worki na śmieci, ścierka, odkamieniacz, rękawiczki, mop, kostka do wc, odświeżacz",
        ),
        Category("laundry", "household", "Laundry", "Pranie", "detergent, laundry detergent, washing powder, laundry, fabric softener, softener, washing liquid, stain remover", "proszek do prania, płyn do prania, kapsułki do prania, płyn do płukania, odplamiacz"),
        Category("paper", "household", "Paper goods", "Artykuły papierowe", "toilet paper, toilet roll, loo roll, kitchen roll, kitchen paper, paper towel, tissue, napkin, serviette", "papier toaletowy, ręcznik papierowy, chusteczki, serwetki, ręcznik kuchenny, ręczniki kuchenne"),
        Category(
            "kitchenware", "household", "Kitchen & home", "Kuchnia i dom",
            "foil, cling film, plastic wrap, baking paper, parchment paper, greaseproof paper, freezer bags, sandwich bags, candle, battery, batteries, light bulb, lightbulb, matches, lighter, paper plates, straws, charcoal",
            "folia, papier do pieczenia, woreczki śniadaniowe, świeczka, świeca, bateria, żarówka, zapałki, zapalniczka, talerzyki papierowe, węgiel drzewny, znicz, słomki, wykałaczki, papier śniadaniowy, talerze, sztućce, garnek, patelnia",
        ),

        Category(
            "personal-care", null, "Health & beauty", "Zdrowie i uroda",
            "shampoo, conditioner, shower gel, body wash, face wash, soap, hand soap, toothpaste, toothbrush, mouthwash, dental floss, deodorant, razor, shaving foam, shaving gel, shaving cream, moisturiser, face cream, hand cream, sun cream, body lotion, sunscreen, sanitary towels, sanitary pads, tampon, cotton pads, cotton buds, plaster, make up, makeup, lip balm, hair dye, hair gel, condom",
            "szampon, odżywka, żel pod prysznic, żel do mycia, płyn do kąpieli, mydło, pasta do zębów, szczoteczka, płyn do płukania ust, nić dentystyczna, dezodorant, antyperspirant, maszynka do golenia, pianka do golenia, żel do golenia, balsam, krem do twarzy, krem do rąk, krem do opalania, podpaski, tampony, płatki kosmetyczne, waciki, patyczki do uszu, plastry, pomadka, farba do włosów, prezerwatywy",
        ),
        Category("medicine", "personal-care", "Medicine", "Leki", "paracetamol, ibuprofen, aspirin, painkiller, vitamin, cough syrup, throat lozenges, medicine", "paracetamol, ibuprofen, apap, aspiryna, witamina, syrop na kaszel, tabletki na gardło, =lek, =leki, magnez"),
        Category("baby", null, "Baby", "Dla dzieci", "nappy, nappies, diaper, wipes, baby wipes, wet wipes, baby food, baby formula, formula milk, infant formula, baby milk", "pieluchy, pieluszki, pampersy, chusteczki nawilżane, mokre chusteczki, mleko modyfikowane, kaszka dla dzieci"),
        Category("pet", null, "Pets", "Dla zwierząt", "dog food, cat food, pet food, cat litter, kitty litter, dog treats, cat treats, bird seed, dog biscuits", "karma, żwirek, przysmaki dla psa, saszetki dla kota, pokarm dla kota, pokarm dla psa"),
        Category("magazines", null, "Papers & magazines", "Prasa i kartki", "newspaper, magazine, greeting card, birthday card", "gazeta, czasopismo, kartka urodzinowa"),
    )

    private val byId = categories.associateBy { it.id }
    private val byParent = categories.groupBy { it.parent }

    operator fun get(id: String): Category? = byId[id]

    /** The category followed by its ancestors: plant-milk, milk, dairy. */
    fun lineage(id: String): List<String> = generateSequence(byId[id]) { byId[it.parent] }.map { it.id }.toList()

    /** The categories directly below one, or the widest ones for null. */
    fun children(id: String?): List<Category> = byParent[id].orEmpty()

    fun isFrozen(id: String): Boolean = "frozen" in lineage(id)
}
