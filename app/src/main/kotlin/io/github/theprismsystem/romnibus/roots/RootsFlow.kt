@file:DeviceOnly

package io.github.theprismsystem.romnibus.roots

import android.net.Uri
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.LibraryScans
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.library.RootOverlap
import io.github.theprismsystem.romnibus.core.library.RootOverlapException
import io.github.theprismsystem.romnibus.core.storage.Ref
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.shell.Overlay
import io.github.theprismsystem.romnibus.shell.moved
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the roots screen needs an activity to open. */
@DeviceOnly
enum class RootRequest { PICK, SETTINGS }

/**
 * The library folders screen. It reads and changes the roots off the main thread and shows each page through the
 * shell, which hands it the keys from either screen.
 */
@DeviceOnly
class RootsFlow(
    private val app: RomnibusApp,
    private val scope: CoroutineScope,
) {
    private val asks = MutableSharedFlow<RootRequest>(extraBufferCapacity = 1)

    /** What an activity should open for the screen: the folder picker or the all-files settings page. */
    val requests: SharedFlow<RootRequest> = asks.asSharedFlow()

    private val page: RootsPage? get() = (app.shell.overlay.value as? Overlay.Roots)?.page

    /** Opens the roots list, saying [note], and focused on [focus] when that line is there. */
    fun open(
        note: RootNote? = null,
        focus: RootLine? = null,
    ) {
        scope.launch(Dispatchers.Main) {
            val roots =
                withContext(Dispatchers.IO) { RootsPage.Roots(app.library.roots.all(), app.rootAccess.access(), note) }
            app.shell.show(Overlay.Roots(roots, focus?.let(roots::indexOf) ?: 0))
        }
    }

    /** Gives a pressed [button] to the roots screen at [open]. Y adds the folder the browser is in. */
    fun key(
        open: Overlay.Roots,
        button: PadButton,
    ) {
        val page = open.page
        when (button) {
            PadButton.UP, PadButton.DOWN ->
                app.shell.show(open.copy(focus = moved(open.focus, button, page.lines.size)))
            PadButton.A -> page.lines.getOrNull(open.focus)?.let(::choose)
            PadButton.B -> back(page)
            PadButton.Y -> (page as? RootsPage.Browse)?.at?.let { at -> add { Ref(at.path) } }
            else -> Unit
        }
    }

    /** Acts on [line] of the page that's open. */
    fun choose(line: RootLine) {
        val page = page ?: return
        when (line) {
            RootLine.AllFiles -> asks.tryEmit(RootRequest.SETTINGS)
            RootLine.Pick -> asks.tryEmit(RootRequest.PICK)
            RootLine.Browse -> browse()
            is RootLine.Root ->
                (page as? RootsPage.Roots)?.let { app.shell.show(Overlay.Roots(RootsPage.Remove(line.root, it))) }
            RootLine.Scan -> {
                scope.launch(Dispatchers.Main) { LibraryScans(app).scan() }
                open(RootNote.Scanning, RootLine.DataPack)
            }
            RootLine.DataPack -> app.shell.checkPack()
            is RootLine.Open -> (page as? RootsPage.Browse)?.let { show(it.from, it.volumes, it.trail + line.folder) }
            RootLine.Remove -> (page as? RootsPage.Remove)?.let(::remove)
            RootLine.Keep -> back(page)
        }
    }

    /** Opens the folder browser at [volumes], the storage volumes unless a caller gives its own. */
    fun browse(volumes: List<Folder> = app.rootAccess.volumes()) {
        scope.launch(Dispatchers.Main) {
            val from = withContext(Dispatchers.IO) { RootsPage.Roots(app.library.roots.all(), app.rootAccess.access()) }
            show(from, volumes, emptyList())
        }
    }

    /** Goes back a step: up a folder, out of the browser or the question, or off the screen. */
    fun back(page: RootsPage) {
        when (page) {
            is RootsPage.Roots -> app.shell.close()
            is RootsPage.Browse ->
                if (page.trail.isEmpty()) {
                    app.shell.show(Overlay.Roots(page.from, page.from.indexOf(RootLine.Browse)))
                } else {
                    show(page.from, page.volumes, page.trail.dropLast(1), leaving = page.trail.last())
                }
            is RootsPage.Remove -> app.shell.show(Overlay.Roots(page.from, page.from.indexOf(RootLine.Root(page.root))))
        }
    }

    /** Adds the folder the picker gave as a root, keeping access to it. */
    fun addTree(tree: Uri) = add { app.rootAccess.keep(tree) }

    /** Catches up when the user comes back from Android's settings: with all-files access now, it opens the browser. */
    fun returned() {
        val roots = page as? RootsPage.Roots
        if (roots != null && !roots.access.allFiles && app.rootAccess.access().allFiles) browse()
    }

    // Lists the last folder of [trail], or the volumes at the top, focused on the folder just left.
    private fun show(
        from: RootsPage.Roots,
        volumes: List<Folder>,
        trail: List<Folder>,
        leaving: Folder? = null,
    ) {
        scope.launch(Dispatchers.Main) {
            val folders = trail.lastOrNull()?.let { withContext(Dispatchers.IO) { app.rootAccess.folders(it.path) } }
            val page = RootsPage.Browse(volumes, trail, folders ?: volumes, from)
            app.shell.show(Overlay.Roots(page, page.folders.indexOf(leaving).coerceAtLeast(0)))
        }
    }

    // Adds the root [ref] gives and shows the roots with what happened, focused on the scan once one is added.
    private fun add(ref: () -> Ref) {
        scope.launch(Dispatchers.Main) {
            val note =
                withContext(Dispatchers.IO) {
                    try {
                        val target = ref()
                        try {
                            RootNote.Added(RootOverlap.path(LibraryScans(app).addRoot(target).ref))
                        } catch (e: RootOverlapException) {
                            RootNote.Overlaps(
                                RootOverlap.path(e.existing.ref),
                                RootOverlap.holds(e.existing.ref, target),
                            )
                        }
                    } catch (_: SecurityException) {
                        RootNote.NotKept
                    }
                }
            open(note, RootLine.Scan.takeIf { note is RootNote.Added })
        }
    }

    private fun remove(page: RootsPage.Remove) {
        scope.launch(Dispatchers.Main) {
            withContext(Dispatchers.IO) {
                app.library.roots.remove(page.root.id)
                app.rootAccess.release(page.root.ref)
            }
            // The folder's games leave the table at once, not when a scan next ends.
            app.libraryView.refresh()
            open(RootNote.Removed(RootOverlap.path(page.root.ref)))
        }
    }
}
