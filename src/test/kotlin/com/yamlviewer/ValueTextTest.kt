package com.yamlviewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValueTextTest {
    private val tenPx: (String) -> Int = { it.length * 10 }

    @Test
    fun `singleLine leaves plain text alone`() = assertEquals("abc", ValueText.singleLine("abc"))

    @Test
    fun `singleLine marks inner line breaks`() = assertEquals("a ⏎ b ⏎ c", ValueText.singleLine("a\nb\nc"))

    @Test
    fun `singleLine drops trailing break from block scalar`() = assertEquals("a ⏎ b", ValueText.singleLine("a\nb\n"))

    @Test
    fun `singleLine treats CRLF and CR as one break`() = assertEquals("a ⏎ b ⏎ c", ValueText.singleLine("a\r\nb\rc"))

    @Test
    fun `singleLine of empty is empty`() = assertEquals("", ValueText.singleLine(""))

    @Test
    fun `fitToWidth keeps text that fits`() =
        assertEquals("abcdefghij", ValueText.fitToWidth("abcdefghij", 100, tenPx))

    @Test
    fun `fitToWidth cuts with ellipsis`() = assertEquals("abcd…", ValueText.fitToWidth("abcdefghij", 50, tenPx))

    @Test
    fun `fitToWidth returns ellipsis when nothing fits`() =
        assertEquals("…", ValueText.fitToWidth("abcdefghij", 5, tenPx))

    @Test
    fun `fitToWidth with zero or negative width returns ellipsis`() {
        assertEquals("…", ValueText.fitToWidth("abc", 0, tenPx))
        assertEquals("…", ValueText.fitToWidth("abc", -20, tenPx))
    }

    @Test
    fun `fitToWidth does not split surrogate pair`() =
        assertEquals("ab…", ValueText.fitToWidth("ab😀cd", 40, tenPx))

    @Test
    fun `fitToWidth handles 100k value`() {
        val big = "x".repeat(100_000)
        assertEquals("x".repeat(9) + "…", ValueText.fitToWidth(big, 100, tenPx))
    }

    private val wide = Int.MAX_VALUE

    @Test
    fun `tooltipHtml escapes html`() {
        val html = ValueText.tooltipHtml("<b>a & \"b\"</b>", wide, tenPx)
        assertTrue(html, html.contains("&lt;b&gt;a&nbsp;&amp;&nbsp;&quot;b&quot;&lt;/b&gt;"))
        assertFalse(html, html.contains("<b>"))
    }

    @Test
    fun `tooltipHtml keeps line breaks`() {
        val html = ValueText.tooltipHtml("a\r\nb\n", wide, tenPx)
        assertEquals("<html><body>a<br>b</body></html>", html)
    }

    @Test
    fun `tooltipHtml keeps indentation`() {
        val html = ValueText.tooltipHtml("list:\n  - item", wide, tenPx)
        assertTrue(html, html.contains("list:<br>&nbsp;&nbsp;-&nbsp;item"))
    }

    @Test
    fun `tooltipHtml wraps words at max width`() {
        // 10 px per char, 50 px per line: "aaa bbb ccc" -> "aaa", "bbb", "ccc"
        assertEquals("<html><body>aaa<br>bbb<br>ccc</body></html>", ValueText.tooltipHtml("aaa bbb ccc", 50, tenPx))
    }

    @Test
    fun `tooltipHtml breaks long unbroken run by characters`() {
        assertEquals("<html><body>xxxx<br>xxxx<br>xx</body></html>", ValueText.tooltipHtml("x".repeat(10), 40, tenPx))
    }

    @Test
    fun `tooltipHtml does not split surrogate pair when breaking`() {
        // "ab😀cd" at 30 px: "ab" (pair would not fit after it), "😀c", "d"
        assertEquals("<html><body>ab<br>\uD83D\uDE00c<br>d</body></html>", ValueText.tooltipHtml("ab\uD83D\uDE00cd", 30, tenPx))
    }

    @Test
    fun `tooltipHtml leaves lines that fit untouched`() {
        assertEquals("<html><body>abc&nbsp;def</body></html>", ValueText.tooltipHtml("abc def", 70, tenPx))
    }

    @Test
    fun `tooltipHtml caps huge values`() {
        val html = ValueText.tooltipHtml("x".repeat(5000 + 1234), wide, tenPx)
        assertTrue(html.contains("x".repeat(5000) + "…&nbsp;(1234&nbsp;more&nbsp;characters)"))
        assertFalse(html.contains("x".repeat(5001)))
    }

    @Test
    fun `tooltipHtml caps number of lines`() {
        val html = ValueText.tooltipHtml((1..100).joinToString("\n") { "l$it" }, wide, tenPx)
        assertTrue(html, html.contains("l39<br>…&nbsp;(61&nbsp;more&nbsp;lines)</body>"))
        assertFalse(html, html.contains("l40"))
        assertEquals(ValueText.MAX_TOOLTIP_LINES, html.split("<br>").size)
    }

    @Test
    fun `tooltipHtml line cap counts wrapped lines`() {
        // 1000 chars, 4 per line = 250 lines -> 39 shown + "211 more lines"
        val html = ValueText.tooltipHtml("x".repeat(1000), 40, tenPx)
        assertTrue(html, html.endsWith("xxxx<br>…&nbsp;(211&nbsp;more&nbsp;lines)</body></html>"))
    }

    @Test
    fun `rowText with unknown width is the single line form`() =
        assertEquals("a ⏎ b", ValueText.rowText("a\nb\n", Int.MAX_VALUE, tenPx))

    @Test
    fun `rowText cuts huge value with ellipsis`() =
        assertEquals("x".repeat(9) + "…", ValueText.rowText("x".repeat(100_000), 100, tenPx))

    @Test
    fun `rowText measures only a bounded prefix of huge values`() {
        var longest = 0
        val recording: (String) -> Int = { longest = maxOf(longest, it.length); it.length * 10 }
        ValueText.rowText("x".repeat(100_000), 100, recording)
        assertTrue("measured a string of $longest chars", longest <= 3 * 101 + 1)
    }

    @Test
    fun `rowText marks line break inside measured prefix of huge value`() =
        assertEquals("ab ⏎ …", ValueText.rowText("ab\n" + "c".repeat(1000), 60, tenPx))

    @Test
    fun `showsInFull when shown equals value`() = assertTrue(ValueText.showsInFull("abc", "abc"))

    @Test
    fun `showsInFull ignores trailing line break of block scalar`() =
        assertTrue(ValueText.showsInFull("short text", "short text\n"))

    @Test
    fun `showsInFull is false for marked inner line breaks`() = assertFalse(ValueText.showsInFull("a ⏎ b", "a\nb"))

    @Test
    fun `showsInFull is false for cut value`() = assertFalse(ValueText.showsInFull("ab…", "abcd"))
}
