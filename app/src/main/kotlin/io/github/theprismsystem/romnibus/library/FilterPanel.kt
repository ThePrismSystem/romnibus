@file:DeviceOnly

package io.github.theprismsystem.romnibus.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.view.Column
import io.github.theprismsystem.romnibus.core.view.QuickFilter
import io.github.theprismsystem.romnibus.core.view.SortKey
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.core.view.ViewState
import io.github.theprismsystem.romnibus.ui.FacetChip
import io.github.theprismsystem.romnibus.ui.OutlineButton
import io.github.theprismsystem.romnibus.ui.Radii
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

private val FIELD = 48.dp
private val FIELD_BORDER = 1.5.dp

/** Search, the quick filters with their counts, the sort keys in order, and which columns show. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterPanel(
    state: ViewState,
    counts: Map<QuickFilter, Int>,
    send: (ViewInput) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.lg, bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Heading(R.string.filter_search)
        SearchField(state.search, onType = { send(ViewInput.OpenKeyboard) }) { send(ViewInput.Search(it)) }
        Heading(R.string.filter_quick)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            QuickFilter.entries.forEach { filter ->
                Chip(stringResource(filter.label), counts[filter], filter in state.quick, "quick-$filter") {
                    send(ViewInput.ToggleQuick(filter))
                }
            }
        }
        Heading(R.string.filter_sort)
        state.sort.forEach { key -> SortLine(key, state.sort, send) }
        val unused = Column.entries.filter { column -> state.sort.none { it.column == column } }
        if (unused.isNotEmpty()) {
            Text(
                stringResource(R.string.filter_then_by),
                style = TimetableType.secondary,
                color = timetable.inkSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                unused.forEach { column ->
                    Chip(stringResource(column.label), null, false, "sort-add-$column") {
                        send(ViewInput.SetSort(state.sort + SortKey(column)))
                    }
                }
            }
        }
        Heading(R.string.filter_columns)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Column.entries.filter { it != Column.GAME }.forEach { column ->
                Chip(stringResource(column.label), null, column !in state.hidden, "column-$column") {
                    send(ViewInput.ToggleColumn(column))
                }
            }
        }
    }
}

@Composable
private fun Heading(text: Int) {
    Text(
        stringResource(text),
        style = TimetableType.keeper,
        color = timetable.ink,
        modifier = Modifier.padding(top = Spacing.md),
    )
}

/** A facet chip that shows the controller's focus as well as a touch. */
@Composable
private fun Chip(
    label: String,
    count: Int?,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    FacetChip(
        label,
        count,
        selected,
        focused,
        onClick,
        Modifier.onFocusChanged { focused = it.isFocused }.testTag(tag),
    )
}

// One sort key: its column, which way it runs (press to flip) and, while another key is left, Remove.
@Composable
private fun SortLine(
    key: SortKey,
    sort: List<SortKey>,
    send: (ViewInput) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = FIELD),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(key.column.label),
            style = TimetableType.keeper,
            color = timetable.ink,
            modifier = Modifier.weight(1f),
        )
        Button(
            stringResource(if (key.descending) R.string.sort_descending else R.string.sort_ascending),
            "sort-flip-${key.column}",
        ) { send(ViewInput.SetSort(sort.map { if (it == key) it.copy(descending = !it.descending) else it })) }
        if (sort.size > 1) {
            Button(stringResource(R.string.sort_remove), "sort-remove-${key.column}") {
                send(ViewInput.SetSort(sort - key))
            }
        }
    }
}

@Composable
private fun Button(
    text: String,
    tag: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    OutlineButton(text, focused, onClick, Modifier.onFocusChanged { focused = it.isFocused }.testTag(tag))
}

/**
 * The search box: touch opens the system keyboard and A opens the controller's. Search set from elsewhere, such as the
 * controller keyboard, shows here too.
 */
@Composable
private fun SearchField(
    text: String,
    onType: () -> Unit,
    onChange: (String) -> Unit,
) {
    val colors = timetable
    var focused by remember { mutableStateOf(false) }
    val field = rememberTextFieldState(text)
    val echoes = remember { SearchEchoes(text) }
    val send by rememberUpdatedState(onChange)
    LaunchedEffect(text) { if (echoes.fromElsewhere(text)) field.setTextAndPlaceCursorAtEnd(text) }
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { if (echoes.typed(it)) send(it) } }
    BasicTextField(
        state = field,
        // The controller reaches the field with the D-pad, which opens the controller keyboard, not the system one.
        // A tap still opens the system keyboard.
        keyboardOptions = KeyboardOptions(showKeyboardOnFocus = false),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TimetableType.body.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.ink),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = FIELD)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    // A reaches the panels as the D-pad's centre; both halves of the press are kept from the field.
                    (event.key == Key.DirectionCenter).also { if (it && event.type == KeyEventType.KeyDown) onType() }
                }.border(
                    BorderStroke(if (focused) 2.dp else FIELD_BORDER, if (focused) colors.ink else colors.inkSecondary),
                    RoundedCornerShape(Radii.control),
                ).testTag("search"),
        decorator =
            TextFieldDecorator { inner ->
                Box(Modifier.padding(horizontal = Spacing.md), contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) {
                        Text(
                            stringResource(R.string.filter_search_hint),
                            style = TimetableType.body,
                            color = colors.inkMuted,
                        )
                    }
                    inner()
                }
            },
    )
}
