package io.github.theprismsystem.romnibus.core.view

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The panel the panel screen shows. */
@Serializable
enum class Panel {
    @SerialName("details")
    DETAILS,

    @SerialName("filter")
    FILTER,

    @SerialName("jobs")
    JOBS,
}

/** A column of the library table, in the order the table draws them. */
@Serializable
enum class Column {
    @SerialName("game")
    GAME,

    @SerialName("region")
    REGION,

    @SerialName("language")
    LANGUAGE,

    @SerialName("size")
    SIZE,

    @SerialName("remarks")
    REMARKS,
}

/** A filter the Filter panel turns on with one press. */
@Serializable
enum class QuickFilter {
    @SerialName("matched")
    MATCHED,

    @SerialName("unmatched")
    UNMATCHED,

    @SerialName("misfiled")
    MISFILED,
}

/** Which face buttons confirm and go back: Xbox puts A at the bottom, Standard swaps A with B and X with Y. */
@Serializable
enum class ButtonLayout {
    @SerialName("xbox")
    XBOX,

    @SerialName("standard")
    STANDARD,
}

@Serializable
data class SortKey(
    val column: Column,
    val descending: Boolean = false,
)

/**
 * Everything the library view needs to look the same after Android closes the app. [platform] is a pool name, and
 * [selected], [focused] and [firstVisible] are file ids.
 */
@Serializable
data class ViewState(
    val platform: String? = null,
    val panel: Panel = Panel.DETAILS,
    val sort: List<SortKey> = listOf(SortKey(Column.GAME)),
    val hidden: Set<Column> = emptySet(),
    val quick: Set<QuickFilter> = emptySet(),
    val search: String = "",
    val selected: Set<Long> = emptySet(),
    val focused: Long? = null,
    val firstVisible: Long? = null,
    val swapped: Boolean = false,
    val screens: ScreenMode = ScreenMode.AUTO,
    val buttons: ButtonLayout = ButtonLayout.XBOX,
    val panelHidden: Boolean = false,
)
