package io.github.theprismsystem.romnibus.core.library

import kotlin.test.Test
import kotlin.test.assertEquals

class SystemInfoTest {
    @Test
    fun readsTheSupportedExtensionsOnceAndLowercased() {
        val text =
            """
            System name:
            snes

            Full system name:
            Nintendo SNES (Super Nintendo)

            Supported file extensions:
            .bin .BIN .bs .BS .fig .FIG
            .sfc .SFC .smc .SMC .zip .ZIP .7z .7Z .sfc

            Launch command:
            %EMULATOR_SNES9X% %ROM% .exe
            """.trimIndent()
        assertEquals(listOf(".bin", ".bs", ".fig", ".sfc", ".smc", ".zip", ".7z"), SystemInfo.extensions(text))
    }

    @Test
    fun windowsLineEndingsAndAStrayWordAreFine() {
        assertEquals(listOf(".xyz"), SystemInfo.extensions("Supported file extensions:\r\n.xyz and .\r\n\r\n"))
    }

    @Test
    fun textWithoutTheSectionGivesNothing() {
        assertEquals(emptyList(), SystemInfo.extensions("System name:\nsnes\n"))
    }
}
