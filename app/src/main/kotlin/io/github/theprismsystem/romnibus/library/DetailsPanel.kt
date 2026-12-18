@file:DeviceOnly

package io.github.theprismsystem.romnibus.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.library.LibraryFile
import io.github.theprismsystem.romnibus.core.library.RootOverlap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.view.LibraryRow
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LABEL = 120.dp
private val LINE = 32.dp

/** What the Details panel reads about a row beyond the row itself: its library folder and a disc's tracks. */
@DeviceOnly
private data class RowFacts(
    val root: String? = null,
    val tracks: List<LibraryFile> = emptyList(),
)

/** The focused row's title, where it is, what it is and how it matched, and a disc's tracks with their sizes. */
@Composable
fun DetailsPanel(
    app: RomnibusApp,
    row: LibraryRow?,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.lg, bottom = Spacing.lg)
            .testTag("details"),
    ) {
        if (row == null) {
            Text(stringResource(R.string.details_none), style = TimetableType.body, color = colors.inkSecondary)
            return@Column
        }
        val facts by produceState(RowFacts(), row.fileId) { value = withContext(Dispatchers.IO) { factsOf(app, row) } }
        Text(
            row.title,
            style = TimetableType.screenTitle,
            color = colors.ink,
            modifier = Modifier.padding(bottom = Spacing.md).testTag("details-title"),
        )
        Box(Modifier.fillMaxWidth().height(2.dp).background(colors.ink))
        Fact(stringResource(R.string.detail_file), row.relPath)
        facts.root?.let { Fact(stringResource(R.string.detail_root), it) }
        Fact(stringResource(R.string.detail_size), phraseText(sizePhrase(row.size)))
        Fact(stringResource(R.string.detail_format), stringResource(formatOf(row.kind, row.container)))
        Fact(
            stringResource(R.string.detail_match),
            phraseText(matchPhrase(row.identity, Platforms.forFolder(row.folder)?.dat)),
        )
        row.hashes?.crc32?.let { Fact(stringResource(R.string.detail_crc), it.uppercase()) }
        row.hashes?.sha1?.let { Fact(stringResource(R.string.detail_sha1), it) }
        row.remark?.let { Fact(stringResource(R.string.detail_remark), phraseText(it.phrase)) }
        if (facts.tracks.isNotEmpty()) Tracks(facts.tracks)
    }
}

// The root's path and volume, and for a cue sheet its tracks, read off the main thread.
private fun factsOf(
    app: RomnibusApp,
    row: LibraryRow,
): RowFacts {
    val root =
        app.library.roots
            .all()
            .firstOrNull { it.id == row.rootId }
    val place =
        root?.let { found ->
            listOfNotNull(RootOverlap.path(found.ref), app.rootAccess.volumeName(found.ref)).joinToString(" · ")
        }
    val tracks = if (row.kind == FileKind.DISC_SHEET) app.library.reads.tracksOf(row.fileId) else emptyList()
    return RowFacts(place, tracks)
}

/** A ruled line in the panel: what it is on the left, and its value. */
@Composable
private fun Fact(
    label: String,
    value: String,
) {
    val colors = timetable
    Row(
        Modifier.fillMaxWidth().heightIn(min = LINE).padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = TimetableType.label, color = colors.inkHeader, modifier = Modifier.width(LABEL))
        Text(value, style = TimetableType.body, color = colors.ink, modifier = Modifier.weight(1f))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
}

@Composable
private fun Tracks(tracks: List<LibraryFile>) {
    val colors = timetable
    Text(
        stringResource(R.string.detail_tracks),
        style = TimetableType.label,
        color = colors.inkHeader,
        modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.xs),
    )
    tracks.forEach { track ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = LINE).padding(vertical = Spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                track.relPath.substringAfterLast('/'),
                style = TimetableType.secondary,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            Text(
                phraseText(sizePhrase(track.size)),
                style = TimetableType.secondary,
                color = colors.ink,
                textAlign = TextAlign.End,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
    }
}
