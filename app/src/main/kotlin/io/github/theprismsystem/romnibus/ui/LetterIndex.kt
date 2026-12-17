@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly

private val STRIP = 24.dp
private val DRAG_AREA = 48.dp
private val LETTERS = listOf('#') + ('A'..'Z')

/**
 * The 24 dp letter strip on the table's right edge, # and A to Z, with [current] on the highlighter. On touch it's a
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
    Box(
        modifier
            .width(DRAG_AREA)
            .fillMaxHeight()
            .pointerInput(Unit) {
                fun at(y: Float) = LETTERS[(y / size.height * LETTERS.size).toInt().coerceIn(0, LETTERS.lastIndex)]
                detectTapGestures { choose.value(at(it.y)) }
            }.pointerInput(Unit) {
                fun at(y: Float) = LETTERS[(y / size.height * LETTERS.size).toInt().coerceIn(0, LETTERS.lastIndex)]
                detectVerticalDragGestures(onDragStart = { choose.value(at(it.y)) }) { change, _ ->
                    choose.value(at(change.position.y))
                }
            },
    ) {
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .width(STRIP)
                .fillMaxHeight()
                .background(colors.ground)
                .drawBehind { drawLine(colors.rule, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) },
        ) {
            LETTERS.forEach { letter ->
                val here = letter == current
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(if (here) colors.highlighter else colors.ground),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        letter.toString(),
                        style =
                            TimetableType.label.copy(
                                fontWeight = if (here) FontWeight.ExtraBold else FontWeight.SemiBold,
                            ),
                        color = if (here) colors.onHighlighter else colors.ink,
                    )
                }
            }
        }
    }
}
