package dev.n88badge.app.ui.photo

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.HeaderIcon
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.Stepper
import dev.n88badge.app.ui.editor.CoverButton
import dev.n88badge.app.ui.editor.CropPreview
import dev.n88badge.app.ui.editor.EditorHeader
import dev.n88badge.app.ui.editor.FillRow
import dev.n88badge.app.ui.editor.HEADER_PREVIEW
import dev.n88badge.app.ui.editor.ZoomRow
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.paperGrid
import dev.n88badge.app.ui.rememberRemover
import dev.n88badge.media.PhotoFrames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREVIEW_MAX_SIDE = 1600

@Composable
fun PhotoEditorScreen(itemId: Long) {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val item by app.playlists.item(itemId).collectAsStateWithLifecycle(null)
    val it = item ?: return
    val playlist by app.playlists.playlist(it.playlistId).collectAsStateWithLifecycle(null)

    var crop by remember(it.id) { mutableStateOf(it.crop) }
    var seconds by remember(it.id) { mutableIntStateOf(it.seconds) }
    val image by produceState<ImageBitmap?>(null, it.uri) {
        value = withContext(Dispatchers.IO) { runCatching { loadPreview(context, it.uri.toUri()) }.getOrNull() }
    }
    val save = {
        app.scope.launch { app.playlists.updateItem(it.copy(cropX = crop.centerX, cropY = crop.centerY, zoom = crop.zoom, fill = crop.fill, seconds = seconds)) }
        nav.back()
    }

    val snackbar = LocalSnackbar.current
    val resources = LocalResources.current
    val position = playlist?.items?.indexOfFirst { i -> i.id == it.id }?.plus(1) ?: 0
    val remover = rememberRemover()

    PaperScreen(
        Modifier.paperGrid(),
        top = {
            ScreenHeader(
                stringResource(R.string.editor_position, stringResource(R.string.item_photo), position, playlist?.items?.size ?: 0), onBack = { save() },
            ) { HeaderIcon(AppIcons.Delete, stringResource(R.string.remove)) { nav.back(); remover.items(listOf(it)) } }
            EditorHeader {
                CropPreview(image, crop, onChange = { c -> crop = c }, fraction = HEADER_PREVIEW)
                CoverButton(enabled = image != null, onClick = {
                    val c = crop
                    app.scope.launch {
                        val ok = runCatching {
                            withContext(Dispatchers.IO) {
                                val picture = PhotoFrames.render(ImageDecoder.createSource(context.contentResolver, it.uri.toUri()), c)
                                app.playlists.setCover(it.playlistId, picture)
                                picture.recycle()
                            }
                        }.isSuccess
                        snackbar.showSnackbar(resources.getString(if (ok) R.string.cover_saved else R.string.cover_failed))
                    }
                })
            }
        },
        bottom = { PrimaryButton(stringResource(R.string.done), onClick = { save() }) },
    ) {
        Hint(stringResource(R.string.photo_hint), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        PaperCard {
            ZoomRow(crop, image) { c -> crop = c }
            AnimatedVisibility(crop.zoom < 1f) { FillRow(crop, image) { c -> crop = c } }
            if (playlist?.isStill == true) Hint(stringResource(R.string.still_hint))
            else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.duration), style = MaterialTheme.typography.bodyLarge)
                    val mixed = playlist?.takeIf { p -> p.hasVideos }
                    if (mixed != null) {
                        // next to videos every second of a photo is stored as many frames
                        Text(
                            stringResource(R.string.photo_cost, formatSize(mixed.bytesOf(it, seconds * 1000L))),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box {
                    Stepper(
                        stringResource(R.string.seconds_short, seconds),
                        onLess = { seconds = (seconds - 1).coerceAtLeast(1) }, onMore = { seconds = (seconds + 1).coerceAtMost(60) },
                        canLess = seconds > 1, canMore = seconds < 60,
                        lessLabel = stringResource(R.string.shorter), moreLabel = stringResource(R.string.longer),
                    )
                }
            }
        }
    }
}

/** Decodes a downscaled copy for the editor; EXIF rotation is applied like in the final render. */
private fun loadPreview(context: android.content.Context, uri: Uri): ImageBitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val w = info.size.width
        val h = info.size.height
        val s = minOf(1f, PREVIEW_MAX_SIDE.toFloat() / maxOf(w, h))
        decoder.setTargetSize((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }.asImageBitmap()
