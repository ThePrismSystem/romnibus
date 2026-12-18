package io.github.theprismsystem.romnibus.core.pack

import io.github.theprismsystem.romnibus.core.curation.CurationFileInfo
import io.github.theprismsystem.romnibus.core.dat.DatInfo
import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.platform.ArcadeDatId
import io.github.theprismsystem.romnibus.core.platform.Platforms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
        val pending = DataPacks.pending(manifest(file(SNES), file(PSX)), emptyList(), emptyList(), listOf("snes"))
        assertEquals(listOf(SNES), pending.map { it.name })
    }

    @Test
    fun arcadeFoldersWantTheirArcadeDats() {
        val fbneo = file(ArcadeDatId.FBNEO_ARCADE.datName)
        assertEquals(
            listOf(fbneo),
            DataPacks.pending(manifest(fbneo, file(SNES)), emptyList(), emptyList(), listOf("fbneo")),
        )
    }

    @Test
    fun anInstalledFileIsNotPending() {
        val pending =
            DataPacks.pending(
                manifest(file(SNES)),
                listOf(installed(SNES, "c".repeat(64))),
                emptyList(),
                listOf("snes"),
            )
        assertTrue(pending.isEmpty())
    }

    @Test
    fun aChangedFileIsPending() {
        val pending =
            DataPacks.pending(
                manifest(file(SNES)),
                listOf(installed(SNES, "d".repeat(64))),
                emptyList(),
                listOf("snes"),
            )
        assertEquals(listOf(SNES), pending.map { it.name })
    }

    @Test
    fun aDatTheUserImportedIsNotPending() {
        val user = installed(SNES, "d".repeat(64), DatSource.IMPORTED)
        assertTrue(DataPacks.pending(manifest(file(SNES)), listOf(user), emptyList(), listOf("snes")).isEmpty())
    }

    @Test
    fun aRemovedImportedDatIsPendingAgain() {
        assertEquals(
            listOf(
                SNES,
            ),
            DataPacks.pending(manifest(file(SNES)), emptyList(), emptyList(), listOf("snes")).map {
                it.name
            },
        )
    }

    @Test
    fun anOfficialDatUnderItsOwnNameKeepsThePackDatOut() {
        val official = installed("NEC - PC Engine - TurboGrafx-16", "d".repeat(64), DatSource.IMPORTED)
        val pending =
            DataPacks.pending(
                manifest(file("NEC - PC Engine - TurboGrafx 16")),
                listOf(official),
                emptyList(),
                listOf("pcengine"),
            )
        assertTrue(pending.isEmpty())
    }

    @Test
    fun unknownKindsAreSkipped() {
        val scores = file(SNES, kind = "scores")
        assertTrue(DataPacks.pending(manifest(scores), emptyList(), emptyList(), listOf("snes")).isEmpty())
    }

    private val config = file("internal-config", kind = DataPacks.RETOOL_CONFIG)
    private val license = file("retool-clonelists-metadata", kind = DataPacks.LICENSE)

    @Test
    fun theConfigLicenseAndTheLibraryListsArePending() {
        val snesList = file(SNES, kind = DataPacks.CLONE_LIST)
        val snesMetadata = file(SNES, kind = DataPacks.RETOOL_METADATA)
        val psxList = file(PSX, kind = DataPacks.CLONE_LIST)
        val all = manifest(file(SNES), snesList, snesMetadata, psxList, config, license)
        val pending = DataPacks.pending(all, emptyList(), emptyList(), listOf("snes"))
        assertEquals(listOf(file(SNES), snesList, snesMetadata, config, license), pending)
    }

    @Test
    fun anInstalledFileIsNotPendingAgain() {
        val snesList = file(SNES, kind = DataPacks.CLONE_LIST)
        val installed =
            listOf(
                CurationFileInfo(DataPacks.CLONE_LIST, SNES, snesList.contentSha256),
                CurationFileInfo(DataPacks.RETOOL_CONFIG, "internal-config", "d".repeat(64)),
                CurationFileInfo(DataPacks.LICENSE, "retool-clonelists-metadata", license.contentSha256),
            )
        val pending = DataPacks.pending(manifest(snesList, config, license), emptyList(), installed, listOf("snes"))
        assertEquals(listOf(config), pending)
    }

    @Test
    fun aPlatformWithoutARetoolNameWantsNoList() {
        val list = file("Sinclair - ZX Spectrum", kind = DataPacks.CLONE_LIST)
        val pending = DataPacks.pending(manifest(list, config), emptyList(), emptyList(), listOf("zxspectrum"))
        assertEquals(listOf(config), pending)
    }

    @Test
    fun aLicenseAloneIsNotAnUpdate() {
        val configInstalled = listOf(CurationFileInfo(DataPacks.RETOOL_CONFIG, "internal-config", config.contentSha256))
        assertEquals(
            PackCheck.UpToDate,
            DataPacks.check(release(config, license), emptyList(), configInstalled, listOf("snes")),
        )
        val withConfig = DataPacks.check(release(config, license), emptyList(), emptyList(), listOf("snes"))
        assertEquals(listOf(config, license), assertIs<PackCheck.Available>(withConfig).files)
    }

    @Test
    fun theCheckNamesEachPlatformOnce() {
        val atariList = file("Atari - Atari 2600", kind = DataPacks.CLONE_LIST)
        val atariMetadata = file("Atari - Atari 2600", kind = DataPacks.RETOOL_METADATA)
        val snesList = file(SNES, kind = DataPacks.CLONE_LIST)
        val release = release(file("Atari - 2600"), atariList, atariMetadata, snesList, config, license)
        val check = DataPacks.check(release, emptyList(), emptyList(), listOf("atari2600", "snes"))
        val names = listOf("atari2600", "snes").map { Platforms.all.getValue(it).name }
        assertEquals(names, assertIs<PackCheck.Available>(check).platforms)
        assertTrue(check.editionRules)
        val configInstalled = listOf(CurationFileInfo(DataPacks.RETOOL_CONFIG, "internal-config", config.contentSha256))
        val withoutConfig = DataPacks.check(release, emptyList(), configInstalled, listOf("snes"))
        assertFalse(assertIs<PackCheck.Available>(withoutConfig).editionRules)
    }

    private fun release(vararg files: PackFile) = PackRelease("data-2026.12.21", manifest(*files), emptyMap())

    @Test
    fun noReleaseIsUpToDate() {
        assertEquals(PackCheck.UpToDate, DataPacks.check(null, emptyList(), emptyList(), listOf("snes")))
    }

    @Test
    fun aReleaseWithNothingPendingIsUpToDate() {
        assertEquals(PackCheck.UpToDate, DataPacks.check(release(file(SNES)), emptyList(), emptyList(), listOf("psx")))
    }

    @Test
    fun aReleaseWithPendingFilesIsAvailable() {
        val release = release(file(SNES), file(PSX))
        assertEquals(
            PackCheck.Available(release, listOf(file(SNES)), listOf(Platforms.all.getValue("snes").name), false),
            DataPacks.check(release, emptyList(), emptyList(), listOf("snes")),
        )
    }

    @Test
    fun checkReadsRommAndOddlyCasedFolderNames() {
        val lynx = "Atari - Lynx"
        val release = release(file(SNES), file(lynx))
        val check = DataPacks.check(release, emptyList(), emptyList(), listOf("SNES", "lynx", "not-a-platform"))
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
