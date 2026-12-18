package io.github.theprismsystem.romnibus.core.curation.retool

import io.github.theprismsystem.romnibus.core.names.Region
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What kind of release a name is, as Retool's edition tables tell. */
enum class Edition { PROMOTED, ORIGINAL, BUDGET, MODERN, DEMOTED }

private val LANGUAGE_CODE = Regex("^[A-Z][a-z](-[A-Za-z]+)?")

/** The tables in Retool's `internal-config.json`: edition tags, and the language each region implies. */
class EditionRules private constructor(
    private val tables: List<Pair<Edition, List<(String) -> Boolean>>>,
    private val implied: Map<String, String>,
) {
    /** The edition of [fullName]: a demoted tag outweighs a modern one, then budget, then promoted. */
    fun editionOf(fullName: String): Edition =
        tables.firstOrNull { (_, tags) -> tags.any { it(fullName) } }?.first ?: Edition.ORIGINAL

    /** The language code [region] implies, such as En for USA, or null when it implies none. */
    fun impliedLanguage(region: Region): String? = implied[region.label]

    companion object {
        /** No tables: every name is an original and no region implies a language. */
        val NONE = EditionRules(emptyList(), emptyMap())

        private val KEYS =
            listOf(
                Edition.DEMOTED to "demoteEditions",
                Edition.MODERN to "modernEditions",
                Edition.BUDGET to "budgetEditions",
                Edition.PROMOTED to "promoteEditions",
            )

        fun parse(json: String): EditionRules =
            readRetool("The Retool config", json) { root ->
                val config = root.jsonObject
                EditionRules(KEYS.map { (edition, key) -> edition to config.array(key).map(::tag) }, implied(config))
            }

        private fun tag(entry: JsonElement): (String) -> Boolean {
            val parts = entry.jsonArray.map { it.jsonPrimitive.content }
            require(parts.size == 2) { "An edition tag isn't a pattern and its kind: $parts" }
            val (pattern, kind) = parts
            return if (kind == "regex") retoolRegex(pattern)::containsMatchIn else { name -> pattern in name }
        }

        private fun implied(config: JsonObject): Map<String, String> {
            val codes =
                config
                    .obj("languages")
                    .mapNotNull { (name, pattern) ->
                        LANGUAGE_CODE.find(pattern.jsonPrimitive.content)?.let { name to it.value }
                    }.toMap()
            return config
                .obj("defaultRegionOrder")
                .mapNotNull { (region, value) -> codes[value.jsonObject.text("impliedLanguage")]?.let { region to it } }
                .toMap()
        }
    }
}
