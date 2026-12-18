package io.github.theprismsystem.romnibus.core.pack

import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.jobs.DownloadStep
import io.github.theprismsystem.romnibus.core.jobs.ImportDatStep
import io.github.theprismsystem.romnibus.core.jobs.InstallCurationStep
import io.github.theprismsystem.romnibus.core.jobs.StepSpec
import io.github.theprismsystem.romnibus.core.storage.Ref

/** Plans a data pack install as job steps, downloading into [packsDir]. */
class DataPackInstaller(
    private val packsDir: Ref,
) {
    /**
     * A download and then an import for each of [files]: a DAT import, or an install for a Retool file. The download is
     * named by the file's content SHA-256, so a retry finds it and two packs never share a name.
     */
    fun steps(
        release: PackRelease,
        files: List<PackFile>,
    ): List<StepSpec> =
        files.flatMap { file ->
            val url =
                release.assetUrls[file.asset]
                    ?: throw DataPackException("Data pack ${release.tag} has no ${file.asset}")
            if (file.kind == DataPacks.DAT) {
                val name = "${file.contentSha256}.dat.xz"
                listOf(
                    DownloadStep(url, file.size, file.sha256, packsDir, name),
                    ImportDatStep(packsDir, name, file.contentSha256, file.name, DatSource.DATA_PACK),
                )
            } else {
                val name = "${file.contentSha256}.${file.kind}.xz"
                listOf(
                    DownloadStep(url, file.size, file.sha256, packsDir, name),
                    InstallCurationStep(packsDir, name, file.contentSha256, file.kind, file.name),
                )
            }
        }
}
