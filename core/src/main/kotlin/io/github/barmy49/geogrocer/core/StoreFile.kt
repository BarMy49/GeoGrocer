package io.github.barmy49.geogrocer.core

import io.github.barmy49.geogrocer.core.StoreProblem.Kind
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * A store file as written on disk. See docs/store-format.md.
 *
 * Everything is optional here so that [StoreFile.read] can report every mistake in one go.
 */
@Serializable
data class StoreFile(
    val format: String? = null,
    val version: Int? = null,
    val id: String? = null,
    val name: String? = null,
    val address: String? = null,
    val metresPerCell: Double? = null,
    val sections: List<SectionEntry> = emptyList(),
    val map: List<String>? = null,
    val products: Map<String, String> = emptyMap(),
) {
    @Serializable
    data class SectionEntry(
        val id: String? = null,
        val name: String? = null,
        val aisle: String? = null,
        /** The name in other languages, by language code: "en" to "Dairy". */
        val names: Map<String, String> = emptyMap(),
        val stocks: List<String> = emptyList(),
    ) {
        /** What the app shows in a language such as "pl". */
        fun nameIn(language: String): String = names[language] ?: name ?: id.orEmpty()
    }

    /** Checks a store that was already parsed, such as one saved by the app. */
    fun check(): StoreImport = StoreValidator(this).validate(emptyList())

    fun write(): String = json.encodeToString(this) + "\n"

    companion object {
        const val FORMAT = "geogrocer-store"
        const val VERSION = 1

        @OptIn(ExperimentalSerializationApi::class)
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            allowComments = true
            allowTrailingComma = true
            prettyPrint = true
            prettyPrintIndent = "  "
            explicitNulls = false
        }

        private val storeKeys = setOf("\$schema", "format", "version", "id", "name", "address", "metresPerCell", "sections", "map", "products")

        fun read(text: String): StoreImport {
            val element = try {
                json.parseToJsonElement(text.removePrefix("\uFEFF"))
            } catch (e: SerializationException) {
                val offset = Regex("""offset (\d+)""").find(e.message.orEmpty())?.groupValues?.get(1)?.toInt()
                val line = offset?.let { text.take(it).count { c -> c == '\n' } + 1 }
                return rejected(if (line == null) StoreProblem(Kind.NOT_JSON) else StoreProblem(Kind.NOT_JSON_NEAR, line))
            }
            val root = element as? JsonObject ?: return rejected(StoreProblem(Kind.NOT_AN_OBJECT))
            val file = try {
                json.decodeFromJsonElement<StoreFile>(root)
            } catch (e: IllegalArgumentException) {
                val path = Regex("""path:? \$\.?(\S+)""").find(e.message.orEmpty())?.groupValues?.get(1)
                return rejected(if (path == null) StoreProblem(Kind.WRONG_TYPE) else StoreProblem(Kind.WRONG_TYPE_AT, path))
            }
            val unknown = (root.keys - storeKeys).map { StoreProblem(Kind.UNKNOWN_FIELD, it) }
            return StoreValidator(file).validate(unknown)
        }

        private fun rejected(problem: StoreProblem) = StoreImport.Rejected(listOf(problem))
    }
}

sealed interface StoreImport {
    /** [warnings] are things the author probably wants to fix. The store works without. */
    data class Accepted(val store: Store, val warnings: List<StoreProblem>) : StoreImport
    data class Rejected(val errors: List<StoreProblem>) : StoreImport
}
