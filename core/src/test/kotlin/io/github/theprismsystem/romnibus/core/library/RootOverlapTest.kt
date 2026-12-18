package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RootOverlapTest {
    private fun root(
        ref: String,
        id: Long = 1,
    ) = LibraryRoot(id, Ref(ref), "primary")

    private fun tree(
        id: String,
        authority: String = EXTERNAL,
    ): String {
        val encoded = id.replace(":", "%3A").replace("/", "%2F")
        return "content://$authority/tree/$encoded/document/$encoded"
    }

    @Test
    fun aPathInsideARootOverlaps() {
        val roms = root("/storage/emulated/0/Roms")
        assertEquals(roms, RootOverlap.of(Ref("/storage/emulated/0/Roms/snes"), listOf(roms)))
    }

    @Test
    fun aPathHoldingARootOverlaps() {
        val roms = root("/storage/1234-5678/Roms")
        assertEquals(roms, RootOverlap.of(Ref("/storage/1234-5678"), listOf(root("/other", 2), roms)))
    }

    @Test
    fun aSiblingWithTheSamePrefixDoesNot() {
        assertNull(RootOverlap.of(Ref("/roms2"), listOf(root("/roms"))))
        assertNull(RootOverlap.of(Ref("/roms"), listOf(root("/roms2"))))
    }

    @Test
    fun aTrailingSlashDoesNotCount() {
        val roms = root("/roms/")
        assertEquals(roms, RootOverlap.of(Ref("/roms"), listOf(roms)))
        assertEquals(roms, RootOverlap.of(Ref("/roms/snes/"), listOf(roms)))
    }

    @Test
    fun aTreeInsideATreeOverlaps() {
        val roms = root(tree("primary:Roms"))
        assertEquals(roms, RootOverlap.of(Ref(tree("primary:Roms/snes")), listOf(roms)))
        assertEquals(roms, RootOverlap.of(Ref("content://$EXTERNAL/tree/primary%3ARoms%2Fsnes"), listOf(roms)))
        assertEquals(roms, RootOverlap.of(Ref(tree("primary:")), listOf(roms)))
        assertNull(RootOverlap.of(Ref(tree("primary:Roms2")), listOf(roms)))
        assertNull(RootOverlap.of(Ref(tree("1234-5678:Roms")), listOf(roms)))
    }

    @Test
    fun anotherAuthorityDoesNot() {
        val roms = root(tree("primary:Roms"))
        assertNull(RootOverlap.of(Ref(tree("primary:Roms/snes", "com.example.documents")), listOf(roms)))
    }

    @Test
    fun aPathAndATreeOfAnotherProviderAreNotCompared() {
        assertNull(RootOverlap.of(Ref("content://com.example.documents/tree/primary%3ARoms"), listOf(root("/"))))
        val shared = root(tree("primary:"))
        assertEquals(shared, RootOverlap.of(Ref("/storage/emulated/0/Roms"), listOf(shared)))
    }

    @Test
    fun aFolderHoldsWhatIsInsideIt() {
        assertEquals(true, RootOverlap.holds(Ref("/roms"), Ref("/roms/snes")))
        assertEquals(false, RootOverlap.holds(Ref("/roms/snes"), Ref("/roms")))
        assertEquals(false, RootOverlap.holds(Ref("/roms"), Ref("/roms2")))
        assertEquals(true, RootOverlap.holds(Ref(tree("primary:")), Ref(tree("primary:Roms"))))
        assertEquals(true, RootOverlap.holds(Ref(tree("primary:")), Ref("/storage/emulated/0")))
    }

    @Test
    fun aRootShowsItsPathOnItsVolume() {
        assertEquals("/Roms/snes", RootOverlap.path(Ref(tree("primary:Roms/snes"))))
        assertEquals("/", RootOverlap.path(Ref(tree("primary:"))))
        assertEquals("/Roms+Hacks", RootOverlap.path(Ref("content://$EXTERNAL/tree/primary%3ARoms%2BHacks")))
        assertEquals("/storage/emulated/0/Roms", RootOverlap.path(Ref("/storage/emulated/0/Roms/")))
    }

    private companion object {
        const val EXTERNAL = "com.android.externalstorage.documents"
    }

    @Test
    fun aPickedFolderOnSharedStorageMeetsItsPath() {
        val picked = Ref("content://com.android.externalstorage.documents/tree/primary%3ARoms")
        assertTrue(RootOverlap.same(picked, Ref("/storage/emulated/0/Roms/")))
        assertTrue(RootOverlap.holds(picked, Ref("/storage/emulated/0/Roms/snes")))
        val card = Ref("content://com.android.externalstorage.documents/tree/1234-ABCD%3A")
        assertTrue(RootOverlap.holds(card, Ref("/storage/1234-ABCD/Roms")))
        assertFalse(RootOverlap.holds(card, Ref("/storage/emulated/0/Roms")))
        val other = Ref("content://com.example.documents/tree/primary%3ARoms")
        assertFalse(RootOverlap.same(other, Ref("/storage/emulated/0/Roms")))
        assertEquals("/Roms", RootOverlap.path(picked))
        assertFalse(RootOverlap.same(Ref("content://com.android.externalstorage.documents/tree/Roms"), Ref("/Roms")))
        assertFalse(
            RootOverlap.holds(
                Ref("content://com.example.documents/tree/a%3A"),
                Ref("content://com.example.documents/tree/b%3ARoms"),
            ),
        )
    }
}
