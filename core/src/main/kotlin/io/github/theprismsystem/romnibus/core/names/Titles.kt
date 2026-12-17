package io.github.theprismsystem.romnibus.core.names

import java.text.Normalizer

private val TRAILING_ARTICLE = Regex(", (the|a|an)( - |$)")
private val APOSTROPHES = Regex("['’`]")
private val COMBINING_MARKS =
    setOf(
        Character.NON_SPACING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt(),
    )

/**
 * A title key for matching across naming conventions: lowercase words with accents folded away, articles and
 * punctuation removed, and `&` or a spaced ` + ` read as "and".
 */
fun normalizeTitle(title: String): String {
    val folded =
        Normalizer
            .normalize(title, Normalizer.Form.NFKD)
            .codePoints()
            .filter { Character.getType(it) !in COMBINING_MARKS }
            .toArray()
            .let { String(it, 0, it.size) }
            .lowercase()
    val spelled =
        TRAILING_ARTICLE
            .replace(folded, "$2")
            .replace(APOSTROPHES, "")
            .replace("&", " and ")
            .replace(" + ", " and ")
    val words =
        spelled
            .codePoints()
            .map { if (Character.isLetterOrDigit(it)) it else ' '.code }
            .toArray()
            .let { String(it, 0, it.size) }
            .split(' ')
            .filter { it.isNotEmpty() }
    val withoutArticle = if (words.size > 1 && words.first() == "the") words.drop(1) else words
    return withoutArticle.joinToString(" ")
}
