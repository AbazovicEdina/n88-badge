package dev.n88badge.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What part of a video becomes a clip, and how. Times are microseconds from the start of the video. */
data class VideoSpec(
    val fps: Int,
    val quality: Int,
    val crop: Crop = Crop(),
    val startUs: Long = 0,
    val endUs: Long = Long.MAX_VALUE,
)

data class VideoInfo(
    val mime: String,
    val width: Int,
    val height: Int,
    /** Clockwise rotation needed for display, as stored in the file. */
    val rotation: Int,
    val durationUs: Long,
    val frameRate: Float,
    val colorTransfer: Int,
) {
    val displayWidth get() = if (rotation % 180 == 0) width else height
    val displayHeight get() = if (rotation % 180 == 0) height else width
    val isHdr get() = colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 || colorTransfer == MediaFormat.COLOR_TRANSFER_HLG
}

data class VideoStats(val decoded: Int, val rendered: Int, val slots: Int, val millis: Long, val decoder: String, val notes: List<String>)

/**
 * Turns a video into badge frames: the platform decoder (usually hardware) renders into an OpenGL
 * texture; a first pass applies the file's rotation, the crop and zoom and draws at three times the target
 * size with four samples per pixel, then two passes filter it down to 368 × 368 like photos. Only frames
 * that are needed for the output frame rate are drawn and encoded.
 */
object VideoFrames {
    const val SIZE = PhotoFrames.SIZE
    /** Size of the picture before the last step; an odd multiple, so every new pixel has one in its middle. */
    private const val MID = SIZE * 3

    fun probe(open: (MediaExtractor) -> Unit): VideoInfo {
        val ex = MediaExtractor()
        try {
            open(ex)
            return info(ex.getTrackFormat(videoTrack(ex)))
        } finally {
            ex.release()
        }
    }

    /**
     * Decodes the video and calls [onFrame] with each encoded frame and the number of output slots it
     * fills (more than one when the source has fewer frames per second than the clip).
     */
    fun convert(
        open: (MediaExtractor) -> Unit,
        spec: VideoSpec,
        overlay: ((Bitmap) -> Unit)? = null,
        onFrame: (jpeg: ByteArray, slots: Int) -> Unit,
    ): VideoStats {
        val t0 = System.currentTimeMillis()
        val notes = ArrayList<String>()
        val ex = MediaExtractor()
        var gl: Gl? = null
        var codec: MediaCodec? = null
        try {
            open(ex)
            val track = videoTrack(ex)
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            val vi = info(format)
            require(vi.durationUs != Long.MAX_VALUE) { "video without a known duration" }
            val endUs = minOf(spec.endUs, vi.durationUs)
            require(endUs > spec.startUs) { "empty time range" }
            val durationUs = endUs - spec.startUs
            val totalSlots = ceil(durationUs * spec.fps / 1_000_000.0).toInt()
            val frameUs = if (vi.frameRate > 0) 1_000_000.0 / vi.frameRate else 1_000_000.0 / 30

            // the rotation is applied in our own drawing, so the decoder must not rotate as well
            format.setInteger(MediaFormat.KEY_ROTATION, 0)
            if (vi.isHdr && Build.VERSION.SDK_INT >= 33) {
                format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }

            gl = Gl()
            val c = MediaCodec.createDecoderByType(vi.mime)
            codec = c
            c.configure(format, gl.surface, null, 0)
            if (vi.isHdr && Build.VERSION.SDK_INT >= 33) {
                val granted = c.inputFormat.containsKey(MediaFormat.KEY_COLOR_TRANSFER_REQUEST)
                notes += "hdr: tone mapping to SDR ${if (granted) "supported" else "NOT supported"} by ${c.name}"
            }
            c.start()
            ex.seekTo(spec.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val square = spec.crop.square(vi.displayWidth, vi.displayHeight)
            val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            // zoomed out: the video covers only [content] of the frame, the backdrop goes around it
            val edge = spec.crop.leavesEdge(vi.displayWidth, vi.displayHeight)
            val composed = if (edge) Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888) else bitmap
            val k = SIZE.toFloat() / square.width()
            val content = Rect(
                (-square.left * k).roundToInt(), (-square.top * k).roundToInt(),
                ((vi.displayWidth - square.left) * k).roundToInt(), ((vi.displayHeight - square.top) * k).roundToInt(),
            )
            val bufInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var nextSlot = 0
            var decoded = 0
            var rendered = 0
            var last: ByteArray? = null
            val stopFeedingUs = endUs + 1_000_000  // B-frames: keep feeding a little past the end
            while (true) {
                if (!inputDone) {
                    val ii = c.dequeueInputBuffer(5_000)
                    if (ii >= 0) {
                        val n = ex.readSampleData(c.getInputBuffer(ii)!!, 0)
                        if (n < 0 || ex.sampleTime > stopFeedingUs) {
                            c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val oi = c.dequeueOutputBuffer(bufInfo, 5_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    notes += "decoder output: color-transfer=${f.getIntOr(MediaFormat.KEY_COLOR_TRANSFER)} " +
                        "color-standard=${f.getIntOr(MediaFormat.KEY_COLOR_STANDARD)} color-range=${f.getIntOr(MediaFormat.KEY_COLOR_RANGE)}"
                }
                if (oi < 0) continue
                val eos = bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                var slots = 0
                if (bufInfo.size > 0) {
                    decoded++
                    val p = bufInfo.presentationTimeUs - spec.startUs
                    // a frame fills every output time it is the nearest frame for
                    while (nextSlot < totalSlots && nextSlot * 1_000_000.0 / spec.fps < p + frameUs / 2) { nextSlot++; slots++ }
                }
                c.releaseOutputBuffer(oi, slots > 0)
                if (slots > 0) {
                    gl.drawFrame(vi, square, bitmap)
                    if (edge) {
                        val canvas = Canvas(composed)
                        Backdrop.draw(canvas, spec.crop.fill, bitmap, Backdrop.cover(SIZE, SIZE, content))
                        canvas.drawBitmap(bitmap, 0f, 0f, null)
                    }
                    overlay?.invoke(composed)
                    val jpeg = PhotoFrames.encode(composed, spec.quality)
                    onFrame(jpeg, slots)
                    last = jpeg
                    rendered++
                }
                if (eos || nextSlot >= totalSlots) break
            }
            if (nextSlot < totalSlots) {
                checkNotNull(last) { "no frame decoded" }
                onFrame(last, totalSlots - nextSlot)
                notes += "filled ${totalSlots - nextSlot} slots at the end with the last frame"
                nextSlot = totalSlots
            }
            bitmap.recycle()
            if (composed !== bitmap) composed.recycle()
            return VideoStats(decoded, rendered, nextSlot, System.currentTimeMillis() - t0, c.name, notes)
        } finally {
            try { codec?.stop() } catch (_: IllegalStateException) {}
            codec?.release()
            gl?.close()
            ex.release()
        }
    }

    private fun MediaFormat.getIntOr(key: String) = if (containsKey(key)) getInteger(key) else -1

    private fun videoTrack(ex: MediaExtractor): Int =
        (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            ?: error("no video track")

    private fun info(f: MediaFormat) = VideoInfo(
        mime = f.getString(MediaFormat.KEY_MIME)!!,
        width = f.getInteger(MediaFormat.KEY_WIDTH),
        height = f.getInteger(MediaFormat.KEY_HEIGHT),
        rotation = if (f.containsKey(MediaFormat.KEY_ROTATION)) ((f.getInteger(MediaFormat.KEY_ROTATION) % 360) + 360) % 360 else 0,
        durationUs = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE,
        frameRate = if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) frameRateOf(f) else 0f,
        colorTransfer = if (f.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else -1,
    )

    private fun frameRateOf(f: MediaFormat): Float =
        try { f.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() } catch (_: ClassCastException) { f.getFloat(MediaFormat.KEY_FRAME_RATE) }

    /** Offscreen OpenGL ES 2 context with the decoder's target texture and three framebuffers. */
    private class Gl : AutoCloseable {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: android.opengl.EGLContext
        private val pbuffer: android.opengl.EGLSurface
        private val oesTex: Int
        private val midTex: Int
        private val midFbo: Int
        private val wideTex: Int
        private val wideFbo: Int
        private val outTex: Int
        private val outFbo: Int
        private val pass1: Int
        private val pass2: Int
        private val thread = HandlerThread("video-frames").apply { start() }
        private val texture: SurfaceTexture
        val surface: Surface
        private val lock = Object()
        private var frameReady = false
        private val texMatrix = FloatArray(16)
        private val pixels: ByteBuffer = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder())
        // full-screen quad: clip position (x, y) and output coordinate (u, v) with v pointing down the image
        private val quad: FloatBuffer = ByteBuffer.allocateDirect(4 * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f)).position(0)
        }

        init {
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            EGL14.eglChooseConfig(display, intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
            ), 0, configs, 0, 1, count, 0)
            check(count[0] > 0) { "no EGL config" }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            pbuffer = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) { "eglMakeCurrent" }

            oesTex = newTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
            midTex = newTexture(GLES20.GL_TEXTURE_2D).also { allocate(it, MID, MID) }
            midFbo = newFramebuffer(midTex)
            wideTex = newTexture(GLES20.GL_TEXTURE_2D).also { allocate(it, SIZE, MID) }
            wideFbo = newFramebuffer(wideTex)
            outTex = newTexture(GLES20.GL_TEXTURE_2D).also { allocate(it, SIZE, SIZE) }
            outFbo = newFramebuffer(outTex)
            pass1 = program(PASS1)
            pass2 = program(PASS2)

            texture = SurfaceTexture(oesTex)
            texture.setOnFrameAvailableListener({ synchronized(lock) { frameReady = true; lock.notifyAll() } }, Handler(thread.looper))
            surface = Surface(texture)
        }

        /** Waits for the frame the decoder was just told to render, draws it and reads it into [bitmap]. */
        fun drawFrame(vi: VideoInfo, square: android.graphics.Rect, bitmap: Bitmap) {
            synchronized(lock) {
                val deadline = System.currentTimeMillis() + 3000
                while (!frameReady) {
                    val left = deadline - System.currentTimeMillis()
                    check(left > 0) { "decoder frame did not arrive" }
                    lock.wait(left)
                }
                frameReady = false
            }
            texture.updateTexImage()
            texture.getTransformMatrix(texMatrix)

            // output (u, v) -> display position -> stored frame position -> texture coordinate (affine)
            fun tex(u: Float, v: Float): FloatArray {
                val dx = (square.left + u * square.width()) / vi.displayWidth
                val dy = (square.top + v * square.height()) / vi.displayHeight
                val (sx, sy) = when (vi.rotation) {
                    90 -> dy to 1 - dx
                    180 -> 1 - dx to 1 - dy
                    270 -> 1 - dy to dx
                    else -> dx to dy
                }
                val x = sx; val y = 1 - sy  // texture coordinates count from the bottom
                val m = texMatrix
                return floatArrayOf(m[0] * x + m[4] * y + m[12], m[1] * x + m[5] * y + m[13])
            }
            val o = tex(0f, 0f); val ux = tex(1f, 0f); val vy = tex(0f, 1f)
            val affine = floatArrayOf(
                ux[0] - o[0], ux[1] - o[1], 0f, 0f,
                vy[0] - o[0], vy[1] - o[1], 0f, 0f,
                0f, 0f, 1f, 0f,
                o[0], o[1], 0f, 1f,
            )

            // pass 1: rotate, crop and zoom into the [MID] px framebuffer, 4 samples per pixel
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, midFbo)
            GLES20.glViewport(0, 0, MID, MID)
            GLES20.glUseProgram(pass1)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(pass1, "sTex"), 0)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(pass1, "uTex"), 1, false, affine, 0)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(pass1, "uStep"), 0.25f / MID)
            // output (u, v) -> display position, to leave out what lies past the picture
            GLES20.glUniform4f(
                GLES20.glGetUniformLocation(pass1, "uDisp"),
                square.width().toFloat() / vi.displayWidth, square.left.toFloat() / vi.displayWidth,
                square.height().toFloat() / vi.displayHeight, square.top.toFloat() / vi.displayHeight,
            )
            drawQuad(pass1)

            // pass 2: down to 368 px with the filter photos get too (see Resample), across and then down
            shrink(midTex, wideFbo, SIZE, MID, 1f / MID, 0f)
            shrink(wideTex, outFbo, SIZE, SIZE, 0f, 1f / MID)

            // row 0 of the framebuffer is the top of the image, so the read needs no flip
            pixels.position(0)
            GLES20.glReadPixels(0, 0, SIZE, SIZE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            checkGl("read")
            pixels.position(0)
            bitmap.copyPixelsFromBuffer(pixels)
        }

        private fun shrink(from: Int, to: Int, width: Int, height: Int, stepX: Float, stepY: Float) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, to)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glUseProgram(pass2)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, from)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(pass2, "sTex"), 0)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(pass2, "uStep"), stepX, stepY)
            GLES20.glUniform1fv(GLES20.glGetUniformLocation(pass2, "uWeight"), WEIGHTS.size, WEIGHTS, 0)
            drawQuad(pass2)
        }

        private fun drawQuad(program: Int) {
            val pos = GLES20.glGetAttribLocation(program, "aPos")
            val uv = GLES20.glGetAttribLocation(program, "aUv")
            quad.position(0)
            GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(pos)
            quad.position(2)
            GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, quad)
            GLES20.glEnableVertexAttribArray(uv)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            checkGl("draw")
        }

        private fun newTexture(target: Int): Int {
            val t = IntArray(1)
            GLES20.glGenTextures(1, t, 0)
            GLES20.glBindTexture(target, t[0])
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            return t[0]
        }

        private fun allocate(tex: Int, width: Int, height: Int) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        }

        private fun newFramebuffer(tex: Int): Int {
            val f = IntArray(1)
            GLES20.glGenFramebuffers(1, f, 0)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f[0])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0)
            check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { "framebuffer incomplete" }
            return f[0]
        }

        private fun program(fragment: String): Int {
            fun shader(type: Int, src: String): Int {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, src)
                GLES20.glCompileShader(s)
                val ok = IntArray(1)
                GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
                check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
                return s
            }
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
            GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(p)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(p) }
            return p
        }

        private fun checkGl(what: String) {
            val e = GLES20.glGetError()
            check(e == GLES20.GL_NO_ERROR) { "GL error 0x${e.toString(16)} in $what" }
        }

        override fun close() {
            surface.release()
            texture.release()
            thread.quitSafely()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, pbuffer)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }

        companion object {
            const val VERTEX = """
                attribute vec2 aPos;
                attribute vec2 aUv;
                varying vec2 vUv;
                void main() { gl_Position = vec4(aPos, 0.0, 1.0); vUv = aUv; }
            """
            const val PASS1 = """
                #extension GL_OES_EGL_image_external : require
                precision highp float;
                varying vec2 vUv;
                uniform samplerExternalOES sTex;
                uniform mat4 uTex;
                uniform float uStep;
                uniform vec4 uDisp;
                // premultiplied: transparent where the sample lies past the picture
                vec4 at(vec2 uv) {
                    vec2 d = uDisp.yw + uDisp.xz * uv;
                    float inside = step(0.0, d.x) * step(d.x, 1.0) * step(0.0, d.y) * step(d.y, 1.0);
                    return vec4(texture2D(sTex, (uTex * vec4(uv, 0.0, 1.0)).xy).rgb * inside, inside);
                }
                void main() {
                    gl_FragColor = 0.25 * (at(vUv + vec2(-uStep, -uStep)) + at(vUv + vec2(uStep, -uStep))
                                         + at(vUv + vec2(-uStep, uStep)) + at(vUv + vec2(uStep, uStep)));
                }
            """
            /** Weights of a pixel in the middle and its eight neighbours on each side, for a third of the size. */
            val WEIGHTS = Resample.weights(MID / SIZE)
            const val PASS2 = """
                precision highp float;
                varying vec2 vUv;
                uniform sampler2D sTex;
                uniform vec2 uStep;
                uniform float uWeight[9];
                // averages light, not codes; colours are premultiplied with their cover
                vec4 light(vec2 uv) {
                    vec4 c = texture2D(sTex, uv);
                    return vec4(pow(c.rgb / max(c.a, 0.004), vec3(2.2)) * c.a, c.a);
                }
                void main() {
                    vec4 c = light(vUv);
                    vec4 sum = c * uWeight[0];
                    vec4 low = c;
                    vec4 high = c;
                    for (int i = 1; i < 9; i++) {
                        vec4 a = light(vUv - uStep * float(i));
                        vec4 b = light(vUv + uStep * float(i));
                        sum += (a + b) * uWeight[i];
                        if (i < 4) { low = min(low, min(a, b)); high = max(high, max(a, b)); }
                    }
                    sum = clamp(sum, low, high);
                    gl_FragColor = vec4(pow(min(sum.rgb / max(sum.a, 0.004), 1.0), vec3(1.0 / 2.2)) * sum.a, sum.a);
                }
            """
        }
    }
}
