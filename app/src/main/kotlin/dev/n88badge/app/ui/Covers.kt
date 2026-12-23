package dev.n88badge.app.ui

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.n88badge.app.container
import dev.n88badge.app.data.Covers
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.gift.GiftBox
import dev.n88badge.app.ui.playlist.HERO_COVER
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.media.PhotoFrames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A playlist's picture, round like the badge: the own cover picture, else the first item, else a
 * dashed circle while the playlist is empty.
 */
@Composable
fun PlaylistCover(p: Playlist, size: Dp) {
    val at = p.entity.coverAt
    val first = p.firstItem
    when {
        // a gift shows its box until it is unwrapped
        p.entity.wrapped -> GiftBox(size)
        at != null -> StoredPicture(p.id, at, size)
        first != null -> Thumbnail(first.uri, size)
        else -> {
            val line = MaterialTheme.colorScheme.onSurfaceVariant
            Box(Modifier.size(size).clip(CircleShape).background(N88.paper.card)) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 1.5.dp.toPx()
                    drawCircle(line, radius = this.size.minDimension / 2 - w, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                }
            }
        }
    }
}

/** A round picture that the app keeps itself (see [Covers]), saved [at] that time. */
@Composable
fun StoredPicture(id: Long, at: Long, size: Dp) {
    val covers = LocalContext.current.container.playlists.covers
    val key = "cover:$id:$at"
    val picture by produceState(Thumbnails[key], key) {
        value = Thumbnails[key] ?: withContext(Dispatchers.IO) { covers.load(id)?.asImageBitmap() }?.also { Thumbnails[key] = it }
    }
    Box(Modifier.size(size).clip(CircleShape).background(N88.paper.kraft)) {
        picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Stands in for the picture of a clip the app did not make. */
@Composable
fun ClipCover(size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(N88.paper.track), contentAlignment = Alignment.Center) {
        Icon(AppIcons.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Round thumbnail of a photo or video, loaded in the background. Plain paper while there is none. */
@Composable
fun Thumbnail(uri: String, size: Dp, isVideo: Boolean = false) {
    val context = LocalContext.current
    // the cover on a playlist's page grows into the preview
    val px = with(LocalDensity.current) { size.roundToPx() } * (if (size >= HERO_COVER) 2 else 1)
    val key = "$px:$uri"
    val image by produceState(Thumbnails[key], key) {
        value = Thumbnails[key] ?: withContext(Dispatchers.IO) { loadThumbnail(context, uri.toUri(), px) }?.also { Thumbnails[key] = it }
    }
    Box(Modifier.size(size)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(N88.paper.track)) {
            image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        if (isVideo) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(N88.paper.action),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = N88.paper.onAction, modifier = Modifier.size(14.dp)) }
        }
    }
}

/** The gallery's own thumbnail, cut to the part that is shown; where it has none, the picture itself at a small size. */
private fun loadThumbnail(context: Context, uri: Uri, side: Int): ImageBitmap? =
    // asked for larger, because a wide picture is fitted into that size and only its middle is shown
    runCatching { context.contentResolver.loadThumbnail(uri, Size(side * 2, side * 2), null) }.recoverCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val scale = minOf(1f, side * 2f / minOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.mapCatching { PhotoFrames.square(it, side) }.getOrNull()?.asImageBitmap()

/**
 * Thumbnails already loaded in this run of the app, so lists show them at once when a screen opens
 * again or rows move. Video thumbnails in particular are slow to make.
 */
internal object Thumbnails {
    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    operator fun get(key: String): ImageBitmap? = cache.get(key)

    operator fun set(key: String, value: ImageBitmap) {
        cache.put(key, value)
    }

    fun clear() = cache.evictAll()
}
