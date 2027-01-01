# GeoGrocer

An Android shopping list that sorts itself by where things are in the store. Write what you need in any order, pick a store, and GeoGrocer gives you the shortest walk from the entrance, past every shelf you need, to the checkout.

<p>
  <img src="docs/images/biedronka.png" width="260" alt="Shopping list sorted by stops, with the route drawn on the floor plan of a Biedronka">
  <img src="docs/images/auchan.png" width="260" alt="The same list in an Auchan, in a different order">
  <img src="docs/images/lidl-dark.png" width="260" alt="The same list in a Lidl, in the dark theme">
  <img src="docs/images/speedrun.png" width="260" alt="A speedrun with one item skipped, eighteen seconds ahead of the best time">
  <img src="docs/images/store-creator.png" width="260" alt="A new store with four sections, and the app says what is inside Beers while it is typed">
  <img src="docs/images/plan-editor.png" width="260" alt="The floor plan of the new store, with the shelf for Beers selected">
  <img src="docs/images/victory.png" width="260" alt="The victory screen with a new best time and the time at every stop">
</p>

## What it does

- **Knows what things are.** "2x milk", "strawberry yoghurt", "1,5 kg ziemniaków" and "tomatos" all end up in the right section. English and Polish work side by side, offline.
- **Knows brands.** "Łaciate", "Tyskie", "Ptasie mleczko" and thousands of other names from [Open Food Facts](docs/open-food-facts.md) come with the app, so they work offline too.
- **Listens.** Tap the microphone and say the whole list: "two milks bread and six eggs" becomes three items. It uses the phone's own speech recognition, so the app needs no microphone permission.
- **Speaks English and Polish.** It follows the phone's language, and the menu switches it for this app only. Section names can be translated in the store file.
- **Finds the shortest route.** Up to 12 sections it is the true optimum, above that very close to it.
- **Follows you.** Ticking an item off tells the app where you are, and anything you add on the way is sorted from there.
- **Helps you draw your own store.** Type "Beers" or "Nabiał" and the app knows what is on those shelves. It draws a first floor plan from that, and you drag the shelves to where they are. The stores that come with the app can be changed the same way.
- **Learns.** If a store keeps something in an odd place, choose the section once. Exporting the store includes what it learned.
- **Leaves frozen food for last**, if you ask it to.
- **Times your trip.** The timer stops by itself with the last item, and a summary shows how long every stop took.
- **Races you.** In a speedrun you compete with your best time, which runs along as a ghost. Best times are kept for each store and list size, because three items are always faster than thirty. An item you can't find can be skipped for a time penalty, which you choose in the settings.
- **Keeps statistics**: trips, items, time, distance, best times and what you buy most often.

## Making a store

**Stores → Create a store**, then type the names of the sections in the order you walk past them. For each one the app fills in what is there:

| You type | It stocks |
| --- | --- |
| Beers | Beer & cider |
| Nabiał | Milk, yoghurt, butter, cream, cheese and eggs |
| Alkohole | Beer, wine and spirits, without the beer if that has its own section |
| Frozen fruit & veg | Frozen fruit & veg |

Tap a section to change what is in it, add single products or give it an aisle number. Below the list the app shows what the store does not have yet.

**Draw a floor plan** turns the sections into a first plan: fresh food along the walls, the rest in the middle. Drag a shelf to move it, drop it on another one to swap them, or pick a section and draw where it is. Without a plan the shopping list follows the order of the sections.

To change a store or start from a copy of one, open its menu in the list of stores. Once you have changed a store, app updates leave it alone.

## Stores are JSON files

Every store can be saved as a `.json` file from its menu and imported again, also on another phone. A store file lists the sections and what they stock, plus an optional floor plan drawn in plain text:

```
"map": [
  "################",
  "#DDDDDDDDDZZZZZ#",
  "#..............#",
  "#V..PP..SS..ZZ.#",
  "#V..PP..SS..ZZ.#",
  "#V.............#",
  "#@@#####$#$#$###"
]
```

See [docs/store-format.md](docs/store-format.md) for the format, and [app/src/main/assets/stores](app/src/main/assets/stores) for three complete examples: a Biedronka, an Auchan and a Lidl in Białystok. Their floor plans are approximate. [docs/bundled-stores.md](docs/bundled-stores.md) says which parts are known and which are guessed.

Import a store from **Stores → Import store file**, or open the `.json` from a file manager or a chat and choose GeoGrocer. If the file has mistakes, the app lists all of them with their position.

## Installing

Download the APK from the [latest release](https://github.com/BarMy49/GeoGrocer/releases/latest) and open it on a phone with Android 8.0 or later. The phone asks once whether the browser or file manager may install apps.

Every release is signed with the same key, so a newer one installs over the old one and keeps your lists and best times. The SHA-256 fingerprint of its certificate is:

```
02:49:48:3D:34:42:DF:BD:C2:34:F7:18:DF:8D:6E:6C:65:4C:3F:96:AE:05:94:3A:CB:F7:17:D8:74:EA:35:D4
```

## Building

Open the project in Android Studio, or with JDK 17+ and the Android SDK installed:

```
./gradlew :app:installDebug              # build and install on a connected device
./gradlew :core:test :app:testDebugUnitTest
```

### Making a release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` on `master`.
2. [Publish a release](https://github.com/BarMy49/GeoGrocer/releases/new) with the target `master` and the version as its tag, such as `v1.1.0`.

The [Release APK](.github/workflows/release.yml) action then runs the tests, builds the signed APK and adds it to the release. It needs two secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | The keystore as text: `base64 -w0 geogrocer-release.jks` |
| `RELEASE_KEYSTORE_PASSWORD` | Its password |

To build a signed APK yourself, put a `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in the project folder and run `./gradlew :app:assembleRelease`. Without that file the APK comes out unsigned. The key itself never goes into the repository.

### Where things are

| Where | What |
| --- | --- |
| `core` | Plain Kotlin, no Android: store files, item recognition, routing |
| `core/…/Catalog.kt` | The product categories and the words that lead to them |
| `core/…/product-names.txt` | Brands and other names from Open Food Facts, see [docs/open-food-facts.md](docs/open-food-facts.md) |
| `core/…/SectionNames.kt` | Guesses what a section stocks from its name |
| `core/…/StoreDraft.kt`, `PlanDrawing.kt` | A store and its floor plan while they are being made |
| `core/…/SpokenList.kt` | Cuts a dictated list into items |
| `app` | The Compose app |

Products and brands are recognised with data from [Open Food Facts](https://world.openfoodfacts.org) and its sister projects, made available under the [Open Database License](https://opendatacommons.org/licenses/odbl/1.0/). [product-names.txt](core/src/main/resources/io/github/barmy49/geogrocer/core/product-names.txt) is available under the same licence.

The Barlow typeface is used under the [SIL Open Font License](licenses/Barlow-OFL.txt).
