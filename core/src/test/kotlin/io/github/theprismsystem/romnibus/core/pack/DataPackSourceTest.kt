package io.github.theprismsystem.romnibus.core.pack

import org.junit.After
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataPackSourceTest {
    private val server = TestServer()
    private val source by lazy { DataPackSource(UrlConnectionHttp(timeoutMillis = 5_000), server.url, REPO) }

    private val snes = PackedDat(datText(SNES, 2), SNES, 2)
    private val manifest =
        DataPackManifest(
            DataPacks.FORMAT,
            "2026.12.14",
            listOf(
                PackSource(
                    "libretro-database",
                    "https://github.com/libretro/libretro-database",
                    "f".repeat(40),
                    "CC-BY-SA-4.0",
                ),
            ),
            listOf(snes.file),
        )

    @After
    fun close() = server.close()

    private fun release(
        tag: String,
        vararg assets: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
    ): String {
        val list =
            assets.joinToString(",") {
                """{"name": "$it", "size": 1, "browser_download_url": "${server.url}/dl/$tag/$it"}"""
            }
        return """{"tag_name": "$tag", "name": "x", "draft": $draft, "prerelease": $prerelease, "assets": [$list]}"""
    }

    private fun releases(vararg releases: String) =
        server.respond("/repos/$REPO/releases", releases.joinToString(",", "[", "]"))

    @Test
    fun findsTheNewestDataRelease() {
        releases(
            release("v0.2.0", "romnibus.apk"),
            release("data-2026.12.28", MANIFEST, draft = true),
            release("data-2026.12.27", MANIFEST, prerelease = true),
            release("data-2026.12.21", snes.file.asset),
            release("data-2026.12.14", MANIFEST, snes.file.asset),
            release("data-2026.12.07", MANIFEST),
        )
        server.respond("/dl/data-2026.12.14/$MANIFEST", DataPacks.encode(manifest))
        val latest = assertNotNull(source.latest())
        assertEquals("data-2026.12.14", latest.tag)
        assertEquals(manifest, latest.manifest)
        assertEquals("${server.url}/dl/data-2026.12.14/${snes.file.asset}", latest.assetUrls[snes.file.asset])
        assertEquals(
            "per_page=30",
            server.requests
                .first()
                .uri.query,
        )
    }

    @Test
    fun noDataReleaseGivesNull() {
        releases(release("v0.2.0", "romnibus.apk"))
        assertNull(source.latest())
    }

    @Test
    fun aRateLimitIsReported() {
        val headers = mapOf("x-ratelimit-remaining" to "0", "x-ratelimit-reset" to "1766000000")
        server.respond("/repos/$REPO/releases", """{"message": "API rate limit exceeded"}""", 403, headers)
        assertEquals(1_766_000_000L, assertFailsWith<RateLimitedException> { source.latest() }.resetEpochSeconds)
    }

    @Test
    fun tooManyRequestsIsARateLimit() {
        server.respond("/repos/$REPO/releases", "", 429)
        assertNull(assertFailsWith<RateLimitedException> { source.latest() }.resetEpochSeconds)
    }

    @Test
    fun aForbiddenAnswerWithRequestsLeftIsNotARateLimit() {
        server.respond("/repos/$REPO/releases", "", 403, mapOf("x-ratelimit-remaining" to "12"))
        val error = assertFailsWith<DataPackException> { source.latest() }
        assertFalse(error is RateLimitedException)
        assertTrue("403" in error.message.orEmpty(), error.message)
    }

    @Test
    fun aServerErrorIsReported() {
        server.respond("/repos/$REPO/releases", "", 500)
        val error = assertFailsWith<DataPackException> { source.latest() }
        assertTrue("500" in error.message.orEmpty(), error.message)
    }

    @Test
    fun aMalformedAnswerIsAnError() {
        server.respond("/repos/$REPO/releases", """{"message": "Not Found"}""")
        assertFailsWith<DataPackException> { source.latest() }
    }

    @Test
    fun aMalformedAssetUrlIsAnError() {
        val asset = """{"name": "$MANIFEST", "browser_download_url": "not a url"}"""
        val release = """{"tag_name": "data-2026.12.14", "assets": [$asset]}"""
        releases(release)
        assertFailsWith<DataPackException> { source.latest() }
    }

    @Test
    fun anUnreachableServerIsAnError() {
        val port = ServerSocket(0).use { it.localPort }
        val error =
            assertFailsWith<DataPackException> {
                DataPackSource(
                    UrlConnectionHttp(),
                    "http://127.0.0.1:$port",
                    REPO,
                ).latest()
            }
        assertIs<java.io.IOException>(error.cause)
    }

    private companion object {
        const val REPO = "owner/repo"
        const val MANIFEST = "manifest.json"
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
    }
}
