package dev.n88badge.app.ui.playlist

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.PreviewClip
import dev.n88badge.app.container
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PlayControls
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.editor.EditorHeader
import dev.n88badge.app.ui.editor.VISIBLE
import dev.n88badge.app.ui.formatDuration
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * The whole playlist as the badge will play it, from the very clip the badge would get. Grows out of the
 * cover at [from] and back into it.
 */
@Composable
fun PreviewScreen(id: Long, from: Rect?) {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val playlist by app.playlists.playlist(id).collectAsStateWithLifecycle(app.playlists.lastSeen(id))
    val p = playlist ?: return

    var clip by remember { mutableStateOf<PreviewClip?>(null) }
    var made by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    // stays while the next clip is made
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    var positionMs by remember { mutableLongStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var scrubbing by remember { mutableStateOf(false) }

    val fingerprint = remember(p.entity, p.items) { p.fingerprint }
    LaunchedEffect(fingerprint) {
        clip = null
        made = 0
        failed = false
        try {
            clip = app.previews.clip(p) { made = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            app.debugLog.log("preview failed: ${e.javaClass.simpleName}: ${e.message}")
            failed = true
        }
    }
    LaunchedEffect(clip) {
        val c = clip ?: return@LaunchedEffect
        if (positionMs >= c.lengthMs) positionMs = 0
        snapshotFlow { c.frameAt(positionMs) }.collect { i -> c.picture(i)?.let { picture = it } }
    }
    LaunchedEffect(clip, playing, scrubbing) {
        val c = clip ?: return@LaunchedEffect
        if (!playing || scrubbing || p.isStill) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        var exact = positionMs.toDouble()
        var written = positionMs
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            // "from the start" moved it
            if (positionMs != written) exact = positionMs.toDouble()
            exact = (exact + minOf((now - last) / 1e6, LONGEST_STEP_MS)) % c.lengthMs
            last = now
            // written only when the picture changes or the slider has to move on
            val next = exact.toLong()
            written = if (c.frameAt(next) != c.frameAt(positionMs) || abs(next - positionMs) >= SLIDER_STEP_MS) next else positionMs
            positionMs = written
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { playing = false }

    val grown = remember { Animatable(if (from == null) 1f else 0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(320)) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close = {
        if (!closing) {
            closing = true
            playing = false
            scope.launch {
                if (from != null) grown.animateTo(0f, tween(240))
                nav.back()
            }
        }
    }
    BackHandler { close() }

    PaperScreen(
        top = {
            Box(Modifier.graphicsLayer { alpha = grown.value }) { ScreenHeader(stringResource(R.string.preview), onBack = { close() }) }
            EditorHeader {
                RoundClip(
                    p, picture, from, grown = { grown.value }, made = { if (clip == null && !failed) made / 100f else null },
                    onClick = if (clip != null && !p.isStill) { { playing = !playing } } else null, playing = playing,
                )
            }
        },
    ) {
        Column(Modifier.graphicsLayer { alpha = grown.value }, verticalArrangement = Arrangement.spacedBy(Space.item)) {
            if (!p.isStill) {
                Position(
                    { positionMs }, clip?.lengthMs ?: p.totalMs, enabled = clip != null,
                    onMove = { scrubbing = true; positionMs = it }, onMoved = { scrubbing = false },
                )
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PlayControls(playing && clip != null, enabled = clip != null, canRestart = true, onRestart = { positionMs = 0 }, onToggle = { playing = !playing })
                }
            }
            val c = clip
            Hint(
                when {
                    failed -> stringResource(R.string.preview_failed)
                    c == null -> stringResource(R.string.preview_making)
                    else -> stringResource(R.string.video_cost, formatSize(c.bytes))
                },
                Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            if (p.hasVideos) {
                SectionTitle(stringResource(R.string.motion))
                MotionChoice(p) { m -> app.scope.launch { app.playlists.setMotion(p.entity, m) } }
            }
        }
    }
}

/** The longest time between two pictures of the phone that counts; a stutter does not skip ahead. */
private const val LONGEST_STEP_MS = 100.0
private const val SLIDER_STEP_MS = 100

/** The ring around the preview and the room between them. */
private val RING_SPACE = 10.dp

/** About the size of the real screen (1.85 inches are 296 dp) with the ring around it. */
private val LARGEST = 296.dp + RING_SPACE * 2

/**
 * The round screen. While it grows or shrinks ([grown] below 1) it sits between the cover at [from] and
 * its own place, and the cover's picture fades into the clip's. [made] is the finished share of the clip,
 * null when there is nothing to wait for.
 */
@Composable
private fun RoundClip(
    p: Playlist, picture: ImageBitmap?, from: Rect?, grown: () -> Float, made: () -> Float?, onClick: (() -> Unit)?, playing: Boolean,
) {
    val ring = N88.paper.ring
    val arc = MaterialTheme.colorScheme.onSurface
    val description = stringResource(R.string.photo_preview)
    val action = stringResource(if (playing) R.string.video_pause else R.string.video_play)
    // leaves room for the controls on a short screen
    val limit = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.45f
    val shown by animateFloatAsState(if (picture != null) 1f else 0f, tween(200), label = "picture")
    var place by remember { mutableStateOf(Rect.Zero) }
    Box(
        Modifier.padding(horizontal = Space.edge).widthIn(max = minOf(LARGEST, limit)).fillMaxWidth().aspectRatio(1f)
            .drawBehind {
                val line = 2.dp.toPx()
                drawCircle(ring, radius = (size.minDimension - line) / 2, alpha = grown(), style = Stroke(line))
                made()?.let { share ->
                    val w = 4.dp.toPx()
                    drawArc(
                        arc, startAngle = -90f, sweepAngle = 360f * share.coerceIn(0.02f, 1f), useCenter = false, alpha = grown(),
                        topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round),
                    )
                }
            }
            .padding(RING_SPACE)
            .onPlaced { place = Rect(it.positionInRoot(), it.size.toSize()) },
    ) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    val t = grown()
                    if (from != null && t < 1f && place.width > 0f) {
                        transformOrigin = TransformOrigin(0f, 0f)
                        val k = lerp(from.width / place.width, 1f, t)
                        scaleX = k
                        scaleY = k
                        translationX = (from.left - place.left) * (1 - t)
                        translationY = (from.top - place.top) * (1 - t)
                    }
                    shape = CircleShape
                    clip = true
                }
                .then(if (onClick != null) Modifier.clickable(onClickLabel = action, onClick = onClick) else Modifier)
                .semantics { contentDescription = description },
        ) {
            // the cover as the playlist's page has loaded it already, so there is no gap
            Box(
                Modifier.requiredSize(HERO_COVER).graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = place.width / size.width
                    scaleY = scaleX
                },
            ) { PlaylistCover(p, HERO_COVER) }
            if (picture != null) Canvas(Modifier.fillMaxSize()) {
                // the screen hides the outermost pixels of the frame
                val inset = (picture.width * (1 - VISIBLE) / 2).toInt()
                val side = picture.width - 2 * inset
                drawImage(
                    picture, IntOffset(inset, inset), IntSize(side, side), dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    alpha = shown * grown(),
                )
            }
        }
    }
}

/** Where in the playlist the preview is, to drag. */
@Composable
private fun Position(at: () -> Long, lengthMs: Long, enabled: Boolean, onMove: (Long) -> Unit, onMoved: () -> Unit) {
    val ms = at().coerceIn(0, lengthMs)
    // whole seconds that have passed, like a player shows them
    val time = formatDuration(ms - ms % 1000)
    val label = stringResource(R.string.preview_position)
    Column {
        Slider(
            value = ms.toFloat(), onValueChange = { onMove(it.toLong()) }, onValueChangeFinished = onMoved,
            valueRange = 0f..lengthMs.toFloat(), enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label; stateDescription = time },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatDuration(lengthMs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
