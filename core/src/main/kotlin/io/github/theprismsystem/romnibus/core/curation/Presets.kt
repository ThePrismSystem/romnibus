package io.github.theprismsystem.romnibus.core.curation

/** The profiles a user starts from. */
object Presets {
    private val DEMOTED = setOf(CategoryGroup.DUMP, CategoryGroup.RELEASE)

    /** Categories PropeR's collection leaves out. */
    private val PROPER_DROPS =
        setOf(
            Category.ADD_ON,
            Category.APPLICATION,
            Category.BAD_DUMP,
            Category.BIOS,
            Category.COVERDISC,
            Category.BONUS_DISC,
            Category.DEMO,
            Category.KIOSK,
            Category.SAMPLE,
            Category.MANUAL,
            Category.MULTIMEDIA,
            Category.PIRATE,
            Category.PROTO,
            Category.BETA,
            Category.PREPRODUCTION,
            Category.UNLICENSED,
            Category.VIDEO,
        )

    /** English first's rule for [category]: dumps and release kinds rank below games, the rest stay. */
    fun defaultRule(category: Category): CategoryRule =
        if (category.group in DEMOTED) CategoryRule.DEMOTE else CategoryRule.KEEP

    fun profile(preset: Preset): Profile =
        when (preset) {
            Preset.ENGLISH_FIRST ->
                base(preset, listOf("USA", "World", "Europe", "UK", "Australia", "Canada", "*", "Japan"), listOf("En"))
            Preset.EVERY_REGION ->
                base(
                    preset,
                    listOf(
                        "USA",
                        "World",
                        "Canada",
                        "Europe",
                        "UK",
                        "Australia",
                        "New Zealand",
                        "Singapore",
                        "Ireland",
                        "Japan",
                        "Asia",
                        "*",
                    ),
                    emptyList(),
                ).copy(categories = rules { if (it in PROPER_DROPS) CategoryRule.DROP else defaultRule(it) })
            Preset.USA -> base(preset, listOf("USA", "World"), listOf("En")).copy(regionMode = ListMode.FILTER)
            Preset.EUROPE ->
                base(
                    preset,
                    listOf(
                        "Europe",
                        "UK",
                        "World",
                        "Germany",
                        "France",
                        "Spain",
                        "Italy",
                        "Netherlands",
                        "Sweden",
                        "Australia",
                        "*",
                    ),
                    listOf("En", "De", "Fr", "Es", "It"),
                )
            Preset.JAPAN -> base(preset, listOf("Japan", "World", "Asia", "*"), listOf("Ja", "En"))
        }

    private fun rules(rule: (Category) -> CategoryRule) = Category.entries.associateWith(rule)

    private fun base(
        preset: Preset,
        regions: List<String>,
        languages: List<String>,
    ) = Profile(
        preset = preset,
        categories = rules(::defaultRule),
        regions = regions,
        regionMode = ListMode.PRIORITY,
        languages = languages,
        languageMode = ListMode.PRIORITY,
        keepWithoutLanguage = true,
        criteria = Criterion.entries,
        criteriaBySystem = emptyMap(),
        revisions = RevisionPreference.NEWEST,
        preferRereleases = false,
    )
}
