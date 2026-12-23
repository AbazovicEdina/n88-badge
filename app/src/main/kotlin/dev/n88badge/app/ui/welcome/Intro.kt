package dev.n88badge.app.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader

/** How many cards explain the badge. */
const val INTRO_PAGES = 3

/**
 * A short message for the middle of a centered screen: a round icon, a title and what follows. Used by
 * the cards that explain the badge and by the end of a pairing. [rose]: a warning or a "please wait".
 */
@Composable
fun CenteredMessage(icon: ImageVector, title: String, rose: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(if (rose) colors.tertiaryContainer else colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (rose) colors.onTertiaryContainer else colors.onPrimaryContainer, modifier = Modifier.size(38.dp))
        }
        Text(
            // like the gift that arrives: the same centered title and hint
            title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        content()
    }
}

/** Text of a [CenteredMessage]: a hint, centered. */
@Composable
fun CenteredText(text: String) = Hint(text, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)

/** One of the cards that explain the badge, with the dots that show where in the cards one is. */
@Composable
fun IntroCard(page: Int) {
    val (icon, title, body) = when (page) {
        0 -> Triple(AppIcons.Play, R.string.intro_play_title, R.string.intro_play_body)
        1 -> Triple(AppIcons.Bluetooth, R.string.intro_button_title, R.string.intro_button_body)
        else -> Triple(AppIcons.Hand, R.string.intro_wait_title, R.string.intro_wait_body)
    }
    CenteredMessage(icon, stringResource(title), rose = page == INTRO_PAGES - 1) {
        CenteredText(stringResource(body))
        PageDots(page)
    }
}

@Composable
private fun PageDots(page: Int) {
    val label = stringResource(R.string.intro_page, page + 1, INTRO_PAGES)
    Row(Modifier.padding(top = 8.dp).semantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(INTRO_PAGES) { i ->
            Box(
                Modifier.size(8.dp).clip(CircleShape)
                    .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

/** The end of a pairing: the badge is known now, or how to find it. */
@Composable
fun PairOutcome(found: Boolean, badgeName: String) {
    if (found) {
        CenteredMessage(AppIcons.Check, stringResource(R.string.pair_done_title, badgeName)) {
            CenteredText(stringResource(R.string.pair_done_body))
        }
    } else {
        CenteredMessage(AppIcons.Search, stringResource(R.string.pair_missing_title), rose = true) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.pair_missing_on, R.string.pair_missing_screen, R.string.pair_missing_near).forEach { CenteredText(stringResource(it)) }
            }
        }
    }
}

/** The end of a pairing that was started from the badge pages: the same words, as a dialog. */
@Composable
fun PairOutcomeDialog(found: Boolean, badgeName: String, onRetry: () -> Unit, onClose: () -> Unit) {
    PaperDialog(
        onDismissRequest = onClose,
        title = if (found) stringResource(R.string.pair_done_title, badgeName) else stringResource(R.string.pair_missing_title),
        confirmButton = {
            if (found) TextButton(onClose) { Text(stringResource(R.string.done)) }
            else TextButton(onRetry) { Text(stringResource(R.string.try_again)) }
        },
        dismissButton = if (found) null else ({ TextButton(onClose) { Text(stringResource(R.string.cancel)) } }),
    ) {
        if (found) Text(stringResource(R.string.pair_done_body))
        else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(R.string.pair_missing_on, R.string.pair_missing_screen, R.string.pair_missing_near).forEach { Text(stringResource(it)) }
        }
    }
}

/** What the settings explain about the badge, in this order: icon, title, text. */
private val HOW = listOf(
    Triple(AppIcons.Play, R.string.intro_play_title, R.string.intro_play_body),
    Triple(AppIcons.Playlist, R.string.how_clip_title, R.string.how_clip_body),
    Triple(AppIcons.Bluetooth, R.string.intro_button_title, R.string.how_button_body),
    Triple(AppIcons.Link, R.string.how_link_title, R.string.how_link_body),
    Triple(AppIcons.Hand, R.string.how_wait_title, R.string.how_wait_body),
    Triple(AppIcons.Qr, R.string.how_qr_title, R.string.how_qr_body),
    Triple(AppIcons.Delete, R.string.how_delete_title, R.string.how_delete_body),
)

/**
 * The badge explained in full, to read up on later. The first start keeps the three short cards; this page
 * says the same and more, all at once, without tapping through.
 */
@Composable
fun IntroScreen() {
    val nav = LocalNavigator.current
    PaperScreen(top = { ScreenHeader(stringResource(R.string.intro_row), onBack = { nav.back() }) }) {
        Column {
            HOW.forEachIndexed { i, (icon, title, body) ->
                if (i > 0) RowDivider()
                HowRow(icon, stringResource(title), stringResource(body))
            }
        }
    }
}

/** One thing to know: plain text with its icon, not a button. */
@Composable
private fun HowRow(icon: ImageVector, title: String, body: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(top = 1.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { heading() })
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
