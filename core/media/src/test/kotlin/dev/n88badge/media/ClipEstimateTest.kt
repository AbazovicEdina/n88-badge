package dev.n88badge.media

import dev.n88badge.media.ClipEstimate.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipEstimateTest {
    @Test fun photoClipsStoreEachPhotoAsFewTimesAsPossible() {
        // display times 10, 5 and 15 s: one frame every 5 s, so 2 + 1 + 3 frames
        assertEquals(6, ClipEstimate.frames(listOf(Part.Photo(10), Part.Photo(5), Part.Photo(15)), Motion.NORMAL))
        assertEquals(3, ClipEstimate.frames(List(3) { Part.Photo(10) }, Motion.FAST))
    }

    @Test fun videoClipsUseTheMotionFrameRate() {
        assertEquals(48, ClipEstimate.frames(listOf(Part.Video(4_000)), Motion.NORMAL))
        assertEquals(96, ClipEstimate.frames(listOf(Part.Video(4_000)), Motion.FAST))
        assertEquals(1, ClipEstimate.frames(listOf(Part.Video(10)), Motion.CALM))  // a started frame counts
    }

    @Test fun photosInVideoClipsCostEverySecond() {
        val mixed = ClipEstimate.frames(listOf(Part.Video(4_000), Part.Photo(10)), Motion.NORMAL)
        assertEquals(48 + 120, mixed)
        assertTrue(ClipEstimate.bytes(listOf(Part.Photo(10)), Motion.NORMAL) < ClipEstimate.bytes(listOf(Part.Video(1_000)), Motion.NORMAL))
    }

    @Test fun aSinglePhotoTakesTheSameRoomHoweverLongItShows() {
        val short = ClipEstimate.bytes(listOf(Part.Photo(1)), Motion.NORMAL)
        assertEquals(short, ClipEstimate.bytes(listOf(Part.Photo(60)), Motion.NORMAL))
        assertEquals(PhotoFrames.STILL_FRAMES.toLong(), ClipEstimate.frames(listOf(Part.Photo(60)), Motion.NORMAL))
    }

    @Test fun measuredFramesCountInsteadOfTheUsualSize() {
        val detailed = Part.Video(4_000, frameBytes = 28_000)
        val unknown = Part.Video(2_000)
        val expected = ClipEstimate.HEADER_BYTES + 48 * (28_000 + ClipEstimate.FRAME_OVERHEAD_BYTES) +
            24 * (ClipEstimate.videoFrameBytes(Motion.NORMAL) + ClipEstimate.FRAME_OVERHEAD_BYTES)
        assertEquals(expected, ClipEstimate.bytes(listOf(detailed, unknown), Motion.NORMAL))
    }

    @Test fun emptyPlaylistsAreFree() {
        assertEquals(0, ClipEstimate.bytes(emptyList(), Motion.NORMAL))
    }

    @Test fun smootherMotionCostsMorePerSecondButLessPerFrame() {
        val steps = listOf(Motion.CALM, Motion.NORMAL, Motion.FAST)
        val perFrame = steps.map { ClipEstimate.videoFrameBytes(it) }
        val perSecond = steps.map { it.fps * ClipEstimate.videoFrameBytes(it) }
        assertEquals(perFrame.sortedDescending(), perFrame)
        assertEquals(perSecond.sorted(), perSecond)
    }
}
