package io.github.theprismsystem.romnibus.core.pack

/** What a check for a newer data pack found. */
sealed interface PackCheck {
    data object UpToDate : PackCheck

    /** The newest pack has [files] the library wants. */
    data class Available(
        val release: PackRelease,
        val files: List<PackFile>,
    ) : PackCheck
}
