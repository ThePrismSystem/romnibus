package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.platform.Platforms

/** The colour family of a platform's badge and line. OTHER is drawn on secondary ink. */
enum class Line { HANDHELD, NINTENDO, SEGA, PLAYSTATION, OTHER }

/** Each platform's line and short label. */
object PlatformLines {
    private const val MAX_LABEL = 5

    private val LINES =
        mapOf(
            Line.HANDHELD to listOf("gb", "gbc", "gba", "nds", "n3ds", "pokemini", "virtualboy"),
            Line.NINTENDO to
                listOf("nes", "famicom", "fds", "snes", "n64", "gc", "wii", "wiiu", "switch", "satellaview", "sufami"),
            Line.SEGA to
                listOf(
                    "sg-1000",
                    "mastersystem",
                    "megadrive",
                    "genesis",
                    "segacd",
                    "sega32x",
                    "saturn",
                    "dreamcast",
                    "gamegear",
                ),
            Line.PLAYSTATION to listOf("psx", "ps2", "ps3", "psp", "psvita"),
        )

    private val LABELS =
        mapOf(
            "n3ds" to "3DS",
            "pokemini" to "PKMN",
            "virtualboy" to "VB",
            "famicom" to "FC",
            "satellaview" to "BSX",
            "sufami" to "STB",
            "switch" to "NSW",
            "switch2" to "NSW2",
            "snesna" to "SNES",
            "sg-1000" to "SG1K",
            "mastersystem" to "SMS",
            "mark3" to "MK3",
            "megadrive" to "MD",
            "megadrivejp" to "MD",
            "genesis" to "GEN",
            "segacd" to "SCD",
            "megacd" to "MCD",
            "megacdjp" to "MCD",
            "sega32x" to "32X",
            "sega32xjp" to "32X",
            "sega32xna" to "32X",
            "saturn" to "SAT",
            "saturnjp" to "SAT",
            "dreamcast" to "DC",
            "gamegear" to "GG",
            "psx" to "PS1",
            "psvita" to "VITA",
            "pcengine" to "PCE",
            "pcenginecd" to "PCECD",
            "supergrafx" to "SGX",
            "atari2600" to "2600",
            "atari5200" to "5200",
            "atari7800" to "7800",
            "atarilynx" to "LYNX",
            "atarijaguar" to "JAG",
            "neogeo" to "NG",
            "neogeocd" to "NGCD",
            "wonderswan" to "WS",
            "wonderswancolor" to "WSC",
            "arcade" to "ARC",
            "zxspectrum" to "ZX",
        )

    fun lineOf(pool: String): Line = LINES.entries.firstOrNull { pool in it.value }?.key ?: Line.OTHER

    /** The platform's common abbreviation in at most five capitals; a short folder name is its own label. */
    fun label(pool: String): String =
        LABELS[pool]
            ?: pool.takeIf { it.length <= MAX_LABEL }?.uppercase()
            ?: pool.filter { it.isLetterOrDigit() }.take(MAX_LABEL).uppercase()

    /** Where [pool] comes within its line: the line's own order, else the platform map's, else last. */
    fun order(pool: String): Int =
        LINES[lineOf(pool)]?.indexOf(pool)
            ?: Platforms.all.keys
                .indexOf(pool)
                .takeIf { it >= 0 }
            ?: Int.MAX_VALUE
}
