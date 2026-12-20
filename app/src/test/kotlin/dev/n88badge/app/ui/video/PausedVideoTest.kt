package dev.n88badge.app.ui.video

import android.app.Application
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.view.TextureView
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import dev.n88badge.media.Crop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PausedVideoTest {
    private val view = TextureView(ApplicationProvider.getApplicationContext()).apply {
        layout(0, 0, SIDE, SIDE)
        draw(Canvas(createBitmap(SIDE, SIDE)))
    }

    /** Where the whole 1600 × 900 video lies in the view. */
    private fun video() = RectF(0f, 0f, SIDE.toFloat(), SIDE.toFloat()).also { view.getTransform(Matrix()).mapRect(it) }

    @Test
    fun `moving the crop draws the view again without a new picture`() {
        assertFalse(view.isDirty)
        view.showCrop(Crop(0.3f, 0.5f, 1f), 1600, 900, SIDE)
        assertTrue(view.isDirty)
    }

    @Test
    fun `the video moves against the crop and grows with the zoom`() {
        view.showCrop(Crop(0.5f, 0.5f, 1f), 1600, 900, SIDE)
        val middle = video()
        assertEquals(SIDE / 2f, middle.centerX(), 0.5f)
        assertEquals(16f / 9, middle.width() / middle.height(), 0.01f)
        view.showCrop(Crop(0.6f, 0.5f, 1f), 1600, 900, SIDE)
        assertEquals(middle.left - 0.1f * middle.width(), video().left, 0.5f)
        view.showCrop(Crop(0.5f, 0.5f, 2f), 1600, 900, SIDE)
        assertEquals(2 * middle.width(), video().width(), 1f)
    }

    private companion object {
        const val SIDE = 400
    }
}
