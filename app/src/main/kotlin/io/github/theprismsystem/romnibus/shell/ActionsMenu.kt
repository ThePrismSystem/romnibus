@file:DeviceOnly

package io.github.theprismsystem.romnibus.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

private val ROW = 48.dp
private val HEAD_RULE = 2.dp

/** The actions menu, a ruled list with the focused line on the highlighter. */
@Composable
fun ActionsMenu(
    actions: List<MenuAction>,
    focus: Int,
    onChoose: (MenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Column(modifier.background(colors.ground).testTag("actions-menu")) {
        Text(
            stringResource(R.string.actions_title),
            style = TimetableType.screenTitle,
            color = colors.ink,
            modifier = Modifier.padding(Spacing.xl),
        )
        Box(Modifier.fillMaxWidth().height(HEAD_RULE).background(colors.ink))
        actions.forEachIndexed { index, action ->
            val here = index == focus
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ROW)
                    .background(if (here) colors.highlighter else colors.ground)
                    .clickable(role = Role.Button) { onChoose(action) }
                    .padding(horizontal = Spacing.xl),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    stringResource(actionLabel(action)),
                    style = if (here) TimetableType.keeper else TimetableType.body,
                    color = if (here) colors.onHighlighter else colors.ink,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
        }
    }
}
