package io.github.theprismsystem.romnibus.core.curation

import java.util.Locale

private val HEX_ID = Regex("[0-9A-Fa-f]{16}")
private const val SWITCH_LOW_BITS = 0xFFFL
private const val SWITCH_UPDATE = 0x800L
private const val SWITCH_DLC_OFFSET = 0x1000L
private const val THREE_DS_WORD = 8
private const val HEX = 16

enum class TitleIdKind { BASE, UPDATE, DLC }

/** What a title id names: the game whose [base] id it belongs to, as the game itself, an update or DLC. */
data class TitleId(
    val base: String,
    val kind: TitleIdKind,
)

/** Reads Switch and 3DS title ids, which tell a game from its updates and DLC. */
object TitleIds {
    /** The title id [id] names, or null when it isn't a Switch or 3DS game's, its update's or its DLC's. */
    fun parse(id: String): TitleId? {
        if (!HEX_ID.matches(id)) return null
        val upper = id.uppercase(Locale.ROOT)
        return when {
            upper.startsWith("01") -> switch(upper.toLong(HEX))
            upper.startsWith("0004") -> threeDs(upper)
            else -> null
        }
    }

    /** A Switch id's low 12 bits are 000 for the game, 800 for its update, and anything else for DLC. */
    private fun switch(id: Long): TitleId {
        val game = id and SWITCH_LOW_BITS.inv()
        return when (id and SWITCH_LOW_BITS) {
            0L -> TitleId(hex(id), TitleIdKind.BASE)
            SWITCH_UPDATE -> TitleId(hex(game), TitleIdKind.UPDATE)
            else -> TitleId(hex(game - SWITCH_DLC_OFFSET), TitleIdKind.DLC)
        }
    }

    /** A 3DS id's high word is 00040000 for the game, 0004000E for its update and 0004008C for DLC. */
    private fun threeDs(id: String): TitleId? {
        val kind =
            when (id.take(THREE_DS_WORD)) {
                "00040000" -> TitleIdKind.BASE
                "0004000E" -> TitleIdKind.UPDATE
                "0004008C" -> TitleIdKind.DLC
                else -> return null
            }
        return TitleId("00040000" + id.drop(THREE_DS_WORD), kind)
    }

    private fun hex(id: Long) = "%016X".format(Locale.ROOT, id)
}
