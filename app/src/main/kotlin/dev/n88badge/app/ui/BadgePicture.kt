package dev.n88badge.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.container
import dev.n88badge.app.data.BadgeImage
import dev.n88badge.app.data.BadgeLook
import dev.n88badge.app.data.Covers
import dev.n88badge.app.data.Playlist

/**
 * The round picture of the badge, as chosen in its settings. [on] is a playlist that is on the badge, if
 * there is one; its cover is shown when that is the choice.
 */
@Composable
fun BadgePicture(on: Playlist?, size: Dp) {
    val app = LocalContext.current.container
    val image by app.settings.badgeImage.collectAsStateWithLifecycle(null)
    // nothing for the moment until the choice is read, so the drawing does not flash up first
    val i = image ?: return Image(EMPTY, contentDescription = null, modifier = Modifier.size(size))
    BadgePicture(i, i.look, on, size)
}

/** The badge's picture as it looks with the choice [look]. */
@Composable
fun BadgePicture(image: BadgeImage, look: BadgeLook, on: Playlist?, size: Dp) {
    val ownAt = image.ownAt
    when {
        look == BadgeLook.OWN && ownAt != null -> StoredPicture(Covers.BADGE, ownAt, size)
        look == BadgeLook.COVER && on != null -> PlaylistCover(on, size)
        else -> Image(SeoulNight, contentDescription = null, modifier = Modifier.size(size).clip(CircleShape))
    }
}

private val EMPTY = ImageVector.Builder("Empty", 1.dp, 1.dp, 1f, 1f).build()

/** Seoul at night: hills, the tower and the roofs under a pink sky. */
private val SeoulNight: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    val rose = SolidColor(Color(0xFFD9A9C6))
    val paper = SolidColor(Color(0xFFF5F1E8))
    val sage = SolidColor(Color(0xFF789487))
    val forest = SolidColor(Color(0xFF33483D))
    val night = SolidColor(Color(0xFF151C18))
    val sand = SolidColor(Color(0xFFD6C9B6))
    val star = addPathNodes("M0-6Q0 0 5 0Q0 0 0 6Q0 0-5 0Q0 0 0-6")
    fun dot(x: Float, y: Float, r: Float) = addPathNodes("M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z")
    ImageVector.Builder("SeoulNight", 100.dp, 100.dp, 100f, 100f).apply {
        addPath(addPathNodes("M0 0H100V100H0Z"), fill = rose)
        addPath(dot(31f, 35f, 16f), fill = paper)
        addPath(addPathNodes("M0 56Q24 42 46 58T110 48V110H0Z"), fill = sage)
        addPath(addPathNodes("M0 70Q23 77 52 54Q76 40 104 61V100H0Z"), fill = forest)
        addPath(addPathNodes("M61 53L64 32H61L60 27H63L64 23H65V11H66V23H67L68 27H71L70 32H67L69 53Z"), fill = night)
        addPath(addPathNodes("M0 80H18V71H27V84H33V67H42V81H60V64H67V73H76V58H83V77H100V110H0Z"), fill = night)
        group(translationX = 46f, translationY = 16f) { addPath(star, fill = paper) }
        group(translationX = 82f, translationY = 34f, scaleX = 0.8f, scaleY = 0.8f) { addPath(star, fill = paper) }
        // lit windows
        listOf(21f to 76f, 36f to 71f, 39f to 77f, 63f to 68f, 79f to 64f).forEach { (x, y) -> addPath(dot(x, y, 1f), fill = sand) }
    }.build()
}
