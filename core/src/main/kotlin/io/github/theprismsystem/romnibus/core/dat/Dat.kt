package io.github.theprismsystem.romnibus.core.dat

import java.io.IOException

data class DatHeader(
    val name: String,
    val version: String?,
)

/** One ROM of a DAT game. Hashes are lowercase hex, and null when the DAT gives none or gives one that isn't hex. */
data class DatRom(
    val name: String,
    val size: Long,
    val crc32: String?,
    val md5: String?,
    val sha1: String?,
    /** For an arcade clone, the parent's ROM this one is shared with. */
    val merge: String? = null,
)

data class DatGame(
    val name: String,
    val description: String? = null,
    val cloneof: String? = null,
    val romof: String? = null,
    val isBios: Boolean = false,
    val isDevice: Boolean = false,
    val year: String? = null,
    val manufacturer: String? = null,
    val region: String? = null,
    /** The DAT's category for the game, such as Games or Demos. Official DATs have one; libretro's don't. */
    val category: String? = null,
    /** clrmamepro fields with no column of their own, such as a franchise or comment. */
    val fields: Map<String, String> = emptyMap(),
    val roms: List<DatRom>,
)

/** Receives a DAT as it is read: the header once, then each game. */
interface DatSink {
    fun header(header: DatHeader)

    fun game(game: DatGame)
}

class DatFormatException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

private val CRC = Regex("[0-9A-Fa-f]{1,8}")

internal fun parseCrc(value: String?): String? =
    value?.trim()?.takeIf { CRC.matches(it) }?.let { "%08x".format(it.toLong(radix = 16)) }

internal fun parseHex(value: String?): String? =
    value
        ?.trim()
        ?.takeIf {
            it.isNotEmpty() &&
                it.all { c ->
                    c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
                }
        }?.lowercase()

internal fun parseSize(value: String?): Long = value?.trim()?.toLongOrNull() ?: 0
