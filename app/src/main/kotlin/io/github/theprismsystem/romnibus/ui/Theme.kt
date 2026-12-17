@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.core.view.Line

/** One edition's colours, from DESIGN.md. Text on highlighter is always [onHighlighter]. */
@Immutable
@DeviceOnly
data class TimetableColors(
    val ground: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkHeader: Color,
    val inkMuted: Color,
    val rule: Color,
    val track: Color,
    val band: Color,
    val bandText: Color,
    val bandSecondary: Color,
    val bandKeycap: Color,
    /** The line under the band, where the band is darker than the ground (night only). */
    val bandEdge: Color?,
    val highlighter: Color,
    val onHighlighter: Color,
    val highlighterPale: Color,
    val highlighterEdge: Color,
    val connection: Color,
    val connectionRemark: Color,
) {
    companion object {
        private val ink = Color(0xff111111)
        private val paper = Color(0xffffffff)
        private val highlighter = Color(0xffffe14a)

        val Day =
            TimetableColors(
                ground = paper,
                ink = ink,
                inkSecondary = Color(0xff4a4a4a),
                inkHeader = Color(0xff3b3b3b),
                inkMuted = Color(0xff6b6b6b),
                rule = Color(0xffd9d9d6),
                track = Color(0xffe4e4e0),
                band = ink,
                bandText = paper,
                bandSecondary = Color(0xffc9c9c9),
                bandKeycap = Color(0xff8a8a8a),
                bandEdge = null,
                highlighter = highlighter,
                onHighlighter = ink,
                highlighterPale = Color(0xfffff5bf),
                highlighterEdge = Color(0xffe0c235),
                connection = Color(0xfffff5bf),
                connectionRemark = Color(0xff3d3a26),
            )

        val Night =
            Day.copy(
                ground = Color(0xff161616),
                ink = Color(0xffecebe8),
                inkSecondary = Color(0xffb5b3ae),
                inkHeader = Color(0xffb5b3ae),
                inkMuted = Color(0xff8a8a8a),
                rule = Color(0xff333333),
                track = Color(0xff333333),
                band = Color(0xff000000),
                bandEdge = Color(0xff3a3a3a),
                connection = Color(0xff202020),
                connectionRemark = Color(0xfff2e6a6),
            )
    }
}

/** The spacing steps and radii from DESIGN.md. */
@DeviceOnly
object Spacing {
    val xxs = 4.dp
    val xs = 6.dp
    val sm = 8.dp
    val cell = 10.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
}

@DeviceOnly
object Radii {
    val keycap = 4.dp
    val badge = 5.dp
    val control = 6.dp
    val pill = 11.dp
    val switch = 16.dp
}

private val LINE_HANDHELD = Color(0xff077777)
private val LINE_NINTENDO = Color(0xffc8102e)
private val LINE_SEGA = Color(0xff1f5fbf)
private val LINE_PLAYSTATION = Color(0xff6b4fbb)
private val LINE_OTHER = Color(0xff4a4a4a)

/** The platform line colours, which appear only on platform badges, the same in both editions. */
fun lineColor(line: Line): Color =
    when (line) {
        Line.HANDHELD -> LINE_HANDHELD
        Line.NINTENDO -> LINE_NINTENDO
        Line.SEGA -> LINE_SEGA
        Line.PLAYSTATION -> LINE_PLAYSTATION
        Line.OTHER -> LINE_OTHER
    }

val LocalTimetable = staticCompositionLocalOf { TimetableColors.Day }

/** The Timetable theme: the day edition, or the night one when the system is dark. */
@Composable
fun RomnibusTheme(
    night: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (night) TimetableColors.Night else TimetableColors.Day
    val scheme =
        if (night) {
            darkColorScheme(
                primary = colors.ink,
                onPrimary = colors.ground,
                secondary = colors.highlighter,
                onSecondary = colors.onHighlighter,
                background = colors.ground,
                onBackground = colors.ink,
                surface = colors.ground,
                onSurface = colors.ink,
                onSurfaceVariant = colors.inkSecondary,
                outline = colors.ink,
                outlineVariant = colors.rule,
            )
        } else {
            lightColorScheme(
                primary = colors.ink,
                onPrimary = colors.ground,
                secondary = colors.highlighter,
                onSecondary = colors.onHighlighter,
                background = colors.ground,
                onBackground = colors.ink,
                surface = colors.ground,
                onSurface = colors.ink,
                onSurfaceVariant = colors.inkSecondary,
                outline = colors.ink,
                outlineVariant = colors.rule,
            )
        }
    CompositionLocalProvider(LocalTimetable provides colors) {
        MaterialTheme(colorScheme = scheme, typography = TimetableType.material, content = content)
    }
}

/** The current edition's colours. */
val timetable: TimetableColors
    @Composable get() = LocalTimetable.current
