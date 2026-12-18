package io.github.theprismsystem.romnibus.core.pack

/** What a check for a newer data pack found. */
sealed interface PackCheck {
    data object UpToDate : PackCheck

    /**
     * The newest pack has [files] the library wants. [platforms] names the library's platforms that get a DAT, clone
     * list or metadata file, each once, and [editionRules] is true when Retool's edition tables are among the files.
     */
    data class Available(
        val release: PackRelease,
        val files: List<PackFile>,
        val platforms: List<String>,
        val editionRules: Boolean,
    ) : PackCheck
}
