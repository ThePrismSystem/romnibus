@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.core.view.HintAction

private val BAR = 44.dp

/** The button hints along the foot of the panel screen, with the primary action alone at the right end, in bold. */
@Composable
fun HintBar(
    hints: List<Hint>,
    layout: ButtonLayout,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    val (primary, others) = hints.partition { it.primary }
    // When the hints don't fit on one line they wrap, and the primary hint keeps the right end of the last line.
    FlowRow(
        modifier
            .fillMaxWidth()
            .heightIn(min = BAR)
            .background(colors.ground)
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        others.forEach { HintItem(it, layout) }
        primary.forEach {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { HintItem(it, layout) }
        }
    }
}

@Composable
private fun HintItem(
    hint: Hint,
    layout: ButtonLayout,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        HintKey(hint.button, layout)
        Text(
            stringResource(hintLabel(hint.action)),
            style =
                if (hint.primary) {
                    TimetableType.secondary.copy(
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    TimetableType.secondary
                },
            color = timetable.ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** What a hint's action is called; the same words start the action wherever else it appears. */
@StringRes
fun hintLabel(action: HintAction): Int =
    when (action) {
        HintAction.LETTER -> R.string.hint_letter
        HintAction.SELECT -> R.string.hint_select
        HintAction.MARK_GROUP -> R.string.hint_mark_group
        HintAction.PANELS -> R.string.hint_panels
        HintAction.ACTIONS -> R.string.hint_actions
        HintAction.BACK -> R.string.hint_back
        HintAction.CLEAR -> R.string.hint_clear
        HintAction.SCAN -> R.string.hint_scan
        HintAction.MOVE -> R.string.hint_move
        HintAction.CHOOSE -> R.string.hint_choose
        HintAction.TYPE -> R.string.hint_type
        HintAction.DELETE -> R.string.hint_delete
        HintAction.SPACE -> R.string.hint_space
        HintAction.DONE -> R.string.hint_done
        HintAction.CANCEL -> R.string.hint_cancel
        HintAction.PAUSE -> R.string.hint_pause
        HintAction.CONTINUE -> R.string.hint_continue
        HintAction.USE_FOLDER -> R.string.hint_use_folder
        HintAction.INSTALL -> R.string.hint_install
        HintAction.CLOSE -> R.string.hint_close
    }
