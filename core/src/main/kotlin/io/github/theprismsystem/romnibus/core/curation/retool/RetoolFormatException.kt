package io.github.theprismsystem.romnibus.core.curation.retool

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

/** Retool data that can't be read: JSON that doesn't parse, a key of the wrong shape, or a regex Java rejects. */
class RetoolFormatException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * Reads [json] as one of Retool's files, called [what] in errors. A parse error, or an element of the wrong shape that
 * [read] meets, becomes a [RetoolFormatException].
 */
internal fun <T> readRetool(
    what: String,
    json: String,
    read: (JsonElement) -> T,
): T =
    try {
        read(Json.parseToJsonElement(json))
    } catch (e: SerializationException) {
        throw RetoolFormatException("$what isn't valid JSON: ${e.message}", e)
    } catch (e: IllegalArgumentException) {
        throw RetoolFormatException("$what can't be read: ${e.message}", e)
    }

/** A pattern from Retool's data. Retool is Python, and Java's regexes read its look-arounds the same way. */
internal fun retoolRegex(
    pattern: String,
    options: Set<RegexOption> = emptySet(),
): Regex =
    try {
        Regex(pattern, options)
    } catch (e: IllegalArgumentException) {
        throw RetoolFormatException("The regex $pattern doesn't compile: ${e.message}", e)
    }

internal fun JsonObject.strings(key: String): List<String> = array(key).map { it.string(key) }

internal fun JsonObject.array(key: String): List<JsonElement> = this[key]?.jsonArray.orEmpty()

internal fun JsonObject.obj(key: String): JsonObject = this[key]?.jsonObject ?: JsonObject(emptyMap())

internal fun JsonObject.text(key: String): String? = this[key]?.string(key)

private fun JsonElement.string(key: String): String {
    val text = this as? JsonPrimitive
    require(text != null && text.isString) { "$key isn't text: $this" }
    return text.content
}

internal fun JsonObject.number(key: String): Int? = this[key]?.let { it.jsonPrimitive.int }

internal fun JsonObject.flag(key: String): Boolean? =
    this[key]?.let { requireNotNull(it.jsonPrimitive.booleanOrNull) { "$key isn't true or false: $it" } }
