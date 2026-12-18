package io.github.theprismsystem.romnibus.core.pack

import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.jobs.DownloadStep
import io.github.theprismsystem.romnibus.core.jobs.ImportDatStep
import io.github.theprismsystem.romnibus.core.jobs.InstallCurationStep
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DataPackInstallerTest {
    private val packs = Ref("/packs")
    private val a = PackedDat(datText("A", 1), "A", 1).file
    private val b = PackedDat(datText("B", 2), "B", 2).file
    private val release =
        PackRelease(
            "data-2026.12.21",
            DataPackManifest(DataPacks.FORMAT, "2026.12.21", emptyList(), listOf(a, b)),
            mapOf(a.asset to "https://x/a", b.asset to "https://x/b", "manifest.json" to "https://x/m"),
        )

    @Test
    fun eachFileIsADownloadThenAnImport() {
        val name = "${a.contentSha256}.dat.xz"
        val steps = DataPackInstaller(packs).steps(release, listOf(a, b))
        assertEquals(4, steps.size)
        assertEquals(DownloadStep("https://x/a", a.size, a.sha256, packs, name), steps[0])
        assertEquals(ImportDatStep(packs, name, a.contentSha256, "A", DatSource.DATA_PACK), steps[1])
        assertEquals("B", (steps[3] as ImportDatStep).datName)
    }

    @Test
    fun curationFilesDownloadThenInstall() {
        val list = a.copy(kind = DataPacks.CLONE_LIST, asset = "a.clone-list.json.xz", name = "Nintendo - Game Boy")
        val withList = release.copy(assetUrls = release.assetUrls + (list.asset to "https://x/c"))
        val name = "${list.contentSha256}.clone_list.xz"
        assertEquals(
            listOf(
                DownloadStep("https://x/c", list.size, list.sha256, packs, name),
                InstallCurationStep(packs, name, list.contentSha256, DataPacks.CLONE_LIST, list.name),
            ),
            DataPackInstaller(packs).steps(withList, listOf(list)),
        )
    }

    @Test
    fun aMissingAssetUrlIsAnError() {
        val missing = a.copy(asset = "gone.dat.xz")
        val error = assertFailsWith<DataPackException> { DataPackInstaller(packs).steps(release, listOf(missing)) }
        assertTrue("gone.dat.xz" in error.message.orEmpty(), error.message)
    }
}
