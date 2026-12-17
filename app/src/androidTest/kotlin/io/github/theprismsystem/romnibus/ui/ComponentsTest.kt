package io.github.theprismsystem.romnibus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.theprismsystem.romnibus.core.view.ButtonLayout
import io.github.theprismsystem.romnibus.core.view.Hint
import io.github.theprismsystem.romnibus.core.view.HintAction
import io.github.theprismsystem.romnibus.core.view.Hints
import io.github.theprismsystem.romnibus.core.view.InputArea
import io.github.theprismsystem.romnibus.core.view.Line
import io.github.theprismsystem.romnibus.core.view.PadButton
import io.github.theprismsystem.romnibus.core.view.Panel
import io.github.theprismsystem.romnibus.core.view.PlatformTab
import io.github.theprismsystem.romnibus.saveCapture
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class ComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    private val tabs =
        listOf(
            PlatformTab("gb", "GB", Line.HANDHELD, 1, 1),
            PlatformTab("gba", "GBA", Line.HANDHELD, 1, 1),
            PlatformTab("nes", "NES", Line.NINTENDO, 1, 1),
            PlatformTab("snes", "SNES", Line.NINTENDO, 788, 3_412),
            PlatformTab("n64", "N64", Line.NINTENDO, 1, 1),
            PlatformTab("genesis", "MD", Line.SEGA, 1, 1),
            PlatformTab("psx", "PS1", Line.PLAYSTATION, 1, 1),
        )

    private fun pixelAt(
        tag: String,
        xDp: Float,
    ): Int {
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val density = compose.density.density
        return bitmap.getPixel((xDp * density).toInt(), bitmap.height / 2)
    }

    @Test
    fun theStandardLayoutShowsTheSwappedGlyphs() {
        compose.setContent {
            RomnibusTheme(night = false) {
                Column(Modifier.testTag("bars")) {
                    HintBar(listOf(Hint(PadButton.A, HintAction.SELECT)), ButtonLayout.STANDARD)
                }
            }
        }
        compose.onNodeWithText("B").assertExists()
        compose.onNodeWithText("A").assertDoesNotExist()
        compose.onNodeWithTag("bars").saveCapture("hint-standard")
    }

    @Test
    fun thePrimaryHintSitsAtTheEnd() {
        compose.setContent {
            RomnibusTheme(night = false) {
                HintBar(
                    Hints.of(InputArea.TABLE, hasSelection = false),
                    ButtonLayout.XBOX,
                    Modifier.width(PANEL_WIDTH.dp).testTag("bar"),
                )
            }
        }
        val bar = compose.onNodeWithTag("bar").getBoundsInRoot()
        val scan = compose.onNodeWithText("Scan the library").getBoundsInRoot()
        val back = compose.onNodeWithText("Back").getBoundsInRoot()
        assertTrue(scan.left > back.right, "$scan after $back")
        assertEquals((bar.right - BAR_PADDING.dp).value, scan.right.value, 1f)
        compose.onNodeWithTag("bar").assertHeightIsEqualTo(HINT_BAR.dp).saveCapture("hint-bar")
    }

    @Test
    fun chipsAndButtonsHave48dpTargets() {
        compose.setContent {
            RomnibusTheme(night = false) {
                Column(Modifier.testTag("controls")) {
                    FacetChip(
                        "USA",
                        count = 1_204,
                        selected = false,
                        focused = false,
                        onClick = {},
                        modifier = Modifier.testTag("chip"),
                    )
                    FacetChip("Europe", count = 312, selected = true, focused = false, onClick = {})
                    FacetChip("Japan", count = 96, selected = false, focused = true, onClick = {})
                    InkButton("Scan the library", focused = false, onClick = {}, modifier = Modifier.testTag("ink"))
                    OutlineButton(
                        "Check for a newer data pack",
                        focused = false,
                        onClick = {},
                        modifier = Modifier.testTag("outline"),
                    )
                }
            }
        }
        listOf("chip", "ink", "outline").forEach { compose.onNodeWithTag(it).assertHeightIsAtLeast(TARGET.dp) }
        compose
            .onNode(hasTestTag("chip-face") and hasAnyAncestor(hasTestTag("chip")), useUnmergedTree = true)
            .assertHeightIsEqualTo(CHIP.dp)
        compose.onNodeWithTag("controls").saveCapture("controls-day")
    }

    @Test
    fun aFocusedButtonFillsWithHighlighter() {
        compose.setContent {
            RomnibusTheme(night = false) {
                InkButton("Scan the library", focused = true, onClick = {}, modifier = Modifier.testTag("button"))
            }
        }
        assertEquals(HIGHLIGHTER, pixelAt("button", INSIDE_BORDER))
        compose.onNodeWithTag("button").saveCapture("button-focused-day")
    }

    @Test
    fun theNightEditionKeepsTheHighlighter() {
        compose.setContent {
            RomnibusTheme(night = true) {
                Column(Modifier.testTag("night")) {
                    InkButton("Scan the library", focused = true, onClick = {}, modifier = Modifier.testTag("focused"))
                    InkButton(
                        "Check for a newer data pack",
                        focused = false,
                        onClick = {},
                        modifier = Modifier.testTag("plain"),
                    )
                }
            }
        }
        assertEquals(HIGHLIGHTER, pixelAt("focused", INSIDE_BORDER))
        assertEquals(NIGHT_INK, pixelAt("plain", INSIDE_BORDER))
        compose.onNodeWithTag("night").saveCapture("buttons-night")
    }

    @Test
    fun theCurrentBadgeIsTaller() {
        compose.setContent {
            RomnibusTheme(night = false) {
                Column {
                    PlatformBadge(tabs[3], current = true, modifier = Modifier.testTag("current"))
                    PlatformBadge(tabs[2], current = false, modifier = Modifier.testTag("other"))
                }
            }
        }
        compose.onNodeWithTag("current").assertHeightIsEqualTo(CURRENT_BADGE.dp)
        compose.onNodeWithTag("other").assertHeightIsEqualTo(BADGE.dp)
    }

    @Test
    fun theBandsHaveTheirHeights() {
        compose.setContent {
            Column {
                for (night in listOf(false, true)) {
                    val edition = if (night) "night" else "day"
                    RomnibusTheme(night = night) {
                        Column(Modifier.width(TOP_WIDTH.dp).background(timetable.ground).testTag("sheet-$edition")) {
                            TopBand(
                                "SNES",
                                "788 games in 3,412 files",
                                tabs,
                                current = "snes",
                                modifier = Modifier.testTag("top-$edition"),
                            )
                            PanelTabs(
                                Panel.DETAILS,
                                waiting = 1,
                                onChoose = {},
                                modifier = Modifier.width(PANEL_WIDTH.dp).testTag("tabs-$edition"),
                            )
                            ProgressStrip(
                                "Hash GBA",
                                done = 1_204,
                                total = 2_980,
                                modifier = Modifier.width(PANEL_WIDTH.dp),
                            )
                            FailedMark()
                            HintBar(
                                Hints.of(InputArea.TABLE, hasSelection = true),
                                ButtonLayout.XBOX,
                                Modifier.width(PANEL_WIDTH.dp),
                            )
                        }
                    }
                }
            }
        }
        for (edition in listOf("day", "night")) {
            compose.onNodeWithTag("top-$edition").assertHeightIsEqualTo(TOP_BAND.dp)
            compose.onNodeWithTag("tabs-$edition").assertHeightIsEqualTo(PANEL_BAND.dp)
            compose.onNodeWithTag("sheet-$edition").saveCapture("bands-$edition")
        }
        assertEquals(2, compose.onAllNodesWithText("1,204 of 2,980").fetchSemanticsNodes().size)
        assertEquals(2, compose.onAllNodesWithText("Failed").fetchSemanticsNodes().size)
    }

    @Test
    fun theLetterIndexMarksTheCurrentLetter() {
        compose.setContent {
            Row {
                for (night in listOf(false, true)) {
                    RomnibusTheme(night = night) {
                        LetterIndex(
                            current = 'L',
                            onLetter = {},
                            modifier = Modifier.height(LETTERS.dp).testTag("letters-$night"),
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("letters-false").assertWidthIsEqualTo(TARGET.dp).saveCapture("letters-day")
        compose.onNodeWithTag("letters-true").saveCapture("letters-night")
    }

    private companion object {
        const val HIGHLIGHTER = 0xffffe14a.toInt()
        const val NIGHT_INK = 0xffecebe8.toInt()
        const val INSIDE_BORDER = 6f
        const val TARGET = 48
        const val CHIP = 32
        const val BADGE = 26
        const val CURRENT_BADGE = 32
        const val TOP_BAND = 56
        const val PANEL_BAND = 48
        const val HINT_BAR = 44
        const val BAR_PADDING = 16
        const val TOP_WIDTH = 960
        const val PANEL_WIDTH = 620
        const val LETTERS = 410
    }
}
