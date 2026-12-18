@file:DeviceOnly

package io.github.theprismsystem.romnibus.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.view.Column
import io.github.theprismsystem.romnibus.core.view.ColumnLayout
import io.github.theprismsystem.romnibus.core.view.LibraryRow
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

private val ROW = 48.dp
private val MARK = 10.dp
internal val MARK_COLUMN = 40.dp

// Each column's share of the table's width, from the widths Columns fits them to.
private val SHARE =
    mapOf(
        Column.GAME to 3f,
        Column.REGION to 1.1f,
        Column.LANGUAGE to 0.6f,
        Column.SIZE to 0.9f,
        Column.REMARKS to 2f,
    )

@Composable
internal fun Rows(
    screen: LibraryScreen,
    layout: ColumnLayout,
    send: (ViewInput) -> Unit,
    modifier: Modifier,
) {
    val rows = screen.rows
    // A new list opens where the last one was left, once the rows have loaded.
    val state =
        remember(screen.tab?.pool, screen.loaded) {
            LazyListState(rows.indexOfFirst { it.fileId == screen.state.firstVisible }.coerceAtLeast(0))
        }
    val current by rememberUpdatedState(rows)
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to state.firstVisibleItemIndex }
            .filter { (moving, _) -> !moving }
            .map { (_, first) -> first }
            .distinctUntilChanged()
            .collect { first -> current.getOrNull(first)?.let { send(ViewInput.Scrolled(it.fileId)) } }
    }
    LaunchedEffect(screen.focus, rows.size) { screen.focus?.let { keepInView(state, it) } }
    if (rows.isEmpty() && screen.loaded) {
        Text(
            stringResource(R.string.table_empty),
            style = TimetableType.body,
            color = timetable.inkSecondary,
            modifier = modifier.fillMaxWidth().padding(Spacing.xl),
        )
        return
    }
    LazyColumn(modifier.fillMaxWidth().testTag("table-rows"), state = state) {
        itemsIndexed(rows, key = { _, row -> row.fileId }) { index, row ->
            TableRow(
                row,
                layout,
                focused = index == screen.focus,
                selected = row.fileId in screen.state.selected,
                onClick = { send(ViewInput.FocusRow(row.fileId)) },
            )
        }
    }
}

// Scrolls only as far as it takes to show the whole focused row, without animating.
private suspend fun keepInView(
    state: LazyListState,
    focus: Int,
) {
    val shown = state.layoutInfo.visibleItemsInfo
    if (shown.isEmpty()) return
    val end = state.layoutInfo.viewportEndOffset
    val whole = shown.filter { it.offset >= 0 && it.offset + it.size <= end }
    when {
        whole.any { it.index == focus } -> Unit
        focus < (whole.firstOrNull()?.index ?: shown.first().index) -> state.scrollToItem(focus)
        else -> state.scrollToItem((focus - whole.size + 1).coerceAtLeast(0))
    }
}

@Composable
private fun TableRow(
    row: LibraryRow,
    layout: ColumnLayout,
    focused: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = timetable
    val ink = if (focused) colors.onHighlighter else colors.ink
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (focused) colors.highlighter else colors.ground)
            .semantics(mergeDescendants = true) {
                this.focused = focused
                this.selected = selected
            }.testTag("row-${row.fileId}")
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = ROW), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(MARK_COLUMN), contentAlignment = Alignment.Center) {
                if (selected) Box(Modifier.size(MARK).background(ink))
            }
            layout.columns.forEach { column ->
                Cell(row, column, layout, focused, ink)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
    }
}

@Composable
private fun RowScope.Cell(
    row: LibraryRow,
    column: Column,
    layout: ColumnLayout,
    focused: Boolean,
    ink: Color,
) {
    val colors = timetable
    val quiet = if (focused) ink else colors.inkSecondary
    when (column) {
        Column.GAME ->
            Column(Modifier.cell(this, column).padding(vertical = Spacing.xs)) {
                Text(
                    row.title,
                    style = titleStyle(row, focused),
                    color = if (row.matched || focused) ink else colors.inkSecondary,
                    modifier = Modifier.testTag("title-${row.fileId}"),
                )
                if (layout.remarksUnderTitle) {
                    remarkText(
                        row,
                    )?.let { Text(it, style = TimetableType.secondary, color = quiet) }
                }
            }
        Column.REGION -> CellText(row.regions.joinToString(", "), column, ink)
        Column.LANGUAGE -> CellText(row.languages.joinToString(", "), column, ink)
        Column.SIZE -> CellText(phraseText(sizePhrase(row.size)), column, ink, TextAlign.End)
        Column.REMARKS -> CellText(remarkText(row).orEmpty(), column, quiet)
    }
}

@Composable
private fun RowScope.CellText(
    text: String,
    column: Column,
    color: Color,
    align: TextAlign = TextAlign.Start,
) {
    Text(
        text,
        style = TimetableType.body,
        color = color,
        textAlign = align,
        modifier = Modifier.cell(this, column).padding(vertical = Spacing.xs),
    )
}

// A matched title is set bold, an unmatched file name regular, and the focused row's extra bold.
private fun titleStyle(
    row: LibraryRow,
    focused: Boolean,
): TextStyle =
    when {
        focused -> TimetableType.keeper.copy(fontWeight = FontWeight.ExtraBold)
        row.matched -> TimetableType.keeper
        else -> TimetableType.body
    }

@Composable
private fun remarkText(row: LibraryRow): String? = row.remark?.phrase?.let { phraseText(it) }

// A column takes its share of the row's width, padded 10 dp on each side.
internal fun Modifier.cell(
    row: RowScope,
    column: Column,
): Modifier = with(row) { this@cell.weight(SHARE.getValue(column)) }.padding(horizontal = Spacing.cell)
