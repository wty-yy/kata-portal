package io.katastack.portal.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageColorParserTest {

    @Test
    fun `parses 3-digit, 4-digit, 6-digit, and 8-digit CSS hex colors`() {
        assertEquals(0xFFFFFFFF.toInt(), PageColorParser.parseCssColorToArgb("#fff"))
        assertEquals(0xFF000000.toInt(), PageColorParser.parseCssColorToArgb("#000"))
        assertEquals(0xFF112233.toInt(), PageColorParser.parseCssColorToArgb("#123"))
        assertEquals(0xFF0F172A.toInt(), PageColorParser.parseCssColorToArgb("  #0F172A  "))
        assertEquals(0xFF1E293B.toInt(), PageColorParser.parseCssColorToArgb("#1e293bff"))
        assertEquals(0xFF112233.toInt(), PageColorParser.parseCssColorToArgb("#123f"))

        // Transparent / near-transparent hex ignored
        assertNull(PageColorParser.parseCssColorToArgb("#1e293b00"))
        assertNull(PageColorParser.parseCssColorToArgb("#1e293b10"))
        assertNull(PageColorParser.parseCssColorToArgb("#fff0"))
    }

    @Test
    fun `parses comma-separated and CSS Color 4 rgb and rgba functions`() {
        assertEquals(0xFF18181B.toInt(), PageColorParser.parseCssColorToArgb("rgb(24, 24, 27)"))
        assertEquals(0xFFF8FAFC.toInt(), PageColorParser.parseCssColorToArgb("rgba(248, 250, 252, 1)"))
        assertEquals(0xFF0B0F17.toInt(), PageColorParser.parseCssColorToArgb("rgba(11, 15, 23, 0.92)"))
        assertEquals(0xFF3B82F6.toInt(), PageColorParser.parseCssColorToArgb("rgb(59 130 246 / 0.85)"))
        assertEquals(0xFF3B82F6.toInt(), PageColorParser.parseCssColorToArgb("rgb(59 130 246 / 80%)"))
        assertEquals(0xFFFF8000.toInt(), PageColorParser.parseCssColorToArgb("rgb(100%, 50%, 0%)"))
        assertEquals(0xFF000000.toInt(), PageColorParser.parseCssColorToArgb("black"))
        assertEquals(0xFFFFFFFF.toInt(), PageColorParser.parseCssColorToArgb("WHITE"))
    }

    @Test
    fun `returns null for transparent, near-transparent, and invalid inputs`() {
        assertNull(PageColorParser.parseCssColorToArgb(null))
        assertNull(PageColorParser.parseCssColorToArgb(""))
        assertNull(PageColorParser.parseCssColorToArgb("transparent"))
        assertNull(PageColorParser.parseCssColorToArgb("rgba(0, 0, 0, 0)"))
        assertNull(PageColorParser.parseCssColorToArgb("rgba(255, 255, 255, 0.1)"))
        assertNull(PageColorParser.parseCssColorToArgb("rgb(255 255 255 / 10%)"))
        assertNull(PageColorParser.parseCssColorToArgb("hsl(210, 50%, 50%)"))
        assertNull(PageColorParser.parseCssColorToArgb("#12345"))
        assertNull(PageColorParser.parseCssColorToArgb("#zzzzzz"))
        assertNull(PageColorParser.parseCssColorToArgb("rgb(10, 20)"))
        assertNull(PageColorParser.parseCssColorToArgb("not-a-color"))
    }
}
