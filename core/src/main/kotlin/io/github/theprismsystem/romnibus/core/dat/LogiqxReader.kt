package io.github.theprismsystem.romnibus.core.dat

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/** Reads Logiqx and MAME XML DATs, `<game>` or `<machine>` at a time. */
internal object LogiqxReader {
    /**
     * More text than any DAT field holds. It bounds memory where the XML parser doesn't limit entity expansion, as
     * Expat before 2.4 on older Android builds doesn't.
     */
    private const val MAX_TEXT = 65_536

    fun read(
        input: InputStream,
        sink: DatSink,
    ) {
        val parser = SAXParserFactory.newInstance().apply { isNamespaceAware = false }.newSAXParser()
        try {
            parser.parse(InputSource(input), Handler(sink))
        } catch (e: SAXException) {
            throw DatFormatException("An XML DAT can't be read: ${e.message}", e)
        }
    }

    private class Handler(
        private val sink: DatSink,
    ) : DefaultHandler() {
        private val path = ArrayDeque<String>()
        private val text = StringBuilder()
        private var build: String? = null
        private var headerName: String? = null
        private var headerVersion: String? = null
        private var headerSent = false
        private var game: DatGame? = null
        private val roms = mutableListOf<DatRom>()

        /**
         * No-Intro and Redump DATs name a DTD on the web. Every external entity, that DTD included, reads as empty, so
         * reading a DAT never touches the network.
         */
        override fun resolveEntity(
            publicId: String?,
            systemId: String?,
        ) = InputSource(StringReader(""))

        override fun startElement(
            uri: String?,
            localName: String?,
            qName: String,
            attributes: Attributes,
        ) {
            text.setLength(0)
            when {
                path.isEmpty() -> build = attributes.getValue("build")
                qName == "game" || qName == "machine" -> {
                    sendHeader()
                    game = game(attributes)
                    roms.clear()
                }
                qName == "rom" && game != null -> roms += rom(attributes)
            }
            path.addLast(qName)
        }

        override fun characters(
            ch: CharArray,
            start: Int,
            length: Int,
        ) {
            if (text.length + length > MAX_TEXT) throw SAXException("An element's text is over $MAX_TEXT characters")
            text.append(ch, start, length)
        }

        override fun endElement(
            uri: String?,
            localName: String?,
            qName: String,
        ) {
            path.removeLast()
            val value = text.toString().trim()
            text.setLength(0)
            val current = game
            when {
                path.lastOrNull() == "header" && qName == "name" -> headerName = value
                path.lastOrNull() == "header" && qName == "version" -> headerVersion = value
                qName == "header" -> sendHeader()
                current == null -> Unit
                qName == "description" -> game = current.copy(description = value)
                qName == "year" -> game = current.copy(year = value)
                qName == "manufacturer" -> game = current.copy(manufacturer = value)
                qName == "category" -> game = current.copy(category = value)
                qName == "game" || qName == "machine" -> {
                    sink.game(current.copy(roms = roms.toList()))
                    game = null
                }
            }
        }

        override fun endDocument() = sendHeader()

        private fun sendHeader() {
            if (headerSent) return
            headerSent = true
            val name = headerName ?: build?.let { "MAME" } ?: ""
            sink.header(DatHeader(name, if (headerName == null) build else headerVersion))
        }

        private fun game(attributes: Attributes): DatGame {
            val isDevice = attributes.getValue("isdevice") == "yes"
            // Older MAME lists mark BIOS sets only with runnable="no", which devices carry too.
            val notRunnable = attributes.getValue("runnable") == "no"
            return DatGame(
                name = attributes.getValue("name").orEmpty(),
                cloneof = attributes.getValue("cloneof"),
                romof = attributes.getValue("romof"),
                isBios = attributes.getValue("isbios") == "yes" || (notRunnable && !isDevice),
                isDevice = isDevice,
                roms = emptyList(),
            )
        }

        private fun rom(attributes: Attributes) =
            DatRom(
                name = attributes.getValue("name").orEmpty(),
                size = parseSize(attributes.getValue("size")),
                crc32 = parseCrc(attributes.getValue("crc")),
                md5 = parseHex(attributes.getValue("md5")),
                sha1 = parseHex(attributes.getValue("sha1")),
                merge = attributes.getValue("merge"),
            )
    }
}
