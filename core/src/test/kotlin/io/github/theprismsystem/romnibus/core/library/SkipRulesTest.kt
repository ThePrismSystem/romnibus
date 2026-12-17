package io.github.theprismsystem.romnibus.core.library

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkipRulesTest {
    @Test
    fun foldersOfMediaSavesAndToolsAreSkippedInAnyCase() {
        val skipped =
            listOf(
                "native-builds",
                "saves",
                "Saves",
                "log",
                "logs",
                "images",
                "media",
                "MEDIA",
                "videos",
                "manuals",
                "downloaded_media",
                "system",
                "Romnibus Quarantine",
                "romnibus quarantine",
                "atari-work",
                ".hidden",
            )
        for (name in skipped) assertTrue(SkipRules.skipsDirectory(name), name)
    }

    @Test
    fun gameFoldersAreWalked() {
        val walked = listOf("updates-dlc", "dlc", "update", "patch", "hack", "translation", "demo", "prototype", "USA")
        for (name in walked) assertFalse(SkipRules.skipsDirectory(name), name)
    }

    @Test
    fun hiddenTemporaryAndConflictFilesAreSkipped() {
        val skipped =
            listOf(
                ".hidden.sfc",
                "._Game.sfc",
                ".romnibus-0f3c-2.part",
                "~syncthing~Game.sfc.tmp",
                "Game.sync-conflict-20261201-101010-ABCDEFG.sfc",
                "Game (Alex's conflicted copy).sfc",
                "Game (Alex's Conflicted Copy 2026-12-01).sfc",
                "systeminfo.txt",
                "SystemInfo.txt",
                "noload.txt",
            )
        for (name in skipped) assertTrue(SkipRules.skipsFile(name), name)
    }

    @Test
    fun romsAreKept() {
        for (name in listOf("Game (USA).sfc", "system.sfc", "media.zip")) assertFalse(SkipRules.skipsFile(name), name)
    }
}
