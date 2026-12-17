package io.github.theprismsystem.romnibus.core.identify

import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.HashedFile
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.parseName
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import java.util.TreeSet

private const val GB = "gb"
private const val GBC = "gbc"
private const val CGB_ONLY = 0xC0
private const val CGB_DUAL = 0x80

/**
 * Where a file in [platform]'s folder belongs instead, if anywhere. A Color-only cart in `gb` goes to `gbc`. A hit in
 * another platform's DAT ([foreignFolder]) goes there, except a `gbc` hit for a file in `gb` and a dual-mode cart in
 * `gbc` that hit the `gb` DAT. A file no DAT [matched] by hash goes to the owner of an extension only platforms outside
 * the pool use; a hash match outranks the extension, so a mono Game Boy dump named `.gbc` stays in `gb`.
 */
internal fun detectMisfile(
    file: HashedFile,
    platform: PlatformMap,
    matched: Boolean,
    foreignFolder: String?,
): Misfile? {
    val cgb = file.mainEntry?.cgbFlag
    val inGb = platform.folder == GB
    val gbcHitInGb = inGb && foreignFolder == GBC
    val dualInGbc = cgb == CGB_DUAL && platform.folder == GBC && foreignFolder == GB
    return when {
        inGb && cgb == CGB_ONLY -> Misfile(GBC, MisfileReason.GBC_ONLY)
        foreignFolder != null && !gbcHitInGb && !dualInGbc -> Misfile(foreignFolder, MisfileReason.OTHER_PLATFORM_DAT)
        matched -> null
        else ->
            extensions(file)
                .firstNotNullOfOrNull { exclusiveOwner(it, platform) }
                ?.let { Misfile(it, MisfileReason.EXCLUSIVE_EXTENSION) }
    }
}

/** The raw file's extension, or each archive entry's in order, lowercased with the dot. */
private fun extensions(file: HashedFile): List<String> {
    val names = if (file.container == Container.RAW) listOf(file.name) else file.entries.map { it.name }
    return names.mapNotNull { name ->
        name.substringAfterLast('.', "").takeIf { it.isNotEmpty() }?.let { ".${it.lowercase()}" }
    }
}

/** The folder that owns [extension] when only platforms outside [platform]'s pool use it: the pool home first. */
private fun exclusiveOwner(
    extension: String,
    platform: PlatformMap,
): String? {
    val owners = Platforms.all.values.filter { extension in it.exclusiveExts }
    if (owners.isEmpty() || owners.any { platform.samePool(it) }) return null
    return owners.minWith(compareBy<PlatformMap>({ it.pool != it.folder }, { it.folder })).folder
}

/**
 * Dual-mode carts in `gb` whose game is also in `gbc` belong in `gbc`. Games compare by title key, so regions don't
 * count, and an empty key (a name made only of tags) matches nothing.
 */
fun crossFolderGbDuplicates(
    gb: List<Triple<Long, HashedFile, Identity>>,
    gbc: List<Triple<Long, HashedFile, Identity>>,
): List<Pair<Long, Misfile>> {
    val inGbc = gbc.map { (_, file, identity) -> gameKey(file, identity) }.filter { it.isNotEmpty() }.toSet()
    return gb
        .filter { (_, file, identity) -> file.mainEntry?.cgbFlag == CGB_DUAL && gameKey(file, identity) in inGbc }
        .map { (id, _, _) -> id to Misfile(GBC, MisfileReason.CROSS_FOLDER_DUPLICATE) }
}

private fun gameKey(
    file: HashedFile,
    identity: Identity,
) = normalizeTitle(parseName(identity.datGame ?: file.name).title)

/**
 * Arcade sets found in more than one folder, by name and ignoring case. Each file is flagged with the first other
 * folder alphabetically. Sorted by file id.
 */
fun arcadeOverlaps(setsByFolder: Map<String, List<Pair<Long, String>>>): List<Pair<Long, Misfile>> {
    val foldersBySet = mutableMapOf<String, TreeSet<String>>()
    for ((folder, sets) in setsByFolder) {
        for ((_, set) in sets) foldersBySet.getOrPut(set.lowercase()) { TreeSet() } += folder
    }
    return setsByFolder
        .flatMap { (folder, sets) ->
            sets.mapNotNull { (id, set) ->
                foldersBySet.getValue(set.lowercase()).firstOrNull { it != folder }?.let {
                    id to Misfile(it, MisfileReason.ARCADE_OVERLAP)
                }
            }
        }.sortedBy { it.first }
}
