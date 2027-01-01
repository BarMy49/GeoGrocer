package io.github.barmy49.geogrocer.core

// What a section stocks is a list of category ids. A category stands for everything below it as well.

/** Whether the list includes a category, by itself or as a part of a wider one. */
fun List<String>.includes(categoryId: String): Boolean = Catalog.lineage(categoryId).any { it in this }

/** Leaves out categories that are part of another one on the list. */
fun List<String>.withoutRepeats(): List<String> = filterNot { id -> Catalog.lineage(id).drop(1).any { it in this } }

/** Adds a whole category. Parts of it that were on the list have no use any more. */
fun List<String>.adding(categoryId: String): List<String> =
    if (includes(categoryId)) this else filterNot { categoryId in Catalog.lineage(it) } + categoryId

/**
 * Takes a category off, and splits up a wider one that it is part of: dairy without eggs is milk, cheese and so on.
 *
 * Nothing changes where the wider one is more than its parts. Health & beauty without medicine has no
 * other name, but it does not need one either: a section that stocks medicine itself goes first.
 */
fun List<String>.removing(categoryId: String): List<String> {
    val above = Catalog.lineage(categoryId)
    fun rest(id: String): List<String> = when {
        id == categoryId -> emptyList()
        id in above && Catalog.children(id).size > 1 -> Catalog.children(id).flatMap { rest(it.id) }
        else -> listOf(id)
    }
    return filterNot { categoryId in Catalog.lineage(it) && it != categoryId }.flatMap(::rest).distinct()
}

/** The categories that none of these sections has, as few and as wide as possible. */
fun missingFrom(sections: List<List<String>>): List<Category> {
    val stocked = sections.flatten().toSet()
    fun missing(category: Category): List<Category> {
        if (category.id in stocked) return emptyList()
        val children = Catalog.children(category.id)
        val parts = children.flatMap(::missing)
        return when {
            parts == children -> listOf(category)
            // One part is not the whole: a shelf with medicine is no place for shampoo.
            children.size == 1 -> listOf(category)
            else -> parts
        }
    }
    return Catalog.children(null).flatMap(::missing)
}
