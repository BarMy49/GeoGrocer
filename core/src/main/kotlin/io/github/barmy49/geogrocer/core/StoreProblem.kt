package io.github.barmy49.geogrocer.core

/** Something wrong with a store file. The app puts it into words, with [args] filled in. */
data class StoreProblem(val kind: Kind, val args: List<Any>) {
    constructor(kind: Kind, vararg args: Any) : this(kind, args.toList())

    /** The comments name the [args] in order. A "section" is its position and name: "2 (Dairy)". */
    enum class Kind {
        NOT_JSON,
        NOT_JSON_NEAR, // line
        NOT_AN_OBJECT,
        WRONG_TYPE,
        WRONG_TYPE_AT, // field
        UNKNOWN_FIELD, // field
        NOT_A_STORE, // expected format
        NEWER_VERSION,
        NO_NAME,
        BAD_SCALE,
        NO_SECTIONS,
        SECTION_WITHOUT_ID, // section
        SECTION_ID_REPEATED, // section, id
        SECTION_ID_RESERVED, // section, id
        SECTION_ID_TOO_LONG, // section
        UNKNOWN_CATEGORY, // section, category
        MISSPELT_CATEGORY, // section, category, suggestion
        UNKNOWN_PRODUCT_SECTION, // product, section id
        MAP_EMPTY,
        MAP_TOO_BIG, // characters, limit
        MAP_UNKNOWN_SYMBOL, // symbol, row, column
        MAP_WITHOUT_ENTRANCE, // symbol
        MAP_WITHOUT_CHECKOUT, // symbol
        NO_WAY_THROUGH,
        SECTION_NOT_ON_MAP, // name, id
        SECTION_UNREACHABLE, // name, id
    }
}
