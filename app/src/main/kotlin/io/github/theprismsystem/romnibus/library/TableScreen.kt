@file:DeviceOnly

package io.github.theprismsystem.romnibus.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.view.Column
import io.github.theprismsystem.romnibus.core.view.ColumnLayout
import io.github.theprismsystem.romnibus.core.view.Columns
import io.github.theprismsystem.romnibus.core.view.LibraryRow
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.ui.LetterIndex
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.TopBand
import io.github.theprismsystem.romnibus.ui.timetable
import java.text.NumberFormat

private val HEADER = 30.dp
private val HEAD_RULE = 2.dp
private val FOOTER = 54.dp
private val INDEX = 24.dp

/** The black band over the table: the platform, its counts and any selection, and the platform badges. */
@Composable
fun LibraryBand(
    screen: LibraryScreen,
    send: (ViewInput) -> Unit,
    modifier: Modifier = Modifier,
) {
    val numbers = NumberFormat.getIntegerInstance()
    val tab = screen.tab
    val counts =
        listOfNotNull(
            tab?.let {
                stringResource(
                    R.string.games_in_files,
                    pluralStringResource(R.plurals.games, it.games, numbers.format(it.games)),
                    pluralStringResource(R.plurals.files, it.files, numbers.format(it.files)),
                )
            },
            screen.state.selected.size
                .takeIf { it > 0 }
                ?.let { stringResource(R.string.selected_count, numbers.format(it)) },
        ).joinToString(" · ")
    TopBand(
        title = tab?.label ?: stringResource(R.string.app_name),
        counts = counts,
        tabs = screen.tabs,
        current = tab?.pool,
        modifier = modifier.testTag("band"),
        onChoose = { send(ViewInput.ChoosePlatform(it)) },
    )
}

/**
 * The platform's files: column headers fitted to the width and font size, a row per file with the focused one on
 * highlighter, the letter index, and the place of the focused row in the footer. Without [footer], as while the
 * controller keyboard docks under the table, the rows take its room.
 */
@Composable
fun LibraryTable(
    screen: LibraryScreen,
    send: (ViewInput) -> Unit,
    modifier: Modifier = Modifier,
    footer: Boolean = true,
) {
    val colors = timetable
    Column(modifier.background(colors.ground)) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val layout =
                    Columns.layout(
                        (maxWidth - MARK_COLUMN).value,
                        LocalDensity.current.fontScale,
                        screen.state.hidden,
                    )
                Column(Modifier.fillMaxSize()) {
                    Headers(layout)
                    Box(Modifier.fillMaxWidth().height(HEAD_RULE).background(colors.ink))
                    Rows(screen, layout, send, Modifier.weight(1f))
                }
            }
            LetterIndex(
                current = screen.focus?.let { screen.letters.getOrNull(it) } ?: screen.letters.firstOrNull() ?: '#',
                onLetter = { letter -> rowAt(screen, letter)?.let { send(ViewInput.FocusRow(it.fileId)) } },
                modifier = Modifier.width(INDEX).fillMaxHeight(),
            )
        }
        if (footer) {
            Box(Modifier.fillMaxWidth().height(HEAD_RULE).background(colors.ink))
            Footer(screen)
        }
    }
}

/** The first row filed under [letter], or under the next letter that has any. */
private fun rowAt(
    screen: LibraryScreen,
    letter: Char,
): LibraryRow? {
    val index = screen.letters.indexOfFirst { it >= letter }.takeIf { it >= 0 } ?: screen.letters.lastIndex
    return screen.rows.getOrNull(index)
}

@Composable
private fun Headers(layout: ColumnLayout) {
    val colors = timetable
    Row(
        Modifier.fillMaxWidth().heightIn(min = HEADER).padding(start = MARK_COLUMN),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        layout.columns.forEach { column ->
            Text(
                stringResource(column.label),
                style = TimetableType.label,
                color = colors.inkHeader,
                textAlign = if (column == Column.SIZE) TextAlign.End else TextAlign.Start,
                modifier = Modifier.cell(this, column).testTag("header-$column"),
            )
        }
    }
}

/** The text of [phrase], filled in. */
@Composable
internal fun phraseText(phrase: Phrase): String =
    phrase.arg?.let { stringResource(phrase.id, it) } ?: stringResource(phrase.id)

@Composable
private fun Footer(screen: LibraryScreen) {
    val colors = timetable
    val numbers = NumberFormat.getIntegerInstance()
    Row(
        Modifier.fillMaxWidth().heightIn(min = FOOTER).padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val place = screen.focus ?: return@Row
        Text(
            stringResource(R.string.table_place, numbers.format(place + 1), numbers.format(screen.rows.size)),
            style = TimetableType.keeper,
            color = colors.ink,
        )
    }
}
