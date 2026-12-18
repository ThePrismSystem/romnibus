package io.github.theprismsystem.romnibus.core.curation.retool

import kotlinx.serialization.json.jsonObject

private const val NO_LANGUAGES = "nolang"

/** One of Retool's metadata files: the languages No-Intro and Redump list for each full name. */
class RetoolMetadata private constructor(
    /** How many names the file lists, with languages or without. */
    val entries: Int,
    private val languages: Map<String, List<String>>,
) {
    /** The languages listed for [fullName], or null when it isn't listed or lists none; `nolang` is none. */
    fun languages(fullName: String): List<String>? =
        languages[fullName]?.filter { it != NO_LANGUAGES }?.ifEmpty { null }

    companion object {
        fun parse(json: String): RetoolMetadata =
            readRetool("The metadata file", json) { root ->
                val names = root.jsonObject
                RetoolMetadata(
                    names.size,
                    names
                        .mapValues { (_, entry) ->
                            entry.jsonObject.strings("languages")
                        }.filterValues { it.isNotEmpty() },
                )
            }
    }
}
