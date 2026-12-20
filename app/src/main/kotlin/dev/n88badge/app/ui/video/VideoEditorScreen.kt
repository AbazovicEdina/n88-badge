package dev.n88badge.app.ui.video

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.data.ItemEntity
import dev.n88badge.app.data.MediaKind
import dev.n88badge.app.data.readGif
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.HeaderIcon
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PlayControls
import dev.n88badge.app.ui.PlayControls
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.editor.CoverButton
import dev.n88badge.app.ui.editor.CropPreview
import dev.n88badge.app.ui.editor.EditorHeader
import dev.n88badge.app.ui.editor.FillRow
import dev.n88badge.app.ui.editor.HEADER_PREVIEW
import dev.n88badge.app.ui.editor.ZoomRow
import dev.n88badge.app.ui.editor.visibleSquare
import dev.n88badge.app.ui.formatDuration
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.paperGrid
import dev.n88badge.app.ui.rememberRemover
import dev.n88badge.media.Backdrop
import dev.n88badge.media.Crop
import dev.n88badge.media.GifFrames
import dev.n88badge.media.PhotoFrames
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Shortest part of a video that can be chosen. */
private const val MIN_PART_MS = 500L
private const val PREVIEW_SIDE = 1080

/**
 * Choose which part of a video goes onto the badge (start and end), and frame it like a photo. The
 * preview shows the frame under the handle that was moved last.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(itemId: Long) {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val item by app.playlists.item(itemId).collectAsStateWithLifecycle(null)
    val it = item ?: return
    val playlist by app.playlists.playlist(it.playlistId).collectAsStateWithLifecycle(null)

    var crop by remember(it.id) { mutableStateOf(it.crop) }
    var start by remember(it.id) { mutableLongStateOf(it.startMs) }
    var end by remember(it.id) { mutableLongStateOf(it.endMs) }
    var previewMs by remember(it.id) { mutableLongStateOf(it.startMs) }
    var playing by remember(it.id) { mutableStateOf(false) }
    // the player stays open while paused, so playing goes on where it stopped
    var opened by remember(it.id) { mutableStateOf(false) }
    // counts taps on "from the start"
    var restarts by remember(it.id) { mutableIntStateOf(0) }
    // the playing video's picture right now, for the blurred edge
    var live by remember(it.id) { mutableStateOf<ImageBitmap?>(null) }
    // where playback is; written often, read only when pausing or saving the cover
    val playedMs = remember(it.id) { mutableLongStateOf(it.startMs) }
    val isGif = it.kind == MediaKind.GIF
    // a GIF is drawn frame by frame, also while it plays; a video plays in a player over the still frame
    val frame = if (isGif) rememberGifFrame(it, previewMs, playing, restarts, start, end, playedMs) else rememberVideoFrame(it, previewMs)
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val resources = LocalResources.current
    val position = playlist?.items?.indexOfFirst { i -> i.id == it.id }?.plus(1) ?: 0
    val remover = rememberRemover()
    val save = {
        app.scope.launch { app.playlists.updateItem(it.copy(cropX = crop.centerX, cropY = crop.centerY, zoom = crop.zoom, fill = crop.fill, startMs = start, endMs = end)) }
        nav.back()
    }
    val duration = it.durationMs.coerceAtLeast(MIN_PART_MS)
    // close to the end (e.g. after moving the end handle) playing starts at the beginning
    val resumeAt = if (previewMs in start..(end - MIN_PART_MS / 2)) previewMs else start
    val pause = {
        previewMs = playedMs.longValue.coerceIn(start, end)
        playing = false
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (playing) pause() }

    PaperScreen(
        Modifier.paperGrid(),
        top = {
            ScreenHeader(
                stringResource(R.string.editor_position, stringResource(if (isGif) R.string.item_gif else R.string.item_video), position, playlist?.items?.size ?: 0), onBack = { save() },
            ) { HeaderIcon(AppIcons.Delete, stringResource(R.string.remove)) { nav.back(); remover.items(listOf(it)) } }
            EditorHeader {
                CropPreview(frame, crop, onChange = { c -> crop = c }, fraction = HEADER_PREVIEW, live = if (opened) live else null) {
                    if (opened && frame != null && !isGif) {
                        val blurs = crop.fill == Backdrop.BLUR && crop.leavesEdge(frame.width, frame.height)
                        PartPlayer(it.uri.toUri(), start, end, resumeAt, playing, restarts, frame, crop, playedMs, onPicture = if (blurs) { b -> live = b } else null)
                    }
                }
                // with large text the cover button moves to a line of its own
                FlowRow(horizontalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                    PlayControls(
                        playing, enabled = frame != null, canRestart = playing || previewMs != start,
                        onRestart = { restarts++; playedMs.longValue = start; previewMs = start },
                        // pausing keeps the picture where playback stopped, e.g. to use it as the cover
                        onToggle = {
                            if (playing) pause() else {
                                if (!opened) live = null
                                opened = true
                                previewMs = resumeAt
                                playedMs.longValue = resumeAt
                                playing = true
                            }
                        },
                    )
                    CoverButton(enabled = frame != null, onClick = {
                        val at = if (playing) playedMs.longValue else previewMs
                        val c = crop
                        app.scope.launch {
                            val ok = runCatching {
                                withContext(Dispatchers.IO) {
                                    val picture = PhotoFrames.framed(pictureAt(context, it, at), c)
                                    app.playlists.setCover(it.playlistId, picture)
                                    picture.recycle()
                                }
                            }.isSuccess
                            snackbar.showSnackbar(resources.getString(if (ok) R.string.cover_saved else R.string.cover_failed))
                        }
                    })
                }
            }
        },
        bottom = { PrimaryButton(stringResource(R.string.done), onClick = { save() }) },
    ) {
        Hint(stringResource(R.string.video_hint), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        PaperCard {
            ZoomRow(crop, frame) { c -> crop = c }
            AnimatedVisibility(crop.zoom < 1f) { FillRow(crop, frame) { c -> crop = c } }
        }
        PaperCard {
            Text(stringResource(R.string.video_part), style = MaterialTheme.typography.titleSmall)
            val rangeLabel = stringResource(R.string.video_part_range, formatDuration(start), formatDuration(end))
            RangeSlider(
                value = start.toFloat()..end.toFloat(),
                onValueChange = { r ->
                    val s = r.start.toLong()
                    val e = r.endInclusive.toLong()
                    if (e - s >= MIN_PART_MS) {
                        playing = false
                        opened = false
                        previewMs = if (s != start) s else e
                        start = s
                        end = e
                    }
                },
                valueRange = 0f..duration.toFloat(),
                modifier = Modifier.semantics { contentDescription = rangeLabel },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatDuration(start), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(R.string.seconds_decimal, "%.1f".format(Locale.GERMANY, (end - start) / 1000f)),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
                Text(formatDuration(end), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            playlist?.let { p -> Hint(stringResource(R.string.video_cost, formatSize(p.bytesOf(it, end - start)))) }
        }
    }
}

/** The video's or GIF's picture at [ms], at preview size. */
private fun pictureAt(context: android.content.Context, item: ItemEntity, ms: Long): Bitmap {
    if (item.kind == MediaKind.GIF) {
        val gif = checkNotNull(readGif(context, item.uri.toUri())?.let { GifFrames.open(it) }) { "GIF not readable" }
        try {
            return gif.frameAt(ms).copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            gif.release()
        }
    }
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(context, item.uri.toUri())
        return checkNotNull(r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, PREVIEW_SIDE, PREVIEW_SIDE)) { "no frame" }
    } finally {
        r.release()
    }
}

/**
 * Plays the chosen part over and over, silent, framed like on the badge, first from [fromMs]. Not
 * [playing] it keeps its picture. Plays at the video's own frame rate; the badge clip may be less smooth
 * (see the motion setting). [onPicture] gets a small copy of the picture a few times a second.
 */
@Composable
private fun PartPlayer(
    uri: Uri,
    startMs: Long,
    endMs: Long,
    fromMs: Long,
    playing: Boolean,
    restarts: Int,
    frame: ImageBitmap,
    crop: Crop,
    playedMs: MutableLongState,
    onPicture: ((ImageBitmap) -> Unit)?,
) {
    val context = LocalContext.current
    val view = remember { TextureView(context).apply { isOpaque = false } }
    val player = remember { MediaPlayer() }
    var sidePx by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    val restartsBefore = remember { restarts }
    val picture by rememberUpdatedState(onPicture)
    DisposableEffect(uri) {
        var surface: Surface? = null
        var copiedAt = 0L
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                surface = Surface(st).also { s -> runCatching { player.setSurface(s) } }
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                runCatching { player.setSurface(null) }
                surface?.release()
                surface = null
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                val now = SystemClock.elapsedRealtime()
                if (picture == null || now - copiedAt < LIVE_EDGE_STEP_MS) return
                copiedAt = now
                // after this frame is drawn; the copy is the whole picture, the view's transform is left out
                view.post {
                    if (!view.isAvailable) return@post
                    val w = (LIVE_EDGE_SIDE * minOf(1f, frame.width.toFloat() / frame.height)).toInt().coerceAtLeast(1)
                    val h = (LIVE_EDGE_SIDE * minOf(1f, frame.height.toFloat() / frame.width)).toInt().coerceAtLeast(1)
                    view.getBitmap(w, h)?.let { b -> picture?.invoke(b.asImageBitmap()) }
                }
            }
        }
        runCatching {
            player.setDataSource(context, uri)
            player.setVolume(0f, 0f)
            player.setOnPreparedListener { p -> p.seekTo(fromMs, MediaPlayer.SEEK_CLOSEST); ready = true }
            // a part that reaches to the end of the file ends here and not below
            player.setOnCompletionListener { p -> runCatching { p.seekTo(startMs, MediaPlayer.SEEK_CLOSEST); p.start() } }
            player.prepareAsync()
        }
        onDispose {
            player.release()
            surface?.release()
        }
    }
    // at once, because a screen that is not visible does not recompose
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { runCatching { if (player.isPlaying) player.pause() } }
    LaunchedEffect(ready, playing) {
        if (ready) runCatching { if (playing) player.start() else if (player.isPlaying) player.pause() }
    }
    LaunchedEffect(ready, restarts) {
        if (ready && restarts != restartsBefore) runCatching { player.seekTo(startMs, MediaPlayer.SEEK_CLOSEST) }
    }
    // back to the start of the part at its end
    LaunchedEffect(player, startMs, endMs) {
        while (true) {
            delay(30)
            val looped = runCatching {
                if (player.isPlaying) {
                    val at = player.currentPosition.toLong()
                    playedMs.longValue = at
                    if (at >= endMs) player.seekTo(startMs, MediaPlayer.SEEK_CLOSEST)
                }
            }
            if (looped.isFailure) break
        }
    }
    AndroidView(
        factory = { view },
        modifier = Modifier.fillMaxSize().onSizeChanged { s -> sidePx = s.width },
        update = { v -> if (sidePx > 0) v.showCrop(crop, frame.width, frame.height, sidePx) },
    )
}

/**
 * The view stretches the [width] × [height] video over its square of [sidePx] pixels; this scales and
 * moves it to the [crop] instead.
 */
internal fun TextureView.showCrop(crop: Crop, width: Int, height: Int, sidePx: Int) {
    val (left, top, side) = crop.visibleSquare(width, height)
    val k = sidePx / side
    setTransform(Matrix().apply {
        setScale(width * k / sidePx, height * k / sidePx)
        postTranslate(-left * k, -top * k)
    })
    // the transform only counts when the view is drawn again; a paused video has no next picture to do that
    invalidate()
}

/**
 * The GIF's picture at [atMs], or, while [playing], its pictures up to [endMs] and from [startMs] on in a
 * loop, beginning at [atMs].
 */
@Composable
private fun rememberGifFrame(item: ItemEntity, atMs: Long, playing: Boolean, restarts: Int, startMs: Long, endMs: Long, playedMs: MutableLongState): ImageBitmap? {
    val context = LocalContext.current
    val gif by produceState<GifFrames?>(null, item.uri) {
        val g = withContext(Dispatchers.IO) { readGif(context, item.uri.toUri())?.let { GifFrames.open(it) } }
        value = g
        awaitDispose { g?.release() }
    }
    val frame by produceState<ImageBitmap?>(null, gif, atMs, playing, restarts, startMs, endMs) {
        val g = gif ?: return@produceState
        fun at(ms: Long) = g.frameAt(ms).copy(Bitmap.Config.ARGB_8888, false).asImageBitmap()
        if (!playing) {
            value = at(atMs)
            return@produceState
        }
        var t = atMs
        while (true) {
            value = at(t)
            playedMs.longValue = t
            delay(GIF_STEP_MS)
            t += GIF_STEP_MS
            if (t >= endMs) t = startMs
        }
    }
    return frame
}

private const val GIF_STEP_MS = 40L

/** How often the blurred edge follows the playing video, and how large the copy for it is. */
private const val LIVE_EDGE_STEP_MS = 80L
private const val LIVE_EDGE_SIDE = 96f

/** Loads the frame at [atMs] in the background; keeps showing the previous one while it loads. */
@Composable
private fun rememberVideoFrame(item: ItemEntity, atMs: Long): ImageBitmap? {
    val context = LocalContext.current
    val retriever = remember(item.uri) {
        MediaMetadataRetriever().also { r -> runCatching { r.setDataSource(context, item.uri.toUri()) } }
    }
    val lock = remember(item.uri) { Mutex() }
    val scope = context.container.scope
    DisposableEffect(retriever) {
        // release only when no frame is being read
        onDispose { scope.launch(Dispatchers.IO) { lock.withLock { runCatching { retriever.release() } } } }
    }
    val frame by produceState<ImageBitmap?>(null, retriever, atMs / 100) {
        delay(120)  // wait until the handle rests a moment
        val bitmap = withContext(Dispatchers.IO) {
            lock.withLock {
                runCatching {
                    retriever.getScaledFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST, PREVIEW_SIDE, PREVIEW_SIDE)
                }.getOrNull()
            }
        }
        if (bitmap != null) value = bitmap.asImageBitmap()
    }
    return frame
}
