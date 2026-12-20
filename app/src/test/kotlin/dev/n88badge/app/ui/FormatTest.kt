package dev.n88badge.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun `sizes lose the decimal from ten megabytes on`() {
        assertEquals("540\u00A0KB", formatSize(540 * 1024))
        assertEquals("1,5\u00A0MB", formatSize(1536 * 1024))
        assertEquals("64\u00A0MB", formatSize(64L * 1024 * 1024))
    }

    @Test
    fun `lengths are seconds up to a minute`() {
        assertEquals("3\u00A0Sek.", formatLength(3_000))
        assertEquals("59\u00A0Sek.", formatLength(59_400))
        assertEquals("1:00\u00A0Min.", formatLength(59_600))
        assertEquals("1:12\u00A0Min.", formatLength(72_000))
    }
}
