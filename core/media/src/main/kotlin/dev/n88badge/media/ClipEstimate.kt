package dev.n88badge.media

/**
 * How smooth videos play. A clip has one frame rate, so this applies to a whole playlist. More frames
 * per second use a lower JPEG quality, so the steps differ less in size than in frame count: in the
 * calibration, 24 fps took about 1.4 times the storage of 8 fps.
 */
enum class Motion(val fps: Int, val quality: Int) {
    CALM(8, 92),
    NORMAL(12, 85),
    FAST(24, 70),
}

/**
 * Clip size before rendering, so the app can show it up front. How large a frame gets depends on the
 * picture: real videos differed by a factor of two. So each photo and video is measured once
 * ([Part.frameBytes]); the values here are only for the moment until that is done.
 */
object ClipEstimate {
    /** AVI header up to the first frame. */
    const val HEADER_BYTES = 5_762L

    /** Per frame: chunk header and index entry. */
    const val FRAME_OVERHEAD_BYTES = 24L

    /** Photo frames at quality 90 were 15.8 to 20 KB. */
    const val PHOTO_FRAME_BYTES = 20_000L

    /** Mean of four real videos at 8 / 12 / 24 fps: 24.8 / 19.3 / 13.7 KB per frame. */
    fun videoFrameBytes(motion: Motion): Long = when (motion) {
        Motion.CALM -> 25_000L
        Motion.NORMAL -> 19_500L
        Motion.FAST -> 14_000L
    }

    sealed interface Part {
        /** Measured bytes of one frame; null when not measured yet. */
        val frameBytes: Long?

        data class Photo(val seconds: Int, override val frameBytes: Long? = null) : Part
        data class Video(val millis: Long, override val frameBytes: Long? = null) : Part
    }

    /** Frames the clip will hold, following the same rules as the clip writers. */
    fun frames(parts: List<Part>, motion: Motion): Long = framesOfEach(parts, motion).sum()

    private fun framesOfEach(parts: List<Part>, motion: Motion): List<Long> {
        if (parts.isEmpty()) return emptyList()
        if (parts.all { it is Part.Photo }) {
            if (parts.size == 1) return listOf(PhotoFrames.STILL_FRAMES.toLong())
            val seconds = parts.map { (it as Part.Photo).seconds }
            val g = seconds.reduce(::gcd)
            return seconds.map { (it / g).toLong() }
        }
        return parts.map {
            when (it) {
                is Part.Photo -> it.seconds.toLong() * motion.fps
                is Part.Video -> (it.millis * motion.fps + 999) / 1000
            }
        }
    }

    fun bytes(parts: List<Part>, motion: Motion): Long {
        if (parts.isEmpty()) return 0
        val usual = if (parts.all { it is Part.Photo }) PHOTO_FRAME_BYTES else videoFrameBytes(motion)
        return HEADER_BYTES + parts.zip(framesOfEach(parts, motion)) { part, n -> n * ((part.frameBytes ?: usual) + FRAME_OVERHEAD_BYTES) }.sum()
    }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}
