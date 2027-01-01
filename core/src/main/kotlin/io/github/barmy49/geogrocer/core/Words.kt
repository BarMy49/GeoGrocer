package io.github.barmy49.geogrocer.core

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

internal enum class Language { EN, PL }

private val marks = Regex("""\p{Mn}+""")
private val wordPattern = Regex("""\p{L}[\p{L}\p{Mn}\p{Nd}']*|\p{Nd}+\p{L}[\p{L}\p{Mn}\p{Nd}]*""")

/** Lower case without accents: "Żółty" becomes "zolty". */
internal fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(marks, "").replace('ł', 'l').replace("'", "")

private const val POLISH_LETTERS = "ąćęłńóśźż"

/** "milk for coffee" is milk: whatever follows one of these only describes the product. "Smak" is for "chipsy o smaku papryki". */
internal val prepositions = setOf("with", "in", "for", "from", "without", "no", "z", "ze", "w", "we", "do", "na", "dla", "bez", "od", "po", "smak", "smaku")
private val fillers = setOf("of", "and", "the", "a", "an", "some", "i", "oraz")

/** One word of an item, with the forms it can be recognised by. */
internal class Token(val raw: String, val polish: Boolean, val afterPreposition: Boolean) {
    val en = stemEnglish(raw)
    val pl = stemPolish(raw)
    val forms get() = setOf(raw, en, pl)
}

internal fun tokenize(text: String): List<Token> {
    var afterPreposition = false
    val tokens = mutableListOf<Token>()
    for (match in wordPattern.findAll(text)) {
        val word = fold(match.value)
        when {
            // A leading "do" or "z" describes nothing yet.
            word in prepositions -> afterPreposition = tokens.isNotEmpty()
            word in fillers || word.length < 2 -> Unit
            else -> tokens += Token(word, match.value.lowercase().any { it in POLISH_LETTERS }, afterPreposition)
        }
    }
    return tokens
}

internal fun stemEnglish(word: String): String = when {
    word.length <= 3 -> word
    word.endsWith("ies") && word.length > 4 -> word.dropLast(3) + "y"
    word.endsWith("ie") && word.length > 4 -> word.dropLast(2) + "y"
    listOf("ches", "shes", "sses", "xes", "oes").any(word::endsWith) -> word.dropLast(2)
    word.endsWith("ss") || word.endsWith("us") -> word
    word.endsWith("s") -> word.dropLast(1)
    else -> word
}

private val polishEndings = listOf("ami", "ach", "owi", "iem", "ow", "om", "em", "ie", "y", "i", "a", "e", "o", "u")

/** Drops the case ending, and the "e" that appears in "bułek" and "ogórek" but not in "bułki" and "ogórki". */
internal fun stemPolish(word: String): String {
    val ending = polishEndings.firstOrNull { word.endsWith(it) && word.length - it.length >= 3 }.orEmpty()
    val stem = word.dropLast(ending.length)
    return if (stem.length > 4 && stem.endsWith("ek")) stem.dropLast(2) + "k" else stem
}

/** Edit distance where swapping two neighbouring letters counts as one mistake. */
internal fun typoDistance(a: String, b: String, limit: Int): Int {
    if (abs(a.length - b.length) > limit) return limit + 1
    val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
    for (i in 1..a.length) for (j in 1..b.length) {
        val cost = if (a[i - 1] == b[j - 1]) 0 else 1
        d[i][j] = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = min(d[i][j], d[i - 2][j - 2] + 1)
    }
    return d[a.length][b.length]
}
