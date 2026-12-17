@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import java.text.NumberFormat

private val BAR = 6.dp
private val MARK = 14.dp
private val MARK_STROKE = 1.5.dp

/** Where the exclamation mark inside the triangle starts and ends, and its dot, as fractions of the mark's height. */
private const val BANG_TOP = 0.38f
private const val BANG_BOTTOM = 0.66f
private const val DOT_CENTRE = 0.8f
private const val DOT_RADIUS = 0.7f

/**
 * A job's progress: its name in bold, its [figures] (by default "1,204 of 2,980") at the right, and a 6 dp ink bar on
 * track grey.
 */
@Composable
fun ProgressStrip(
    name: String,
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    @StringRes figures: Int = R.string.progress_figures,
) {
    val colors = timetable
    val numbers = NumberFormat.getIntegerInstance()
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                name,
                style = TimetableType.keeper,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(figures, numbers.format(done), numbers.format(total)),
                style = TimetableType.secondary,
                color = colors.ink,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(BAR)
                .background(colors.track),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(colors.ink),
            )
        }
    }
}

/** Failure, said with an outlined triangle and the word "Failed" in bold ink, never with colour. */
@Composable
fun FailedMark(modifier: Modifier = Modifier) {
    val colors = timetable
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Canvas(Modifier.size(scaled(MARK))) {
            val stroke = MARK_STROKE.toPx()
            val triangle =
                Path().apply {
                    moveTo(size.width / 2, stroke)
                    lineTo(size.width - stroke, size.height - stroke)
                    lineTo(stroke, size.height - stroke)
                    close()
                }
            drawPath(triangle, colors.ink, style = Stroke(stroke, join = StrokeJoin.Round))
            drawLine(
                colors.ink,
                Offset(size.width / 2, size.height * BANG_TOP),
                Offset(size.width / 2, size.height * BANG_BOTTOM),
                stroke,
            )
            drawCircle(colors.ink, stroke * DOT_RADIUS, Offset(size.width / 2, size.height * DOT_CENTRE))
        }
        Text(stringResource(R.string.failed), style = TimetableType.keeper, color = colors.ink)
    }
}
