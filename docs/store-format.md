# Store files

A store is one `.json` file. It says which products each section stocks and, if you draw it, where the sections are. GeoGrocer works out the shortest walk from that.

You don't have to write one by hand: the app can create and change stores under **Stores**, and save them in this format. This page is for those who would rather use a text editor, or want to know what is in the file.

## The quickest store

List the sections in the order you walk past them. That is all it takes: the shopping list follows the same order.

```json
{
  "format": "geogrocer-store",
  "name": "Corner Shop",
  "sections": [
    { "id": "door", "name": "Crates by the door", "stocks": ["produce"] },
    { "id": "fridge", "name": "Fridge", "stocks": ["dairy", "deli"] },
    { "id": "shelf", "name": "Back shelf", "stocks": ["pantry", "snacks"] }
  ]
}
```

## A store with a floor plan

Add a `map` and the app finds the shortest route for each list. The map is a drawing made of text: every character is one square of the shop floor, seen from above.

```json
{
  "format": "geogrocer-store",
  "version": 1,
  "id": "market-square",
  "name": "Market Square",
  "address": "1 Market Square",
  "metresPerCell": 1,
  "sections": [
    { "id": "V", "name": "Fruit & vegetables", "stocks": ["produce"] },
    { "id": "D", "name": "Dairy wall", "names": { "pl": "Nabiał" }, "stocks": ["milk", "yoghurt", "cheese", "eggs"] },
    { "id": "P", "name": "Pasta & tins", "aisle": "1", "stocks": ["pasta", "canned"] },
    { "id": "S", "name": "Snacks & drinks", "aisle": "2", "stocks": ["snacks", "drinks"] },
    { "id": "Z", "name": "Freezers", "stocks": ["frozen"] }
  ],
  "map": [
    "################",
    "#DDDDDDDDDZZZZZ#",
    "#..............#",
    "#V..PP..SS..ZZ.#",
    "#V..PP..SS..ZZ.#",
    "#V..PP..SS..ZZ.#",
    "#V.............#",
    "#@@#####$#$#$###"
  ],
  "products": {
    "hummus": "D"
  }
}
```

| Character | Meaning |
| --- | --- |
| `.` | Floor you can walk on |
| `#` or space | Wall, or anything else in the way |
| `@` | Entrance |
| `$` | Checkout |
| A section `id` | Shelf belonging to that section |

Tips for drawing:

- Rough is fine. What matters is which sections face the same aisle, not exact sizes.
- A shelf unit with different products on each side is two columns, such as `PS`. You reach `P` from the left and `S` from the right.
- The same character can appear in several places, for example bread by the door and again at the back. The route uses whichever is handier.
- You collect from the middle of a section, so split a very long shelf into two sections.
- Every section has to be on the map and reachable from the entrance.

## Fields

| Field | Needed | Meaning |
| --- | --- | --- |
| `format` | yes | Always `"geogrocer-store"` |
| `version` | no | Always `1` for now |
| `id` | no | Identifies the store. Importing a file with the same `id` replaces the old version. Made from the name when left out |
| `name` | yes | Shown in the app |
| `address` | no | Shown in the store list, handy for telling branches apart |
| `metresPerCell` | no | Size of one map square. Without it the app does not show distances |
| `sections` | yes | See below |
| `map` | no | The floor plan. Without it, sections are visited in the order listed |
| `products` | no | Exceptions, as `"product": "section id"`. These win over the categories |

Each section has:

| Field | Needed | Meaning |
| --- | --- | --- |
| `id` | yes | With a map, the one character that draws it. Upper and lower case differ |
| `name` | no | Shown above the items to collect there |
| `names` | no | The name in other languages, such as `{ "en": "Dairy" }`. The app shows the one that fits its language (`en` or `pl`) and otherwise `name` |
| `aisle` | no | Aisle number on the sign |
| `stocks` | no | Categories from the list below, in the order you pass them |

Comments (`// …`) and trailing commas are allowed. If something is wrong, the app lists every mistake with its position and imports nothing.

When you move an item to another section in the app, it is remembered for that store. Exporting the store writes those corrections into `products`, so the shared file gets better with use.

## Categories

A section that stocks a category also takes everything indented below it. The most precise match wins, so `dairy` in one section and `cheese` in another works as you would expect.

- `produce` Fruit & vegetables
  - `fruit` Fruit
  - `vegetables` Vegetables
    - `salad` Salad leaves
  - `herbs` Fresh herbs
- `flowers` Flowers & plants
- `bakery` Bakery
  - `bread` Bread & rolls
    - `tortillas` Wraps & tortillas
  - `pastries` Cakes & pastries
- `dairy` Dairy
  - `milk` Milk
    - `plant-milk` Plant milk
  - `yoghurt` Yoghurt
  - `butter` Butter & margarine
  - `cream` Cream & desserts
  - `cheese` Cheese
  - `eggs` Eggs
- `meat` Meat
  - `poultry` Poultry
  - `beef` Beef
  - `pork` Pork
  - `mince` Mince
- `deli` Deli & cold cuts
- `ready-meals` Chilled ready meals
- `fish` Fish & seafood
- `frozen` Frozen food
  - `frozen-vegetables` Frozen fruit & veg
  - `frozen-meals` Frozen pizza & meals
  - `ice-cream` Ice cream & ice
- `pantry` Pantry
  - `pasta` Pasta & noodles
  - `rice` Rice & grains
  - `baking` Baking
  - `oil` Oil & vinegar
  - `sauces` Sauces & condiments
  - `spices` Herbs & spices
  - `canned` Tins & jars
  - `cereal` Breakfast cereal
  - `spreads` Jam, honey & spreads
- `snacks` Snacks
  - `crisps` Crisps & salty snacks
  - `nuts` Nuts & dried fruit
  - `sweets` Chocolate & sweets
  - `biscuits` Biscuits
- `drinks` Drinks
  - `water` Water
  - `juice` Juice
  - `soft-drinks` Soft drinks
  - `coffee` Coffee
  - `tea` Tea & hot chocolate
  - `beer` Beer & cider
  - `wine` Wine
  - `spirits` Spirits
- `household` Household
  - `cleaning` Cleaning
  - `laundry` Laundry
  - `paper` Paper goods
  - `kitchenware` Kitchen & home
- `personal-care` Health & beauty
  - `medicine` Medicine
- `baby` Baby
- `pet` Pets
- `magazines` Papers & magazines
