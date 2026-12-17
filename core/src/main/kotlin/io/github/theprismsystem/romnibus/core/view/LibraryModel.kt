package io.github.theprismsystem.romnibus.core.view

/**
 * The library view's whole state: the saved [state], the tabs, the current [tab]'s rows ([all]) and the ones shown
 * after sorting and filtering, the table cursor over [shown], and where input goes.
 */
internal data class LibraryModel(
    val state: ViewState,
    val tabs: List<PlatformTab>,
    val tab: PlatformTab?,
    val all: List<LibraryRow>,
    val shown: List<LibraryRow>,
    val cursor: TableCursor,
    val area: InputArea,
) {
    fun screen() =
        LibraryScreen(state, tabs, tab, shown, cursor.focus, area, Hints.of(area, cursor.selected.isNotEmpty()))

    /** Moves the cursor and writes its selection and focused file into the state. */
    fun withCursor(cursor: TableCursor) =
        copy(
            cursor = cursor,
            state = state.copy(selected = cursor.selected, focused = cursor.focus?.let { shown.getOrNull(it)?.fileId }),
        )

    /**
     * Sorts and filters the rows by the state, keeping the focused file and the scroll position where they're still
     * shown, else the first row and the top. A range in progress ends.
     */
    fun arranged(): LibraryModel {
        val shown = LibraryTable.apply(all, state.sort, state.quick, state.search)
        val focus = shown.indexOfFirst { it.fileId == state.focused }.takeIf { it >= 0 } ?: shown.indices.firstOrNull()
        val visible = state.firstVisible?.takeIf { id -> shown.any { it.fileId == id } }
        return copy(shown = shown, state = state.copy(firstVisible = visible))
            .withCursor(TableCursor(focus, state.selected))
    }
}
