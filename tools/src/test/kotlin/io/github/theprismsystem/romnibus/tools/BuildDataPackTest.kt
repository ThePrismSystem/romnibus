package io.github.theprismsystem.romnibus.tools

import io.github.theprismsystem.romnibus.core.platform.Platforms
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuildDataPackTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val stdout = ByteArrayOutputStream()
    private val stderr = ByteArrayOutputStream()

    private fun run(vararg args: String) = runBuild(arrayOf(*args), PrintStream(stdout), PrintStream(stderr))

    private fun build(
        libretro: File,
        retool: File = tmp.newFolder(),
    ) = run(
        "--libretro",
        libretro.path,
        "--retool",
        retool.path,
        "--commit",
        "abc",
        "--retool-commit",
        "def",
        "--version",
        "2026.12.21",
        "--out",
        File(tmp.root, "out").path,
    )

    @Test
    fun aPackMissingADatFails() {
        val libretro = tmp.newFolder("libretro")
        File(libretro, "metadat/no-intro").mkdirs()
        File(
            libretro,
            "metadat/no-intro/snes.dat",
        ).writeText(clrMamePro("Nintendo - Super Nintendo Entertainment System"))
        assertEquals(1, build(libretro))
        assertTrue(File(tmp.root, "out/nintendo-super-nintendo-entertainment-system.dat.xz").isFile)
        val printed = stdout.toString().lines()
        assertEquals("Missing:", printed.first())
        assertTrue("Sony - PlayStation" in printed)
    }

    @Test
    fun aCompletePackSucceeds() {
        val libretro = tmp.newFolder("libretro")
        File(libretro, "metadat/no-intro").mkdirs()
        Platforms.all.values.mapNotNull { it.dat }.distinct().forEachIndexed { i, name ->
            File(libretro, "metadat/no-intro/$i.dat").writeText(clrMamePro(name))
        }
        for (path in ARCADE_PATHS) {
            File(libretro, path).apply { parentFile.mkdirs() }.writeText(ARCADE_XML)
        }
        val retool = tmp.newFolder("retool")
        Platforms.all.values.mapNotNull { it.retool }.distinct().forEach { name ->
            File(retool, "metadata/$name (No-Intro).json").apply { parentFile.mkdirs() }.writeText("{}")
        }
        File(retool, "config").mkdirs()
        File(retool, "config/internal-config.json").writeText("{}")
        File(retool, "LICENSE").writeText("BSD 3-Clause License")
        assertEquals(0, build(libretro, retool), stdout.toString())
        assertEquals("Missing:", stdout.toString().trim())
    }

    @Test
    fun theRetoolFlagsAreRequired() {
        assertEquals(2, run("--libretro", "a", "--commit", "b", "--version", "c", "--out", "d"))
        assertTrue(stderr.toString().startsWith("Usage:"), stderr.toString())
    }

    @Test
    fun badArgumentsPrintUsage() {
        assertEquals(2, run("--libretro", "x"))
        assertTrue(stderr.toString().startsWith("Usage:"), stderr.toString())
        assertEquals(2, run("--nonsense", "x", "--libretro", "a", "--commit", "b", "--version", "c", "--out", "d"))
        assertEquals(2, run("--libretro"))
    }

    private fun clrMamePro(name: String) =
        """clrmamepro ( name "$name" ) game ( name "G" rom ( name "g.bin" size 1 crc 00000001 ) )"""

    private companion object {
        val ARCADE_PATHS =
            listOf(
                "metadat/fbneo-split/FinalBurn Neo (ClrMame Pro XML, Arcade only).dat",
                "metadat/mame/MAME 2003-Plus XML.xml",
                "metadat/mame/MAME 2010 XML.xml",
                "metadat/mame/MAME 2016 XML (Arcade Only).xml",
            )
        const val ARCADE_XML =
            """<?xml version="1.0"?><mame><game name="m"><description>M</description>""" +
                """<rom name="a" size="1" crc="00000001"/></game></mame>"""
    }
}
