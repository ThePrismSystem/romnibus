package io.github.theprismsystem.romnibus.core.disc

import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.Charset
import kotlin.test.Test
import kotlin.test.assertEquals

class SheetResolverTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val resolver = SheetResolver(PathStorage())
    private val dir by lazy { File(tmp.root, "psx").apply { mkdirs() } }

    private fun file(path: String) =
        File(dir, path).apply {
            parentFile.mkdirs()
            writeText("track")
        }

    private fun ref(file: File) = Ref(file.path)

    private fun resolve(
        text: String,
        charset: Charset = Charsets.UTF_8,
        sheet: String = "Game.cue",
    ) = resolver.resolve(Ref(dir.path), sheet, text.toByteArray(charset))

    @Test
    fun utf8NamesResolve() {
        val track = file("Pokémon (Track 1).bin")
        val resolved = resolve("\uFEFFFILE \"Pokémon (Track 1).bin\" BINARY\n  TRACK 01 MODE2/2352\n")
        assertEquals(listOf(SheetTrack("Pokémon (Track 1).bin", ref(track))), resolved.tracks)
        assertEquals(Charsets.UTF_8, resolved.charset)
    }

    @Test
    fun latin1NamesResolve() {
        val track = file("Pokémon (Track 1).bin")
        val resolved = resolve("FILE \"Pokémon (Track 1).bin\" BINARY\n", WINDOWS_1252)
        assertEquals(listOf(SheetTrack("Pokémon (Track 1).bin", ref(track))), resolved.tracks)
        assertEquals(WINDOWS_1252, resolved.charset)
    }

    @Test
    fun shiftJisNamesResolve() {
        val track = file("ゲーム (Track 1).bin")
        val resolved = resolve("FILE \"ゲーム (Track 1).bin\" BINARY\n", SHIFT_JIS)
        assertEquals(listOf(SheetTrack("ゲーム (Track 1).bin", ref(track))), resolved.tracks)
        assertEquals(SHIFT_JIS, resolved.charset)
    }

    @Test
    fun aTieGoesToWindows1252() {
        val resolved = resolve("FILE \"Pokémon.bin\" BINARY\n", WINDOWS_1252)
        assertEquals(listOf(SheetTrack("Pokémon.bin", null)), resolved.tracks)
        assertEquals(WINDOWS_1252, resolved.charset)
    }

    @Test
    fun backslashesNameASubfolder() {
        val track = file("tracks/Game (Track 2).bin")
        val here = file("Game (Track 1).bin")
        assertEquals(
            listOf(ref(here), ref(track)),
            resolve("FILE \".\\Game (Track 1).bin\" BINARY\nFILE \"tracks\\Game (Track 2).bin\" BINARY\n").tracks.map {
                it.ref
            },
        )
    }

    @Test
    fun caseDoesNotMatter() {
        val track = file("tracks/game.bin")
        assertEquals(listOf(ref(track)), resolve("FILE \"TRACKS/GAME.BIN\" BINARY\n").tracks.map { it.ref })
    }

    @Test
    fun aCaseInsensitiveFileSystemStillGivesTheNameOnDisk() {
        val track = file("Game (Track 1).bin")
        // As on a FAT card or casefolded storage, a lookup in another case finds the file under the name asked for.
        val casefolded =
            object : Storage by PathStorage() {
                override fun child(
                    dir: Ref,
                    name: String,
                ): Ref? = Ref("${dir.id}/$name").takeIf { File(dir.id).list().orEmpty().any { it.equals(name, true) } }
            }
        val resolved =
            SheetResolver(
                casefolded,
            ).resolve(Ref(dir.path), "Game.cue", "FILE \"game (track 1).bin\" BINARY\n".toByteArray())
        assertEquals(listOf(ref(track)), resolved.tracks.map { it.ref })
    }

    @Test
    fun missingParentAndEmptyNamesAreNull() {
        File(tmp.root, "other.bin").writeText("x")
        val names = listOf("missing.bin", "..\\other.bin", "  ")
        val text = names.joinToString("") { "FILE \"$it\" BINARY\n" }
        assertEquals(names.map { SheetTrack(it, null) }, resolve(text).tracks)
    }

    @Test
    fun gdiTracksResolve() {
        val tracks = listOf(file("track01.bin"), file("track 02.raw"), file("track03.bin"))
        val gdi = "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 \"track 02.raw\" 0\n3 45000 4 2352 track03.bin 0\n"
        assertEquals(tracks.map(::ref), resolve(gdi, sheet = "Game.GDI").tracks.map { it.ref })
    }

    private companion object {
        val WINDOWS_1252: Charset = Charset.forName("windows-1252")
        val SHIFT_JIS: Charset = Charset.forName("Shift_JIS")
    }
}
