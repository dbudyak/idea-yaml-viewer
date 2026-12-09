package com.yamlviewer

/** Text transformations for showing scalar values in the tree and its tooltips. */
object ValueText {
    const val ELLIPSIS = "…"
    const val LINE_BREAK_MARK = " ⏎ "
    const val MAX_TOOLTIP_CHARS = 5000

    private val LINE_BREAK = Regex("\r\n|\r|\n")

    /** One-line form of [value]: trailing line breaks dropped, inner ones shown as [LINE_BREAK_MARK]. */
    fun singleLine(value: String): String =
        value.trimEnd('\r', '\n').replace(LINE_BREAK, LINE_BREAK_MARK)

    /**
     * [text] if it fits in [maxWidth] according to [measure]; otherwise the longest prefix that fits
     * together with [ELLIPSIS], never splitting a surrogate pair. Returns [ELLIPSIS] when nothing fits.
     */
    fun fitToWidth(text: String, maxWidth: Int, measure: (String) -> Int): String {
        if (maxWidth > 0 && measure(text) <= maxWidth) return text
        // Binary search for the longest prefix length whose prefix + ellipsis fits.
        var low = 0
        var high = text.length - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (measure(text.substring(0, mid) + ELLIPSIS) <= maxWidth) low = mid else high = mid - 1
        }
        var length = low
        if (length > 0 && Character.isHighSurrogate(text[length - 1])) length--
        return text.substring(0, length) + ELLIPSIS
    }

    /**
     * HTML tooltip for [value]: capped at [MAX_TOOLTIP_CHARS], escaped, line breaks kept.
     * Text wraps at [wrapWidthPx] when given.
     */
    fun tooltipHtml(value: String, wrapWidthPx: Int?): String {
        val capped = if (value.length > MAX_TOOLTIP_CHARS) {
            val cut = if (Character.isHighSurrogate(value[MAX_TOOLTIP_CHARS - 1])) MAX_TOOLTIP_CHARS - 1 else MAX_TOOLTIP_CHARS
            value.substring(0, cut) + "$ELLIPSIS (${value.length - cut} more characters)"
        } else {
            value
        }
        val body = escapeHtml(capped.trimEnd('\r', '\n')).replace(LINE_BREAK, "<br>")
        val style = if (wrapWidthPx != null) " style=\"width: ${wrapWidthPx}px\"" else ""
        return "<html><body$style>$body</body></html>"
    }

    private fun escapeHtml(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(c)
            }
        }
    }
}
