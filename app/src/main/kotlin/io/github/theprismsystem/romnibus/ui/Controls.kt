@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import java.text.NumberFormat

private val TARGET = 48.dp
private val CHIP = 32.dp
private val FOCUS_BORDER = 2.dp

/**
 * A facet value to filter on: 32 dp drawn inside a 48 dp touch target, with its [count] beside it. Selected chips are
 * ink; the focused one takes the highlighter with a 2 dp ink border.
 */
@Composable
fun FacetChip(
    label: String,
    count: Int?,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    val shape = RoundedCornerShape(Radii.badge)
    val fill =
        when {
            focused -> colors.highlighter
            selected -> colors.ink
            else -> colors.ground
        }
    val text =
        if (focused) {
            colors.onHighlighter
        } else if (selected) {
            colors.ground
        } else {
            colors.ink
        }
    Box(
        modifier
            .heightIn(min = TARGET)
            .semantics { this.selected = selected }
            .clickable(role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .testTag("chip-face")
                .heightIn(min = CHIP)
                .background(fill, shape)
                .border(if (focused) FOCUS_BORDER else 1.dp, if (focused) colors.onHighlighter else colors.ink, shape)
                .padding(horizontal = Spacing.cell),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(label, style = TimetableType.keeper.copy(fontWeight = FontWeight.SemiBold), color = text)
            count?.let {
                Text(
                    NumberFormat.getIntegerInstance().format(it),
                    style = TimetableType.label.copy(fontWeight = FontWeight.Normal),
                    color = if (focused || selected) text else colors.inkSecondary,
                )
            }
        }
    }
}

/**
 * The filled ink button, 48 dp tall. Focused, it fills with the highlighter, gains a 2 dp ink border and goes extra
 * bold.
 */
@Composable
fun InkButton(
    text: String,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    ButtonFrame(
        text = text,
        focused = focused,
        fill = colors.ink,
        textColor = colors.ground,
        border = null,
        onClick = onClick,
        modifier = modifier,
    )
}

/** The outlined button: a 2 dp ink border on the ground, for secondary actions and ones that can't be undone. */
@Composable
fun OutlineButton(
    text: String,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    ButtonFrame(
        text = text,
        focused = focused,
        fill = colors.ground,
        textColor = colors.ink,
        border = colors.ink,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun ButtonFrame(
    text: String,
    focused: Boolean,
    fill: Color,
    textColor: Color,
    border: Color?,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = timetable
    val shape = RoundedCornerShape(Radii.control)
    val edge = if (focused) colors.onHighlighter else border
    Box(
        modifier
            .heightIn(min = TARGET)
            .background(if (focused) colors.highlighter else fill, shape)
            .then(if (edge != null) Modifier.border(FOCUS_BORDER, edge, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TimetableType.keeper.copy(fontWeight = if (focused) FontWeight.ExtraBold else FontWeight.Bold),
            color = if (focused) colors.onHighlighter else textColor,
        )
    }
}
