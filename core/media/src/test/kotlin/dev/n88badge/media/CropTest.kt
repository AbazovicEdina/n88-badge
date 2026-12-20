package dev.n88badge.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CropTest {
    @Test fun zoomOneFillsTheShortSide() {
        val c = Crop(0.5f, 0.5f, 1f)
        assertEquals(Triple(420, 0, 1080), c.squareOf(1920, 1080))
        assertFalse(c.leavesEdge(1920, 1080))
    }

    @Test fun squareStaysInsideWhenItFits() {
        assertEquals(Triple(1380, 0, 540), Crop(1f, 0f, 2f).squareOf(1920, 1080))
    }

    @Test fun zoomedOutTheSquareHoldsThePicture() {
        // side 2160 is larger than both sides: the picture stays inside the square
        val c = Crop(0.5f, 0.5f, 0.5f)
        assertEquals(Triple(-120, -540, 2160), c.squareOf(1920, 1080))
        assertTrue(c.leavesEdge(1920, 1080))
        // moved as far as possible: the picture touches the square's edge
        assertEquals(Triple(-240, -1080, 2160), Crop(0f, 0f, 0.5f).squareOf(1920, 1080))
        assertEquals(Triple(0, 0, 2160), Crop(1f, 1f, 0.5f).squareOf(1920, 1080))
    }

    @Test fun slightlyZoomedOutLeavesAnEdgeOnTheShortSideOnly() {
        // side 1350: inside the long side, past the short side
        val (left, top, side) = Crop(0.5f, 0.5f, 0.8f).squareOf(1920, 1080)
        assertEquals(1350, side)
        assertTrue(left in 0..(1920 - side))
        assertTrue(top < 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zoomBelowTheLimitIsRejected() { Crop(zoom = 0.4f) }
}
