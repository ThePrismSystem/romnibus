package io.github.theprismsystem.romnibus.core.library

import io.github.theprismsystem.romnibus.core.storage.PathStorage
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.storage.Storage
import io.github.theprismsystem.romnibus.core.storage.StorageException
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LibraryWalkerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val storage = PathStorage()
    private val root by lazy { Ref(tmp.root.path) }

    private fun file(
        path: String,
        text: String = "rom",
    ) = File(tmp.root, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    private fun dir(path: String) = File(tmp.root, path).apply { mkdirs() }

    private fun walk(
        folder: String,
        storage: Storage = this.storage,
    ): FolderWalk {
        val walker = LibraryWalker(storage)
        return walker.walk(walker.platformFolders(root).folders.single { it.name == folder })
    }

    private fun paths(walk: FolderWalk) = walk.candidates.map { it.relPath }

    @Test
    fun findsPlatformFoldersByEsdeAndRommNamesInAnyCase() {
        for (name in listOf("SNES", "gc", "ngc", "lynx")) dir(name)
        val folders = LibraryWalker(storage).platformFolders(root).folders
        assertEquals(
            listOf("SNES" to "snes", "gc" to "gc", "lynx" to "atarilynx", "ngc" to "gc"),
            folders.map { it.name to it.platform.folder },
        )
        assertEquals(Ref(File(tmp.root, "SNES").path), folders.first().ref)
    }

    @Test
    fun appsAndUnknownFoldersAreLeftOut() {
        for (name in listOf("androidapps", "notes", "snes", "media")) dir(name)
        file("readme.txt")
        val listing = LibraryWalker(storage).platformFolders(root)
        assertEquals(listOf("snes"), listing.folders.map { it.name })
        assertEquals(listOf("notes"), listing.unknown)
    }

    @Test
    fun walksOnlyTheFolderExtensionsNested() {
        file("snes/a.sfc", "abc")
        file("snes/USA/b.SMC")
        file("snes/readme.txt")
        file("snes/a.png")
        val walk = walk("snes")
        assertEquals(listOf("USA/b.SMC", "a.sfc"), paths(walk))
        assertTrue(walk.complete)
        val a = walk.candidates.last()
        assertEquals(Ref(File(tmp.root, "snes/a.sfc").path), a.ref)
        assertEquals(3, a.size)
        assertEquals(File(tmp.root, "snes/a.sfc").lastModified(), a.modified)
        assertFalse(a.isDirectory)
    }

    @Test
    fun systeminfoAddsExtensions() {
        file("snes/systeminfo.txt", "Supported file extensions:\n.sfc .XYZ\n\nLaunch command:\nx\n")
        file("snes/c.xyz")
        assertEquals(listOf("c.xyz"), paths(walk("snes")))
    }

    @Test
    fun skippedFoldersAndFilesAreNotWalked() {
        for (path in listOf("media/x.sfc", "saves/x.sfc", ".hidden/x.sfc", "ok/x.sfc", "ok/.x.sfc")) file("snes/$path")
        assertEquals(listOf("ok/x.sfc"), paths(walk("snes")))
    }

    @Test
    fun noloadSkipsItsFolder() {
        file("snes/hacks/NoLoad.txt")
        file("snes/hacks/h.sfc")
        file("snes/a.sfc")
        assertEquals(listOf("a.sfc"), paths(walk("snes")))
    }

    @Test
    fun noloadInThePlatformFolderGivesAnEmptyCompleteWalk() {
        file("gba/noload.txt")
        file("gba/a.gba")
        val walk = walk("gba")
        assertEquals(emptyList(), walk.candidates)
        assertTrue(walk.complete)
    }

    @Test
    fun aFolderNamedLikeAGameIsACandidateAndIsWalked() {
        file("psx/Final Fantasy VII.m3u/Final Fantasy VII.m3u")
        file("psx/Final Fantasy VII.m3u/Disc 1.chd")
        file("psx/Final Fantasy VII.m3u/Disc 2.chd")
        file("ps3/Game (USA).ps3/PS3_GAME/x.sfo")
        val psx = walk("psx").candidates
        assertEquals(
            listOf(
                "Final Fantasy VII.m3u",
                "Final Fantasy VII.m3u/Disc 1.chd",
                "Final Fantasy VII.m3u/Disc 2.chd",
                "Final Fantasy VII.m3u/Final Fantasy VII.m3u",
            ),
            psx.map { it.relPath },
        )
        assertEquals(listOf(true, false, false, false), psx.map { it.isDirectory })
        assertEquals(listOf("Game (USA).ps3"), paths(walk("ps3")))
    }

    @Test
    fun anUnreadableSubfolderMakesTheWalkIncomplete() {
        file("snes/a.sfc")
        file("snes/broken/b.sfc")
        file("snes/z/c.sfc")
        val walk = walk("snes", Failing(storage, listing = "snes/broken"))
        assertEquals(listOf("a.sfc", "z/c.sfc"), paths(walk))
        assertFalse(walk.complete)
        assertEquals(listOf("broken: denied"), walk.errors)
    }

    @Test
    fun anUnreadablePlatformFolderGivesNothing() {
        file("snes/a.sfc")
        val walk = walk("snes", Failing(storage, listing = "snes"))
        assertEquals(emptyList(), walk.candidates)
        assertEquals(listOf(".: denied"), walk.errors)
    }

    @Test
    fun anUnreadableSysteminfoMakesTheWalkIncomplete() {
        file("snes/systeminfo.txt", "Supported file extensions:\n.xyz\n")
        file("snes/a.sfc")
        val walk = walk("snes", Failing(storage, reading = "snes/systeminfo.txt"))
        assertEquals(listOf("a.sfc"), paths(walk))
        assertEquals(listOf("systeminfo.txt: denied"), walk.errors)
    }

    @Test
    fun pathStorageGivesFileKeys() {
        val dir = Ref(dir("keys").path)
        val a = storage.create(dir, "a.sfc")
        val b = storage.create(dir, "b.sfc")
        val key = assertNotNull(storage.stat(a)?.fileKey)
        val renamed = storage.rename(dir, "a.sfc", "c.sfc")
        assertEquals(key, storage.stat(renamed)?.fileKey)
        assertEquals(key, storage.list(dir).single { it.name == "c.sfc" }.fileKey)
        assertNotEquals(key, storage.stat(b)?.fileKey)
    }

    /** Fails listing the directory, or reading the file, at a path ending in the one given. */
    private class Failing(
        private val inner: Storage,
        private val listing: String? = null,
        private val reading: String? = null,
    ) : Storage by inner {
        override fun list(dir: Ref) =
            if (listing != null &&
                dir.id.endsWith("/$listing")
            ) {
                throw denied()
            } else {
                inner.list(dir)
            }

        override fun openRead(ref: Ref): InputStream =
            if (reading != null && ref.id.endsWith("/$reading")) throw denied() else inner.openRead(ref)

        private fun denied() = StorageException("denied")
    }
}
