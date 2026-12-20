package dev.n88badge.app.ui.editor

import android.graphics.Rect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import dev.n88badge.app.R
import dev.n88badge.app.data.isOwnColor
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.Swatches
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.media.Backdrop
import dev.n88badge.media.Crop
import dev.n88badge.media.PhotoFrames
import kotlin.math.abs

const val MAX_ZOOM = 4f

/** The badge shows a circle of 360 px inside its 368 px frame. */
internal const val VISIBLE = 360f / 368f

/**
 * Edge choices for a zoomed-out picture: blurred copy, black, white. Next to them any own colour can be
 * mixed. The app's palette is left out on purpose, it has nothing to do with what is on the badge.
 */
val FILLS: List<Pair<Int, Int>> = listOf(
    Backdrop.BLUR to R.string.fill_blur,
    0xFF000000.toInt() to R.string.fill_black,
    0xFFFFFFFF.toInt() to R.string.fill_white,
)

/**
 * Round preview: exactly the part of the picture the badge shows, with the chosen edge when zoomed
 * out. Drag to move, pinch to zoom, and a button to put it back in the middle. The [image] may be any size; the crop is relative. While a video
 * plays in the [overlay], [live] is its picture right now, so that the blurred edge moves along like on
 * the badge.
 */
@Composable
fun CropPreview(
    image: ImageBitmap?,
    crop: Crop,
    onChange: (Crop) -> Unit,
    modifier: Modifier = Modifier,
    fraction: Float = 0.84f,
    live: ImageBitmap? = null,
    overlay: @Composable () -> Unit = {},
) {
    val ring = N88.paper.ring
    val description = stringResource(R.string.photo_preview)
    var latest by remember { mutableStateOf(crop) }
    LaunchedEffect(crop) { latest = crop }
    val edge = image != null && crop.leavesEdge(image.width, image.height)
    val source = live ?: image
    val backdrop = remember(source, crop.fill, edge) {
        if (edge && source != null) backdropOf(source, crop.fill, if (live != null) LIVE_SIZE else PhotoFrames.SIZE) else null
    }
    Box(modifier.fillMaxWidth(fraction).aspectRatio(1f)) {
        Box(
            Modifier.fillMaxSize()
                .border(2.dp, ring, CircleShape).padding(8.dp)
                .clip(CircleShape).background(N88.paper.kraft)
                .semantics { contentDescription = description },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val img = image ?: return@Canvas
                val (visLeft, visTop, visSide) = crop.visibleSquare(img.width, img.height)
                val k = size.width / visSide
                if (backdrop != null) {
                    val bi = (backdrop.width * (1 - VISIBLE) / 2).toInt()
                    val bs = backdrop.width - 2 * bi
                    drawImage(backdrop, IntOffset(bi, bi), IntSize(bs, bs), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                }
                // the part of the picture inside the circle
                val l = maxOf(visLeft, 0f); val t = maxOf(visTop, 0f)
                val r = minOf(visLeft + visSide, img.width.toFloat()); val b = minOf(visTop + visSide, img.height.toFloat())
                if (r - l >= 1 && b - t >= 1) {
                    drawImage(
                        img, IntOffset(l.toInt(), t.toInt()), IntSize((r - l).toInt(), (b - t).toInt()),
                        dstOffset = IntOffset(((l - visLeft) * k).toInt(), ((t - visTop) * k).toInt()),
                        dstSize = IntSize(((r - l) * k).toInt(), ((b - t) * k).toInt()),
                    )
                }
            }
            overlay()
            // on top of the overlay, so moving and zooming also work while a video plays
            Box(
                Modifier.fillMaxSize().pointerInput(image) {
                    val img = image ?: return@pointerInput
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val c = latest
                        val z = (c.zoom * zoomChange).coerceIn(Crop.MIN_ZOOM, MAX_ZOOM)
                        // one preview pixel covers (crop side / preview size) image pixels
                        val side = minOf(img.width, img.height) / z
                        val scale = side * VISIBLE / size.width
                        val next = c.copy(
                            centerX = c.centerX - pan.x * scale / img.width,
                            centerY = c.centerY - pan.y * scale / img.height,
                            zoom = z,
                        ).clamped(img)
                        latest = next
                        onChange(next)
                    }
                },
            )
        }
        CenterButton(image != null && !crop.isCentered, Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = 4.dp)) {
            onChange(latest.copy(centerX = 0.5f, centerY = 0.5f))
        }
    }
}

private val Crop.isCentered get() = abs(centerX - 0.5f) < 0.005f && abs(centerY - 0.5f) < 0.005f

/** In the free corner next to the circle, and only while the picture is not in the middle. The zoom stays. */
@Composable
private fun CenterButton(visible: Boolean, modifier: Modifier, onClick: () -> Unit) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        // 48 dp to touch, 40 dp to see
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(N88.paper.card).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Center, stringResource(R.string.center), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp)) }
        }
    }
}

/** Left, top and side of the part of a [width] × [height] picture that the round screen shows. */
fun Crop.visibleSquare(width: Int, height: Int): Triple<Float, Float, Float> {
    val sq = square(width, height)
    // the circle shows the middle 360/368 of the square
    val inset = sq.width() * (1 - VISIBLE) / 2
    return Triple(sq.left + inset, sq.top + inset, sq.width() * VISIBLE)
}

/** An edge that is made many times a second is drawn small; on a blur that does not show. */
private const val LIVE_SIZE = 92

/** The edge around a zoomed-out picture, made the same way as for the badge, [size] pixels wide. */
private fun backdropOf(image: ImageBitmap, fill: Int, size: Int): ImageBitmap {
    val source = image.asAndroidBitmap()
    val out = createBitmap(size, size)
    Backdrop.draw(android.graphics.Canvas(out), fill, source, Backdrop.cover(source.width, source.height, Rect(0, 0, source.width, source.height)), size)
    return out.asImageBitmap()
}

/** Zoom slider with its value. Below 1× the picture gets smaller than the circle. */
@Composable
fun ZoomRow(crop: Crop, image: ImageBitmap?, onChange: (Crop) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.zoom), style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = crop.zoom,
            onValueChange = { z ->
                // snaps to 1×, where the picture just fills the circle
                val snapped = if (z in 0.95f..1.05f) 1f else z
                onChange(crop.copy(zoom = snapped).clamped(image))
            },
            valueRange = Crop.MIN_ZOOM..MAX_ZOOM, modifier = Modifier.weight(1f),
        )
        Text(
            "%.1f×".format(crop.zoom).replace('.', ','), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 40.dp), textAlign = TextAlign.End,
        )
    }
}

/** Choice of what fills the edge; shown only while the picture does not fill the circle. */
@Composable
fun FillRow(crop: Crop, image: ImageBitmap?, onChange: (Crop) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.fill_title), style = MaterialTheme.typography.bodyLarge)
        val chosen = FILLS.indexOfFirst { it.first == crop.fill }
        val names = FILLS.map { (fill, label) -> (if (fill == Backdrop.BLUR) Color.DarkGray else Color(fill)) to stringResource(label) }
        Swatches(
            names, if (chosen >= 0) chosen else crop.fill,
            drawn = { i ->
                if (FILLS[i].first == Backdrop.BLUR) {
                    if (image != null) Image(image, null, Modifier.fillMaxSize().blur(3.dp), contentScale = ContentScale.Crop)
                    // keeps the check mark readable on any picture
                    if (i == chosen) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
                }
            },
        ) { i -> onChange(crop.copy(fill = if (isOwnColor(i)) i else FILLS[i].first)) }
    }
}

/**
 * Keeps the crop square inside the image where it fits, and the image inside the square where the
 * square is larger.
 */
fun Crop.clamped(image: ImageBitmap?): Crop {
    image ?: return this
    val side = minOf(image.width, image.height) / zoom
    val hx = side / 2 / image.width
    val hy = side / 2 / image.height
    return copy(
        centerX = centerX.coerceIn(minOf(hx, 1 - hx), maxOf(hx, 1 - hx)),
        centerY = centerY.coerceIn(minOf(hy, 1 - hy), maxOf(hy, 1 - hy)),
    )
}

/** Saves what the preview shows as the playlist's cover picture. */
@Composable
fun CoverButton(onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled) {
        Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.cover_set_here), style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The upper part of an editor: the round preview and its buttons. It stays in place while the settings
 * below it scroll, so the effect of every change is visible.
 */
@Composable
fun EditorHeader(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content()
    }
}

/** Size of the preview at the top of an editor: large, but leaves room for the settings. */
const val HEADER_PREVIEW = 0.66f
