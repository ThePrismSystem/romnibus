package io.github.theprismsystem.romnibus.core.pack

import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

/** HTTP GET, so tests and a desktop build can bring their own. */
interface Http {
    /** Returns the response whatever its status; throws [IOException] only when there's no response. */
    fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse
}

/** A response. Header names in [headers] are lowercase. Closing it closes [body]. */
class HttpResponse(
    val status: Int,
    val headers: Map<String, List<String>>,
    val body: InputStream,
) : Closeable {
    fun header(name: String): String? = headers[name.lowercase()]?.firstOrNull()

    override fun close() = body.close()
}

/** [Http] over [HttpURLConnection]. It follows redirects and sends a generic `User-Agent: Romnibus`. */
class UrlConnectionHttp(
    private val timeoutMillis: Int = 30_000,
) : Http {
    override fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse {
        val connection =
            urlOf(url).openConnection() as? HttpURLConnection ?: throw IOException("$url isn't an HTTP URL")
        connection.connectTimeout = timeoutMillis
        connection.readTimeout = timeoutMillis
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", USER_AGENT)
        headers.forEach(connection::setRequestProperty)
        val status = connection.responseCode
        val body = if (status < HttpURLConnection.HTTP_BAD_REQUEST) connection.inputStream else connection.errorStream
        val names =
            connection.headerFields.entries.mapNotNull { (name, values) ->
                name?.let { it.lowercase() to values }
            }
        return HttpResponse(status, names.toMap(), body ?: ByteArrayInputStream(ByteArray(0)))
    }

    // URLs come from the network, so one that doesn't parse is an IOException like any other bad answer.
    private fun urlOf(url: String): URL =
        try {
            URI(url).toURL()
        } catch (e: URISyntaxException) {
            throw malformed(url, e)
        } catch (e: IllegalArgumentException) {
            throw malformed(url, e)
        }

    private fun malformed(
        url: String,
        cause: Exception,
    ) = MalformedURLException("\"$url\" isn't a URL").apply { initCause(cause) }

    private companion object {
        const val USER_AGENT = "Romnibus"
    }
}
