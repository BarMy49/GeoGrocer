package io.github.barmy49.geogrocer.core

import java.io.File

internal fun read(text: String): Store = when (val result = StoreFile.read(text)) {
    is StoreImport.Accepted -> result.store
    is StoreImport.Rejected -> error(result.errors.joinToString("\n"))
}

internal fun store(sections: String, vararg map: String): Store = read(
    """{ "format": "geogrocer-store", "name": "Test", "metresPerCell": 1, "sections": [$sections], "map": [${map.joinToString { "\"$it\"" }}] }""",
)

private fun example(name: String) = read(File("src/test/resources/stores/example-$name.json").readText())

/** Made-up stores, so that the tests do not change whenever a real shop moves its shelves. */
internal val supermarket by lazy { example("supermarket") }
internal val discounter by lazy { example("discounter") }
internal val cornerShop by lazy { example("corner-shop") }

/** The stores that come with the app. */
internal val bundledFiles = File("../app/src/main/assets/stores").listFiles().orEmpty().sorted()
