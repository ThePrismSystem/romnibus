package io.github.theprismsystem.romnibus.tools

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

    @Test
    fun mainWritesThePack() {
        val libretro = tmp.newFolder("libretro")
        File(libretro, "metadat/no-intro").mkdirs()
        File(libretro, "metadat/no-intro/snes.dat")
            .writeText(
                """clrmamepro ( name "Nintendo - Super Nintendo Entertainment System" ) """ +
                    """game ( name "G" rom ( name "g.sfc" size 1 crc 00000001 ) )""",
            )
        val out = File(tmp.root, "out")
        val status = run("--libretro", libretro.path, "--commit", "abc", "--version", "2026.12.21", "--out", out.path)
        assertEquals(0, status)
        assertTrue(File(out, "manifest.json").isFile)
        assertTrue(File(out, "nintendo-super-nintendo-entertainment-system.dat.xz").isFile)
        val printed = stdout.toString().lines()
        assertEquals("Missing:", printed.first())
        assertTrue("Sony - PlayStation" in printed)
    }

    @Test
    fun badArgumentsPrintUsage() {
        assertEquals(2, run("--libretro", "x"))
        assertTrue(stderr.toString().startsWith("Usage:"), stderr.toString())
        assertEquals(2, run("--nonsense", "x", "--libretro", "a", "--commit", "b", "--version", "c", "--out", "d"))
        assertEquals(2, run("--libretro"))
    }
}
