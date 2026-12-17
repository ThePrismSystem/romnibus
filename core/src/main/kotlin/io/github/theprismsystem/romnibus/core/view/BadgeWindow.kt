package io.github.theprismsystem.romnibus.core.view

/** Which platform badges fit in the top band: the current one, then its neighbours as room allows. */
object BadgeWindow {
    /**
     * The run of badges, by index into [widths], that fits in [available] with [gap] between badges. It starts at
     * [current] (the first badge when there's none) and takes neighbours from the right and the left in turn, passing
     * over a side whose next badge doesn't fit.
     */
    fun fit(
        widths: List<Int>,
        current: Int,
        available: Int,
        gap: Int,
    ): IntRange {
        if (widths.isEmpty()) return IntRange.EMPTY
        val start = current.coerceIn(widths.indices)
        var first = start
        var last = start
        var used = widths[start]
        var rightFirst = true
        while (true) {
            val sides = if (rightFirst) listOf(last + 1, first - 1) else listOf(first - 1, last + 1)
            val next = sides.firstOrNull { it in widths.indices && used + gap + widths[it] <= available } ?: break
            used += gap + widths[next]
            if (next > last) last = next else first = next
            rightFirst = !rightFirst
        }
        return first..last
    }
}
