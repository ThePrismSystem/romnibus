package io.github.theprismsystem.romnibus.library

import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.view.Column
import io.github.theprismsystem.romnibus.core.view.QuickFilter
import io.github.theprismsystem.romnibus.core.view.Remark
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LabelsTest {
    private val locale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.US)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    @Test
    fun everyRemarkSaysWhatsWrong() {
        assertEquals(Phrase(R.string.remark_unreadable, "Disk full"), Remark.Unreadable("Disk full").phrase)
        assertEquals(Phrase(R.string.remark_misfiled, "gba"), Remark.Misfiled("gba").phrase)
        assertEquals(Phrase(R.string.remark_no_match), Remark.NoMatch.phrase)
        assertEquals(Phrase(R.string.remark_not_checked), Remark.NotChecked.phrase)
        assertEquals(Phrase(R.string.remark_name_only), Remark.NameOnly.phrase)
        assertEquals(Phrase(R.string.remark_set_incomplete), Remark.SetIncomplete.phrase)
        assertEquals(Phrase(R.string.remark_needs_parent), Remark.NeedsParent.phrase)
        assertEquals(Phrase(R.string.remark_headerless), Remark.Headerless.phrase)
        assertEquals(Phrase(R.string.remark_byte_order), Remark.ByteOrder.phrase)
    }

    @Test
    fun columnsFiltersAndJobStatesHaveNames() {
        assertEquals(
            listOf(
                R.string.column_game,
                R.string.column_region,
                R.string.column_language,
                R.string.column_size,
                R.string.column_remarks,
            ),
            Column.entries.map { it.label },
        )
        assertEquals(
            listOf(R.string.quick_matched, R.string.quick_unmatched, R.string.quick_misfiled),
            QuickFilter.entries.map { it.label },
        )
        assertEquals(
            mapOf(
                JobState.QUEUED to R.string.job_waiting,
                JobState.RUNNING to R.string.job_running,
                JobState.PAUSED to R.string.job_paused,
                JobState.FAILED to R.string.job_failed,
                JobState.DONE to R.string.job_done,
            ),
            JobState.entries.associateWith { it.label },
        )
    }

    @Test
    fun sizesUseTheLargestUnitUnderAThousandAndTwentyFour() {
        assertEquals(Phrase(R.string.size_bytes, "512"), sizePhrase(512))
        assertEquals(Phrase(R.string.size_kb, "1.0"), sizePhrase(1024))
        assertEquals(Phrase(R.string.size_mb, "3.0"), sizePhrase(3L * 1024 * 1024))
        assertEquals(Phrase(R.string.size_mb, "1.5"), sizePhrase(1536L * 1024))
        assertEquals(Phrase(R.string.size_gb, "4.5"), sizePhrase(4608L * 1024 * 1024))
        // Gigabytes are the largest unit, so a larger size stays in them.
        assertEquals(Phrase(R.string.size_gb, "2,048.0"), sizePhrase(2048L * 1024 * 1024 * 1024))
    }

    @Test
    fun aFormatNamesTheKindOfFileOrItsContainer() {
        assertEquals(R.string.format_raw, formatOf(FileKind.ROM, Container.RAW))
        assertEquals(R.string.format_zip, formatOf(FileKind.ROM, Container.ZIP))
        assertEquals(R.string.format_7z, formatOf(FileKind.TRACK, Container.SEVEN_ZIP))
        assertEquals(R.string.format_chd, formatOf(FileKind.ROM, Container.CHD))
        assertEquals(R.string.format_disc, formatOf(FileKind.DISC_SHEET, Container.RAW))
        assertEquals(R.string.format_playlist, formatOf(FileKind.PLAYLIST, Container.RAW))
        assertEquals(R.string.format_folder, formatOf(FileKind.GAME_FOLDER, Container.RAW))
    }

    @Test
    fun aMatchSaysHowAndInWhichDat() {
        val dat = "Nintendo - Super Nintendo Entertainment System"
        assertEquals(Phrase(R.string.match_hash_in, dat), matchPhrase(Identity(MatchKind.HASH), dat))
        assertEquals(Phrase(R.string.match_arcade_in, dat), matchPhrase(Identity(MatchKind.ARCADE), dat))
        assertEquals(Phrase(R.string.match_name_in, dat), matchPhrase(Identity(MatchKind.NAME), dat))
        assertEquals(Phrase(R.string.match_hash), matchPhrase(Identity(MatchKind.HASH), null))
        assertEquals(Phrase(R.string.match_arcade), matchPhrase(Identity(MatchKind.ARCADE), null))
        assertEquals(Phrase(R.string.match_name), matchPhrase(Identity(MatchKind.NAME), null))
        assertEquals(Phrase(R.string.match_none), matchPhrase(Identity(MatchKind.UNKNOWN), dat))
        assertEquals(Phrase(R.string.match_none), matchPhrase(null, dat))
        assertEquals(Phrase(R.string.match_unhashed), matchPhrase(Identity(MatchKind.UNHASHED), dat))
    }
}
