package io.github.theprismsystem.romnibus.core.pack

import org.junit.After
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UrlConnectionHttpTest {
    private val server = TestServer()
    private val http = UrlConnectionHttp(timeoutMillis = 5_000)

    @After
    fun close() = server.close()

    private fun text(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ) = http.get(url, headers).use { it.status to it.body.readBytes().decodeToString() }

    @Test
    fun followsARedirect() {
        server.respond("/from", "", status = 302, headers = mapOf("Location" to "${server.url}/to"))
        server.respond("/to", "landed")
        assertEquals(200 to "landed", text("${server.url}/from"))
    }

    @Test
    fun sendsTheUserAgent() {
        server.respond("/ua", "ok", headers = mapOf("X-Custom" to "1"))
        val headers = http.get("${server.url}/ua", mapOf("Accept" to "application/json")).use { it.headers }
        val sent = server.requests.single().headers
        assertEquals(listOf("Romnibus"), sent["User-agent"])
        assertEquals(listOf("application/json"), sent["Accept"])
        assertEquals(listOf("1"), headers["x-custom"])
    }

    @Test
    fun reportsAnErrorStatusWithItsBody() {
        server.respond("/missing", "nope", status = 404)
        server.respond("/empty", "", status = 500)
        assertEquals(404 to "nope", text("${server.url}/missing"))
        assertEquals(500 to "", text("${server.url}/empty"))
    }

    @Test
    fun aMalformedUrlIsAnIOException() {
        assertFailsWith<IOException> { http.get("not a url") }
        assertFailsWith<IOException> { http.get("") }
    }

    @Test
    fun refusesANonHttpUrl() {
        assertFailsWith<IOException> { http.get("file:///etc/hostname") }
    }
}
