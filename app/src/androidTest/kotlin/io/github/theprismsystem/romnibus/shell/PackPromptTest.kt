package io.github.theprismsystem.romnibus.shell

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.pack.DataPackManifest
import io.github.theprismsystem.romnibus.core.pack.DataPacks
import io.github.theprismsystem.romnibus.core.pack.PackCheck
import io.github.theprismsystem.romnibus.core.pack.PackFile
import io.github.theprismsystem.romnibus.core.pack.PackRelease
import io.github.theprismsystem.romnibus.ui.RomnibusTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PackPromptTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun file(
        kind: String,
        name: String,
    ) = PackFile(
        kind = kind,
        asset = "${name.lowercase()}.$kind.xz",
        name = name,
        source = "test",
        path = name,
        size = 1,
        sha256 = "a".repeat(64),
        contentSha256 = "b".repeat(64),
        games = 0,
    )

    private val files =
        listOf(
            file(DataPacks.DAT, "Atari - 2600"),
            file(DataPacks.CLONE_LIST, "Atari - Atari 2600"),
            file(DataPacks.RETOOL_CONFIG, "internal-config"),
            file(DataPacks.LICENSE, "retool-clonelists-metadata"),
        )

    private fun show(
        platforms: List<String>,
        editionRules: Boolean,
    ) {
        val release =
            PackRelease(
                "data-2026.12.21",
                DataPackManifest(DataPacks.FORMAT, "2026.12.21", emptyList(), files),
                emptyMap(),
            )
        val check = PackCheck.Available(release, files, platforms, editionRules)
        compose.setContent {
            RomnibusTheme(night = false) { PackPrompt(Overlay.Pack(PackState.Found(check)), onInstall = {}) }
        }
    }

    @Test
    fun aFoundPackListsEachPlatformOnceAndThenTheEditionRules() {
        show(listOf(ATARI, SNES), editionRules = true)
        compose.onNodeWithText(context.getString(R.string.pack_found, "2026.12.21")).assertIsDisplayed()
        compose.onAllNodesWithText(ATARI).assertCountEquals(1)
        compose.onNodeWithText(SNES).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.pack_edition_rules)).assertIsDisplayed()
        for (name in files.map { it.name }) compose.onAllNodesWithText(name).assertCountEquals(0)
    }

    @Test
    fun withoutNewEditionRulesThereIsNoRowForThem() {
        show(listOf(ATARI), editionRules = false)
        compose.onNodeWithText(ATARI).assertIsDisplayed()
        compose.onAllNodesWithText(context.getString(R.string.pack_edition_rules)).assertCountEquals(0)
    }

    private companion object {
        const val ATARI = "Atari 2600"
        const val SNES = "Nintendo SNES (Super Nintendo)"
    }
}
