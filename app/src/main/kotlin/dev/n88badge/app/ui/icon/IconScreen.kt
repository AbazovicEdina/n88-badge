package dev.n88badge.app.ui.icon

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.MainActivity
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.editor.CropPreview
import dev.n88badge.app.ui.editor.FillRow
import dev.n88badge.app.ui.editor.ZoomRow
import dev.n88badge.media.Backdrop
import dev.n88badge.media.Crop
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHORTCUT_ID = "own_icon"

/** Adaptive icons are 108 dp with the middle 72 dp visible; at 4 px per dp. */
private const val ICON_PX = 432
private const val VISIBLE_SHARE = 72f / 108f

/**
 * An own picture as a shortcut on the home screen. Android does not let an app change its real icon to
 * any picture, so the app asks the launcher to pin a shortcut with it instead. The picture stays on
 * the phone; nothing is stored by the app.
 */
@Composable
fun IconScreen(uri: String) {
    val context = LocalContext.current
    val app = context.container
    val nav = LocalNavigator.current
    val snackbar = LocalSnackbar.current
    val resources = LocalResources.current
    val name by app.settings.badgeName.collectAsStateWithLifecycle(null)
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
        top = { ScreenHeader(stringResource(R.string.icon_title), onBack = { nav.back() }) },
        bottom = {
            PrimaryButton(stringResource(R.string.icon_pin), enabled = image != null, onClick = {
                val label = name ?: resources.getString(R.string.app_name)
                app.scope.launch {
                    val message = withContext(Dispatchers.IO) {
                        runCatching { pin(context, uri.toUri(), crop, label) }.getOrElse { R.string.icon_failed }
                    }
                    snackbar.showSnackbar(resources.getString(message))
                }
                nav.back()
            })
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CropPreview(image, crop, onChange = { c -> crop = c })
            Hint(stringResource(R.string.icon_hint), textAlign = TextAlign.Center)
        }
        PaperCard {
            ZoomRow(crop, image) { c -> crop = c }
            AnimatedVisibility(crop.zoom < 1f) { FillRow(crop, image) { c -> crop = c } }
        }
    }
}

/** Renders the icon and asks the launcher to pin it, or updates an existing one. Returns the message to show. */
private fun pin(context: Context, uri: Uri, crop: Crop, label: String): Int {
    val sm = context.getSystemService(ShortcutManager::class.java)
    if (!sm.isRequestPinShortcutSupported) return R.string.icon_unsupported
    val info = ShortcutInfo.Builder(context, SHORTCUT_ID)
        .setShortLabel(label)
        .setIcon(Icon.createWithAdaptiveBitmap(render(context, uri, crop)))
        .setIntent(
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
        .build()
    return if (sm.pinnedShortcuts.any { it.id == SHORTCUT_ID }) {
        sm.updateShortcuts(listOf(info))
        R.string.icon_updated
    } else {
        sm.requestPinShortcut(info, null)
        R.string.icon_requested
    }
}

/**
 * The chosen square fills the visible middle of the icon; the rest of the 108 dp layer continues the
 * picture, or the chosen edge where the picture ends.
 */
private fun render(context: Context, uri: Uri, crop: Crop): Bitmap {
    var square: Rect? = null
    var scale = 1f
    val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        val w = info.size.width
        val h = info.size.height
        val sq = crop.square(w, h)
        square = sq
        // the visible square becomes 288 px, the whole layer 432 px
        scale = ICON_PX * VISIBLE_SHARE / sq.width()
        d.setTargetSize(maxOf(1, (w * scale).roundToInt()), maxOf(1, (h * scale).roundToInt()))
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val sq = checkNotNull(square)
    val out = createBitmap(ICON_PX, ICON_PX)
    val canvas = Canvas(out)
    Backdrop.draw(canvas, crop.fill, picture, Backdrop.cover(picture.width, picture.height, Rect(0, 0, picture.width, picture.height)), ICON_PX)
    val margin = ICON_PX * (1 - VISIBLE_SHARE) / 2
    canvas.drawBitmap(picture, margin - sq.left * scale, margin - sq.top * scale, Paint(Paint.FILTER_BITMAP_FLAG))
    picture.recycle()
    return out
}
