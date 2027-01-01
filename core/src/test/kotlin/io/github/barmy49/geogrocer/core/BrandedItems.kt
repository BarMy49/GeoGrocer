package io.github.barmy49.geogrocer.core

/** Brands and less common products, the way they are written on shopping lists in Poland. */
internal object BrandedItems {
    val byCategory: Map<String, List<String>> by lazy { EverydayItems.parse(LISTED) }

    private const val LISTED = """
        milk: mleko zagęszczone, łaciate 3,2%, mleko łaciate, mleko łowickie
        plant-milk: oatly, alpro owsiane, napój owsiany bez cukru
        butter: delma, kasia, rama, masło extra polskie, osełka
        yoghurt: jogobella truskawka, activia, actimel, bakoma, ayran, jogurt pitny, danone, skyr waniliowy, zott naturalny, danio
        cream: monte, śmietanka 30% łaciata, panna cotta
        cheese: almette, hochland plastry, president camembert, philadelphia, serek wiejski, twaróg półtłusty, piątnica serek wiejski, grana padano, burrata, ser pleśniowy, bryndza, scamorza
        deli: tarczyński, berlinki, kabanosy tarczyński, krakus szynka, mielonka, salceson, schab pieczony plastry, prosciutto
        poultry: nogi z kurczaka, podudzia z kurczaka, filet z kurczaka, korpus z kurczaka
        meat: golonka, żeberka
        fish: łosoś wędzony, tatar z łososia, dorada, paluszki krabowe, matiasy, tilapia, śledzie w oleju
        sweets: wedel, milka, kinder bueno, ptasie mleczko, wawel, haribo, mentos, orbit, tic tac, toffifee, merci, michałki, snickers, grześki, princessa, raffaello, sezamki, baton proteinowy, prince polo, knoppers
        biscuits: delicje, belvita, oreo, petit beurre, pieguski, hity, jeżyki, wafle prince polo
        crisps: lays, lay's zielona cebulka, pringles, cheetos, crunchips, doritos, monster munch, lajkonik paluszki, prażynki, chrupki kukurydziane, wasa
        soft-drinks: pepsi max, sprite, mirinda, 7up, tiger, monster, oshee, nestea, schweppes, red bull, dr pepper, kwas chlebowy, mountain dew
        juice: kubuś, tymbark, tymbark jabłko mięta, hortex sok pomarańczowy, cappy, sok z marchwi, kubuś marchewka, fortuna, tarczyn
        water: cisowianka, żywiec zdrój, nałęczowianka, muszynianka, kropla beskidu
        beer: tyskie, żubr, lech, okocim, desperados, heineken, somersby, perła, łomża
        wine: prosecco, wino musujące
        spirits: żubrówka, soplica, jack daniels, jagermeister, żołądkowa gorzka
        coffee: jacobs, nescafe, tchibo, lavazza, inka, cappuccino, mk cafe
        tea: lipton, dilmah, melisa, rooibos, pokrzywa, saga
        pasta: lubella, barilla, makaron lubella świderki, vifon, zupka vifon, orecchiette, soba
        rice: kasza jaglana, ryż jaśminowy, quinoa, kuskus
        canned: pudliszki fasolka, kukurydza bonduelle, brzoskwinie w syropie, fasolka po bretońsku, paprykarz szczeciński, konserwa turystyczna, korniszony, passata pomidorowa, ananas w puszce
        sauces: winiary majonez, majonez kielecki, heinz, kikkoman, ajwar, ajvar, tortex, sos czosnkowy
        spices: kucharek, vegeta, kamis, prymat, czosnek granulowany, garam masala
        baking: kisiel, galaretka, delecta, cukier puder, cukier wanilinowy, bułka tarta, ksylitol, erytrytol, mleko w proszku
        cereal: chocapic, cini minis, cheerios, corn flakes, płatki górskie, crownfield
        spreads: nutella, łowicz dżem, dżem łowicz, masło orzechowe felix, syrop klonowy, krem orzechowy
        ice-cream: magnum, big milk, algida, grycan, lody koral
        frozen-meals: pizza guseppe, frytki aviko, zapiekanki, frosta, pizza ristorante
        frozen: hortex mrożonka, mrożone maliny, kopytka mrożone
        frozen-vegetables: mieszanka chińska
        ready-meals: pierogi virtu, hummus sante, tortellini, sajgonki, sałatka grecka, zapiekanka makaronowa, pasta jajeczna, krokiety, beyond burger
        bread: tost pszenny, pumpernikiel, sucharki
        pastries: strucla makowa, babka, eklerki, faworki, brioszka
        cleaning: domestos, ludwik, cif, finish, ajax, fairy, bref, płyn do naczyń fairy, worki jan niezbędny
        laundry: ariel, vizir, persil, perwoll, lenor, vanish, silan
        paper: velvet, regina, foxy, mola, ręczniki kuchenne
        personal-care: nivea, dove, colgate, head & shoulders, elmex, blend-a-med, ziaja, gillette, always, rexona, woda micelarna, lakier do paznokci, tusz do rzęs, szczoteczki do zębów oral-b, krem nivea, maseczka do twarzy, garnier
        baby: bobovita, gerber, pampers, bebilon, hipp, dada, huggies, kaszka mleczna
        pet: whiskas, pedigree, felix, sheba, kitekat, chappi, purina, przysmaki dla kota, karma mokra
        medicine: apap, ibuprom, gripex, strepsils, rutinoscorbin, theraflu, magnez, witamina d3
        nuts: bakalland orzechy, żurawina suszona, bakalland, alesto, pestki słonecznika
        kitchenware: papier śniadaniowy, folia spożywcza, słomki
        eggs: jajka z wolnego wybiegu, jaja przepiórcze
        vegetables: pomidorki koktajlowe, kiełki, bataty, cukinia, kapusta pekińska, rzodkiewki, botwinka, fenkuł
        salad: mieszanka sałat
        fruit: pomelo, liczi, maliny, borówki amerykańskie, granat, marakuja, pitaja
    """
}
