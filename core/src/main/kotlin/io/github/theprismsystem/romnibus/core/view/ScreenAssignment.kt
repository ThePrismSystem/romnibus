package io.github.theprismsystem.romnibus.core.view

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A display as the app sees it. */
data class ScreenInfo(
    val id: Int,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val isDefault: Boolean,
    val isOn: Boolean,
    val isPrivate: Boolean,
) {
    val widthDp: Float get() = widthPx * DP_DENSITY / densityDpi
    val heightDp: Float get() = heightPx * DP_DENSITY / densityDpi

    private companion object {
        const val DP_DENSITY = 160f
    }
}

/** Whether the app may use a second display for its panels, or keeps to one screen. */
@Serializable
enum class ScreenMode {
    @SerialName("auto")
    AUTO,

    @SerialName("one")
    ONE,
}

/** The display ids that show the table and the panels; [panels] is null on one screen. */
data class ScreenRoles(
    val table: Int,
    val panels: Int?,
)

/**
 * Gives each role a display by size, never by display id: the Thor makes its large screen the default display and the
 * AYANEO Pocket DS its small one.
 */
object ScreenAssignment {
    private const val MIN_SHORT_SIDE_DP = 320f

    /**
     * The table takes the usable display with the largest area, the default display on a tie, and the panels the next
     * largest when [mode] allows a second screen. A display is usable when it's on, not private, and at least 320 dp on
     * its short side, which leaves out a display a device reports but doesn't have, as long as it reports it as off.
     */
    fun assign(
        screens: List<ScreenInfo>,
        mode: ScreenMode,
        swapped: Boolean,
    ): ScreenRoles {
        val usable =
            screens
                .filter { it.isOn && !it.isPrivate && minOf(it.widthDp, it.heightDp) >= MIN_SHORT_SIDE_DP }
                .sortedWith(
                    compareByDescending<ScreenInfo> { it.widthDp * it.heightDp }.thenByDescending { it.isDefault },
                )
        val table = usable.firstOrNull()?.id ?: screens.firstOrNull { it.isDefault }?.id ?: screens.first().id
        val panels = usable.getOrNull(1)?.id?.takeIf { mode == ScreenMode.AUTO }
        return if (swapped && panels != null) ScreenRoles(panels, table) else ScreenRoles(table, panels)
    }
}
