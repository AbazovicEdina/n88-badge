package dev.n88badge.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.BadgePicture
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space

/** The full text; the browser opens it, the app itself has no internet. */
private const val DETAILS = "https://github.com/AbazovicEdina/n88-badge/blob/main/PRIVACY.md"

/** Where pictures go and what the app does not do, in a few words. The details are in PRIVACY.md. */
@Composable
fun PrivacyScreen() {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    PaperScreen(top = { ScreenHeader(stringResource(R.string.privacy), onBack = { nav.back() }) }) {
        PaperCard {
            Way()
            Text(
                stringResource(R.string.privacy_way), style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        SectionTitle(stringResource(R.string.privacy_sees))
        Text(stringResource(R.string.privacy_sees_body), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.privacy_gifts), style = MaterialTheme.typography.bodyLarge)

        SectionTitle(stringResource(R.string.privacy_none))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row { Missing(R.string.privacy_no_internet, Modifier.weight(1f)); Missing(R.string.privacy_no_account, Modifier.weight(1f)) }
            Row { Missing(R.string.privacy_no_ads, Modifier.weight(1f)); Missing(R.string.privacy_no_statistics, Modifier.weight(1f)) }
        }

        PaperCard(Modifier.padding(top = Space.section - Space.item), padding = 0.dp) {
            Column {
                SettingRow(
                    AppIcons.Lock, stringResource(R.string.privacy_permissions), stringResource(R.string.privacy_permissions_list),
                    onClick = { context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) },
                )
                RowDivider(Modifier.padding(horizontal = Space.card))
                SettingRow(
                    AppIcons.Open, stringResource(R.string.privacy_details), stringResource(R.string.privacy_details_where),
                    onClick = { context.open(Intent(Intent.ACTION_VIEW, DETAILS.toUri())) },
                )
            }
        }
        Hint(stringResource(R.string.privacy_bluetooth))
    }
}

/** A phone without a browser stays on this page. */
private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}

/** Something the app does not have. Plain text, so it does not look like a button. */
@Composable
private fun Missing(@StringRes text: Int, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(AppIcons.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The way of the pictures: from the phone over Bluetooth to the badge. The words below say the same. */
@Composable
private fun Way() {
    val app = LocalContext.current.container
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(emptyList())
    val case = N88.paper.action
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 72.dp, height = 124.dp)) {
            val edge = 7.dp.toPx()
            drawRoundRect(case, cornerRadius = CornerRadius(14.dp.toPx()))
            drawRoundRect(SCREEN, Offset(edge, edge), Size(size.width - 2 * edge, size.height - 2 * edge), CornerRadius(8.dp.toPx()))
            val inner = edge + 5.dp.toPx()
            val gap = 4.dp.toPx()
            val tile = Size((size.width - 2 * inner - gap) / 2, (size.height - 2 * inner - 2 * gap) / 3)
            PICTURES.forEachIndexed { i, colors ->
                val at = Offset(inner + i % 2 * (tile.width + gap), inner + i / 2 * (tile.height + gap))
                drawRoundRect(Brush.linearGradient(colors, at, Offset(at.x + tile.width, at.y + tile.height)), at, tile, CornerRadius(4.dp.toPx()))
            }
        }
        // shorter where there is little room, so the badge stays round
        Box(Modifier.weight(1f, fill = false).padding(horizontal = 6.dp).widthIn(max = 88.dp).fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                drawLine(line, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            }
            Box(Modifier.size(36.dp).background(case, CircleShape), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Bluetooth, contentDescription = null, tint = N88.paper.onAction, modifier = Modifier.size(20.dp))
            }
        }
        Box(Modifier.background(case, CircleShape).padding(7.dp)) { BadgePicture(playlists.firstOrNull { it.entity.badgeFileName != null }, 92.dp) }
    }
}

private val SCREEN = Color(0xFFF5F1E8)

/** Six made-up pictures in the colours of the app. */
private val PICTURES = listOf(
    0xFF33483D to 0xFF789487, 0xFFD9A9C6 to 0xFFF5F1E8, 0xFFD6C9B6 to 0xFF789487,
    0xFF633B54 to 0xFFD9A9C6, 0xFF789487 to 0xFFD6C9B6, 0xFF33483D to 0xFF633B54,
).map { (from, to) -> listOf(Color(from), Color(to)) }
