package io.github.theprismsystem.romnibus.core.view

/** Applies the library view's inputs to its model, reading rows from [source] only when the platform changes. */
internal class ViewReducer(
    private val source: RowSource,
) {
    /**
     * Reads the tabs and opens [saved]'s platform, else the first tab, keeping the saved search, sort and filters and
     * whatever of the saved selection, focus and scroll the rows still hold.
     */
    fun open(
        saved: ViewState,
        area: InputArea = InputArea.TABLE,
    ): LibraryModel {
        val tabs = source.platforms()
        val tab = tabs.firstOrNull { it.pool == saved.platform } ?: tabs.firstOrNull()
        val all = tab?.let { source.rows(it.pool) }.orEmpty()
        val ids = all.mapTo(HashSet()) { it.fileId }
        val state = saved.copy(platform = tab?.pool, selected = saved.selected.filterTo(LinkedHashSet()) { it in ids })
        return LibraryModel(state, tabs, tab, all, emptyList(), TableCursor(null, state.selected), area).arranged()
    }

    fun reduce(
        model: LibraryModel,
        input: ViewInput,
    ): Pair<LibraryModel, ViewCommand?> =
        when (input) {
            is ViewInput.Press -> model.keyboard?.let { type(model, it, input.button) } ?: press(model, input.button)
            ViewInput.OpenKeyboard ->
                model.copy(keyboard = KeyboardState(model.state.search, model.state.search)) to null
            is ViewInput.Release -> model.withCursor(PadInput.release(model.cursor, input.button)) to null
            is ViewInput.ChoosePlatform ->
                (model.tabs.firstOrNull { it.pool == input.pool }?.let { switchTo(model, it) } ?: model) to null
            is ViewInput.FocusRow ->
                model.withCursor(
                    model.cursor.copy(
                        focus =
                            model.shown.indexOfFirst { it.fileId == input.fileId }.takeIf { it >= 0 }
                                ?: model.cursor.focus,
                    ),
                ) to
                    null
            is ViewInput.Area -> model.copy(area = input.area) to null
            else -> settle(model, input) to null
        }

    /** Inputs that change only the saved state, re-sorting and re-filtering when they change what's shown. */
    private fun settle(
        model: LibraryModel,
        input: ViewInput,
    ): LibraryModel {
        val state = model.state
        return when (input) {
            is ViewInput.Search -> model.copy(state = state.copy(search = input.text)).arranged()
            is ViewInput.ToggleQuick ->
                model
                    .copy(
                        state = state.copy(quick = state.quick.toggled(input.filter)),
                    ).arranged()
            is ViewInput.SetSort -> model.copy(state = state.copy(sort = input.keys)).arranged()
            is ViewInput.ToggleColumn -> model.copy(state = state.copy(hidden = state.hidden.toggled(input.column)))
            is ViewInput.ChoosePanel -> model.copy(state = state.copy(panel = input.panel))
            is ViewInput.Scrolled -> model.copy(state = state.copy(firstVisible = input.firstVisible))
            ViewInput.SwapScreens -> model.copy(state = state.copy(swapped = !state.swapped))
            is ViewInput.SetScreens -> model.copy(state = state.copy(screens = input.mode))
            is ViewInput.SetButtons -> model.copy(state = state.copy(buttons = input.layout))
            is ViewInput.HidePanel -> model.copy(state = state.copy(panelHidden = input.hidden))
            else -> model
        }
    }

    /**
     * The table's grammar applies in the table. The shoulders, Select and Start work in every area, and B in the
     * panels goes back to the table; the other buttons belong to whatever has focus there.
     */
    private fun press(
        model: LibraryModel,
        button: PadButton,
    ): Pair<LibraryModel, ViewCommand?> {
        val result =
            when {
                model.area == InputArea.TABLE || button in EVERYWHERE ->
                    PadInput.press(model.cursor, button, model.shown, model.letters)
                // B in the panels hands the keys back to the table.
                model.area == InputArea.PANEL && button == PadButton.B -> PadResult(model.cursor, ViewCommand.TABLE)
                else -> PadResult(model.cursor, null)
            }
        val moved = model.withCursor(result.cursor)
        return when (val command = result.command) {
            ViewCommand.PREVIOUS_PLATFORM -> step(moved, -1) to null
            ViewCommand.NEXT_PLATFORM -> step(moved, 1) to null
            ViewCommand.PREVIOUS_PANEL ->
                moved.copy(state = moved.state.copy(panel = moved.state.panel.next(-1))) to
                    null
            ViewCommand.NEXT_PANEL -> moved.copy(state = moved.state.copy(panel = moved.state.panel.next(1))) to null
            else -> moved to command
        }
    }

    /** A press on the open keyboard: the search follows the text, and Done or Cancel closes the keyboard. */
    private fun type(
        model: LibraryModel,
        keyboard: KeyboardState,
        button: PadButton,
    ): Pair<LibraryModel, ViewCommand?> {
        val (open, search) =
            when (val result = keyboard.press(button)) {
                is KeyResult.Typing -> result.state to result.state.text
                is KeyResult.Done -> null to result.text
                is KeyResult.Cancelled -> null to result.original
            }
        val typed = model.copy(keyboard = open)
        return (
            if (search ==
                model.state.search
            ) {
                typed
            } else {
                typed.copy(state = model.state.copy(search = search)).arranged()
            }
        ) to
            null
    }

    /** The tab [by] places away, wrapping around; a single tab stays put. */
    private fun step(
        model: LibraryModel,
        by: Int,
    ): LibraryModel {
        val index = model.tabs.indexOfFirst { it.pool == model.tab?.pool }
        val next = model.tabs.getOrNull((index + by).mod(model.tabs.size.coerceAtLeast(1)))
        return if (next == null || next.pool == model.tab?.pool) model else switchTo(model, next)
    }

    /** Opens [tab] with nothing selected and the first row focused. */
    private fun switchTo(
        model: LibraryModel,
        tab: PlatformTab,
    ): LibraryModel {
        val state = model.state.copy(platform = tab.pool, selected = emptySet(), focused = null, firstVisible = null)
        return model
            .copy(
                state = state,
                tab = tab,
                all = source.rows(tab.pool),
                cursor = TableCursor(null, emptySet()),
            ).arranged()
    }

    private companion object {
        val EVERYWHERE =
            setOf(PadButton.L1, PadButton.R1, PadButton.L2, PadButton.R2, PadButton.SELECT, PadButton.START)

        fun <T> Set<T>.toggled(item: T) = if (item in this) this - item else this + item

        fun Panel.next(by: Int) = Panel.entries[(ordinal + by).mod(Panel.entries.size)]
    }
}
