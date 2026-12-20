package dev.n88badge.app.ui.upload

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.badge.UploadState
import dev.n88badge.app.container
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.PlaylistEntity
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.HandText
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.ListRow
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.TapedNote
import dev.n88badge.app.ui.badge.BadgePanel
import dev.n88badge.app.ui.badge.clipLabel
import dev.n88badge.app.ui.badge.problemRes
import dev.n88badge.app.ui.badge.rememberBadgeAccess
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.progress
import dev.n88badge.app.ui.scrollThumb
import dev.n88badge.app.ui.summaryLabel
import dev.n88badge.app.ui.theme.N88
import kotlinx.coroutines.launch

@Composable
fun UploadScreen(playlistId: Long) {
    val app = LocalContext.current.container
    val resources = LocalResources.current
    val nav = LocalNavigator.current
    val snackbar = LocalSnackbar.current
    val playlist by app.playlists.playlist(playlistId).collectAsStateWithLifecycle(null)
    val state by app.uploads.state.collectAsStateWithLifecycle()
    val step by app.badge.step.collectAsStateWithLifecycle()
    val clips by app.playlists.badgeClips.collectAsStateWithLifecycle(emptyMap())
    val p = playlist

    val start = rememberBadgeAccess(
        onDenied = { app.scope.launch { snackbar.showSnackbar(resources.getString(R.string.permission_needed)) } },
        notifications = true,
    ) { playlist?.let { app.startUpload(listOf(it)) } }
    // start once the playlist is loaded, unless this playlist is already on its way
    LaunchedEffect(p != null) { if (p != null && state?.playlistId != playlistId) { app.uploads.clear(); start() } }
    // keep the screen on while the clip is made and sent
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    WatchUpload()

    val s = state?.takeIf { it.playlistId == playlistId }
    val leave = { app.uploads.clear(); nav.back() }
    val cancel = { app.uploads.cancel(); nav.back() }

    UploadContent(p, s, step, clips, onBack = nav::back, onLeave = leave, onCancel = cancel, onRetry = { app.uploads.clear(); start() })
}

/** Tells the upload that a screen about it is in front, so it need not ask for the button by notification. */
@Composable
fun WatchUpload() {
    val uploads = LocalContext.current.container.uploads
    LifecycleStartEffect(uploads) {
        uploads.watched = true
        onStopOrDispose { uploads.watched = false }
    }
}

/** The steps of one upload, each state drawn from its arguments alone. */
@Composable
internal fun UploadContent(
    p: Playlist?,
    s: UploadState?,
    step: BadgeStep,
    clips: Map<String, PlaylistEntity>,
    onBack: () -> Unit,
    onLeave: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    PaperScreen(
        top = { ScreenHeader(stringResource(R.string.upload_title), onBack = if (s is UploadState.Done || s is UploadState.Failed) onLeave else onBack) },
        bottom = {
            when {
                s is UploadState.Done -> PrimaryButton(stringResource(R.string.done), onClick = onLeave)
                s is UploadState.Failed -> {
                    PrimaryButton(stringResource(R.string.try_again), icon = AppIcons.Refresh, onClick = onRetry)
                    GhostButton(stringResource(R.string.cancel), onClick = onLeave)
                }
                s is UploadState.Transferring && step != BadgeStep.Idle -> BadgePanel(step, onCancel = onCancel)
                else -> GhostButton(stringResource(R.string.cancel), onClick = onCancel)
            }
        },
    ) {
        if (p != null) ListRow(p.name, summaryLabel(p), leading = { PlaylistCover(p, 48.dp) })

        val rendered = s != null && s !is UploadState.Rendering
        val connected = rendered && (step is BadgeStep.Working || s is UploadState.Done || s is UploadState.Choosing)
        PaperCard {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                StepRow(
                    stringResource(R.string.upload_rendering), done = rendered, active = s is UploadState.Rendering,
                    detail = (s as? UploadState.Rendering)?.let { "${it.progress} %" } ?: (s as? UploadState.Transferring)?.let { formatSize(it.clipBytes) },
                )
                StepRow(stringResource(R.string.upload_connected), done = connected, active = rendered && !connected && s !is UploadState.Failed, detail = null)
                StepRow(stringResource(R.string.upload_transfer), done = s is UploadState.Done, active = connected && s !is UploadState.Done && s !is UploadState.Failed, detail = null)
            }
        }
        if (s != null && s !is UploadState.Done && s !is UploadState.Failed) Hint(stringResource(R.string.upload_leave_ok))
        if (s is UploadState.Failed) Text(stringResource(problemRes(s.problem)), style = MaterialTheme.typography.titleSmall, color = N88.paper.ring)
        if (s is UploadState.Done) TapedNote(Modifier.padding(top = 16.dp)) { HandText(stringResource(R.string.upload_done_note)) }
    }

    if (s is UploadState.Choosing) ChooseVictim(s, clips)
}

@Composable
private fun StepRow(label: String, done: Boolean, active: Boolean, detail: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            when {
                done -> Box(Modifier.size(28.dp).clip(CircleShape).background(N88.paper.action).border(1.5.dp, N88.paper.actionEdge, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Check, contentDescription = null, tint = N88.paper.onAction, modifier = Modifier.size(18.dp))
                }
                active -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                else -> Box(Modifier.size(28.dp).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
            }
        }
        Text(
            label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (done || active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Not enough room on the badge: which clip may go for the new one. */
@Composable
internal fun ChooseVictim(s: UploadState.Choosing, clips: Map<String, PlaylistEntity>) {
    var picked by remember(s) { mutableStateOf<String?>(null) }
    val missing = ((s.needKib - s.snapshot.freeKib).coerceAtLeast(1)) * 1024
    PaperDialog(
        onDismissRequest = { }, title = stringResource(R.string.upload_choose_title),
        confirmButton = { TextButton({ s.answer.complete(picked) }, enabled = picked != null) { Text(stringResource(R.string.upload_choose_delete)) } },
        dismissButton = { TextButton({ s.answer.complete(null) }) { Text(stringResource(R.string.cancel)) } },
    ) {
        // many clips scroll; the buttons below stay
        val scroll = rememberScrollState()
        Column(Modifier.scrollThumb { scroll.progress() }.verticalScroll(scroll).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.upload_choose_body, formatSize(missing)))
            s.snapshot.files.forEach { f ->
                val size = clips[f.name]?.clipBytes
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(picked == f.name, role = Role.RadioButton) { picked = f.name },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = picked == f.name, onClick = null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(clipLabel(f.name, clips), style = MaterialTheme.typography.bodyLarge)
                        Hint(
                            if (clips[f.name] != null) stringResource(R.string.badge_from_app) + (size?.let { " · " + formatSize(it) } ?: "")
                            else stringResource(R.string.badge_from_before_short),
                        )
                    }
                }
            }
            Hint(stringResource(R.string.upload_choose_hint))
        }
    }
}
