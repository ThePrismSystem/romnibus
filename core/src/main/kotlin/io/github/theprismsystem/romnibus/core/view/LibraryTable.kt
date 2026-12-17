package io.github.theprismsystem.romnibus.core.view

import java.text.Normalizer
import java.util.Locale

/** Sorting, filtering, searching and letter jumps over a platform's rows. */
object LibraryTable {
    /**
     * The rows that meet any of the [quick] filters and contain [search] in their title or path, sorted by [sort] in
     * order with the path breaking ties.
     */
    fun apply(
        rows: List<LibraryRow>,
        sort: List<SortKey>,
        quick: Set<QuickFilter>,
        search: String,
    ): List<LibraryRow> {
        val needle = fold(search.trim())
        val titles = rows.associate { it.fileId to fold(it.title) }
        val byKeys =
            sort
                .map { comparatorOf(it, titles) }
                .fold(Comparator<LibraryRow> { _, _ -> 0 }) { all, next -> all.then(next) }
        return rows
            .filter { row -> quick.isEmpty() || quick.any { meets(row, it) } }
            .filter { needle.isEmpty() || needle in titles.getValue(it.fileId) || needle in fold(it.relPath) }
            .sortedWith(byKeys.thenBy { it.relPath })
    }

    /** The title's first letter, A to Z with accents ignored, or `#`. */
    fun letterOf(row: LibraryRow): Char = initialOf(fold(row.title))

    /** Every row's letter, in order, worked out once for the jumps and the letter index. */
    fun lettersOf(rows: List<LibraryRow>): List<Char> = rows.map(::letterOf)

    /**
     * The first row of the next letter block ([step] 1) or the previous one ([step] -1) in list order, or [from] when
     * there's none.
     */
    fun jump(
        rows: List<LibraryRow>,
        from: Int,
        step: Int,
    ): Int = jumpIn(lettersOf(rows), from, step)

    /** [jump] over letters already worked out with [lettersOf]. */
    fun jumpIn(
        letters: List<Char>,
        from: Int,
        step: Int,
    ): Int {
        val start = blockStart(letters, from)
        return when {
            letters.isEmpty() -> from
            step > 0 -> (from + 1 until letters.size).firstOrNull { letters[it] != letters[from] } ?: from
            start == 0 -> from
            else -> blockStart(letters, start - 1)
        }
    }

    /** Whether [row] meets the quick [filter]. */
    fun meets(
        row: LibraryRow,
        filter: QuickFilter,
    ) = when (filter) {
        QuickFilter.MATCHED -> row.matched
        QuickFilter.UNMATCHED -> !row.matched
        QuickFilter.MISFILED -> row.identity?.misfile != null
    }

    /** Titles sort on the same folded text [letterOf] reads, with the `#` block first, so letter blocks stay whole. */
    private fun comparatorOf(
        key: SortKey,
        titles: Map<Long, String>,
    ): Comparator<LibraryRow> =
        when (key.column) {
            Column.GAME ->
                directed(
                    compareBy({ initialOf(titles.getValue(it.fileId)) != '#' }, { titles.getValue(it.fileId) }),
                    key.descending,
                )
            Column.REGION -> missingLast(key.descending) { it.regions.firstOrNull() }
            Column.LANGUAGE -> missingLast(key.descending) { it.languages.firstOrNull() }
            Column.SIZE -> directed(compareBy { it.size }, key.descending)
            Column.REMARKS -> missingLast(key.descending) { it.remark?.rank }
        }

    private fun directed(
        comparator: Comparator<LibraryRow>,
        descending: Boolean,
    ) = if (descending) comparator.reversed() else comparator

    private fun <T : Comparable<T>> missingLast(
        descending: Boolean,
        selector: (LibraryRow) -> T?,
    ): Comparator<LibraryRow> = compareBy(nullsLast(if (descending) reverseOrder() else naturalOrder<T>()), selector)
}

private val MARKS = Regex("\\p{Mn}+")

/** Lower case with accents and other combining marks removed, for search and for the letter index. */
private fun fold(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

private fun initialOf(folded: String): Char = folded.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'

private fun blockStart(
    letters: List<Char>,
    index: Int,
): Int {
    var start = index
    while (start > 0 && letters[start - 1] == letters[index]) start--
    return start
}
