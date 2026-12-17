package io.github.theprismsystem.romnibus.core.dat

import java.security.MessageDigest

fun sha256Of(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** Imports [bytes] under their own SHA-256, as a caller holding the whole file does. */
fun DatStore.importBytes(
    bytes: ByteArray,
    source: DatSource,
    name: String? = null,
): ImportResult = import(bytes.inputStream(), source, sha256Of(bytes), name)

/** Imports [text] and returns the stored DAT, for tests that expect the import to go through. */
fun DatStore.importText(
    text: String,
    source: DatSource,
    name: String? = null,
): DatInfo = (importBytes(text.toByteArray(), source, name) as ImportResult.Imported).info
