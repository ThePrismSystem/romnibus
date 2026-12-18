package io.github.theprismsystem.romnibus.core.curation.retool

import kotlinx.serialization.json.jsonObject

/** One of Retool's metadata files: the languages No-Intro and Redump list for each full name. */
class RetoolMetadata private constructor(
    private val languages: Map<String, List<String>>,
) {
    /** The languages listed for [fullName], or null when it isn't listed or lists none. */
    fun languages(fullName: String): List<String>? = languages[fullName]

    companion object {
        fun parse(json: String): RetoolMetadata =
            readRetool("The metadata file", json) { root ->
                RetoolMetadata(
                    root.jsonObject
                        .mapValues { (_, entry) -> entry.jsonObject.strings("languages") }
                        .filterValues { it.isNotEmpty() },
                )
            }
    }
}
