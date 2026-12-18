package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.fileDriver
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ProfileStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val file by lazy { tmp.newFile("romnibus.db") }

    private fun <T> withStore(use: (ProfileStore) -> T): T =
        fileDriver(file).use { use(ProfileStore(openDatabase(it))) }

    @Test
    fun anEmptyStoreGivesEnglishFirst() {
        assertEquals(Presets.profile(Preset.ENGLISH_FIRST), withStore { it.load() })
    }

    @Test
    fun aSavedProfileComesBack() {
        val japan = Presets.profile(Preset.JAPAN)
        val edited = japan.copy(preset = null, languages = listOf("En"), languageMode = ListMode.FILTER)
        withStore { it.save(japan) }
        withStore { it.save(edited) }
        assertEquals(edited, withStore { it.load() })
    }

    @Test
    fun theDigestChangesWithTheProfile() {
        val profile = Presets.profile(Preset.ENGLISH_FIRST)
        assertEquals(profile.digest(), profile.copy().digest())
        assertEquals(64, profile.digest().length)
        assertNotEquals(profile.digest(), profile.copy(preferRereleases = true).digest())
        assertNotEquals(profile.digest(), Presets.profile(Preset.USA).digest())
        withStore { it.save(profile) }
        assertEquals(profile.digest(), withStore { it.load() }.digest())
    }
}
