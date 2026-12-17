package io.github.theprismsystem.romnibus.core.view

import io.github.theprismsystem.romnibus.core.hash.AltKind
import io.github.theprismsystem.romnibus.core.hash.Container
import io.github.theprismsystem.romnibus.core.hash.EntryHash
import io.github.theprismsystem.romnibus.core.identify.Identity
import io.github.theprismsystem.romnibus.core.identify.MatchKind
import io.github.theprismsystem.romnibus.core.identify.SetStatus
import io.github.theprismsystem.romnibus.core.library.FileKind

/**
 * A row of the library table: a ROM, disc sheet, playlist or game folder. A sheet's [size] includes its tracks', and
 * [hashes] is the file's largest entry.
 */
data class LibraryRow(
    val fileId: Long,
    val rootId: Long,
    val folder: String,
    val relPath: String,
    val kind: FileKind,
    val container: Container,
    val hashes: EntryHash?,
    val title: String,
    val matched: Boolean,
    val regions: List<String>,
    val languages: List<String>,
    val size: Long,
    val remark: Remark?,
    val identity: Identity?,
)

/** The one thing the Remarks column says about a row, the first that applies in the order declared here. */
sealed interface Remark {
    data class Unreadable(
        val message: String,
    ) : Remark

    data class Misfiled(
        val folder: String,
    ) : Remark

    data object NoMatch : Remark

    data object NotChecked : Remark

    data object NameOnly : Remark

    data object SetIncomplete : Remark

    data object NeedsParent : Remark

    data object Headerless : Remark

    data object ByteOrder : Remark

    companion object {
        /** The remark for a file that failed with [error] or was identified as [identity], if any. */
        fun of(
            error: String?,
            identity: Identity?,
        ): Remark? =
            error?.let(::Unreadable)
                ?: identity?.misfile?.let { Misfiled(it.targetFolder) }
                ?: identity?.let(::fromIdentity)

        private fun fromIdentity(identity: Identity): Remark? =
            when (identity.kind) {
                MatchKind.UNKNOWN -> NoMatch
                MatchKind.UNHASHED -> NotChecked
                MatchKind.NAME -> NameOnly
                MatchKind.HASH, MatchKind.ARCADE ->
                    identity.arcade?.status?.let(::fromStatus)
                        ?: identity.altKind?.let(::fromAlt)
            }

        private fun fromStatus(status: SetStatus): Remark? =
            when (status) {
                is SetStatus.Incomplete -> SetIncomplete
                SetStatus.SplitNeedsParent -> NeedsParent
                SetStatus.Unknown -> NameOnly
                SetStatus.Complete -> null
            }

        private fun fromAlt(alt: AltKind): Remark =
            when (alt) {
                is AltKind.Headerless -> Headerless
                AltKind.N64Normalized -> ByteOrder
            }
    }
}

/** Where a remark comes in precedence, 0 first. */
internal val Remark.rank: Int
    get() =
        when (this) {
            is Remark.Unreadable -> 0
            is Remark.Misfiled -> 1
            Remark.NoMatch -> 2
            Remark.NotChecked -> 3
            Remark.NameOnly -> 4
            Remark.SetIncomplete -> 5
            Remark.NeedsParent -> 6
            Remark.Headerless -> 7
            Remark.ByteOrder -> 8
        }
