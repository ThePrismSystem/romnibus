package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import kotlinx.serialization.json.Json

/** Keeps the one [ViewState] in the database as JSON. */
class ViewStateStore(
    db: RomnibusDatabase,
) {
    private val queries = db.viewQueries
    private val json =
        Json {
            encodeDefaults = false
            ignoreUnknownKeys = true
        }

    /** The saved state, or the defaults when there's none or it can't be read. */
    fun load(): ViewState {
        val text = queries.viewState().executeAsOneOrNull() ?: return ViewState()
        return try {
            json.decodeFromString(ViewState.serializer(), text)
        } catch (_: IllegalArgumentException) {
            // Covers SerializationException, which extends it, and values the serializer rejects.
            ViewState()
        }
    }

    fun save(state: ViewState) = queries.saveViewState(json.encodeToString(ViewState.serializer(), state))
}
