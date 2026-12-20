package dev.n88badge.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorChoiceTest {
    private val names = Accent.entries.map { it.name }

    @Test
    fun `presets and mixed colours come back as they were stored`() {
        for (choice in names.indices.toList() + listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF0A0B0C.toInt(), 0xFF633B54.toInt())) {
            assertEquals(choice, colorFromText(colorToText(choice, names), names))
        }
    }

    @Test
    fun `settings from before mixed colours stay valid`() {
        assertEquals(Accent.PLUM.ordinal, colorFromText("PLUM", names))
        assertEquals(Accent.PINE.ordinal, colorFromText(null, names))
        assertEquals(Accent.PINE.ordinal, colorFromText("gone", names))
        assertEquals(Accent.PINE.ordinal, colorFromText("#12", names))
    }

    @Test
    fun `a mixed colour is never mistaken for a preset`() {
        assertTrue(isOwnColor(parseHex("000000")!!))
        assertTrue(isOwnColor(parseHex("ffffff")!!))
        assertFalse(isOwnColor(0))
    }

    @Test
    fun `only six hex digits are a colour`() {
        for (bad in listOf(null, "", "12345", "1234567", "12345G", "-12345")) assertNull(bad, parseHex(bad))
    }
}
