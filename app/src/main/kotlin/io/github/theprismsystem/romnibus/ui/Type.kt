@file:DeviceOnly

package io.github.theprismsystem.romnibus.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R

private val WEIGHTS = listOf(400, 600, 700, 800)

/** Archivo, bundled as a variable font, at one width with the weights DESIGN.md uses. */
private fun archivo(width: Float) =
    FontFamily(
        WEIGHTS.map { weight ->
            Font(
                R.font.archivo,
                FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
            )
        },
    )

val Archivo75 = archivo(75f)
val Archivo80 = archivo(80f)
val Archivo85 = archivo(85f)

private const val TABULAR = "tnum"

/** The type ladder from DESIGN.md. Every role that can hold a number sets tabular figures. */
@DeviceOnly
object TimetableType {
    val bandTitle =
        TextStyle(fontFamily = Archivo75, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 1.1.em)
    val screenTitle =
        TextStyle(fontFamily = Archivo80, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 1.15.em)
    val tab = TextStyle(fontFamily = Archivo85, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    val body =
        TextStyle(
            fontFamily = Archivo85,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 1.4.em,
            fontFeatureSettings = TABULAR,
        )
    val keeper =
        TextStyle(fontFamily = Archivo85, fontWeight = FontWeight.Bold, fontSize = 14.sp, fontFeatureSettings = TABULAR)
    val connection =
        TextStyle(
            fontFamily = Archivo85,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            fontFeatureSettings = TABULAR,
        )
    val secondary = connection
    val label =
        TextStyle(
            fontFamily = Archivo85,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            fontFeatureSettings = TABULAR,
        )

    /** Material's roles mapped onto the ladder, so Material pieces underneath set the same type. */
    val material =
        Typography(
            headlineSmall = bandTitle,
            titleLarge = screenTitle,
            titleMedium = tab,
            titleSmall = keeper,
            bodyLarge = body,
            bodyMedium = body,
            bodySmall = secondary,
            labelLarge = keeper,
            labelMedium = label,
            labelSmall = label,
        )
}
