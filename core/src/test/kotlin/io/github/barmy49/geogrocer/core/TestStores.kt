package io.github.barmy49.geogrocer.core

import java.io.File

internal fun read(text: String): Store = when (val result = StoreFile.read(text)) {
    is StoreImport.Accepted -> result.store
    is StoreImport.Rejected -> error(result.errors.joinToString("\n"))
}

internal fun store(sections: String, vararg map: String): Store = read(
    """{ "format": "geogrocer-store", "name": "Test", "metresPerCell": 1, "sections": [$sections], "map": [${map.joinToString { "\"$it\"" }}] }""",
)

private fun bundled(name: String) = read(File("../app/src/main/assets/stores/$name.json").readText())

internal val supermarket by lazy { bundled("example-supermarket") }
internal val discounter by lazy { bundled("example-discounter") }
internal val cornerShop by lazy { bundled("example-corner-shop") }
