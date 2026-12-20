package dev.n88badge.app.ui.theme

import androidx.compose.ui.graphics.Color
import dev.n88badge.app.data.Accent
import dev.n88badge.app.data.Ink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The colours the user can choose must stay readable without further thought. */
class ContrastTest {
    private val page = Color(0xFFF5F1E8)
    private val night = Color(0xFF2E3832)
    private val mixed = listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFE066, 0xFF777777, 0xFFE91E63, 0xFF2A4B8D, 0xFF00FF00).map { it.toInt() }

    @Test
    fun `automatic text reads well on every accent`() {
        for (dark in listOf(false, true)) for (accent in Accent.entries.indices + mixed) {
            val fill = accentColor(accent, dark)
            val ratio = contrast(inkOn(fill, Ink.AUTO), fill)
            // between the two text colours no tone in the middle gets further than 3.9
            assertTrue("$accent dark=$dark $ratio", ratio >= if (accent in Accent.entries.indices) TEXT_CONTRAST else 3.9f)
        }
    }

    @Test
    fun `text buttons and edges reach their contrast in both themes`() {
        for ((dark, on) in listOf(false to page, true to night)) for (accent in Accent.entries.indices + mixed) {
            val color = accentColor(accent, dark)
            assertTrue(contrast(readable(color, on, TEXT_CONTRAST), on) >= TEXT_CONTRAST)
            assertTrue(contrast(readable(color, on, EDGE_CONTRAST), on) >= EDGE_CONTRAST)
        }
    }

    @Test
    fun `a colour that is readable already stays as it is`() {
        assertEquals(Color(0xFF633B54), readable(Color(0xFF633B54), page, TEXT_CONTRAST))
    }

    @Test
    fun `a mixed colour is the same by day and by night, the presets are not`() {
        for (c in mixed) assertEquals(accentColor(c, dark = false), accentColor(c, dark = true))
        for (a in Accent.entries.indices) assertNotEquals(accentColor(a, dark = false), accentColor(a, dark = true))
    }
}
