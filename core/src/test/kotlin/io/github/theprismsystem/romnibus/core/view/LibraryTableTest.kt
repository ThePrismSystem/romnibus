package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.Misfile
import io.github.theprismsystem.romnibus.core.identify.MisfileReason
import io.github.theprismsystem.romnibus.core.library.FileKind
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryTableTest {
    private var nextId = 0L

    private fun row(
        title: String,
        relPath: String = "$title.sfc",
        size: Long = 16,
    ) = LibraryRow(
        fileId = nextId++,
        rootId = 1,
        folder = "snes",
        relPath = relPath,
        kind = FileKind.ROM,
        container = Container.RAW,
        hashes = null,
        title = title,
        matched = true,
        regions = emptyList(),
        languages = emptyList(),
        size = size,
        remark = null,
        identity = Identity(MatchKind.HASH),
    )

    private fun titles(rows: List<LibraryRow>) = rows.map { it.title }

    private fun sorted(
        rows: List<LibraryRow>,
        vararg keys: SortKey,
    ) = LibraryTable.apply(rows, keys.toList(), emptySet(), "")

    @Test
    fun sortKeysApplyInOrder() {
        val rows = listOf(row("b", size = 1), row("a", size = 2), row("C", size = 1))
        assertEquals(listOf("a", "b", "C"), titles(sorted(rows, SortKey(Column.GAME))))
        assertEquals(listOf("C", "b", "a"), titles(sorted(rows, SortKey(Column.GAME, descending = true))))
        assertEquals(listOf("b", "C", "a"), titles(sorted(rows, SortKey(Column.SIZE), SortKey(Column.GAME))))
        assertEquals(
            listOf("a", "C", "b"),
            titles(sorted(rows, SortKey(Column.SIZE, descending = true), SortKey(Column.GAME, descending = true))),
        )
    }

    @Test
    fun pathBreaksTies() {
        val rows = listOf(row("Same", relPath = "z.sfc"), row("Same", relPath = "a.sfc"))
        assertEquals(listOf("a.sfc", "z.sfc"), sorted(rows, SortKey(Column.GAME)).map { it.relPath })
    }

    @Test
    fun rowsWithoutARegionSortLast() {
        val rows =
            listOf(
                row("none"),
                row("usa").copy(regions = listOf("USA")),
                row("eur").copy(regions = listOf("Europe", "USA")),
            )
        assertEquals(listOf("eur", "usa", "none"), titles(sorted(rows, SortKey(Column.REGION))))
        assertEquals(listOf("usa", "eur", "none"), titles(sorted(rows, SortKey(Column.REGION, descending = true))))
        assertEquals(listOf("none"), titles(sorted(listOf(row("none")), SortKey(Column.LANGUAGE))))
    }

    @Test
    fun remarksSortByPrecedenceWithNoneLast() {
        val rows =
            listOf(
                row("plain"),
                row("name").copy(remark = Remark.NameOnly),
                row("bad").copy(remark = Remark.Unreadable("x")),
            )
        assertEquals(listOf("bad", "name", "plain"), titles(sorted(rows, SortKey(Column.REMARKS))))
    }

    @Test
    fun quickFiltersKeepRowsMeetingAny() {
        val rows =
            listOf(
                row("hit"),
                row("miss").copy(matched = false, identity = Identity(MatchKind.UNKNOWN)),
                row(
                    "moved",
                ).copy(identity = Identity(MatchKind.HASH, misfile = Misfile("gba", MisfileReason.OTHER_PLATFORM_DAT))),
            )

        fun quick(vararg filters: QuickFilter) =
            titles(LibraryTable.apply(rows, listOf(SortKey(Column.GAME)), filters.toSet(), ""))
        assertEquals(listOf("hit", "miss", "moved"), quick())
        assertEquals(listOf("hit", "moved"), quick(QuickFilter.MATCHED))
        assertEquals(listOf("miss"), quick(QuickFilter.UNMATCHED))
        assertEquals(listOf("miss", "moved"), quick(QuickFilter.UNMATCHED, QuickFilter.MISFILED))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        val rows = listOf(row("Pokémon Red (USA)"), row("Tetris (World)"))
        assertEquals(listOf("Pokémon Red (USA)"), titles(LibraryTable.apply(rows, emptyList(), emptySet(), "pokemon")))
        assertEquals(listOf("Pokémon Red (USA)"), titles(LibraryTable.apply(rows, emptyList(), emptySet(), "POKÉ")))
    }

    @Test
    fun searchLooksAtThePathToo() {
        val rows = listOf(row("Game (USA)", relPath = "Hacks/game.sfc"), row("Other (USA)"))
        assertEquals(listOf("Game (USA)"), titles(LibraryTable.apply(rows, emptyList(), emptySet(), "hacks")))
    }

    @Test
    fun lettersAreAToZOrHash() {
        assertEquals('A', LibraryTable.letterOf(row("apple")))
        assertEquals('E', LibraryTable.letterOf(row("Élan")))
        assertEquals('#', LibraryTable.letterOf(row("1942")))
        assertEquals('#', LibraryTable.letterOf(row("")))
    }

    @Test
    fun jumpGoesToTheNextLetterWithRows() {
        val rows = listOf(row("1942"), row("Alpha"), row("Apple"), row("Car"), row("Delta"))
        assertEquals(1, LibraryTable.jump(rows, 0, 1))
        assertEquals(3, LibraryTable.jump(rows, 1, 1))
        assertEquals(3, LibraryTable.jump(rows, 2, 1))
        assertEquals(1, LibraryTable.jump(rows, 3, -1))
        assertEquals(0, LibraryTable.jump(rows, 2, -1))
        assertEquals(0, LibraryTable.jump(rows, 1, -1))
    }

    @Test
    fun jumpStaysAtTheEnds() {
        val rows = listOf(row("Alpha"), row("Apple"), row("Car"))
        assertEquals(2, LibraryTable.jump(rows, 2, 1))
        assertEquals(0, LibraryTable.jump(rows, 0, -1))
        assertEquals(1, LibraryTable.jump(rows, 1, -1))
        assertEquals(0, LibraryTable.jump(emptyList(), 0, 1))
    }

    @Test
    fun theGameSortAgreesWithTheLetters() {
        val rows = listOf(row("Zelda"), row("École"), row("~Tilde"), row("Alpha"), row("ドラえもん"), row("1942"))
        val sorted = sorted(rows, SortKey(Column.GAME))
        assertEquals(listOf("1942", "~Tilde", "ドラえもん", "Alpha", "École", "Zelda"), titles(sorted))
        assertEquals(4, LibraryTable.jump(sorted, 3, 1))
        assertEquals(
            listOf("Zelda", "École", "Alpha", "ドラえもん", "~Tilde", "1942"),
            titles(sorted(rows, SortKey(Column.GAME, descending = true))),
        )
    }
}
