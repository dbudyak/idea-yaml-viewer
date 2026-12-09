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

    @Test
    fun `tooltipHtml escapes html`() {
        val html = ValueText.tooltipHtml("<b>a & \"b\"</b>", null)
        assertTrue(html, html.contains("&lt;b&gt;a &amp; &quot;b&quot;&lt;/b&gt;"))
        assertFalse(html, html.contains("<b>"))
    }

    @Test
    fun `tooltipHtml keeps line breaks`() {
        val html = ValueText.tooltipHtml("a\r\nb\n", null)
        assertTrue(html, html.contains("a<br>b</body>"))
    }

    @Test
    fun `tooltipHtml width style only when wrapping`() {
        assertTrue(ValueText.tooltipHtml("a", 600).contains("width: 600px"))
        assertFalse(ValueText.tooltipHtml("a", null).contains("width"))
    }

    @Test
    fun `tooltipHtml caps huge values`() {
        val html = ValueText.tooltipHtml("x".repeat(5000 + 1234), null)
        assertTrue(html.contains("x".repeat(5000) + "… (1234 more characters)"))
        assertFalse(html.contains("x".repeat(5001)))
    }
}
