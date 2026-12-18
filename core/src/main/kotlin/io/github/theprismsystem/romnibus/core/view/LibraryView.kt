package io.github.theprismsystem.romnibus.core.view

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * What the library screens draw: [rows] are the current tab's rows sorted and filtered, [focus] indexes them, and
 * [letters] holds each row's letter. [counts] counts the whole tab's rows each quick filter keeps. Until [loaded], the
 * saved state hasn't been read and the screen holds only defaults. While the controller keyboard is open, [keyboard]
 * holds what it's typing and its focused key.
 */
data class LibraryScreen(
    val state: ViewState,
    val tabs: List<PlatformTab>,
    val tab: PlatformTab?,
    val rows: List<LibraryRow>,
    val focus: Int?,
    val area: InputArea,
    val hints: List<Hint>,
    val letters: List<Char>,
    val counts: Map<QuickFilter, Int>,
    val loaded: Boolean,
    val keyboard: KeyboardState? = null,
)

/** Everything the screens can ask of the library view. */
sealed interface ViewInput {
    data class Press(
        val button: PadButton,
    ) : ViewInput

    data class Release(
        val button: PadButton,
    ) : ViewInput

    data class Search(
        val text: String,
    ) : ViewInput

    data class ToggleQuick(
        val filter: QuickFilter,
    ) : ViewInput

    data class SetSort(
        val keys: List<SortKey>,
    ) : ViewInput

    data class ToggleColumn(
        val column: Column,
    ) : ViewInput

    data class FocusRow(
        val fileId: Long,
    ) : ViewInput

    data class ChoosePlatform(
        val pool: String,
    ) : ViewInput

    data class ChoosePanel(
        val panel: Panel,
    ) : ViewInput

    data class Scrolled(
        val firstVisible: Long?,
    ) : ViewInput

    data class Area(
        val area: InputArea,
    ) : ViewInput

    data object SwapScreens : ViewInput

    data class SetScreens(
        val mode: ScreenMode,
    ) : ViewInput

    data class SetButtons(
        val layout: ButtonLayout,
    ) : ViewInput

    data class HidePanel(
        val hidden: Boolean,
    ) : ViewInput

    /** Opens the controller keyboard on the search. While it's open, every pad button goes to it. */
    data object OpenKeyboard : ViewInput
}

/**
 * The one library view both screens share. It loads the saved state, the tabs and the current tab's rows on [work],
 * applies inputs in order there, and saves each new state there too, skipping any a newer one has replaced. Rows are
 * read again only on [refresh] and when the platform changes. Actions, the primary action and leaving go out on
 * [commands].
 */
class LibraryView(
    source: RowSource,
    private val store: ViewStateStore,
    scope: CoroutineScope,
    work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val reducer = ViewReducer(source)
    private val inbox = Channel<ViewInput?>(Channel.UNLIMITED)
    private val current = MutableStateFlow(EMPTY)
    private val outgoing = MutableSharedFlow<ViewCommand>(extraBufferCapacity = COMMAND_BUFFER)
    private val saves = MutableStateFlow<ViewState?>(null)

    val screen: StateFlow<LibraryScreen> = current.asStateFlow()
    val commands: SharedFlow<ViewCommand> = outgoing.asSharedFlow()

    init {
        scope.launch(work) {
            val saved = attempt { store.load() } ?: ViewState()
            var model = attempt { reducer.open(saved) } ?: LibraryModel.empty(saved)
            show(model)
            for (input in inbox) {
                // An input whose rows can't be read leaves the view as it was.
                val (next, command) =
                    attempt {
                        input?.let { reducer.reduce(model, it) }
                            ?: (reducer.open(model.state, model.area).copy(keyboard = model.keyboard) to null)
                    }
                        ?: (model to null)
                model = next
                show(model)
                command?.let { outgoing.tryEmit(it) }
            }
        }
        // A state that can't be saved, as on a full disk, is dropped; the next change tries again.
        scope.launch(work) { saves.filterNotNull().collect { attempt { store.save(it) } } }
    }

    fun send(input: ViewInput) {
        inbox.trySend(input)
    }

    /** Reads the tabs and the current tab's rows again, as after a scan. */
    fun refresh() {
        inbox.trySend(null)
    }

    /** [block]'s result, or null when it throws anything but cancellation. */
    private inline fun <T> attempt(block: () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private fun show(model: LibraryModel) {
        current.value = model.screen()
        saves.value = model.state
    }

    private companion object {
        const val COMMAND_BUFFER = 16
        val EMPTY =
            LibraryScreen(
                ViewState(),
                emptyList(),
                null,
                emptyList(),
                null,
                InputArea.TABLE,
                Hints.of(InputArea.TABLE, hasSelection = false),
                emptyList(),
                emptyMap(),
                loaded = false,
            )
    }
}
