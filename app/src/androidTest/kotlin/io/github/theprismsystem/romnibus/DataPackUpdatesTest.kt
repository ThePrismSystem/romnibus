package io.github.theprismsystem.romnibus

import android.os.SystemClock
import android.provider.DocumentsContract
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.pack.DataPackManifest
import io.github.theprismsystem.romnibus.core.pack.DataPackSource
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.core.pack.PackFile
import io.github.theprismsystem.romnibus.core.pack.UrlConnectionHttp
import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.Ref
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs

@RunWith(AndroidJUnit4::class)
class DataPackUpdatesTest {
    private val app = ApplicationProvider.getApplicationContext<RomnibusApp>()
    private val server = MockWebServer()
    private var scenario: ActivityScenario<MainActivity>? = null

    // A game named for this run gives the DAT bytes no earlier run installed, so it's always pending.
    private val text =
        """clrmamepro ( name "$SNES" version "test" ) """ +
            """game ( name "Test ${UUID.randomUUID()}" rom ( name "t.sfc" size 16 crc 0000abcd ) )"""
    private val asset by lazy { xz(text.toByteArray()) }
    private val file by lazy {
        PackFile(
            kind = DataPacks.DAT,
            asset = "snes.dat.xz",
            name = SNES,
            source = "libretro-database",
            path = "metadat/no-intro/$SNES.dat",
            size = asset.size.toLong(),
            sha256 = Hashing.sha256(asset.inputStream()),
            contentSha256 = Hashing.sha256(text.byteInputStream()),
            games = 1,
        )
    }

    @Before
    fun setUp() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    when (request.url.encodedPath) {
                        "/repos/$REPO/releases" -> MockResponse.Builder().body(releases()).build()
                        "/dl/manifest.json" -> MockResponse.Builder().body(manifest()).build()
                        "/dl/snes.dat.xz" -> MockResponse.Builder().body(Buffer().write(asset)).build()
                        else -> MockResponse.Builder().code(404).build()
                    }
            }
        server.start()
    }

    @After
    fun tearDown() {
        scenario?.close()
        server.close()
        app.dats.remove(SNES)
    }

    private fun updates() =
        DataPackUpdates(app, DataPackSource(UrlConnectionHttp(), server.url("/").toString().trimEnd('/'), REPO))

    private fun releases(): String {
        val assets =
            listOf("manifest.json", "snes.dat.xz").joinToString(",") {
                """{"name": "$it", "browser_download_url": "${server.url("/dl/$it")}"}"""
            }
        return """[{"tag_name": "data-2026.12.21", "draft": false, "prerelease": false, "assets": [$assets]}]"""
    }

    private fun manifest() =
        DataPacks.encode(DataPackManifest(DataPacks.FORMAT, "2026.12.21", emptyList(), listOf(file)))

    private fun xz(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream()
            .also { out ->
                XZOutputStream(out, LZMA2Options()).use { it.write(bytes) }
            }.toByteArray()

    private fun awaitDone(id: JobId) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (app.journal.job(id)?.state != JobState.DONE) {
            val state = app.journal.job(id)?.state
            check(state != JobState.FAILED) { "the job failed: ${app.journal.steps(id).mapNotNull { it.error }}" }
            check(SystemClock.uptimeMillis() < deadline) { "the job is $state, not done" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    @Test
    fun aFolderThatCantBeReadIsLeftOutOfTheLibraryCheck() {
        // A picked folder whose grant is gone, which Android refuses to list.
        val id = "primary:NoGrant-${UUID.randomUUID()}"
        val tree = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", id)
        val lost =
            app.library.roots.add(
                Ref(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()),
                "primary",
            )
        try {
            assertIs<PackCheck>(runBlocking { updates().checkLibrary() })
        } finally {
            app.library.roots.remove(lost.id)
        }
    }

    @Test
    fun aPackInstallsOnTheDevice() {
        // The job service starts in the foreground only while the app is in front.
        scenario = ActivityScenario.launch(MainActivity::class.java)
        val check = assertIs<PackCheck.Available>(runBlocking { updates().check(listOf("snes")) })
        assertEquals(listOf(file), check.files)

        awaitDone(runBlocking { updates().install(check) })

        assertEquals(file.contentSha256, app.dats.active(SNES)?.sha256)
        assertEquals(PackCheck.UpToDate, runBlocking { updates().check(listOf("snes")) })
    }

    @Test
    fun upToDateWhenNothingIsPending() {
        assertEquals(PackCheck.UpToDate, runBlocking { updates().check(listOf("psx")) })
    }

    @Test
    fun aRommFolderNameCounts() {
        assertIs<PackCheck.Available>(runBlocking { updates().check(listOf("SNES")) })
    }

    private companion object {
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val REPO = "ThePrismSystem/romnibus"
        const val TIMEOUT_MILLIS = 30_000L
        const val POLL_MILLIS = 50L
    }
}
