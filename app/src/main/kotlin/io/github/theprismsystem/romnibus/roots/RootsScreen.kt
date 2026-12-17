@file:DeviceOnly

package io.github.theprismsystem.romnibus.roots

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.library.RootOverlap
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.shell.Overlay
import io.github.theprismsystem.romnibus.ui.HintBar
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

private val BAND = 56.dp
private val ROW = 64.dp
private val HEAD_RULE = 2.dp
private val MEASURE = 720.dp

/**
 * The library folders screen, over the whole table window: a band, the page's heading, its lines in a ruled list with
 * the focused one filled, and the hint bar. It's laid out like the first-launch comp's setup step.
 */
@Composable
fun RootsScreen(
    open: Overlay.Roots,
    hints: List<Hint>,
    buttons: ButtonLayout,
    volumeOf: (Ref) -> String?,
    onLine: (RootLine) -> Unit,
    onUse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Column(modifier.fillMaxSize().background(colors.ground).testTag("roots")) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = BAND)
                .background(colors.band)
                .padding(horizontal = Spacing.xl),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(stringResource(R.string.roots_title), style = TimetableType.bandTitle, color = colors.bandText)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val page = open.page) {
                is RootsPage.Roots -> RootsList(page, open.focus, volumeOf, onLine)
                is RootsPage.Browse -> FolderBrowser(page, open.focus, { onLine(RootLine.Open(it)) }, onUse)
                is RootsPage.Remove ->
                    Choices(
                        stringResource(R.string.root_remove_title, RootOverlap.path(page.root.ref)),
                        stringResource(R.string.root_remove_body),
                        null,
                        page.lines,
                        open.focus,
                        volumeOf,
                        onLine,
                    )
            }
        }
        HintBar(hints, buttons)
    }
}

@Composable
private fun RootsList(
    page: RootsPage.Roots,
    focus: Int,
    volumeOf: (Ref) -> String?,
    onLine: (RootLine) -> Unit,
) {
    val first = page.roots.isEmpty()
    Choices(
        heading = if (first) stringResource(R.string.roots_first_title) else null,
        body = stringResource(if (first) R.string.roots_first_body else R.string.roots_body),
        note = page.note?.let { noteText(it) },
        lines = page.lines,
        focus = focus,
        volumeOf = volumeOf,
        onLine = onLine,
    )
}

@Composable
private fun Choices(
    heading: String?,
    body: String,
    note: String?,
    lines: List<RootLine>,
    focus: Int,
    volumeOf: (Ref) -> String?,
    onLine: (RootLine) -> Unit,
) {
    val colors = timetable
    Column(Modifier.fillMaxSize().padding(top = Spacing.xl)) {
        Column(
            Modifier.padding(horizontal = Spacing.xl).widthIn(max = MEASURE),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            heading?.let { Text(it, style = TimetableType.screenTitle, color = colors.ink) }
            Text(body, style = TimetableType.body, color = colors.ink)
            note?.let { Text(it, style = TimetableType.keeper, color = colors.ink) }
        }
        RuledLines(lines, focus, Modifier.padding(top = Spacing.lg)) { line, here ->
            val (title, detail) = lineText(line, volumeOf)
            ChoiceRow(title, detail, here) { onLine(line) }
        }
    }
}

/** [lines] under a 2 dp ink rule, scrolled so the [focus] line shows, each drawn by [row]. */
@Composable
internal fun <T> RuledLines(
    lines: List<T>,
    focus: Int,
    modifier: Modifier = Modifier,
    row: @Composable (T, Boolean) -> Unit,
) {
    val colors = timetable
    val state = rememberLazyListState()
    LaunchedEffect(focus, lines.size) {
        val shown = state.layoutInfo.visibleItemsInfo
        val whole = shown.dropLast(1).any { it.index == focus }
        if (focus in lines.indices && !whole) state.animateScrollToItem(focus)
    }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(HEAD_RULE).background(colors.ink))
        LazyColumn(state = state) {
            itemsIndexed(lines) { index, line ->
                row(line, index == focus)
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
            }
        }
    }
}

/** A line A or a tap chooses: its [title], and the [detail] under it when there is one. The focused line is filled. */
@Composable
internal fun ChoiceRow(
    title: String,
    detail: String?,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val colors = timetable
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW)
            .background(if (focused) colors.highlighter else colors.ground)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            title,
            style = if (focused) TimetableType.keeper else TimetableType.body,
            color = if (focused) colors.onHighlighter else colors.ink,
        )
        detail?.let {
            Text(
                it,
                style = TimetableType.secondary,
                color = if (focused) colors.onHighlighter else colors.inkSecondary,
            )
        }
    }
}

@Composable
private fun lineText(
    line: RootLine,
    volumeOf: (Ref) -> String?,
): Pair<String, String?> =
    when (line) {
        RootLine.AllFiles -> stringResource(R.string.root_all_files) to stringResource(R.string.root_all_files_detail)
        RootLine.Pick -> stringResource(R.string.root_pick) to stringResource(R.string.root_pick_detail)
        RootLine.Browse -> stringResource(R.string.root_browse) to stringResource(R.string.root_browse_detail)
        is RootLine.Root -> RootOverlap.path(line.root.ref) to volumeOf(line.root.ref)
        RootLine.Scan -> stringResource(R.string.job_scan) to stringResource(R.string.root_scan_detail)
        RootLine.DataPack -> stringResource(R.string.root_data_pack) to stringResource(R.string.root_data_pack_detail)
        is RootLine.Open -> line.folder.name to null
        RootLine.Remove -> stringResource(R.string.root_remove) to null
        RootLine.Keep -> stringResource(R.string.root_keep) to null
    }

@Composable
private fun noteText(note: RootNote): String =
    when (note) {
        is RootNote.Added -> stringResource(R.string.note_added, note.path)
        is RootNote.Removed -> stringResource(R.string.note_removed, note.path)
        is RootNote.Overlaps ->
            stringResource(
                if (note.inside) R.string.note_inside else R.string.note_holds,
                note.path,
            )
        RootNote.NotKept -> stringResource(R.string.note_not_kept)
        RootNote.Scanning -> stringResource(R.string.note_scanning)
    }
