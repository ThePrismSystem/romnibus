package io.github.theprismsystem.romnibus.core.pack

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.github.theprismsystem.romnibus.core.dat.sha256Of
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList

fun xz(bytes: ByteArray): ByteArray =
    ByteArrayOutputStream().also { out -> XZOutputStream(out, LZMA2Options()).use { it.write(bytes) } }.toByteArray()

/** A clrmamepro DAT named [name] with [games] games, each with one ROM whose CRC starts at [crcBase]. */
fun datText(
    name: String,
    games: Int,
    crcBase: Int = 1,
): String =
    """clrmamepro ( name "$name" version "1" )""" +
        (0 until games).joinToString("") { i ->
            """ game ( name "$name $i" rom ( name "$i.bin" size 16 crc ${"%08x".format(crcBase + i)} ) )"""
        }

/** A packed DAT as the builder would describe it, with the xz bytes its asset holds. */
class PackedDat(
    text: String,
    name: String,
    games: Int,
) {
    val asset: ByteArray = xz(text.toByteArray())
    val file =
        PackFile(
            kind = DataPacks.DAT,
            asset = name.lowercase().replace(' ', '-') + ".dat.xz",
            name = name,
            source = "libretro-database",
            path = "metadat/no-intro/$name.dat",
            size = asset.size.toLong(),
            sha256 = sha256Of(asset),
            contentSha256 = sha256Of(text.toByteArray()),
            games = games.toLong(),
        )
}

/** Serves [files] by URL; anything else is a 404. [failAfter] cuts every body off with an IOException. */
class FakeHttp(
    private val files: Map<String, ByteArray>,
    var failAfter: Int? = null,
) : Http {
    override fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse {
        val bytes = files[url] ?: return HttpResponse(404, emptyMap(), ByteArrayInputStream(ByteArray(0)))
        val body = failAfter?.let { FailingStream(bytes, it) } ?: ByteArrayInputStream(bytes)
        return HttpResponse(200, emptyMap(), body)
    }
}

private class FailingStream(
    private val bytes: ByteArray,
    private val failAt: Int,
) : InputStream() {
    private var position = 0

    override fun read(): Int {
        if (position == failAt) throw IOException("connection reset")
        return if (position < bytes.size) bytes[position++].toInt() and 0xff else -1
    }
}

/** An HTTP server on 127.0.0.1 that records what it was sent. */
class TestServer : Closeable {
    class Request(
        val uri: URI,
        val headers: Map<String, List<String>>,
    )

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { start() }
    val url = "http://127.0.0.1:${server.address.port}"
    val requests: MutableList<Request> = CopyOnWriteArrayList()

    fun handle(
        path: String,
        handler: (HttpExchange) -> Unit,
    ) {
        server.createContext(path) { exchange ->
            try {
                requests += Request(exchange.requestURI, exchange.requestHeaders.toMap())
                handler(exchange)
            } finally {
                exchange.close()
            }
        }
    }

    fun respond(
        path: String,
        body: String,
        status: Int = 200,
        headers: Map<String, String> = emptyMap(),
    ) = handle(path) { exchange ->
        headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
        val bytes = body.toByteArray()
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        exchange.responseBody.write(bytes)
    }

    override fun close() = server.stop(0)
}
