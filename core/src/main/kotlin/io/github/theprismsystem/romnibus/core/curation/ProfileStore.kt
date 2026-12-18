package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import kotlinx.serialization.json.Json

/** The user's one 1G1R profile, kept as JSON. */
class ProfileStore(
    db: RomnibusDatabase,
) {
    private val queries = db.curationQueries

    /** The saved profile, or English first when none is saved. */
    fun load(): Profile =
        queries.profile().executeAsOneOrNull()?.let { Json.decodeFromString(Profile.serializer(), it) }
            ?: Presets.profile(Preset.ENGLISH_FIRST)

    fun save(profile: Profile) = queries.saveProfile(Json.encodeToString(Profile.serializer(), profile))
}
