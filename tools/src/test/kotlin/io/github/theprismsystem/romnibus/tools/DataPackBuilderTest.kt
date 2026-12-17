package io.github.theprismsystem.romnibus.tools

import io.github.theprismsystem.romnibus.core.pack.DataPacks
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.tukaani.xz.XZInputStream
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DataPackBuilderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val libretro by lazy { tmp.newFolder("libretro") }

    private fun write(
        path: String,
        text: String,
    ) = File(libretro, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    private fun clrMamePro(
        name: String,
        vararg games: String,
    ) = """clrmamepro ( name "$name" version "2026.11.14" )""" +
        games.joinToString(
            "",
        ) { """ game ( name "$it" rom ( name "$it.bin" size 16 crc 0000000${it.length % 10} ) )""" }

    private fun build(out: File = tmp.newFolder()) =
        DataPackBuilder(libretro.toPath(), out.toPath()).build(COMMIT, "2026.12.21")

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(it)
        }

    @Test
    fun keepsDatsAPlatformNames() {
        write("metadat/no-intro/$SNES.dat", clrMamePro(SNES, "Super Mario World (USA)"))
        write("metadat/no-intro/Not A Platform.dat", clrMamePro("Not A Platform", "Game"))
        val files = build().manifest.files
        assertEquals(listOf(SNES), files.map { it.name })
        assertEquals("nintendo-super-nintendo-entertainment-system.dat.xz", files.single().asset)
        assertEquals("metadat/no-intro/$SNES.dat", files.single().path)
        assertEquals(1L, files.single().games)
        assertEquals("2026.11.14", files.single().version)
    }

    @Test
    fun arcadeDatsTakeTheirEmulatorsName() {
        write(
            "metadat/mame/MAME 2003-Plus XML.xml",
            """<?xml version="1.0"?><mame><game name="m"><description>M</description>""" +
                """<rom name="a" size="1" crc="00000001"/></game></mame>""",
        )
        val file = build().manifest.files.single()
        assertEquals("MAME 2003-Plus", file.name)
        assertEquals("mame-2003-plus.dat.xz", file.asset)
    }

    @Test
    fun assetsDecompressToTheDatAndMatchTheirHashes() {
        val text = clrMamePro(SNES, "Super Mario World (USA)", "Super Metroid (USA)")
        write("metadat/no-intro/$SNES.dat", text)
        val out = tmp.newFolder()
        val file = build(out).manifest.files.single()
        val asset = File(out, file.asset).readBytes()
        assertEquals(file.size, asset.size.toLong())
        assertEquals(file.sha256, sha256(asset))
        val content = XZInputStream(asset.inputStream()).readBytes()
        assertEquals(text, content.decodeToString())
        assertEquals(file.contentSha256, sha256(content))
        assertEquals(DataPacks.encode(build(out).manifest) + "\n", File(out, "manifest.json").readText())
    }

    @Test
    fun missingDatsAreReported() {
        write("metadat/no-intro/$SNES.dat", clrMamePro(SNES, "Game"))
        val missing = build().missing
        assertTrue("Sony - PlayStation" in missing)
        assertTrue("MAME 2016" in missing)
        assertTrue(SNES !in missing)
        assertEquals(missing.sorted(), missing)
    }

    @Test
    fun aDatThatFailsToParseIsAnError() {
        write("metadat/no-intro/Broken.dat", """<?xml version="1.0"?><datafile><game name="x"><rom""")
        val error = assertFailsWith<IllegalStateException> { build() }
        assertTrue("Broken.dat" in error.message.orEmpty(), error.message)
    }

    @Test
    fun twoFilesWithOneNameIsAnError() {
        write("metadat/no-intro/$SNES.dat", clrMamePro(SNES, "A"))
        write("metadat/no-intro/$SNES (copy).dat", clrMamePro(SNES, "B"))
        val error = assertFailsWith<IllegalStateException> { build() }
        assertTrue(SNES in error.message.orEmpty(), error.message)
    }

    @Test
    fun aDiscPlatformTakesRedumpsCopy() {
        write("metadat/no-intro/$PSP.dat", clrMamePro(PSP, "Digital"))
        write("metadat/redump/$PSP.dat", clrMamePro(PSP, "Disc"))
        assertEquals(
            "metadat/redump/$PSP.dat",
            build()
                .manifest.files
                .single()
                .path,
        )
    }

    @Test
    fun theSameInputGivesTheSameOutput() {
        write("metadat/no-intro/$SNES.dat", clrMamePro(SNES, "Super Mario World (USA)"))
        write("metadat/redump/Sony - PlayStation.dat", clrMamePro("Sony - PlayStation", "Game"))
        val first = tmp.newFolder()
        val second = tmp.newFolder()
        build(first)
        build(second)
        assertEquals(File(first, "manifest.json").readText(), File(second, "manifest.json").readText())
        val manifest = DataPacks.parse(File(first, "manifest.json").readText())
        assertEquals(manifest.files.map { it.asset }.sorted(), manifest.files.map { it.asset })
        assertEquals(COMMIT, manifest.sources.single().commit)
        assertEquals("CC-BY-SA-4.0", manifest.sources.single().license)
    }

    private companion object {
        const val COMMIT = "cfa993720857619c41e117863462e857fa3db9a9"
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val PSP = "Sony - PlayStation Portable"
    }
}
