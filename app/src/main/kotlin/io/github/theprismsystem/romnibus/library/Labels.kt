package io.github.theprismsystem.romnibus.library

import androidx.annotation.StringRes
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.library.FileKind
import io.github.theprismsystem.romnibus.core.view.Column
import io.github.theprismsystem.romnibus.core.view.QuickFilter
import io.github.theprismsystem.romnibus.core.view.Remark
import java.text.NumberFormat

/** What the Remarks column says about a row. */
val Remark.phrase: Phrase
    get() =
        when (this) {
            is Remark.Unreadable -> Phrase(R.string.remark_unreadable, message)
            is Remark.Misfiled -> Phrase(R.string.remark_misfiled, folder)
            Remark.NoMatch -> Phrase(R.string.remark_no_match)
            Remark.NotChecked -> Phrase(R.string.remark_not_checked)
            Remark.NameOnly -> Phrase(R.string.remark_name_only)
            Remark.SetIncomplete -> Phrase(R.string.remark_set_incomplete)
            Remark.NeedsParent -> Phrase(R.string.remark_needs_parent)
            Remark.Headerless -> Phrase(R.string.remark_headerless)
            Remark.ByteOrder -> Phrase(R.string.remark_byte_order)
        }

/** The column's header, and its name in the Filter panel. */
@get:StringRes
val Column.label: Int
    get() =
        when (this) {
            Column.GAME -> R.string.column_game
            Column.REGION -> R.string.column_region
            Column.LANGUAGE -> R.string.column_language
            Column.SIZE -> R.string.column_size
            Column.REMARKS -> R.string.column_remarks
        }

@get:StringRes
val QuickFilter.label: Int
    get() =
        when (this) {
            QuickFilter.MATCHED -> R.string.quick_matched
            QuickFilter.UNMATCHED -> R.string.quick_unmatched
            QuickFilter.MISFILED -> R.string.quick_misfiled
        }

/** What the Jobs panel says a job is doing. */
@get:StringRes
val JobState.label: Int
    get() =
        when (this) {
            JobState.QUEUED -> R.string.job_waiting
            JobState.RUNNING -> R.string.job_running
            JobState.PAUSED -> R.string.job_paused
            JobState.FAILED -> R.string.job_failed
            JobState.DONE -> R.string.job_done
        }

private const val UNIT = 1024.0
private val UNITS = listOf(R.string.size_kb, R.string.size_mb, R.string.size_gb)

/** A file size in the largest unit that keeps it at or over 1, to one decimal; under a kilobyte, in bytes. */
fun sizePhrase(bytes: Long): Phrase {
    if (bytes < UNIT) return Phrase(R.string.size_bytes, NumberFormat.getIntegerInstance().format(bytes))
    var value = bytes / UNIT
    var unit = 0
    while (value >= UNIT && unit < UNITS.lastIndex) {
        value /= UNIT
        unit++
    }
    val figures =
        NumberFormat.getNumberInstance().apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    return Phrase(UNITS[unit], figures.format(value))
}

/** What kind of file a row is: a sheet, playlist or folder by its kind, and a ROM or track by its container. */
@StringRes
fun formatOf(
    kind: FileKind,
    container: Container,
): Int =
    when (kind) {
        FileKind.DISC_SHEET -> R.string.format_disc
        FileKind.PLAYLIST -> R.string.format_playlist
        FileKind.GAME_FOLDER -> R.string.format_folder
        FileKind.ROM, FileKind.TRACK ->
            when (container) {
                Container.RAW -> R.string.format_raw
                Container.ZIP -> R.string.format_zip
                Container.SEVEN_ZIP -> R.string.format_7z
                Container.CHD -> R.string.format_chd
            }
    }

/** How a row was matched, and in the platform's [dat] when it names one. */
fun matchPhrase(
    identity: Identity?,
    dat: String?,
): Phrase =
    when (identity?.kind) {
        null, MatchKind.UNKNOWN -> Phrase(R.string.match_none)
        MatchKind.UNHASHED -> Phrase(R.string.match_unhashed)
        MatchKind.HASH -> dat?.let { Phrase(R.string.match_hash_in, it) } ?: Phrase(R.string.match_hash)
        MatchKind.ARCADE -> dat?.let { Phrase(R.string.match_arcade_in, it) } ?: Phrase(R.string.match_arcade)
        MatchKind.NAME -> dat?.let { Phrase(R.string.match_name_in, it) } ?: Phrase(R.string.match_name)
    }
