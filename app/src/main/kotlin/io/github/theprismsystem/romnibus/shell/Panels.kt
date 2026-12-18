@file:DeviceOnly

package io.github.theprismsystem.romnibus.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.core.view.LibraryScreen
import io.github.theprismsystem.romnibus.core.view.Panel
import io.github.theprismsystem.romnibus.core.view.ViewInput
import io.github.theprismsystem.romnibus.library.DetailsPanel
import io.github.theprismsystem.romnibus.library.FilterPanel
import io.github.theprismsystem.romnibus.library.JobsPanel
import io.github.theprismsystem.romnibus.library.KeyboardSheet
import io.github.theprismsystem.romnibus.ui.HintBar
import io.github.theprismsystem.romnibus.ui.PanelTabs
import io.github.theprismsystem.romnibus.ui.ProgressStrip
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.scaled
import io.github.theprismsystem.romnibus.ui.timetable
import java.text.NumberFormat

private val TARGET = 48.dp
private val JOB_RULE = 2.dp
private val BAR = 6.dp
private val GLYPH = 14.dp
private val GLYPH_STROKE = 1.5.dp

/** Where the hide glyph's divider sits across its box. */
private const val GLYPH_DIVIDER = 0.65f

/** How the panels sit: filling the panel screen, in a column beside the table, or as a sheet docked under it. */
@DeviceOnly
enum class PanelsStyle { FULL, SIDE, SHEET }

/**
 * Details, Filter and Jobs under their tabs, with the running job's progress under a 2 dp rule. The panel screen adds
 * the hint bar; the column beside the table adds a Hide control; the sheet keeps only the tabs and the running job
 * until the panels have the keys.
 */
@Composable
fun Panels(
    screen: LibraryScreen,
    jobs: JobsNow,
    overlay: Overlay?,
    actions: List<MenuAction>,
    style: PanelsStyle,
    app: RomnibusApp,
    send: (ViewInput) -> Unit,
    onAction: (MenuAction) -> Unit,
    onJob: (JobId, JobAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Column(modifier.background(colors.ground)) {
        Row(Modifier.fillMaxWidth().background(colors.band), verticalAlignment = Alignment.CenterVertically) {
            PanelTabs(
                screen.state.panel,
                jobs.waiting,
                onChoose = { send(ViewInput.ChoosePanel(it)) },
                Modifier.weight(1f),
            )
            when (style) {
                PanelsStyle.SIDE -> HideControl { send(ViewInput.HidePanel(true)) }
                PanelsStyle.SHEET -> jobs.current?.let { BandProgress(it, Modifier.weight(1f)) }
                PanelsStyle.FULL -> Unit
            }
        }
        // The sheet shows a panel only while the panels have the keys; the rest of the time the table needs the room.
        if (style != PanelsStyle.SHEET || screen.area == InputArea.PANEL) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val keyboard = screen.keyboard
                when {
                    // On the panel screen the keyboard takes the body; on one screen it docks under the table.
                    keyboard != null && style == PanelsStyle.FULL ->
                        KeyboardSheet(keyboard, docked = false, Modifier.fillMaxSize())
                    else -> Body(app, screen, jobs, send, onJob)
                }
                // The menu opens on the screen with the keys; the table draws it while the table has them.
                val here = style == PanelsStyle.SIDE || (style == PanelsStyle.FULL && screen.area != InputArea.TABLE)
                if (overlay is Overlay.Actions && here) {
                    ActionsMenu(actions, overlay.focus, onAction, Modifier.fillMaxSize().background(colors.ground))
                }
            }
            if (style != PanelsStyle.SHEET) jobs.current?.let { RunningJob(it) }
        }
        if (style == PanelsStyle.FULL) HintBar(hintsFor(overlay, screen), screen.state.buttons)
    }
}

@Composable
private fun RunningJob(job: JobLine) {
    val colors = timetable
    Column {
        Box(Modifier.fillMaxWidth().height(JOB_RULE).background(colors.ink))
        ProgressStrip(
            jobName(job.kind)?.let { stringResource(it) } ?: job.kind,
            job.done,
            job.total,
            figures = R.string.progress_steps,
            modifier = Modifier.padding(Spacing.lg),
        )
    }
}

/** The running job inside the sheet's black band, in white. */
@Composable
private fun BandProgress(
    job: JobLine,
    modifier: Modifier,
) {
    val colors = timetable
    val numbers = NumberFormat.getIntegerInstance()
    val fraction = if (job.total > 0) (job.done.toFloat() / job.total).coerceIn(0f, 1f) else 0f
    Column(modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                jobName(job.kind)?.let { stringResource(it) } ?: job.kind,
                style = TimetableType.keeper,
                color = colors.bandText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.progress_steps, numbers.format(job.done), numbers.format(job.total)),
                style = TimetableType.secondary,
                color = colors.bandText,
                maxLines = 1,
            )
        }
        Box(Modifier.fillMaxWidth().height(BAR).background(colors.bandKeycap)) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.bandText))
        }
    }
}

/** The side column's Hide control, set off from the tabs by a rule. */
@Composable
private fun HideControl(onHide: () -> Unit) {
    val colors = timetable
    Row(
        Modifier
            .heightIn(min = TARGET)
            .drawBehind { drawLine(colors.bandKeycap, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClick = onHide)
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Canvas(Modifier.size(scaled(GLYPH))) {
            val stroke = GLYPH_STROKE.toPx()
            drawRect(colors.bandText, style = Stroke(stroke))
            val x = size.width * GLYPH_DIVIDER
            drawLine(colors.bandText, Offset(x, 0f), Offset(x, size.height), stroke)
        }
        Text(stringResource(R.string.hide), style = TimetableType.keeper, color = colors.bandText)
    }
}

/** The width of the column the panels take beside the table on one screen. */
val SIDE_WIDTH = 405.dp

// The open tab's panel.
@Composable
private fun Body(
    app: RomnibusApp,
    screen: LibraryScreen,
    jobs: JobsNow,
    send: (ViewInput) -> Unit,
    onJob: (JobId, JobAction) -> Unit,
) {
    when (screen.state.panel) {
        Panel.DETAILS -> DetailsPanel(app, screen.focus?.let(screen.rows::getOrNull), Modifier.fillMaxSize())
        Panel.FILTER -> FilterPanel(screen.state, screen.counts, send, Modifier.fillMaxSize())
        Panel.JOBS -> JobsPanel(jobs.lines, onJob, Modifier.fillMaxSize())
    }
}
