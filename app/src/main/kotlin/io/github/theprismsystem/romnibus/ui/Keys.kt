@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hints
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.PlatformTab

private val KEY = 22.dp
private val TARGET = 48.dp
private val BADGE = 26.dp
private val BADGE_CURRENT = 32.dp
private val RING = 2.dp
private val INK = Color(0xff111111)

/** The D-pad's arms are a third of its width, with corners and a hollow centre a quarter of an arm. */
private const val DPAD_THIRDS = 3f
private const val DPAD_ROUNDING = 0.25f

/** A length that grows with the system font scale, so marks and keys scale like the text beside them. */
@Composable
internal fun scaled(size: Dp): Dp = with(LocalDensity.current) { size.value.sp.toDp() }

/** A controller button's name on a black band, outlined like the key on the device. */
@Composable
fun Keycap(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    Box(
        modifier
            .heightIn(min = scaled(KEY))
            .widthIn(min = scaled(KEY + Spacing.xxs))
            .border(1.dp, colors.bandKeycap, RoundedCornerShape(Radii.keycap))
            .padding(horizontal = Spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = TimetableType.label, color = colors.bandText)
    }
}

/**
 * A platform's line-coloured badge in the top band. The current platform is taller and wears the badge ring: 2 dp of
 * ink inside 2 dp of white, the one ring in the system.
 */
@Composable
fun PlatformBadge(
    tab: PlatformTab,
    current: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val shape = RoundedCornerShape(if (current) Radii.control else Radii.badge)
    val ring =
        if (current) {
            Modifier.drawBehind {
                val outer = (RING * 2).toPx()
                val inner = RING.toPx()
                val radius = Radii.control.toPx()
                drawRoundRect(
                    Color.White,
                    Offset(-outer, -outer),
                    Size(size.width + outer * 2, size.height + outer * 2),
                    CornerRadius(radius + outer),
                )
                drawRoundRect(
                    INK,
                    Offset(-inner, -inner),
                    Size(size.width + inner * 2, size.height + inner * 2),
                    CornerRadius(radius + inner),
                )
            }
        } else {
            Modifier
        }
    // The badge is drawn 26 or 32 dp tall inside a 48 dp touch target that says which platform is current.
    Box(
        modifier
            .heightIn(min = TARGET)
            .selectable(selected = current, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .testTag("badge-face")
                .then(ring)
                .heightIn(min = if (current) BADGE_CURRENT else BADGE)
                .background(lineColor(tab.line), shape)
                .padding(horizontal = if (current) Spacing.md else Spacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tab.label,
                style =
                    if (current) {
                        TimetableType.tab.copy(fontWeight = FontWeight.ExtraBold)
                    } else {
                        TimetableType.keeper.copy(fontSize = 13.sp)
                    },
                color = Color.White,
            )
        }
    }
}

/**
 * The key a hint names: a round keycap for A, B, X and Y, a pill for Select, Start and the shoulders, and a drawn
 * D-pad for the directions. The face buttons show the name printed on the button under [layout].
 */
@Composable
fun HintKey(
    button: PadButton,
    layout: ButtonLayout,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    val size = scaled(KEY)
    when (button) {
        PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT -> DPad(modifier.size(size))
        PadButton.A, PadButton.B, PadButton.X, PadButton.Y ->
            Box(modifier.size(size).background(colors.ink, CircleShape), contentAlignment = Alignment.Center) {
                Text(
                    Hints.label(button, layout),
                    style = TimetableType.label.copy(fontWeight = FontWeight.Bold),
                    color = colors.ground,
                )
            }
        else ->
            Box(
                modifier
                    .height(size)
                    .background(colors.ink, RoundedCornerShape(Radii.pill))
                    .padding(horizontal = Spacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    Hints.label(button, layout),
                    style = TimetableType.label.copy(fontWeight = FontWeight.Bold),
                    color = colors.ground,
                )
            }
    }
}

/** A D-pad drawn as a cross with a hollow centre. */
@Composable
private fun DPad(modifier: Modifier) {
    val colors = timetable
    Canvas(modifier) {
        val arm = size.width / DPAD_THIRDS
        val corner = CornerRadius(arm * DPAD_ROUNDING)
        drawRoundRect(colors.ink, Offset(arm, 0f), Size(arm, size.height), corner)
        drawRoundRect(colors.ink, Offset(0f, arm), Size(size.width, arm), corner)
        drawCircle(colors.ground, radius = arm * DPAD_ROUNDING, center = center)
    }
}
