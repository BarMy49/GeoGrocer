# GeoGrocer

An Android shopping list that sorts itself by where things are in the store. Write what you need in any order, pick a store, and GeoGrocer gives you the shortest walk from the entrance, past every shelf you need, to the checkout.

<p>
  <img src="docs/images/biedronka.png" width="260" alt="Shopping list sorted by stops, with the route drawn on the floor plan of a Biedronka">
  <img src="docs/images/auchan.png" width="260" alt="The same list in an Auchan, in a different order">
  <img src="docs/images/lidl-dark.png" width="260" alt="The same list in a Lidl, in the dark theme">
  <img src="docs/images/speedrun.png" width="260" alt="A speedrun, seven seconds ahead of the best time">
  <img src="docs/images/victory.png" width="260" alt="The victory screen with a new best time and the time at every stop">
</p>

## What it does

- **Knows what things are.** "2x milk", "strawberry yoghurt", "1,5 kg ziemniaków" and "tomatos" all end up in the right section. English and Polish work side by side, offline.
- **Listens.** Tap the microphone and say the whole list: "two milks bread and six eggs" becomes three items. It uses the phone's own speech recognition, so the app needs no microphone permission.
- **Speaks English and Polish.** It follows the phone's language, and the menu switches it for this app only. Section names can be translated in the store file.
- **Finds the shortest route.** Up to 12 sections it is the true optimum, above that very close to it.
- **Follows you.** Ticking an item off tells the app where you are, and anything you add on the way is sorted from there.
- **Learns.** If a store keeps something in an odd place, choose the section once. Exporting the store includes what it learned.
- **Leaves frozen food for last**, if you ask it to.
- **Times your trip.** The timer stops by itself with the last item, and a summary shows how long every stop took.
- **Races you.** In a speedrun you compete with your best time, which runs along as a ghost. Best times are kept for each store and list size, because three items are always faster than thirty.
- **Keeps statistics**: trips, items, time, distance, best times and what you buy most often.

## Stores are JSON files

A store file lists the sections and what they stock, plus an optional floor plan drawn in plain text:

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

## Building

Open the project in Android Studio, or with JDK 17+ and the Android SDK installed:

```
./gradlew :app:installDebug              # build and install on a connected device
./gradlew :core:test :app:testDebugUnitTest
```

Runs on Android 8.0 and later.

| Where | What |
| --- | --- |
| `core` | Plain Kotlin, no Android: store files, item recognition, routing |
| `core/…/Catalog.kt` | The product categories and the words that lead to them |
| `core/…/SpokenList.kt` | Cuts a dictated list into items |
| `app` | The Compose app |

The Barlow typeface is used under the [SIL Open Font License](licenses/Barlow-OFL.txt).
