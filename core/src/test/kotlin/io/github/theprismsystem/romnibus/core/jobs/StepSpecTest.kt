package io.github.theprismsystem.romnibus.core.jobs

import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlin.test.Test
import kotlin.test.assertEquals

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
