package dev.n88badge.app.ui.folders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which folder chips the start screen shows on its one line; the plus must never be pushed out. */
class FolderChipsTest {
    private val gap = 8
    private val all = 56
    private val more = 92
    private val new = 53
    private val least = 84

    private fun row(names: List<Int>, chosen: Int = -1, width: Int = 352, scale: Int = 1) =
        foldersInSight(names, chosen, all * scale, more * scale, new, gap, width, least)

    /** Lines that the chips take, wrapped like on the screen. */
    private fun lines(names: List<Int>, row: FolderRow, width: Int, scale: Int = 1): Int {
        val widths = listOf(all * scale) + row.shown.map { names[it].coerceAtMost(row.longest) } +
            (if (row.shown.size < names.size) listOf(more * scale) else emptyList()) + new
        var line = 1
        var x = 0
        widths.forEachIndexed { i, w ->
            if (i > 0 && x + gap + w > width) { line++; x = w } else x += (if (i > 0) gap else 0) + w
        }
        return line
    }

    @Test
    fun `a few folders are all shown`() {
        assertEquals(listOf(0, 1), row(listOf(80, 70)).shown)
        assertEquals(emptyList<Int>(), row(emptyList()).shown)
    }

    @Test
    fun `everything stays on one line, however many folders there are and whichever is chosen`() {
        for (count in 1..40) for (width in listOf(330, 352, 380)) for (chosen in -1 until count) {
            val names = List(count) { 60 + it * 37 % 190 }
            val row = row(names, chosen, width)
            assertEquals("$count folders on $width, chosen $chosen", 1, lines(names, row, width))
            if (chosen >= 0) assertTrue("folder $chosen of $count", chosen in row.shown)
        }
    }

    @Test
    fun `very large text takes a second line instead of cutting names to nothing`() {
        val names = List(12) { 180 }
        val row = row(names, chosen = 7, width = 288, scale = 2)
        assertTrue(7 in row.shown)
        assertTrue(lines(names, row, 288, scale = 2) <= 2)
        assertTrue(row.longest >= least)
    }

    @Test
    fun `a long name is only cut when it has to be`() {
        assertTrue(row(listOf(220)).longest >= 220)
        val cut = row(listOf(300, 80, 80, 80), chosen = 0)
        assertTrue(0 in cut.shown)
        assertTrue(cut.longest in least..299)
    }

    @Test
    fun `the first folders keep their order`() {
        val shown = row(List(20) { 60 }, chosen = 15).shown
        assertEquals(shown.sorted(), shown)
        assertEquals(15, shown.last())
    }
}
