package io.github.theprismsystem.romnibus.core.curation

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.theprismsystem.romnibus.core.TestClock
import io.github.theprismsystem.romnibus.core.curation.retool.Edition
import io.github.theprismsystem.romnibus.core.curation.retool.EditionRules
import io.github.theprismsystem.romnibus.core.dat.sha256Of
import io.github.theprismsystem.romnibus.core.db.RomnibusDatabase
import io.github.theprismsystem.romnibus.core.db.openDatabase
import io.github.theprismsystem.romnibus.core.jobs.Volumes
import io.github.theprismsystem.romnibus.core.names.Region
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.platform.Platforms
import io.github.theprismsystem.romnibus.core.storage.Ref
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CurationDataTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), RomnibusDatabase.Schema)
    private val files = CurationFiles(openDatabase(driver), TestClock())
    private val volumes by lazy { Volumes(tmp.root.toPath()) }
    private val dir by lazy { volumes.dir() }
    private val data by lazy { CurationData(volumes.storage, files) }
    private val snes = Platforms.all.getValue("snes")
    private val psx = Platforms.all.getValue("psx")
    private val zxSpectrum = Platforms.all.getValue("zxspectrum")

    @After
    fun close() = driver.close()

    /** Writes [text] as an installed file of [kind] named [name], as the install step leaves it. */
    private fun install(
        kind: String,
        name: String,
        text: String,
    ): String {
        val sha256 = sha256Of(text.toByteArray())
        files.put(kind, name, sha256, volumes.write(dir, "curation-$sha256.json", text.toByteArray()))
        return sha256
    }

    @Test
    fun installedFilesLoad() {
        install(DataPacks.CLONE_LIST, SNES, LIST)
        install(DataPacks.RETOOL_METADATA, SNES, METADATA)
        install(DataPacks.RETOOL_CONFIG, CONFIG_NAME, CONFIG)
        val list = assertNotNull(data.cloneList(snes))
        assertEquals(
            "Kirby Super Star",
            list
                .match(
                    "Kirby's Fun Pak (Europe)",
                    "Kirby's Fun Pak",
                    emptyList(),
                    emptyList(),
                ) {
                    0
                }?.group,
        )
        assertEquals(listOf("En", "Fr"), data.metadata(snes)?.languages("Kirby's Fun Pak (Europe)"))
        assertEquals(Edition.BUDGET, data.editions().editionOf("Game (USA) (Greatest Hits)"))
        assertEquals("En", data.editions().impliedLanguage(Region.USA))
        assertSame(list, data.cloneList(snes))
        assertEquals(emptyList(), data.problems)
    }

    @Test
    fun nothingInstalledReadsAsNothing() {
        assertNull(data.cloneList(snes))
        assertNull(data.metadata(snes))
        assertSame(EditionRules.NONE, data.editions())
        assertNull(data.cloneList(zxSpectrum))
        assertNull(data.metadata(zxSpectrum))
        assertEquals(emptyList(), data.problems)
    }

    @Test
    fun aCloneListThatDoesNotParseIsSkipped() {
        install(DataPacks.CLONE_LIST, SNES, """{"variants": [{"titles": []}]}""")
        install(DataPacks.RETOOL_METADATA, SNES, METADATA)
        install(DataPacks.RETOOL_CONFIG, CONFIG_NAME, CONFIG)
        assertNull(data.cloneList(snes))
        assertNull(data.cloneList(snes))
        assertNotNull(data.metadata(snes))
        assertEquals(Edition.BUDGET, data.editions().editionOf("Game (USA) (Greatest Hits)"))
        val problem = data.problems.single()
        assertTrue(problem.startsWith("clone_list $SNES can't be read: "), problem)
    }

    @Test
    fun aMissingFileIsAProblemNotAFailure() {
        files.put(DataPacks.RETOOL_METADATA, SNES, "a".repeat(64), Ref(tmp.root.resolve("gone.json").path))
        files.put(DataPacks.RETOOL_CONFIG, CONFIG_NAME, "b".repeat(64), Ref(tmp.root.resolve("gone too.json").path))
        assertNull(data.metadata(snes))
        assertSame(EditionRules.NONE, data.editions())
        assertEquals(2, data.problems.size)
        assertTrue(data.problems.first().startsWith("retool_metadata $SNES can't be read: "), data.problems.first())
        assertTrue(data.problems.last().startsWith("retool_config $CONFIG_NAME can't be read: "), data.problems.last())
    }

    @Test
    fun theDigestChangesWithTheConfig() {
        val none = data.digest(snes)
        assertEquals(sha256Of(ByteArray(0)), none)
        install(DataPacks.CLONE_LIST, SNES, LIST)
        val withList = data.digest(snes)
        assertNotEquals(none, withList)
        install(DataPacks.RETOOL_CONFIG, CONFIG_NAME, CONFIG)
        val withConfig = data.digest(snes)
        assertNotEquals(withList, withConfig)
        install(DataPacks.RETOOL_CONFIG, CONFIG_NAME, """{"budgetEditions": []}""")
        assertNotEquals(withConfig, data.digest(snes))
        val snesDigest = data.digest(snes)
        install(DataPacks.CLONE_LIST, checkNotNull(psx.retool), """{"variants": []}""")
        assertEquals(snesDigest, data.digest(snes))
    }

    @Test
    fun aNewVersionIsReadAgain() {
        install(DataPacks.CLONE_LIST, SNES, LIST)
        val first = data.cloneList(snes)
        install(
            DataPacks.CLONE_LIST,
            SNES,
            """{"variants": [{"group": "Other", "titles": [{"searchTerm": "Other"}]}]}""",
        )
        val second = assertNotNull(data.cloneList(snes))
        assertNotEquals(first, second)
        assertEquals("Other", second.match("Other (USA)", "Other", emptyList(), emptyList()) { 0 }?.group)
    }

    private companion object {
        const val SNES = "Nintendo - Super Nintendo Entertainment System"
        const val CONFIG_NAME = "internal-config"
        const val LIST =
            """{"variants": [{"group": "Kirby Super Star", "titles": [
              {"searchTerm": "Kirby Super Star"}, {"searchTerm": "Kirby's Fun Pak"}]}]}"""
        const val METADATA = """{"Kirby's Fun Pak (Europe)": {"languages": ["En", "Fr"]}}"""
        const val CONFIG =
            """{"budgetEditions": [["(Greatest Hits)", "string"]], "languages": {"English": "En"},
              "defaultRegionOrder": {"USA": {"impliedLanguage": "English"}}}"""
    }
}
