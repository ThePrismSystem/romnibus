package io.github.theprismsystem.romnibus.core.view

/** The columns the table shows, in order, and whether the remark goes under the title instead of in its own column. */
data class ColumnLayout(
    val columns: List<Column>,
    val remarksUnderTitle: Boolean,
)

/** Fits the table's columns to its width at the system font scale. */
object Columns {
    private val MIN_WIDTH_DP =
        mapOf(
            Column.GAME to 280f,
            Column.REGION to 110f,
            Column.LANGUAGE to 60f,
            Column.SIZE to 90f,
            Column.REMARKS to 200f,
        )

    /**
     * Leaves out the [hidden] columns (never Game), then until the rest fit: Language, then Size; then Region if
     * Remarks fits as a column without it; else Remarks folds under the title, then Region goes if it still doesn't
     * fit.
     */
    fun layout(
        widthDp: Float,
        fontScale: Float,
        hidden: Set<Column>,
    ): ColumnLayout {
        val shown = Column.entries.filter { it == Column.GAME || it !in hidden }
        val noLanguage = shown - Column.LANGUAGE
        val noSize = noLanguage - Column.SIZE
        val candidates =
            buildList {
                add(ColumnLayout(shown, false))
                add(ColumnLayout(noLanguage, false))
                add(ColumnLayout(noSize, false))
                if (Column.REMARKS in noSize) {
                    add(ColumnLayout(noSize - Column.REGION, false))
                    add(ColumnLayout(noSize - Column.REMARKS, true))
                    add(ColumnLayout(noSize - Column.REMARKS - Column.REGION, true))
                } else {
                    add(ColumnLayout(noSize - Column.REGION, false))
                }
            }
        return candidates.firstOrNull { layout ->
            layout.columns.sumOf { MIN_WIDTH_DP.getValue(it).toDouble() } *
                fontScale <=
                widthDp
        }
            ?: candidates.last()
    }
}
