package io.github.theprismsystem.romnibus.jobs

import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.theprismsystem.romnibus.MainActivity
import io.github.theprismsystem.romnibus.RomnibusApp
import io.github.theprismsystem.romnibus.core.jobs.BatchId
import io.github.theprismsystem.romnibus.core.jobs.CopyStep
import io.github.theprismsystem.romnibus.core.jobs.DeleteStep
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.jobs.StepContext
import io.github.theprismsystem.romnibus.core.jobs.tempName
import io.github.theprismsystem.romnibus.core.storage.Hashing
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(AndroidJUnit4::class)
class JobServiceTest {
    private val app = ApplicationProvider.getApplicationContext<RomnibusApp>()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var root: File

    // The activity is in front first, so starting the service counts as a foreground start.
    @Before
    fun setUp() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        root = File(app.filesDir, "jobservicetest-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        scenario.close()
        root.deleteRecursively()
    }

    private fun dir(name: String) = Ref(File(root, name).apply { mkdirs() }.path)

    private fun bytes(size: Int) = ByteArray(size) { (it % 251).toByte() }

    /** Plans moving a.bin from src/ to dst/ as a copy and a delete. */
    private fun planMove(content: ByteArray): Triple<JobId, Ref, Ref> {
        val src = dir("src")
        val dst = dir("dst")
        File(src.id, "a.bin").writeBytes(content)
        val size = content.size.toLong()
        val sha1 = Hashing.sha1(content.inputStream())
        val steps = listOf(CopyStep(src, "a.bin", size, sha1, dst, "a.bin"), DeleteStep(src, "a.bin", size, sha1))
        return Triple(app.engine.enqueue("move", BatchId.random(), steps), src, dst)
    }

    private fun startService() = ContextCompat.startForegroundService(app, Intent(app, JobService::class.java))

    private fun awaitState(
        id: JobId,
        state: JobState,
    ) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (app.journal.job(id)?.state != state) {
            check(SystemClock.uptimeMillis() < deadline) { "the job is ${app.journal.job(id)?.state}, not $state" }
            SystemClock.sleep(POLL_MILLIS)
        }
    }

    @Test
    fun runsAQueuedCopyJob() {
        val content = bytes(100_000)
        val (id, src, dst) = planMove(content)

        startService()
        awaitState(id, JobState.DONE)

        assertContentEquals(content, File(dst.id, "a.bin").readBytes())
        assertFalse(File(src.id, "a.bin").exists())
    }

    @Test
    fun reconcilesAnInterruptedStepOnStart() {
        val content = bytes(100_000)
        val (id, src, dst) = planMove(content)
        // As a kill would leave it: the copy started and wrote part of its temp file.
        app.journal.moveJob(id, setOf(JobState.QUEUED), JobState.RUNNING)
        app.journal.startStep(id, 0)
        File(dst.id, tempName(StepContext(id, 0))).writeBytes(bytes(100))

        startService()
        awaitState(id, JobState.DONE)

        assertEquals(listOf("a.bin"), File(dst.id).list()?.toList())
        assertContentEquals(content, File(dst.id, "a.bin").readBytes())
        assertFalse(File(src.id, "a.bin").exists())
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val POLL_MILLIS = 50L
    }
}
