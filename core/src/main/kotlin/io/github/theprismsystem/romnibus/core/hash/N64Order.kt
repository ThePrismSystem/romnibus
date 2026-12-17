package io.github.theprismsystem.romnibus.core.hash

/** N64 dump byte orders. No-Intro hashes the big-endian `.z64` order. */
enum class N64Order(
    private val magic: List<Int>,
    /** How many bytes each swap reverses: 1 leaves the bytes alone. */
    val group: Int,
) {
    Z64(listOf(0x80, 0x37, 0x12, 0x40), 1),
    V64(listOf(0x37, 0x80, 0x40, 0x12), 2),
    N64(listOf(0x40, 0x12, 0x37, 0x80), 4),
    ;

    fun matches(prefix: ByteArray): Boolean =
        prefix.size >= magic.size && magic.indices.all { prefix[it].toInt() and BYTE_MASK == magic[it] }

    private companion object {
        const val BYTE_MASK = 0xFF
    }
}

fun detectN64Order(prefix: ByteArray): N64Order? = N64Order.entries.firstOrNull { it.matches(prefix) }
