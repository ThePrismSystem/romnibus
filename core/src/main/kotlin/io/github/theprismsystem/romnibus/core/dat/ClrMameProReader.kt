package io.github.theprismsystem.romnibus.core.dat

import java.io.BufferedReader
import java.io.PushbackReader
import java.io.Reader

/** Reads clrmamepro's `kind ( key value child ( ... ) )` format one top-level block at a time. */
internal class ClrMameProReader(
    reader: Reader,
) {
    private sealed interface Token {
        data object Open : Token

        data object Close : Token

        data object End : Token

        data class Word(
            val text: String,
        ) : Token
    }

    private val input = PushbackReader(BufferedReader(reader), 1)
    private var pending: Token? = null

    private var headerSent = false

    fun read(sink: DatSink) {
        var token = next()
        while (token != Token.End) {
            if (token is Token.Word) topLevel(token.text, sink)
            token = next()
        }
        header(sink, DatHeader("", null))
    }

    /** A top-level `kind ( ... )` block. A word with no block after it is skipped. */
    private fun topLevel(
        kind: String,
        sink: DatSink,
    ) {
        if (next() != Token.Open) {
            pushBack()
            return
        }
        val block = block()
        when (kind) {
            "clrmamepro" -> header(sink, DatHeader(block.get("name").orEmpty(), block.get("version")))
            "game", "machine", "resource" -> {
                header(sink, DatHeader("", null))
                sink.game(game(block, isBios = kind == "resource"))
            }
        }
    }

    private fun header(
        sink: DatSink,
        header: DatHeader,
    ) {
        if (!headerSent) sink.header(header)
        headerSent = true
    }

    private var last: Token = Token.End

    private fun next(): Token {
        val token = pending ?: scan()
        pending = null
        last = token
        return token
    }

    private fun pushBack() {
        pending = last
    }

    private fun block(): Block {
        val block = Block()
        while (true) {
            when (val token = next()) {
                Token.Close -> return block
                Token.End -> throw DatFormatException("A clrmamepro DAT ends inside a block, so it may be cut short")
                Token.Open -> throw DatFormatException("A clrmamepro DAT has a '(' where a key belongs")
                is Token.Word -> {
                    when (val value = next()) {
                        Token.Open -> block.children += token.text to block()
                        is Token.Word -> block.pairs += token.text to value.text
                        else -> pushBack()
                    }
                }
            }
        }
    }

    private fun scan(): Token {
        var c = input.read()
        while (c >= 0 && (Character.isWhitespace(c) || c == BOM)) c = input.read()
        return when (c) {
            -1 -> Token.End
            '('.code -> Token.Open
            ')'.code -> Token.Close
            '"'.code -> Token.Word(quoted())
            else -> {
                input.unread(c)
                Token.Word(
                    readUntil(keepStop = true) { it == '('.code || it == ')'.code || Character.isWhitespace(it) },
                )
            }
        }
    }

    /** Reads up to the first character [stop] accepts, which is consumed unless [keepStop], or to the end. */
    private fun quoted(): String {
        val text = StringBuilder()
        var c = input.read()
        while (c != '"'.code) {
            if (c < 0) throw DatFormatException("A clrmamepro DAT ends inside a quoted value, so it may be cut short")
            text.append(c.toChar())
            c = input.read()
        }
        return text.toString()
    }

    private fun readUntil(
        keepStop: Boolean = false,
        stop: (Int) -> Boolean,
    ): String {
        val text = StringBuilder()
        var c = input.read()
        while (c >= 0 && !stop(c)) {
            text.append(c.toChar())
            c = input.read()
        }
        if (c >= 0 && keepStop) input.unread(c)
        return text.toString()
    }

    private companion object {
        const val BOM = 0xFEFF
    }
}

/** A parsed `( key value key ( ... ) )` block. */
private class Block {
    val pairs = mutableListOf<Pair<String, String>>()
    val children = mutableListOf<Pair<String, Block>>()

    fun get(key: String): String? = pairs.firstOrNull { it.first == key }?.second
}

private fun game(
    block: Block,
    isBios: Boolean,
): DatGame {
    val known = setOf("name", "description", "cloneof", "romof", "year", "manufacturer", "region")
    return DatGame(
        name = block.get("name").orEmpty(),
        description = block.get("description"),
        cloneof = block.get("cloneof"),
        romof = block.get("romof"),
        isBios = isBios,
        year = block.get("year"),
        manufacturer = block.get("manufacturer"),
        region = block.get("region"),
        fields = block.pairs.filter { it.first !in known }.toMap(),
        roms = block.children.filter { it.first == "rom" }.map { rom(it.second) },
    )
}

private fun rom(block: Block) =
    DatRom(
        name = block.get("name").orEmpty(),
        size = parseSize(block.get("size")),
        crc32 = parseCrc(block.get("crc")),
        md5 = parseHex(block.get("md5")),
        sha1 = parseHex(block.get("sha1")),
        merge = block.get("merge"),
    )
