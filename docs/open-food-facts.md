# Product names from Open Food Facts

GeoGrocer knows words such as "milk" and "ser żółty" from a hand-written catalogue ([Catalog.kt](../core/src/main/kotlin/io/github/barmy49/geogrocer/core/Catalog.kt)). Brands and less common products come from [Open Food Facts](https://world.openfoodfacts.org), a free database of food products made by volunteers, and its sister projects Open Beauty Facts, Open Pet Food Facts and Open Products Facts.

The app does not ask these databases anything while you shop. A list of names comes with it: [product-names.txt](../core/src/main/resources/io/github/barmy49/geogrocer/core/product-names.txt). So it works without a connection, answers while you type, and your list stays on the phone. Open Food Facts also asks apps not to use its search for every letter that is typed.

## What the names bring

Measured with products sold in Poland that were kept aside when the names were learned, and with the three stores that come with the app:

| What is on the list | Right shelf, catalogue only | Right shelf, with the names | Wrong shelf, catalogue only | Wrong shelf, with the names |
| --- | --- | --- | --- | --- |
| Full product name | 51 % | 70 % | 24 % | 17 % |
| Full product name and brand | 50 % | 73 % | 18 % | 15 % |
| Only the brand | 3 % | 47 % | 3 % | 11 % |

The rest is not recognised, so the section has to be chosen by hand. Full names on packages are harder than what people write on a shopping list, and some products are filed wrongly in the database, so these numbers are for comparing versions and not for how often the app is right in daily use. Many brands make all sorts of things and cannot be told from the name alone.

## How the list is made

1. [categories.txt](../tools/openfoodfacts/categories.txt) says which categories of Open Food Facts belong in which category of the app.
2. The Polish and English words for all those categories are added, such as "orecchiette" or "scamorza", if the app does not know them yet.
3. Words, brands and phrases that are typical of one category are taken from the names of the products sold in Poland. A name is only added if it brings clearly more of those products to the right shelf than it leads astray.
4. [brands.txt](../tools/openfoodfacts/brands.txt) has brands that everybody knows but the database has too little about. It is written by hand and wins over what was learned.

The hand-written catalogue always wins over the list, and the products in a store file win over both.

## Making it again

Download these into one folder, about 1.6 GB:

- From `https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/`: `en.openfoodfacts.org.products.csv.gz`, `en.openbeautyfacts.org.products.csv.gz`, `en.openpetfoodfacts.org.products.csv.gz` and `en.openproductsfacts.org.products.csv.gz`
- From `https://raw.githubusercontent.com/openfoodfacts/openfoodfacts-server/main/taxonomies/`, into a subfolder `taxonomies`: `food/categories.txt` as `food.txt`, `beauty/categories.txt` as `beauty.txt`, `petfood/categories.txt` as `petfood.txt` and `product/categories.txt` as `product.txt`

Then run this. It takes a few minutes the first time, prints the numbers in the table above and writes the new list.

```
./gradlew :core:openFoodFacts -Pexports=/path/to/folder
./gradlew :core:test
```

The current list was made from the exports of 28 December 2026.

## Licence

The databases are available under the [Open Database License](https://opendatacommons.org/licenses/odbl/1.0/) and their contents under the [Database Contents License](https://opendatacommons.org/licenses/dbcl/1.0/). The list is derived from them, so the same licences apply to it, and the app names the source on the Stores screen.
