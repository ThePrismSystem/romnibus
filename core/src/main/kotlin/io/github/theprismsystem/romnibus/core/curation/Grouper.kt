package io.github.theprismsystem.romnibus.core.curation

import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.names.normalizeTitle
import io.github.theprismsystem.romnibus.core.names.withoutPartTags
import io.github.theprismsystem.romnibus.core.platform.PlatformKind
import io.github.theprismsystem.romnibus.core.platform.PlatformMap
import io.github.theprismsystem.romnibus.core.platform.Platforms
import java.util.Locale

private val RELEASE_ORDER =
    compareBy<Release>({ it.candidate.folder }, { it.candidate.relPath }, { it.candidate.fileId })
private val COMPANION_KINDS = setOf(FileKind.PLAYLIST, FileKind.GAME_FOLDER)
private val HACK_WORD = Regex("""\bhack\b""", RegexOption.IGNORE_CASE)
private val WHITESPACE = Regex("""\s+""")

/** How much a key counts when a group's releases have several: an arcade parent's most, then any byte match's. */
private const val PARENT_SET = 4
private const val BY_BYTES = 3
private const val BY_NAME = 2
private const val UNMATCHED = 0

/** A release's group key, the title it would give the group, and how much it counts. */
private class Keyed(
    val key: String,
    val title: String,
    val weight: Int,
)

/** A group taking shape: its key and title, the releases that compete in it, and those that go along. */
private class Draft(
    val key: String,
    val title: String,
    val members: List<Release>,
) {
    val variants = mutableListOf<Release>()
    val companions = mutableListOf<Release>()
}

/** Sorts a pool's releases into games. */
class Grouper(
    private val discs: DiscCatalog,
) {
    /**
     * The games [releases] make, sorted by key: releases with the same content or the same key share a game, hacks and
     * translations join the game their title names, and playlists and game folders the game with their set. The same
     * releases give the same groups in any order. [platform] gives a platform by its name, for the disc catalog.
     */
    fun group(
        releases: List<Release>,
        platform: (String) -> PlatformMap,
    ): List<GameGroup> {
        val (companions, rest) = releases.sortedWith(RELEASE_ORDER).partition { it.candidate.kind in COMPANION_KINDS }
        val (variants, members) = rest.partition(::isVariant)
        val drafts = drafts(members).toMutableList()
        val byKey = drafts.flatMap { draft -> draft.members.map { keyed(it).key to draft } }.toMap()
        val orphans = mutableMapOf<String, Draft>()
        for (variant in variants) {
            val keyed = variantKeyed(variant)
            val draft = byKey[keyed.key] ?: orphans.getOrPut(keyed.key) { Draft(keyed.key, keyed.title, emptyList()) }
            draft.variants += variant
        }
        drafts += orphans.values
        val bySet = drafts.flatMap { draft -> draft.members.map { nameKey(it.fullName) to draft } }.reversed().toMap()
        for (companion in companions) {
            val draft =
                // A companion's name without its extension: a game folder's name ends in one too, as in `Game.m3u`.
                bySet[
                    nameKey(
                        companion.candidate.relPath
                            .substringAfterLast('/')
                            .substringBeforeLast('.'),
                    ),
                ]
                    ?: fileKeyed(companion).let { Draft(it.key, it.title, emptyList()).also(drafts::add) }
            draft.companions += companion
        }
        return drafts.map { build(it, platform) }.sortedBy { it.key }
    }

    private fun build(
        draft: Draft,
        platform: (String) -> PlatformMap,
    ): GameGroup {
        val (attached, bases) =
            draft.members.partition {
                (
                    titleIdOf(
                        it,
                    )?.kind ?: TitleIdKind.BASE
                ) != TitleIdKind.BASE
            }
        val updates =
            attached
                .map {
                    it to
                        if (titleIdOf(it)?.kind == TitleIdKind.UPDATE) AttachmentKind.UPDATE else AttachmentKind.DLC
                }.sortedWith(
                    compareBy<Pair<Release, AttachmentKind>> {
                        it.second
                    }.thenBy(RELEASE_ORDER) { it.first },
                )
        val sets =
            bases
                .groupBy(::setKey)
                .entries
                .sortedBy { it.key }
                .map { (key, releases) -> ReleaseSet(key, releases, complete(releases, platform)) }
        return GameGroup(
            key = draft.key,
            title = draft.title,
            confidence = confidence(draft.members.ifEmpty { draft.variants + draft.companions }),
            sets = sets,
            variants = draft.variants.toList(),
            updates = updates,
            companions = draft.companions.toList(),
        )
    }

    /**
     * Whether [releases], one set, has every disc: those the catalog lists for it, or with no catalog entry, every
     * number from 1 to the highest. A set without disc numbers is complete.
     */
    private fun complete(
        releases: List<Release>,
        platform: (String) -> PlatformMap,
    ): Boolean {
        val numbers = releases.mapNotNull { it.name.disc }.toSet()
        if (numbers.isEmpty()) return true
        val first = releases.first()
        val expected =
            discs.discs(platform(first.candidate.platform), withoutPartTags(first.fullName))
                ?: (1..numbers.max()).toSet()
        return numbers.containsAll(expected)
    }
}

/** Releases with the same content or key share a draft; its key and title come from its weightiest release. */
private fun drafts(members: List<Release>): List<Draft> {
    val keyed = members.map(::keyed)
    val roots = UnionFind(members.size)
    val byContent = mutableMapOf<ContentKey, Int>()
    val byKey = mutableMapOf<String, Int>()
    members.forEachIndexed { i, release ->
        release.candidate.content?.let { roots.union(i, byContent.getOrPut(it) { i }) }
        roots.union(i, byKey.getOrPut(keyed[i].key) { i })
    }
    val order = compareByDescending<Keyed> { it.weight }.thenBy { it.key }.thenBy { it.title }
    return members.indices.groupBy(roots::find).values.map { ids ->
        val lead = ids.map { keyed[it] }.sortedWith(order).first()
        Draft(lead.key, lead.title, ids.map { members[it] })
    }
}

private fun keyed(release: Release): Keyed {
    val titleId = titleIdOf(release)
    val arcade = release.candidate.identity?.arcade
    val kind = release.candidate.identity?.kind ?: MatchKind.UNKNOWN
    return when {
        titleId != null -> Keyed("title-id:${titleId.base}", release.name.title, BY_BYTES)
        arcade != null ->
            Keyed(
                "arcade:${(arcade.parent ?: arcade.set).lowercase(Locale.ROOT)}",
                release.name.title,
                if (arcade.parent == null) PARENT_SET else BY_BYTES,
            )
        // A Switch file without a title id can be a base game, an update or DLC, so it doesn't group by title.
        kind == MatchKind.UNKNOWN || Platforms.all[release.candidate.platform]?.kind == PlatformKind.SWITCH ->
            fileKeyed(release)
        else ->
            titleKeyed(
                release.clone?.group ?: release.name.title,
                if (kind ==
                    MatchKind.HASH
                ) {
                    BY_BYTES
                } else {
                    BY_NAME
                },
            )
    } ?: fileKeyed(release)
}

/** A hack's title without the word hack, so `Super Mario World Hack` joins Super Mario World. */
private fun variantKeyed(release: Release): Keyed {
    val title = release.clone?.group ?: release.name.title
    val own =
        if (Category.HACK in
            release.categories
        ) {
            title.replace(HACK_WORD, " ").replace(WHITESPACE, " ").trim()
        } else {
            title
        }
    return titleKeyed(own, UNMATCHED) ?: fileKeyed(release)
}

private fun titleKeyed(
    title: String,
    weight: Int,
): Keyed? = normalizeTitle(title).takeIf { it.isNotEmpty() }?.let { Keyed("title:$it", title, weight) }

private fun fileKeyed(release: Release) =
    Keyed("file:${release.candidate.folder}/${release.candidate.relPath}", release.name.title, UNMATCHED)

private fun isVariant(release: Release) =
    Category.HACK in release.categories || Category.TRANSLATION in release.categories

private fun titleIdOf(release: Release) = release.fileName.titleId?.let(TitleIds::parse)

/** A full name without its part tags, lowercased with spaces collapsed. */
private fun nameKey(fullName: String) = withoutPartTags(fullName).lowercase(Locale.ROOT).replace(WHITESPACE, " ").trim()

/**
 * A set's key: its name key, then its release and content categories, so a part tag such as `(Demo Disc)` doesn't
 * put a demo in its game's set.
 */
private fun setKey(release: Release): String =
    nameKey(release.fullName) +
        release.categories
            .filter { it.group == CategoryGroup.RELEASE || it.group == CategoryGroup.CONTENT }
            .sorted()
            .joinToString("") { " [${it.name.lowercase(Locale.ROOT)}]" }

/** Byte matches all round, or one content in common, is HASH; any name match is NAME. */
private fun confidence(releases: List<Release>): Confidence {
    val kinds = releases.map { it.candidate.identity?.kind ?: MatchKind.UNKNOWN }
    val content = releases.first().candidate.content
    val identical = releases.size > 1 && content != null && releases.all { it.candidate.content == content }
    return when {
        kinds.any { it == MatchKind.NAME || it == MatchKind.UNHASHED } -> Confidence.NAME
        kinds.all { it == MatchKind.HASH || it == MatchKind.ARCADE } || identical -> Confidence.HASH
        else -> Confidence.UNKNOWN
    }
}

private class UnionFind(
    size: Int,
) {
    private val parent = IntArray(size) { it }

    fun find(i: Int): Int {
        var root = i
        while (parent[root] != root) root = parent[root]
        var node = i
        while (parent[node] != root) {
            val next = parent[node]
            parent[node] = root
            node = next
        }
        return root
    }

    fun union(
        a: Int,
        b: Int,
    ) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) parent[maxOf(ra, rb)] = minOf(ra, rb)
    }
}
