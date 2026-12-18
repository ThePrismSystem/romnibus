@file:DeviceOnly

package io.github.theprismsystem.romnibus.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.view.KeyboardGrid
import io.github.theprismsystem.romnibus.core.view.KeyboardState
import io.github.theprismsystem.romnibus.ui.Radii
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

private val KEY = 48.dp
private val COMPACT_KEY = 40.dp
private val FIELD = 48.dp
private val FIELD_BORDER = 1.5.dp
private val FOCUS_BORDER = 2.dp
private val CARET_WIDTH = 2.dp
private val CARET_HEIGHT = 20.dp
private val RULE = 2.dp

// Docked under the table, the field takes a third of the width and the keys the rest.
private const val FIELD_SHARE = 1f
private const val KEYS_SHARE = 2f

/**
 * The controller keyboard: what's typed so far, then the keys, with the focused one on highlighter. On the panel screen
 * the field sits over the keys; [docked] under the table on one screen, it sits beside them over a 2 dp rule, and the
 * keys are compact, so the table keeps a few rows in view.
 */
@Composable
fun KeyboardSheet(
    keyboard: KeyboardState,
    docked: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    if (docked) {
        Column(modifier.background(colors.ground).testTag("keyboard")) {
            Box(Modifier.fillMaxWidth().height(RULE).background(colors.ink))
            Row(
                Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
            ) {
                TypedText(keyboard.text, Modifier.weight(FIELD_SHARE))
                Keys(keyboard, COMPACT_KEY, Modifier.weight(KEYS_SHARE))
            }
        }
    } else {
        Column(
            modifier
                .background(colors.ground)
                .testTag("keyboard")
                .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.lg, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            TypedText(keyboard.text, Modifier.fillMaxWidth())
            Keys(keyboard, KEY, Modifier.fillMaxWidth())
        }
    }
}

// The search as typed, labelled above like any text field, with a drawn caret at its end.
@Composable
private fun TypedText(
    text: String,
    modifier: Modifier,
) {
    val colors = timetable
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(stringResource(R.string.filter_search), style = TimetableType.label, color = colors.ink)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = FIELD)
                .border(FIELD_BORDER, colors.inkSecondary, RoundedCornerShape(Radii.control))
                .padding(horizontal = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (text.isEmpty()) {
                Box(Modifier.width(CARET_WIDTH).height(CARET_HEIGHT).background(colors.ink))
                Text(
                    stringResource(R.string.filter_search_hint),
                    style = TimetableType.body,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(start = Spacing.xxs),
                )
            } else {
                Text(text, style = TimetableType.body, color = colors.ink, modifier = Modifier.testTag("keyboard-text"))
                Box(Modifier.width(CARET_WIDTH).height(CARET_HEIGHT).background(colors.ink))
            }
        }
    }
}

// Ten columns of equal keys with even gaps; each key of the last row spans the columns above it, gaps included.
@Composable
private fun Keys(
    keyboard: KeyboardState,
    height: Dp,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier) {
        val columns = KeyboardGrid.ROWS.first().size
        val unit = (maxWidth - Spacing.xs * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            KeyboardGrid.ROWS.forEachIndexed { row, keys ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    keys.forEachIndexed { column, key ->
                        val span = if (row == KeyboardGrid.ROWS.lastIndex) KeyboardGrid.SPANS[column].count() else 1
                        Key(
                            key,
                            focused = keyboard.row == row && keyboard.column == column,
                            Modifier.width(unit * span + Spacing.xs * (span - 1)).heightIn(min = height),
                        )
                    }
                }
            }
        }
    }
}

// A keycap: 1 dp ink border on the ground. Done is the primary action, filled with ink. The focused key takes the
// highlighter with a 2 dp ink border and extra bold text.
@Composable
private fun Key(
    key: String,
    focused: Boolean,
    modifier: Modifier,
) {
    val colors = timetable
    val primary = key == KeyboardGrid.DONE
    val shape = RoundedCornerShape(Radii.keycap)
    val fill =
        when {
            focused -> colors.highlighter
            primary -> colors.ink
            else -> colors.ground
        }
    val ink =
        when {
            focused -> colors.onHighlighter
            primary -> colors.ground
            else -> colors.ink
        }
    Box(
        modifier
            .semantics(mergeDescendants = true) { selected = focused }
            .testTag(keyTag(key))
            .background(fill, shape)
            .border(if (focused) FOCUS_BORDER else 1.dp, if (focused) colors.onHighlighter else colors.ink, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            keyLabel(key),
            style = TimetableType.keeper.copy(fontWeight = if (focused) FontWeight.ExtraBold else FontWeight.Bold),
            color = ink,
        )
    }
}

@Composable
private fun keyLabel(key: String): String =
    when (key) {
        KeyboardGrid.SPACE -> stringResource(R.string.hint_space)
        KeyboardGrid.DELETE -> stringResource(R.string.hint_delete)
        KeyboardGrid.DONE -> stringResource(R.string.hint_done)
        else -> key
    }

private fun keyTag(key: String): String =
    when (key) {
        KeyboardGrid.SPACE -> "key-space"
        KeyboardGrid.DELETE -> "key-delete"
        KeyboardGrid.DONE -> "key-done"
        else -> "key-$key"
    }
