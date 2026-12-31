# The stores that come with the app

None of the three chains publishes floor plans of its shops. These maps are put together from press photos and articles, and the gaps are filled with what is usual in shops of that kind. Treat them as a starting point: walk through the shop once, correct the file, and import it again. The format is explained in [store-format.md](store-format.md).

When you change a file here, raise `BUNDLED_VERSION` in `ShoppingViewModel.kt`. Installed apps then read the files again. Corrections made in the app are kept.

## Biedronka, ul. Trawiasta 2

The best documented of the three, thanks to photos from its opening in September 2020.

| Part of the map | Where it comes from |
| --- | --- |
| Floor of 733 m², 5 tills | [Press release][b1] |
| Fridges along one wall, fruit and vegetable stands beside them, bakery and cakes across the far end | [Photos][b1] |
| Cold cuts next to cheese, with cheese further in | [Photos][b1] |
| Water on the wall past the bakery, freezers and jars on the way there | [Photos][b1] |
| "Nowe w tym tygodniu" baskets beside the fruit | [Photos][b1] |
| Fruit and vegetables first after the entrance | [Article about the chain, 2015][b2] |
| Only frozen food in low freezers | [Article about the chain, 2021][b3] |
| Beer, wine and spirits on the shelf behind the baskets | Guessed from cans and bottles in the background of a photo |
| Shape of the floor, side of the entrance, dairy, meat, ready meals and all other shelves | Guessed |

## Lidl, ul. Poleska 71

No usable photo or description of this branch was found, only its size. The map follows what is written about Lidl shops in general.

| Part of the map | Where it comes from |
| --- | --- |
| Floor of about 1270 m² | [Article about the opening, 2023][l1] |
| Bakery first, then fruit and vegetables, dairy, and meat with cold cuts | [Article about Lidl shops, 2026][l2] |
| Long aisles along the shop with the fridges across the far end | [Article about Lidl shops, 2024][l3] |
| Dairy in the corner, meat at the very end | [Article about Lidl shops, 2025][l4] |
| Shape of the floor, tills, freezers, alcohol, special buys and all other shelves | Guessed |

Some Lidl shops are built as a mirror image. If this one is, reverse every row of the map.

## Auchan, ul. Hetmańska 16

The least certain of the three. Nothing was found about where things are in this branch, and the size of its shop floor is not published either, so the file has no `metresPerCell` and the app shows no distances.

| Part of the map | Where it comes from |
| --- | --- |
| Fresh food on the left with bread, a bistro corner and cakes, fruit and vegetables like a market, home and seasonal goods on the right | [Press release about another branch, Piaseczno, 2022][a1] |
| Everything else | Guessed |

[b1]: https://media.biedronka.pl/108991-biedronka-zaprasza-na-wygodne-zakupy-w-bialymstoku
[b2]: https://www.dlahandlu.pl/detal-hurt/planogramy-lidla-i-biedronki-zobacz-jak-ukladaja-asortyment-aby-zwiekszyc-sprzedaz,44134.html
[b3]: https://businessinsider.com.pl/finanse/handel/sklepy-biedronki-przeszly-mocny-lifting-siec-zaprasza-do-biedronek-30/yl3rxr1
[l1]: https://bialystok.naszemiasto.pl/otwarcie-nowego-lidla-przy-ul-poleskiej-to-11-sklep-tej/ar/c3-9445219
[l2]: https://bezprawnik.pl/lidle-sa-takie-same-ale-nie-do-konca/
[l3]: https://businessinsider.com.pl/wiadomosci/lidl-testuje-nowy-uklad-sklepow-zobacz-co-sie-zmienia/z4tgyn0
[l4]: https://espresso.com.pl/nowy-uklad-sklepow-lidl-nie-wszystkim-sie-spodoba/
[a1]: https://media.auchan.pl/pr/783621/auchan-retail-polska-wprowadza-innowacyjny-koncept-hipermarketu-otwarty-na-nowe-potrzeby-i-styl-zycia-konsumenta
