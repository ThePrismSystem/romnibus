@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hints
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.Panel
import io.github.theprismsystem.romnibus.core.view.PlatformTab
import java.text.NumberFormat

private val TOP_BAND = 56.dp
private val PANEL_BAND = 48.dp
private val UNDERLINE = 4.dp
private val COUNT_PILL = 18.dp

/** Past this font scale the top band shows only the current platform's neighbours. */
private const val LARGE_FONT = 1.15f

/** Draws the night edition's 1 dp line under a band, inside the band's own height. */
private fun Modifier.bandEdge(colors: TimetableColors) =
    drawBehind {
        colors.bandEdge?.let { edge ->
            val y = size.height - 0.5.dp.toPx()
            drawLine(edge, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
    }

/**
 * The top screen's black band: the platform's name and counts on the left, and its platform badges between the L1
 * and R1 keycaps on the right. At large font scales only the current platform and its neighbours show.
 */
@Composable
fun TopBand(
    title: String,
    counts: String,
    tabs: List<PlatformTab>,
    current: String?,
    modifier: Modifier = Modifier,
    onChoose: (String) -> Unit = {},
) {
    val colors = timetable
    val large = LocalDensity.current.fontScale > LARGE_FONT
    val index = tabs.indexOfFirst { it.pool == current }
    val shown =
        if (large &&
            index >= 0
        ) {
            tabs.subList((index - 1).coerceAtLeast(0), (index + 2).coerceAtMost(tabs.size))
        } else {
            tabs
        }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = TOP_BAND)
            .background(colors.band)
            .bandEdge(colors)
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TimetableType.bandTitle,
                color = colors.bandText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                counts,
                style = TimetableType.secondary.copy(fontSize = 12.sp),
                color = colors.bandSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Keycap(Hints.label(PadButton.L1, ButtonLayout.XBOX))
            shown.forEach { tab -> PlatformBadge(tab, tab.pool == current, onClick = { onChoose(tab.pool) }) }
            Keycap(Hints.label(PadButton.R1, ButtonLayout.XBOX))
        }
    }
}

/**
 * The panel screen's black band: Details, Filter and Jobs between the L2 and R2 keycaps. The active tab is white and
 * bold over a 4 dp highlighter underline, and a highlighter pill counts the jobs waiting.
 */
@Composable
fun PanelTabs(
    active: Panel,
    waiting: Int,
    onChoose: (Panel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = PANEL_BAND)
            .background(colors.band)
            .bandEdge(colors)
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Keycap(Hints.label(PadButton.L2, ButtonLayout.XBOX))
        Spacer(Modifier.padding(start = Spacing.sm))
        Panel.entries.forEach { panel ->
            PanelTab(panel, panel == active, if (panel == Panel.JOBS) waiting else 0) { onChoose(panel) }
        }
        Spacer(Modifier.weight(1f))
        Keycap(Hints.label(PadButton.R2, ButtonLayout.XBOX))
    }
}

@Composable
private fun PanelTab(
    panel: Panel,
    active: Boolean,
    waiting: Int,
    onClick: () -> Unit,
) {
    val colors = timetable
    Box(
        Modifier
            .heightIn(min = PANEL_BAND)
            .drawBehind {
                if (active) {
                    val line = UNDERLINE.toPx()
                    drawRect(colors.highlighter, Offset(0f, size.height - line), Size(size.width, line))
                }
            }.semantics { selected = active }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = Spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                stringResource(panelName(panel)),
                style = TimetableType.tab.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold),
                color = if (active) colors.bandText else colors.bandSecondary,
            )
            if (waiting > 0) {
                Box(
                    Modifier
                        .heightIn(min = COUNT_PILL)
                        .widthIn(min = COUNT_PILL)
                        .background(colors.highlighter, RoundedCornerShape(Radii.pill))
                        .padding(horizontal = Spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        NumberFormat.getIntegerInstance().format(waiting),
                        style = TimetableType.label.copy(fontWeight = FontWeight.Bold),
                        color = colors.onHighlighter,
                    )
                }
            }
        }
    }
}

private fun panelName(panel: Panel) =
    when (panel) {
        Panel.DETAILS -> R.string.panel_details
        Panel.FILTER -> R.string.panel_filter
        Panel.JOBS -> R.string.panel_jobs
    }
