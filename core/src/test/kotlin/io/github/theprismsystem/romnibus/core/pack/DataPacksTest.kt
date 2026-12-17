package io.github.theprismsystem.romnibus.core.pack

import io.github.theprismsystem.romnibus.core.dat.DatInfo
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.platform.ArcadeDatId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DataPacksTest {
    private fun file(
        name: String,
        contentSha256: String = "c".repeat(64),
        kind: String = DataPacks.DAT,
    ) = PackFile(
        kind = kind,
        asset = name.lowercase().replace(Regex("[^a-z0-9]+"), "-") + ".dat.xz",
        name = name,
        version = "2026.11.14",
        source = "libretro-database",
        path = "metadat/no-intro/$name.dat",
        size = 1_000,
        sha256 = "a".repeat(64),
        contentSha256 = contentSha256,
        games = 10,
    )

    private val libretro =
        PackSource("libretro-database", "https://github.com/libretro/libretro-database", "f".repeat(40), "CC-BY-SA-4.0")

    private fun manifest(vararg files: PackFile) =
        DataPackManifest(DataPacks.FORMAT, "2026.12.21", listOf(libretro), files.toList())

    private fun installed(
        name: String,
        sha256: String,
        source: DatSource = DatSource.DATA_PACK,
    ) = DatInfo(name, "1", source, 0, 10, sha256)

    @Test
    fun aManifestRoundTrips() {
        val m = manifest(file(SNES), file(PSX).copy(version = null))
        assertEquals(m, DataPacks.parse(DataPacks.encode(m)))
    }

    @Test
    fun unknownKeysAreIgnored() {
        val text =
            DataPacks
                .encode(manifest(file(SNES)))
                .replaceFirst("{", """{"signed_by": "later",""")
                .replace(""""games": 10""", """"games": 10, "platforms": ["snes"]""")
        assertEquals(manifest(file(SNES)), DataPacks.parse(text))
    }

    @Test
    fun aNewerFormatIsRefused() {
        val error =
            assertFailsWith<UnsupportedPackFormatException> {
                DataPacks.parse("""{"format": 2, "version": "x", "layout": "something new"}""")
            }
        assertEquals(2, error.format)
    }

    @Test
    fun malformedJsonIsADataPackException() {
        assertFailsWith<DataPackException> { DataPacks.parse("""{"format": 1, "version": """) }
        assertFailsWith<DataPackException> { DataPacks.parse("""{"format": 1}""") }
        assertFailsWith<DataPackException> { DataPacks.parse("""{"version": "2026.12.21"}""") }
        assertFailsWith<DataPackException> { DataPacks.parse("""{"format": "one"}""") }
    }

    @Test
    fun onlyWantedFilesArePending() {
        val pending = DataPacks.pending(manifest(file(SNES), file(PSX)), emptyList(), listOf("snes"))
        assertEquals(listOf(SNES), pending.map { it.name })
    }

    @Test
    fun arcadeFoldersWantTheirArcadeDats() {
        val fbneo = file(ArcadeDatId.FBNEO_ARCADE.datName)
        assertEquals(listOf(fbneo), DataPacks.pending(manifest(fbneo, file(SNES)), emptyList(), listOf("fbneo")))
    }

    @Test
    fun anInstalledFileIsNotPending() {
        val pending = DataPacks.pending(manifest(file(SNES)), listOf(installed(SNES, "c".repeat(64))), listOf("snes"))
        assertTrue(pending.isEmpty())
    }

    @Test
    fun aChangedFileIsPending() {
        val pending = DataPacks.pending(manifest(file(SNES)), listOf(installed(SNES, "d".repeat(64))), listOf("snes"))
        assertEquals(listOf(SNES), pending.map { it.name })
    }

    @Test
    fun aDatTheUserImportedIsNotPending() {
        val user = installed(SNES, "d".repeat(64), DatSource.IMPORTED)
        assertTrue(DataPacks.pending(manifest(file(SNES)), listOf(user), listOf("snes")).isEmpty())
    }

    @Test
    fun aRemovedImportedDatIsPendingAgain() {
        assertEquals(listOf(SNES), DataPacks.pending(manifest(file(SNES)), emptyList(), listOf("snes")).map { it.name })
    }

    @Test
    fun anOfficialDatUnderItsOwnNameKeepsThePackDatOut() {
        val official = installed("NEC - PC Engine - TurboGrafx-16", "d".repeat(64), DatSource.IMPORTED)
        val pending =
            DataPacks.pending(
                manifest(file("NEC - PC Engine - TurboGrafx 16")),
                listOf(official),
                listOf("pcengine"),
            )
        assertTrue(pending.isEmpty())
    }

    @Test
    fun otherKindsAreSkipped() {
        val cloneList = file(SNES, kind = "clone_list")
        assertTrue(DataPacks.pending(manifest(cloneList), emptyList(), listOf("snes")).isEmpty())
    }

    private fun release(vararg files: PackFile) = PackRelease("data-2026.12.21", manifest(*files), emptyMap())

    @Test
    fun noReleaseIsUpToDate() {
        assertEquals(PackCheck.UpToDate, DataPacks.check(null, emptyList(), listOf("snes")))
    }

    @Test
    fun aReleaseWithNothingPendingIsUpToDate() {
        assertEquals(PackCheck.UpToDate, DataPacks.check(release(file(SNES)), emptyList(), listOf("psx")))
    }

    @Test
    fun aReleaseWithPendingFilesIsAvailable() {
        val release = release(file(SNES), file(PSX))
        assertEquals(
            PackCheck.Available(release, listOf(file(SNES))),
            DataPacks.check(release, emptyList(), listOf("snes")),
        )
    }

    @Test
    fun checkReadsRommAndOddlyCasedFolderNames() {
        val lynx = "Atari - Lynx"
        val release = release(file(SNES), file(lynx))
        val check = DataPacks.check(release, emptyList(), listOf("SNES", "lynx", "not-a-platform"))
        assertEquals(listOf(SNES, lynx), (check as PackCheck.Available).files.map { it.name })
    }

    @Test
    fun arcadeDatNamesAreDistinct() {
        val names = ArcadeDatId.entries.map { it.datName }
        assertEquals(names.distinct(), names)
        assertEquals("MAME", ArcadeDatId.MAME_CURRENT.datName)
    }

    private companion object {
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val PSX = "Sony - PlayStation"
    }
}
