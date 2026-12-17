package io.github.theprismsystem.romnibus.core.view

/** The letter index beside the table: # and A to Z, top to bottom. */
object LetterStrip {
    val letters: List<Char> = listOf('#') + ('A'..'Z')

    /** The letter at [offset] along a strip [extent] long, clamped to the ends. */
    fun at(
        offset: Float,
        extent: Float,
    ): Char = letters[(offset / extent * letters.size).toInt().coerceIn(letters.indices)]

    /**
     * Whether every letter gets its own [line] in [extent]; when not, the strip shows only #, the current letter and
     * Z.
     */
    fun fits(
        extent: Float,
        line: Float,
    ): Boolean = extent >= line * letters.size

    /** Where [letter] sits on the folded strip, from 0 at # to 1 at Z. */
    fun place(letter: Char): Float = letters.indexOf(letter).coerceAtLeast(0) / (letters.size - 1f)
}
