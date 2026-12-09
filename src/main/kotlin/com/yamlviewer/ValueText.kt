package com.yamlviewer

/** Text transformations for showing scalar values in the tree and its tooltips. */
object ValueText {
    const val ELLIPSIS = "…"
    const val LINE_BREAK_MARK = " ⏎ "
    const val MAX_TOOLTIP_CHARS = 5000
    /** Tooltip lines after wrapping, including the "… (N more lines)" line, so it stays on screen. */
    const val MAX_TOOLTIP_LINES = 40

    private val LINE_BREAK = Regex("\r\n|\r|\n")

    /** One-line form of [value]: trailing line breaks dropped, inner ones shown as [LINE_BREAK_MARK]. */
    fun singleLine(value: String): String =
        value.trimEnd('\r', '\n').replace(LINE_BREAK, LINE_BREAK_MARK)

    /**
     * Text for a value in a tree row: [singleLine] form cut to [maxWidth] with [fitToWidth].
     * Only a prefix of [maxWidth] + 1 characters is looked at (every glyph is at least 1px wide), so the
     * cost does not grow with the length of the value. [Int.MAX_VALUE] means the width is not known yet.
     */
    fun rowText(value: String, maxWidth: Int, measure: (String) -> Int): String {
        if (maxWidth == Int.MAX_VALUE) return singleLine(value)
        if (maxWidth <= 0) return ELLIPSIS
        val limit = maxWidth + 1
        // A prefix this long cannot fit, so fitToWidth always ends it with an ellipsis.
        val line = if (value.length <= limit) singleLine(value) else value.substring(0, limit).replace(LINE_BREAK, LINE_BREAK_MARK)
        return fitToWidth(line, maxWidth, measure)
    }

    /** True when [shown] (from [rowText]) is all of [value], ignoring trailing line breaks that rows never show. */
    fun showsInFull(shown: String, value: String): Boolean {
        var end = value.length
        while (end > 0 && (value[end - 1] == '\n' || value[end - 1] == '\r')) end--
        return shown.length == end && value.regionMatches(0, shown, 0, end)
    }

    /**
     * [text] if it fits in [maxWidth] according to [measure]; otherwise the longest prefix that fits
     * together with [ELLIPSIS], never splitting a surrogate pair. Returns [ELLIPSIS] when nothing fits.
     */
    fun fitToWidth(text: String, maxWidth: Int, measure: (String) -> Int): String {
        if (maxWidth > 0 && measure(text) <= maxWidth) return text
        return text.substring(0, longestPrefix(text, maxWidth, ELLIPSIS, measure)) + ELLIPSIS
    }

    /**
     * Length of the longest prefix of [text] that fits in [maxWidth] together with [suffix],
     * never ending between the two halves of a surrogate pair. 0 when nothing fits.
     */
    private fun longestPrefix(text: String, maxWidth: Int, suffix: String, measure: (String) -> Int): Int {
        var low = 0
        var high = text.length
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (measure(text.substring(0, mid) + suffix) <= maxWidth) low = mid else high = mid - 1
        }
        if (low > 0 && low < text.length && Character.isHighSurrogate(text[low - 1])) low--
        return low
    }

    /**
     * HTML tooltip for [value]: capped at [MAX_TOOLTIP_CHARS] and [MAX_TOOLTIP_LINES], line breaks kept, lines wrapped so none is
     * wider than [maxLineWidth] according to [measure] (at spaces, or between characters inside long runs
     * such as base64), escaped, spaces kept as non-breaking so indentation survives and HTML does not re-wrap.
     */
    fun tooltipHtml(value: String, maxLineWidth: Int, measure: (String) -> Int): String {
        val capped = if (value.length > MAX_TOOLTIP_CHARS) {
            val cut = if (Character.isHighSurrogate(value[MAX_TOOLTIP_CHARS - 1])) MAX_TOOLTIP_CHARS - 1 else MAX_TOOLTIP_CHARS
            value.substring(0, cut) + "$ELLIPSIS (${value.length - cut} more characters)"
        } else {
            value
        }
        val lines = capped.trimEnd('\r', '\n')
            .split(LINE_BREAK)
            .flatMap { wrapLine(it, maxLineWidth, measure) }
        val shown = if (lines.size > MAX_TOOLTIP_LINES) {
            lines.take(MAX_TOOLTIP_LINES - 1) + "$ELLIPSIS (${lines.size - (MAX_TOOLTIP_LINES - 1)} more lines)"
        } else {
            lines
        }
        val body = shown.joinToString("<br>") { escapeHtml(it).replace(" ", "&nbsp;") }
        return "<html><body>$body</body></html>"
    }

    private val TOKEN = Regex("\\s+|\\S+")

    private fun wrapLine(line: String, maxWidth: Int, measure: (String) -> Int): List<String> {
        if (measure(line) <= maxWidth) return listOf(line)
        val lines = mutableListOf<String>()
        var current = ""
        for (token in TOKEN.findAll(line).map { it.value }) {
            if (measure(current + token) <= maxWidth) {
                current += token
                continue
            }
            if (token.isBlank()) {
                // Break at the whitespace; it is not carried to the next line.
                if (current.isNotEmpty()) lines += current
                current = ""
                continue
            }
            if (current.isNotEmpty()) lines += current.trimEnd()
            var rest = token
            while (measure(rest) > maxWidth) {
                // At least one code point per line, even if it alone is wider than maxWidth.
                val minimum = if (rest.length > 1 && Character.isHighSurrogate(rest[0])) 2 else 1
                val length = maxOf(longestPrefix(rest, maxWidth, "", measure), minimum)
                lines += rest.substring(0, length)
                rest = rest.substring(length)
            }
            current = rest
        }
        if (current.isNotEmpty()) lines += current
        return lines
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
