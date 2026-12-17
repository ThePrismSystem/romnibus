package io.github.theprismsystem.romnibus.core.hash

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class N64Test {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun n64Orders() {
        assertEquals(N64Order.Z64, detectN64Order(bytes(0x80, 0x37, 0x12, 0x40)))
        assertEquals(N64Order.V64, detectN64Order(bytes(0x37, 0x80, 0x40, 0x12)))
        assertEquals(N64Order.N64, detectN64Order(bytes(0x40, 0x12, 0x37, 0x80)))
        assertNull(detectN64Order(bytes(0, 0, 0, 0)))
        assertNull(detectN64Order(bytes(0x80, 0x37)))
    }
}
