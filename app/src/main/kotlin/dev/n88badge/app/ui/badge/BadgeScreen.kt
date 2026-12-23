package dev.n88badge.app.ui.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.badge.SyncPlan
import dev.n88badge.app.container
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.ClipCover
import dev.n88badge.app.ui.FitRow
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.ListRow
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.NotePanel
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ROW_ICON_INSET
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.SpaceBar
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.welcome.PairOutcomeDialog
import kotlinx.coroutines.launch

@Composable
fun BadgeScreen() {
    val app = LocalContext.current.container
    val resources = LocalResources.current
    val snackbar = LocalSnackbar.current
    val address by app.settings.badgeAddress.collectAsStateWithLifecycle(null)
    val state by app.settings.badgeState.collectAsStateWithLifecycle(null)
    val step by app.badge.step.collectAsStateWithLifecycle()
    val clips by app.playlists.badgeClips.collectAsStateWithLifecycle(emptyMap())
    val badgeName by app.settings.badgeName.collectAsStateWithLifecycle(null)
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val busy = step != BadgeStep.Idle

    LaunchedEffect(Unit) {
        app.problems.collect { snackbar.showSnackbar(resources.getString(problemRes(it))) }
    }
    val denied = { app.scope.launch { snackbar.showSnackbar(resources.getString(R.string.permission_needed)) }; Unit }
    val pair = rememberBadgeAccess(denied) { app.pairBadge() }
    val paired by app.paired.collectAsStateWithLifecycle()
    val refresh = rememberBadgeAccess(denied) { app.badgeAction { app.badge.refresh() } }
    var deleteName by remember { mutableStateOf("") }
    val delete = rememberBadgeAccess(denied) { val n = deleteName; app.badgeAction { app.badge.delete(n) } }
    var confirmAll by remember { mutableStateOf(false) }
    val deleteAll = rememberBadgeAccess(denied) { app.deleteAllClips() }

    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(emptyList())
    val nav = LocalNavigator.current

    PaperScreen(
        top = { ScreenHeader(badgeName ?: stringResource(R.string.badge_default_name), onBack = { nav.back() }) },
        bottom = {
            when {
                busy -> BadgePanel(step, onCancel = { app.cancelBadgeAction() })
                address == null -> PrimaryButton(stringResource(R.string.badge_pair), onClick = pair)
                else -> PrimaryButton(stringResource(R.string.badge_refresh), icon = AppIcons.Refresh, onClick = refresh)
            }
        },
    ) {
        if (address == null) {
            Hint(stringResource(R.string.badge_not_paired))
            PaperCard { PairSteps() }
            return@PaperScreen
        }
        val s = state
        if (s == null) {
            NotePanel {
                Text(stringResource(R.string.note_unknown), style = MaterialTheme.typography.titleLarge)
                SpaceBar(0f, fits = true, Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.badge_unknown), style = MaterialTheme.typography.bodyMedium)
            }
            return@PaperScreen
        }
        val ours = s.files.sumOf { clips[it]?.clipBytes ?: 0 }
        NotePanel {
            FitRow(
                fill = false,
                first = { Text(stringResource(R.string.note_free, formatSize(s.freeKib * 1024)), style = MaterialTheme.typography.titleLarge) },
                second = { s.battery?.let { BatteryLevel(it, s.batteryLow) } },
            )
            SpaceBar(SyncPlan.shareOf(ours, s.freeKib * 1024), fits = true, Modifier.padding(vertical = 4.dp))
            Text(
                (if (ours > 0) stringResource(R.string.badge_used, formatSize(ours)) + " · " else "") + stringResource(R.string.badge_free_at, seenLabel(s.at)),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (s.batteryLow) Text(stringResource(R.string.battery_low), style = MaterialTheme.typography.bodyMedium, color = N88.paper.ring)
        }
        SectionTitle(stringResource(R.string.badge_on_it))
        if (s.files.isEmpty()) Hint(stringResource(R.string.badge_empty))
        Column {
            s.files.forEachIndexed { i, name ->
                if (i > 0) RowDivider()
                val clip = clips[name]
                val size = clip?.clipBytes?.let { " · " + formatSize(it) } ?: ""
                ListRow(
                    clipLabel(name, clips), if (clip != null) stringResource(R.string.badge_from_app) + size else stringResource(R.string.badge_from_before_short),
                    leading = { playlists.firstOrNull { it.entity.badgeFileName == name }?.let { PlaylistCover(it, 48.dp) } ?: ClipCover(48.dp) },
                    trailing = {
                        IconButton(onClick = { confirmDelete = name }, enabled = !busy, modifier = Modifier.offset(x = ROW_ICON_INSET)) {
                            Icon(AppIcons.Delete, contentDescription = stringResource(R.string.delete), tint = N88.paper.ring)
                        }
                    },
                )
            }
        }
        // everything at once, also clips of other phones; one clip has its own bin already
        if (s.files.size > 1) GhostButton(stringResource(R.string.delete_all), onClick = { confirmAll = true }, enabled = !busy, icon = AppIcons.Delete)
    }

    paired?.takeIf { !it.welcome && !busy }?.let { p ->
        PairOutcomeDialog(p.found, badgeName ?: stringResource(R.string.badge_default_name), onRetry = { app.clearPaired(); pair() }, onClose = { app.clearPaired() })
    }
    if (confirmAll) {
        PaperDialog(
            onDismissRequest = { confirmAll = false }, title = stringResource(R.string.delete_all_title),
            confirmButton = { TextButton({ confirmAll = false; deleteAll() }) { Text(stringResource(R.string.delete_all_yes), color = N88.paper.ring) } },
            dismissButton = { TextButton({ confirmAll = false }) { Text(stringResource(R.string.keep)) } },
        ) { Text(stringResource(R.string.delete_all_body)) }
    }
    confirmDelete?.let { name ->
        PaperDialog(
            onDismissRequest = { confirmDelete = null }, title = stringResource(R.string.delete_clip_title),
            confirmButton = { TextButton({ confirmDelete = null; deleteName = name; delete() }) { Text(stringResource(R.string.delete), color = N88.paper.ring) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text(stringResource(R.string.keep)) } },
        ) { Text(stringResource(R.string.delete_clip_body, clipLabel(name, clips))) }
    }
}

@Composable
private fun BatteryLevel(level: Int, low: Boolean) {
    val color = if (low) N88.paper.ring else MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(AppIcons.Battery, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.battery_at, level), style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** The two steps to make the badge reachable, numbered. */
@Composable
fun PairSteps() {
    // the number and the first line of its text share one middle, and the circle grows with the text
    val line = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() }
    val circle = maxOf(28.dp, line + 6.dp)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(R.string.badge_pair_step1, R.string.badge_pair_step2).forEachIndexed { i, text ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(circle).clip(CircleShape).background(N88.paper.kraft), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = N88.paper.onKraft)
                }
                Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(top = (circle - line) / 2))
            }
        }
    }
}
