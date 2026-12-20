package dev.n88badge.app.ui.cover

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.core.net.toUri
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.data.Covers
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.editor.CropPreview
import dev.n88badge.app.ui.editor.EditorHeader
import dev.n88badge.app.ui.editor.FillRow
import dev.n88badge.app.ui.editor.HEADER_PREVIEW
import dev.n88badge.app.ui.editor.ZoomRow
import dev.n88badge.media.Crop
import dev.n88badge.media.PhotoFrames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Any picture from the gallery as a playlist's cover. */
@Composable
fun CoverScreen(playlistId: Long, uri: String) {
    val app = LocalContext.current.container
    RoundPictureScreen(uri, stringResource(R.string.cover), stringResource(R.string.cover_set_here), R.string.cover_saved) { picture ->
        app.playlists.setCover(playlistId, picture)
    }
}

/** Any picture from the gallery as the picture of the badge in the app. */
@Composable
fun BadgePictureScreen(uri: String) {
    val app = LocalContext.current.container
    RoundPictureScreen(uri, stringResource(R.string.badge_picture), stringResource(R.string.use), R.string.badge_picture_saved) { picture ->
        app.playlists.covers.save(Covers.BADGE, picture)
        app.settings.setBadgePicture(System.currentTimeMillis())
    }
}

/**
 * Frames a picture like a photo and hands it to [save], on a background thread. The app keeps a small
 * copy, so the picture stays when the original is gone.
 */
@Composable
private fun RoundPictureScreen(uri: String, title: String, button: String, @StringRes saved: Int, save: suspend (Bitmap) -> Unit) {
    val context = LocalContext.current
    val app = context.container
    val nav = LocalNavigator.current
    val snackbar = LocalSnackbar.current
    val resources = LocalResources.current
    var crop by remember(uri) { mutableStateOf(Crop()) }
    val image by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri.toUri())) { d, info, _ ->
                    val s = minOf(1f, 1600f / maxOf(info.size.width, info.size.height))
                    d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }.asImageBitmap()
            }.getOrNull()
        }
    }

    PaperScreen(
        top = {
            ScreenHeader(title, onBack = { nav.back() })
            EditorHeader {
                CropPreview(image, crop, onChange = { c -> crop = c }, fraction = HEADER_PREVIEW)
            }
        },
        bottom = {
            PrimaryButton(button, enabled = image != null, onClick = {
                val c = crop
                app.scope.launch {
                    val ok = runCatching {
                        withContext(Dispatchers.IO) {
                            val picture = PhotoFrames.render(ImageDecoder.createSource(context.contentResolver, uri.toUri()), c)
                            save(picture)
                            picture.recycle()
                        }
                    }.isSuccess
                    snackbar.showSnackbar(resources.getString(if (ok) saved else R.string.cover_failed))
                }
                nav.back()
            })
        },
    ) {
        Hint(stringResource(R.string.photo_hint), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        PaperCard {
            ZoomRow(crop, image) { c -> crop = c }
            AnimatedVisibility(crop.zoom < 1f) { FillRow(crop, image) { c -> crop = c } }
        }
    }
}
