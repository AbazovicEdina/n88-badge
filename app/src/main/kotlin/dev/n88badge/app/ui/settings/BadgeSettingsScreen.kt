package dev.n88badge.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.container
import dev.n88badge.app.data.BadgeImage
import dev.n88badge.app.data.BadgeLook
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.BadgePicture
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.ListRow
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.Route
import dev.n88badge.app.ui.RowArrow
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.Segmented
import dev.n88badge.app.ui.TickMark
import dev.n88badge.app.ui.badge.BadgePanel
import dev.n88badge.app.ui.badge.problemRes
import dev.n88badge.app.ui.badge.rememberBadgeAccess
import dev.n88badge.app.ui.welcome.PairOutcomeDialog
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space
import dev.n88badge.protocol.Control
import kotlinx.coroutines.launch

/**
 * The badge's own settings, usually set once: its name and picture in the app and the language of its menus.
 * Connecting another badge sits apart at the bottom.
 */
@Composable
fun BadgeSettingsScreen() {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val resources = LocalResources.current
    val snackbar = LocalSnackbar.current
    val name by app.settings.badgeName.collectAsStateWithLifecycle(null)
    val language by app.settings.badgeLanguage.collectAsStateWithLifecycle(Control.LANGUAGE_ENGLISH)
    val address by app.settings.badgeAddress.collectAsStateWithLifecycle(null)
    val step by app.badge.step.collectAsStateWithLifecycle()
    val image by app.settings.badgeImage.collectAsStateWithLifecycle(BadgeImage())
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(emptyList())
    var naming by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) nav.go(Route.BadgePicture(uri.toString()))
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(Unit) { app.problems.collect { snackbar.showSnackbar(resources.getString(problemRes(it))) } }
    val pair = rememberBadgeAccess({ app.scope.launch { snackbar.showSnackbar(resources.getString(R.string.permission_needed)) } }) {
        app.pairBadge()
    }
    val paired by app.paired.collectAsStateWithLifecycle()
    paired?.takeIf { !it.welcome && step == BadgeStep.Idle }?.let { p ->
        PairOutcomeDialog(p.found, name ?: stringResource(R.string.badge_default_name), onRetry = { app.clearPaired(); pair() }, onClose = { app.clearPaired() })
    }

    PaperScreen(
        top = { ScreenHeader(stringResource(R.string.badge_settings_title), onBack = { nav.back() }) },
        bottom = {
            if (step != BadgeStep.Idle) {
                BadgePanel(step, onCancel = { app.cancelBadgeAction() })
            } else {
                GhostButton(stringResource(if (address == null) R.string.badge_pair else R.string.badge_pair_again), onClick = pair)
            }
        },
    ) {
        PaperCard(padding = 0.dp) {
            ListRow(
                stringResource(R.string.badge_name), name ?: stringResource(R.string.badge_name_none),
                Modifier.clickable(role = Role.Button) { naming = true }.padding(horizontal = Space.card),
                leading = { Icon(AppIcons.Edit, contentDescription = null) },
                trailing = { RowArrow() },
            )
        }
        SectionTitle(stringResource(R.string.badge_picture))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BadgeLook.entries.forEach { look ->
                LookTile(look, image, playlists.firstOrNull { it.entity.badgeFileName != null }, selected = look == image.look, Modifier.weight(1f)) {
                    // the first own picture has to be picked before it can be shown
                    if (look == BadgeLook.OWN && image.ownAt == null) pick() else app.scope.launch { app.settings.setBadgeLook(look) }
                }
            }
        }
        if (image.look == BadgeLook.OWN) GhostButton(stringResource(R.string.badge_picture_change), onClick = pick, icon = AppIcons.Image, minHeight = 50.dp)
        Hint(
            stringResource(if (image.look == BadgeLook.COVER) R.string.badge_picture_cover_hint else R.string.badge_picture_hint),
        )
        SectionTitle(stringResource(R.string.badge_language))
        val codes = listOf(Control.LANGUAGE_ENGLISH, Control.LANGUAGE_GERMAN)
        Segmented(codes.map { stringResource(languageLabel(it)) }, codes.indexOf(language).coerceAtLeast(0)) { i ->
            app.scope.launch { app.settings.setBadgeLanguage(codes[i]) }
        }
        Hint(stringResource(R.string.badge_language_hint))
    }

    if (naming) NameDialog(name.orEmpty(), onDismiss = { naming = false }) { n ->
        naming = false
        app.scope.launch { app.settings.setBadgeName(n) }
    }
}

/** One picture to choose, round like the badge, with its name; the chosen one has a ring and a check mark. */
@Composable
private fun LookTile(look: BadgeLook, image: BadgeImage, on: Playlist?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(MaterialTheme.shapes.medium).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Box(Modifier.border(2.dp, if (selected) colors.onSurface else Color.Transparent, CircleShape).padding(5.dp)) {
                if (look == BadgeLook.OWN && image.ownAt == null) {
                    Box(Modifier.size(LOOK_SIZE).clip(CircleShape).background(N88.paper.track), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Add, contentDescription = null, tint = colors.onSurface)
                    }
                } else if (look == BadgeLook.COVER && on == null) {
                    Box(Modifier.size(LOOK_SIZE).clip(CircleShape).background(N88.paper.track), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Image, contentDescription = null, tint = colors.onSurfaceVariant)
                    }
                } else BadgePicture(image, look, on, LOOK_SIZE)
            }
            if (selected) TickMark(Modifier.align(Alignment.TopEnd))
        }
        Text(
            stringResource(
                when (look) {
                    BadgeLook.SEOUL -> R.string.badge_picture_seoul
                    BadgeLook.COVER -> R.string.badge_picture_cover
                    BadgeLook.OWN -> R.string.badge_picture_own
                },
            ),
            style = if (selected) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant, maxLines = 1, softWrap = false,
        )
    }
}

private val LOOK_SIZE = 72.dp

@Composable
private fun NameDialog(initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    PaperDialog(
        onDismissRequest = onDismiss, title = stringResource(R.string.badge_name),
        confirmButton = { TextButton({ onDone(text) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it.take(24) }, singleLine = true, placeholder = { Text(stringResource(R.string.badge_default_name)) })
            Hint(stringResource(R.string.badge_name_hint))
        }
    }
}
