package io.github.theprismsystem.romnibus.library

/**
 * Keeps the search field and the view's search apart while the view catches up. The field sends each change to the
 * view, which echoes it back later; an echo must not put back text the user has typed past. A search the field didn't
 * send, such as one from the controller keyboard or a reset, replaces the field's text.
 */
class SearchEchoes(
    start: String,
) {
    private var last = start
    private val waiting = ArrayDeque<String>()

    /** Whether the field's [text] is new, and so goes to the view; it's then awaited back. */
    fun typed(text: String): Boolean {
        if (text == last) return false
        last = text
        waiting.addLast(text)
        return true
    }

    /**
     * Whether the view's [search] came from elsewhere and so replaces the field's text. An echo, and any older echo
     * the view skipped on its way to it, is let go.
     */
    fun fromElsewhere(search: String): Boolean {
        val echo = waiting.indexOf(search)
        val elsewhere = echo < 0 && search != last
        when {
            echo >= 0 -> repeat(echo + 1) { waiting.removeFirst() }
            elsewhere -> {
                waiting.clear()
                last = search
            }
        }
        return elsewhere
    }
}
