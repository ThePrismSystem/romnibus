package io.github.theprismsystem.romnibus.core.platform

import io.github.theprismsystem.romnibus.core.hash.HashRules
import io.github.theprismsystem.romnibus.core.hash.HeaderRule
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PlatformKind {
    @SerialName("cartridge")
    CARTRIDGE,

    @SerialName("disc")
    DISC,

    @SerialName("arcade")
    ARCADE,

    @SerialName("switch")
    SWITCH,

    @SerialName("other")
    OTHER,

    /** Folders of app and game shortcuts, such as androidapps and steam, that Romnibus leaves alone. */
    @SerialName("apps")
    APPS,
}

/** The folder names a library uses: ES-DE's, the default, or RomM's. */
enum class FolderLayout { ES_DE, ROMM }

/**
 * An arcade DAT a folder's emulators run, with the name it's stored under. The data pack stores libretro's lists under
 * these names, since their own headers are missing or plain `MAME`. [MAME_CURRENT] is what a user's own
 * `mame -listxml` imports as.
 */
@Serializable
enum class ArcadeDatId(
    val datName: String,
) {
    @SerialName("fbneo_arcade")
    FBNEO_ARCADE("FinalBurn Neo - Arcade Games"),

    @SerialName("mame_current")
    MAME_CURRENT("MAME"),

    @SerialName("mame_2003_plus")
    MAME_2003_PLUS("MAME 2003-Plus"),

    @SerialName("mame_2010")
    MAME_2010("MAME 2010"),

    @SerialName("mame_2016")
    MAME_2016("MAME 2016"),
}

/** One ROM folder and what identifies its files: its DAT, header rules, pool, and ids at metadata providers. */
@Serializable
data class PlatformMap(
    /** The ES-DE folder name. */
    val folder: String,
    /** ES-DE's full name for the system. */
    val name: String,
    val kind: PlatformKind,
    /** The extensions ES-DE accepts in the folder, lowercase with the dot. */
    val extensions: List<String> = emptyList(),
    /** RomM's slug for the platform, or null when RomM has none. */
    val romm: String? = null,
    /** The header name of the platform's DAT in libretro-database, which ships in data packs. */
    val dat: String? = null,
    /** The official No-Intro or Redump names of the same DAT, where they differ from libretro's. */
    @SerialName("dat_aliases") val datAliases: List<String> = emptyList(),
    val retool: String? = null,
    @SerialName("igdb_platform") val igdbPlatform: Int? = null,
    @SerialName("ra_console") val raConsole: Int? = null,
    @SerialName("ss_system") val ssSystem: Int? = null,
    val launchbox: String? = null,
    @SerialName("header_rule") val headerRule: HeaderRule? = null,
    val n64: Boolean = false,
    val gb: Boolean = false,
    /** Arcade DATs the folder's emulators run, the default first. */
    @SerialName("arcade_dats") val arcadeDats: List<ArcadeDatId> = emptyList(),
    /** Extensions only this platform's files use, so a file with one elsewhere is misfiled. */
    @SerialName("exclusive_exts") val exclusiveExts: List<String> = emptyList(),
    /** Folders that hold the same hardware's games, such as snes, sfc and snesna, share a pool. */
    val pool: String? = null,
) {
    val hashRules: HashRules get() = HashRules(headerRule, n64, gb)

    /** Whether the DAT named [name] is this platform's own, under libretro's name or an official one. */
    fun ownsDat(name: String): Boolean = name == dat || name in datAliases

    fun samePool(other: PlatformMap): Boolean = folder == other.folder || (pool != null && pool == other.pool)

    fun folderIn(layout: FolderLayout): String =
        when (layout) {
            FolderLayout.ES_DE -> folder
            FolderLayout.ROMM -> romm ?: folder
        }
}
