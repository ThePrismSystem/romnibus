package io.github.theprismsystem.romnibus.core.db

import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A released schema must never change: journals written by that release are migrated from it.
 * SQLDelight's schema task overwrites the saved file silently, so its hash is pinned here. A new
 * release adds its own N.db and a line below; an existing line never changes.
 */
class SavedSchemaTest {
    @Test
    fun savedSchemasAreUnchanged() {
        val saved =
            File("src/main/sqldelight/databases")
                .listFiles { file -> file.extension == "db" }
                .orEmpty()
                .associate { it.name to sha256(it) }

        assertEquals(
            mapOf("1.db" to "40d8292583863f234bb111a76fe17f55b32e4c15aa08851e31defbd76e5baa40"),
            saved,
        )
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
