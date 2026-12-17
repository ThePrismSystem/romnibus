package io.github.theprismsystem.romnibus.core.dat

import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream

object DatParser {
    private const val UTF8_BOM_FIRST = 0xEF
    private const val UTF8_BOM_REST = 2

    /** Reads a Logiqx or MAME XML DAT, or a clrmamepro text DAT, into [sink]. The first character tells them apart. */
    fun parse(
        input: InputStream,
        sink: DatSink,
    ) {
        val stream = PushbackInputStream(input, 1)
        var first = stream.read()
        if (first == UTF8_BOM_FIRST) {
            repeat(UTF8_BOM_REST) { stream.read() }
            first = stream.read()
        }
        while (first >= 0 && Character.isWhitespace(first)) first = stream.read()
        if (first >= 0) stream.unread(first)
        if (first == '<'.code) {
            LogiqxReader.read(stream, sink)
        } else {
            ClrMameProReader(InputStreamReader(stream, Charsets.UTF_8)).read(sink)
        }
    }
}
