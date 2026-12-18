@file:DeviceOnly

package io.github.theprismsystem.romnibus.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.ui.InkButton
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

private val ROW = 40.dp
private val HEAD_RULE = 2.dp
private val MEASURE = 620.dp

/**
 * What a data pack check found: the platforms it has new DATs or Retool files for and whether Retool's edition rules
 * changed, that the library is up to date, or why it failed.
 */
@Composable
fun PackPrompt(
    pack: Overlay.Pack,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Column(
        modifier
            .background(colors.ground)
            .testTag("pack-prompt")
            .padding(Spacing.xl)
            .widthIn(max = MEASURE),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(stringResource(R.string.pack_title), style = TimetableType.screenTitle, color = colors.ink)
        when (val state = pack.state) {
            PackState.Checking ->
                Text(
                    stringResource(R.string.pack_checking),
                    style = TimetableType.body,
                    color = colors.ink,
                )
            PackState.UpToDate ->
                Text(
                    stringResource(R.string.pack_up_to_date),
                    style = TimetableType.body,
                    color = colors.ink,
                )
            is PackState.Failed ->
                Text(stringResource(R.string.pack_failed, state.reason), style = TimetableType.body, color = colors.ink)
            is PackState.Found -> {
                Text(
                    stringResource(R.string.pack_found, state.check.release.manifest.version),
                    style = TimetableType.body,
                    color = colors.ink,
                )
                Column {
                    Box(Modifier.fillMaxWidth().height(HEAD_RULE).background(colors.ink))
                    val rows =
                        state.check.platforms +
                            listOfNotNull(
                                stringResource(R.string.pack_edition_rules).takeIf { state.check.editionRules },
                            )
                    rows.forEach { row ->
                        Box(Modifier.fillMaxWidth().heightIn(min = ROW), contentAlignment = Alignment.CenterStart) {
                            Text(row, style = TimetableType.body, color = colors.ink)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
                    }
                }
                InkButton(stringResource(R.string.hint_install), focused = true, onClick = onInstall)
            }
        }
    }
}
