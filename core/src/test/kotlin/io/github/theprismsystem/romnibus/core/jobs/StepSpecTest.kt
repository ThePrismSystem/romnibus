package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.dat.DatSource
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StepSpecTest {
    @Test
    fun eachSpecRoundTrips() {
        val specs =
            listOf(
                CopyStep(Ref("/s"), "a.bin", 3, "abc", Ref("/t"), "b.bin"),
                RenameStep(Ref("/r"), "a", "b"),
                MoveStep(Ref("/f"), "a.bin", Ref("/t")),
                DeleteStep(Ref("/d"), "a.bin", 3, "abc"),
                DeleteStep(Ref("/d"), "a.bin", 3, "abc", FileCheck(Ref("/t"), "a.bin", 3, "abc")),
            )

        specs.forEach { assertEquals(it, StepSpecs.decode(StepSpecs.encode(it))) }
    }

    @Test
    fun packStepsRoundTripUnderTheirOps() {
        val download = DownloadStep("https://x/a.dat.xz", 3, "ab", Ref("/p"), "cd.dat.xz")
        val import = ImportDatStep(Ref("/p"), "cd.dat.xz", "cd", "Name", DatSource.DATA_PACK)
        assertTrue(StepSpecs.encode(download).startsWith("""{"op":"download","""))
        assertTrue(StepSpecs.encode(import).startsWith("""{"op":"import_dat","""))
        val install = InstallCurationStep(Ref("/p"), "cd.clone_list.xz", "cd", "clone_list", "Name")
        assertTrue(StepSpecs.encode(install).startsWith("""{"op":"install_curation","""))
        listOf(download, import, install).forEach { assertEquals(it, StepSpecs.decode(StepSpecs.encode(it))) }
    }

    @Test
    fun scanStepsEncodeToTheirPinnedJson() {
        val scan = ScanFolderStep(1, 2, Ref("/r"), "snes")
        assertEquals(
            """{"op":"scan_folder","scanId":1,"rootId":2,"root":"/r","folder":"snes"}""",
            StepSpecs.encode(scan),
        )
        assertEquals("""{"op":"identify_library","scanId":1}""", StepSpecs.encode(IdentifyStep(1)))
        listOf(scan, IdentifyStep(1)).forEach { assertEquals(it, StepSpecs.decode(StepSpecs.encode(it))) }
    }

    @Test
    fun renameDecodesFromItsPinnedJson() =
        assertEquals(
            RenameStep(Ref("/r"), "a", "b"),
            StepSpecs.decode("""{"op":"rename","dir":"/r","from":"a","to":"b"}"""),
        )

    @Test
    fun copyEncodesToItsPinnedJson() =
        assertEquals(
            """{"op":"copy","sourceDir":"/s","sourceName":"a.bin","size":3,""" +
                """"sha1":"abc","targetDir":"/t","targetName":"b.bin"}""",
            StepSpecs.encode(CopyStep(Ref("/s"), "a.bin", 3, "abc", Ref("/t"), "b.bin")),
        )
}
