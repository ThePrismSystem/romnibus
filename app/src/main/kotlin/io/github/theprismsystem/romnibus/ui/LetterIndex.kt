@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.core.view.LetterStrip

private val STRIP = 24.dp

/** A BiasAlignment runs from -1 at the top to 1 at the bottom. */
private const val BIAS_SPAN = 2f

/**
 * The 24 dp letter strip on the table's right edge, # and A to Z, with [current] on the highlighter. When the letters
 * don't each get a line, as at large font sizes, it folds to #, the current letter and Z on a rule. On touch it's a
 * drag strip whose 48 dp area takes in 24 dp of the table's margin; the D-pad jumps by letter without it.
 */
@Composable
fun LetterIndex(
    current: Char,
    onLetter: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    val choose = rememberUpdatedState(onLetter)
    val line = rememberTextMeasurer().measure("M", TimetableType.label).size.height
    BoxWithConstraints(
        modifier
            .width(STRIP * 2)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectTapGestures { choose.value(LetterStrip.at(it.y, size.height.toFloat())) }
            }.pointerInput(Unit) {
                val extent = { size.height.toFloat() }
                detectVerticalDragGestures(
                    onDragStart = { choose.value(LetterStrip.at(it.y, extent())) },
                ) { change, _ ->
                    choose.value(LetterStrip.at(change.position.y, extent()))
                }
            },
    ) {
        val strip =
            Modifier
                .align(Alignment.TopEnd)
                .width(STRIP)
                .fillMaxHeight()
                .background(colors.ground)
                .drawBehind { drawLine(colors.rule, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) }
        if (LetterStrip.fits(constraints.maxHeight.toFloat(), line.toFloat())) {
            Column(strip) {
                LetterStrip.letters.forEach { LetterCell(it, it == current, Modifier.weight(1f)) }
            }
        } else {
            Box(
                strip.drawBehind {
                    val x = size.width / 2
                    drawLine(colors.rule, Offset(x, line.toFloat()), Offset(x, size.height - line), 1.dp.toPx())
                },
            ) {
                LetterCell('#', current == '#', Modifier.align(Alignment.TopCenter))
                LetterCell('Z', current == 'Z', Modifier.align(Alignment.BottomCenter))
                if (current != '#' && current != 'Z') {
                    val place = LetterStrip.place(current) * BIAS_SPAN - 1
                    LetterCell(current, true, Modifier.align(BiasAlignment(0f, place)))
                }
            }
        }
    }
}

@Composable
private fun LetterCell(
    letter: Char,
    here: Boolean,
    modifier: Modifier,
) {
    val colors = timetable
    Box(
        modifier
            .fillMaxWidth()
            .background(if (here) colors.highlighter else colors.ground),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letter.toString(),
            style = TimetableType.label.copy(fontWeight = if (here) FontWeight.ExtraBold else FontWeight.SemiBold),
            color = if (here) colors.onHighlighter else colors.ink,
        )
    }
}
