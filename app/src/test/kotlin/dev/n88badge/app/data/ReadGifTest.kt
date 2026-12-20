package dev.n88badge.app.data

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import dev.n88badge.media.GifFrames
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReadGifTest {
    @get:Rule val folder = TemporaryFolder()

    private fun read(file: File) = readGif(ApplicationProvider.getApplicationContext(), Uri.fromFile(file))

    @Test
    fun `a file comes back whole`() {
        val bytes = Random(1).nextBytes(300_000)
        assertArrayEquals(bytes, read(folder.newFile().apply { writeBytes(bytes) }))
    }

    @Test
    fun `a file that is too large or gone is not read`() {
        val large = folder.newFile().also { f -> RandomAccessFile(f, "rw").use { it.setLength(GifFrames.MAX_BYTES + 1L) } }
        assertNull(read(large))
        assertNull(read(File(folder.root, "gone.gif")))
    }
}
