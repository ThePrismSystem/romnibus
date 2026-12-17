@file:DeviceOnly

package io.github.theprismsystem.romnibus.roots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.ui.InkButton
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

/**
 * The folder browser: the storage volumes at the top, then the folders inside the one opened. A opens a folder, Y
 * uses the one it's in, and B goes up; the button does what Y does for touch.
 */
@Composable
fun FolderBrowser(
    page: RootsPage.Browse,
    focus: Int,
    onOpen: (Folder) -> Unit,
    onUse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    val at = page.at
    Column(modifier.fillMaxSize().padding(top = Spacing.xl).testTag("folder-browser")) {
        Column(Modifier.padding(horizontal = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                at?.path ?: stringResource(R.string.browse_volumes),
                style = TimetableType.screenTitle,
                color = colors.ink,
            )
            if (at != null) InkButton(stringResource(R.string.hint_use_folder), focused = false, onClick = onUse)
            if (page.folders.isEmpty()) {
                Text(stringResource(R.string.browse_empty), style = TimetableType.body, color = colors.inkSecondary)
            }
        }
        RuledLines(page.folders, focus, Modifier.padding(top = Spacing.lg)) { folder, here ->
            ChoiceRow(folder.name, folder.path.takeIf { at == null }, here) { onOpen(folder) }
        }
    }
}
