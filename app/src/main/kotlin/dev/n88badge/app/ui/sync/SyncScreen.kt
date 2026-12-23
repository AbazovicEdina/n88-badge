package dev.n88badge.app.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.badge.SyncPlan
import dev.n88badge.app.badge.UploadRun
import dev.n88badge.app.badge.UploadState
import dev.n88badge.app.container
import dev.n88badge.app.data.BadgeState
import dev.n88badge.app.data.OnBadge
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.CheckMark
import dev.n88badge.app.ui.ClipCover
import dev.n88badge.app.ui.FitRow
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.HandText
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.ListRow
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.NotePanel
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.PaperListScreen
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.Segmented
import dev.n88badge.app.ui.SpaceBar
import dev.n88badge.app.ui.TapedNote
import dev.n88badge.app.ui.badge.BadgePanel
import dev.n88badge.app.ui.badge.aboutLabel
import dev.n88badge.app.ui.badge.clipLabel
import dev.n88badge.app.ui.badge.problemRes
import dev.n88badge.app.ui.badge.rememberBadgeAccess
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space
import dev.n88badge.app.ui.upload.ChooseVictim
import dev.n88badge.app.ui.upload.WatchUpload
import kotlinx.coroutines.launch

/**
 * What should be on the badge: a check mark means "on the badge". What is there now starts checked;
 * checking a playlist puts it on, unchecking one takes its clip off. Changed playlists that stay checked
 * are sent again, unless the older version is to stay. Clips that another app put on the badge are listed apart and stay unless unchecked;
 * deleting them asks once more, because the app cannot bring them back. Everything happens in one
 * connection: first the deletions, then the new clips.
 */
@Composable
fun SyncScreen(add: Set<Long> = emptySet()) {
    val app = LocalContext.current.container
    val resources = LocalResources.current
    val nav = LocalNavigator.current
    val snackbar = LocalSnackbar.current
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(null)
    val badge by app.settings.badgeState.collectAsStateWithLifecycle(null)
    val rate by app.settings.uploadRate.collectAsStateWithLifecycle(18_000L)
    val state by app.uploads.state.collectAsStateWithLifecycle()
    val run by app.uploads.run.collectAsStateWithLifecycle()
    val step by app.badge.step.collectAsStateWithLifecycle()
    val clips by app.playlists.badgeClips.collectAsStateWithLifecycle(emptyMap())
    // a finished run from earlier is not shown here
    LaunchedEffect(Unit) { app.uploads.clear() }
    val list = playlists ?: return

    var chosen by remember { mutableStateOf<Set<Long>?>(null) }
    var kept by remember { mutableStateOf<Set<String>?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val wanted = chosen ?: (SyncPlan.onBadgeNow(list) + add.filter { id -> list.any { it.id == id && it.hasContent } })
    val files = badge?.files.orEmpty()
    val others = files.filter { it !in clips }
    val keep = kept ?: others.toSet()
    val plan = SyncPlan.of(list, wanted, files, keep)
    val r = run
    val s = state
    val busy = r != null && s !is UploadState.Done && s !is UploadState.Failed

    val send = rememberBadgeAccess(
        onDenied = { app.scope.launch { snackbar.showSnackbar(resources.getString(R.string.permission_needed)) } },
        notifications = true,
    ) {
        if (r != null) {
            // after a failure only what was not done yet goes again
            app.uploads.clear()
            app.startUpload(list.filter { it.id in r.ids && it.id !in r.sent }, r.remove.filter { it !in r.removed })
        } else {
            app.startUpload(plan.send, plan.remove)
        }
    }
    val view = LocalView.current
    DisposableEffect(busy) { view.keepScreenOn = busy; onDispose { view.keepScreenOn = false } }
    WatchUpload()
    val leave = { app.uploads.clear(); nav.back() }
    val cancel = { app.uploads.cancel(); nav.back() }

    val name by app.settings.badgeName.collectAsStateWithLifecycle(null)

    PaperListScreen(
        spacing = Arrangement.Top,
        top = { ScreenHeader(stringResource(R.string.upload_title), onBack = { if (busy) nav.back() else leave() }) },
        bottom = {
            when {
                r == null -> {
                    if (!plan.isEmpty) Hint(summary(plan), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    PrimaryButton(
                        stringResource(if (plan.isEmpty) R.string.sync_nothing else R.string.sync_apply), icon = if (plan.isEmpty) null else AppIcons.Upload,
                        enabled = !plan.isEmpty, onClick = { if (plan.removedOthers > 0) confirming = true else send() },
                    )
                }
                s is UploadState.Done -> PrimaryButton(stringResource(R.string.done), onClick = leave)
                s is UploadState.Failed -> {
                    PrimaryButton(stringResource(R.string.try_again), icon = AppIcons.Refresh, onClick = send)
                    GhostButton(stringResource(R.string.cancel), onClick = leave)
                }
                s is UploadState.Transferring && step != BadgeStep.Idle -> BadgePanel(step, onCancel = cancel)
                else -> GhostButton(stringResource(R.string.cancel), onClick = cancel)
            }
        },
    ) {
        if (r == null) {
            item("storage") { StoragePanel(name ?: stringResource(R.string.badge_default_name), plan, badge, rate) }
            item("hint") { Hint(stringResource(R.string.sync_hint), Modifier.padding(top = 12.dp)) }
            item("playlists") { SectionTitle(stringResource(R.string.playlists_title), Modifier.padding(top = Space.item, bottom = 4.dp)) }
            itemsIndexed(list, key = { _, p -> p.id }) { i, p ->
                if (i > 0) RowDivider()
                val on = p.id in wanted
                val (text, changes) = statusOf(p, on)
                CheckRow(
                    p.name, text, changes, checked = on, enabled = p.hasContent || on,
                    size = if (p.keepsClip) p.entity.clipBytes else p.takeIf { it.hasContent }?.estimatedBytes,
                    cover = { PlaylistCover(p, 48.dp) },
                ) { chosen = if (it) wanted + p.id else wanted - p.id }
                if (on && p.onBadge == OnBadge.CHANGED && p.hasContent) {
                    Box(Modifier.padding(start = ROW_COVER_START, bottom = 12.dp)) {
                        Segmented(listOf(stringResource(R.string.sync_new), stringResource(R.string.sync_old)), if (p.keepsClip) 1 else 0) { v ->
                            app.scope.launch { app.playlists.keepClip(p, keep = v == 1) }
                        }
                    }
                }
            }
            if (others.isNotEmpty()) {
                item("others") { SectionTitle(stringResource(R.string.sync_others), Modifier.padding(top = 4.dp, bottom = 4.dp)) }
                itemsIndexed(others, key = { _, file -> file }) { i, file ->
                    if (i > 0) RowDivider()
                    val on = file in keep
                    CheckRow(
                        clipLabel(file, clips, unknown = file), stringResource(if (on) R.string.sync_stays else R.string.sync_delete) + " · " + stringResource(R.string.sync_other_hint),
                        changes = !on, checked = on, enabled = true, size = null, cover = { ClipCover(48.dp) },
                    ) { kept = if (it) keep + file else keep - file }
                }
            }
        } else {
            val names = list.associate { (it.entity.badgeFileName ?: "") to it.name }
            item("leave") { if (busy) Hint(stringResource(R.string.upload_leave_ok), Modifier.padding(bottom = 8.dp)) }
            itemsIndexed(r.remove, key = { _, file -> file }) { i, file ->
                if (i > 0) RowDivider()
                val gone = file in r.removed
                RunRow(clipLabel(file, clips, unknown = names[file] ?: file), stringResource(if (gone) R.string.sync_deleted else R.string.sync_delete), gone, working = false, strong = !gone) { ClipCover(48.dp) }
            }
            itemsIndexed(list.filter { it.id in r.ids }, key = { _, p -> p.id }) { i, p ->
                if (i > 0 || r.remove.isNotEmpty()) RowDivider()
                val (text, strong) = runStatus(p.id, r, s, step)
                RunRow(p.name, text, p.id in r.sent, s?.playlistId == p.id && s !is UploadState.Failed, strong) { PlaylistCover(p, 48.dp) }
            }
        }
        if (s is UploadState.Failed) item("problem") {
            Text(stringResource(problemRes(s.problem)), style = MaterialTheme.typography.titleSmall, color = N88.paper.ring, modifier = Modifier.padding(top = 16.dp))
        }
        if (s is UploadState.Done) item("done") { TapedNote(Modifier.padding(top = 16.dp)) { HandText(stringResource(R.string.upload_done_note)) } }
    }

    if (confirming) {
        PaperDialog(
            onDismissRequest = { confirming = false }, title = stringResource(R.string.sync_confirm_title),
            confirmButton = { TextButton({ confirming = false; send() }) { Text(stringResource(R.string.sync_confirm_yes), color = N88.paper.ring) } },
            dismissButton = { TextButton({ confirming = false }) { Text(stringResource(R.string.cancel)) } },
        ) { Text(pluralStringResource(R.plurals.sync_confirm_body, plan.removedOthers, plan.removedOthers)) }
    }
    if (s is UploadState.Choosing) ChooseVictim(s, clips)
}

/** "1 kommt drauf · 1 wird aktualisiert · 2 werden gelöscht" */
@Composable
private fun summary(plan: SyncPlan): String = listOfNotNull(
    plan.added.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.sync_added, it, it) },
    plan.updated.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.sync_updated, it, it) },
    plan.remove.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.sync_removed, it, it) },
).joinToString(" · ")

/** What the check mark means for this playlist, and whether that changes something on the badge. */
@Composable
private fun statusOf(p: Playlist, on: Boolean): Pair<String, Boolean> = when {
    !p.hasContent && p.onBadge == OnBadge.NO -> stringResource(R.string.stub_empty) to false
    !on && p.onBadge != OnBadge.NO -> stringResource(R.string.sync_delete) to true
    !on -> stringResource(R.string.sync_off) to false
    p.onBadge == OnBadge.NO -> stringResource(R.string.sync_add) to true
    p.keepsClip -> stringResource(R.string.sync_stays_old) to false
    p.onBadge == OnBadge.CHANGED -> stringResource(R.string.sync_update) to true
    else -> stringResource(R.string.sync_stays) to false
}

/** Where the cover starts in a [CheckRow]: after the check mark and the space next to it. */
private val ROW_COVER_START = 34.dp

/** One clip to check or uncheck; the whole row is the touch area. What [changes] is in plum. */
@Composable
private fun CheckRow(title: String, status: String, changes: Boolean, checked: Boolean, enabled: Boolean, size: Long?, cover: @Composable () -> Unit, onChange: (Boolean) -> Unit) {
    ListRow(
        title, status, metaColor = if (changes) N88.paper.ring else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        leading = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CheckMark(checked, enabled)
                cover()
            }
        },
        trailing = { if (size != null) Hint(formatSize(size)) },
    )
}

/** A row while the run goes: a check mark when done, a spinner while it is worked on. */
@Composable
private fun RunRow(title: String, status: String, done: Boolean, working: Boolean, strong: Boolean = false, cover: @Composable () -> Unit) {
    ListRow(
        title, status, metaColor = if (strong) N88.paper.ring else MaterialTheme.colorScheme.onSurfaceVariant,
        leading = cover,
        trailing = {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                when {
                    done -> Icon(AppIcons.Check, contentDescription = null)
                    working -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                }
            }
        },
    )
}

/** While sending: where this playlist is in the run. */
@Composable
private fun runStatus(id: Long, run: UploadRun, s: UploadState?, step: BadgeStep): Pair<String, Boolean> = when {
    id in run.sent -> stringResource(R.string.sync_sent) to false
    s?.playlistId != id -> stringResource(if (s is UploadState.Failed) R.string.sync_not_sent else R.string.sync_waiting) to false
    s is UploadState.Rendering -> stringResource(R.string.sync_rendering, s.progress) to false
    s is UploadState.Choosing -> stringResource(R.string.sync_choosing) to true
    s is UploadState.Failed -> stringResource(R.string.sync_not_sent) to true
    step == BadgeStep.Searching -> stringResource(R.string.sync_button) to true
    step is BadgeStep.Working -> stringResource(R.string.sync_sending, step.progress ?: 0) to false
    else -> stringResource(R.string.sync_connecting) to false
}

/**
 * The badge's storage now and after the plan: the last known free space plus what the deleted and
 * replaced clips of the app give back. The bar is always there and shows how full the badge gets with
 * the checked playlists. Clips of other apps have no known size, so with those the answer can only be
 * "maybe".
 */
@Composable
private fun StoragePanel(name: String, plan: SyncPlan, badge: BadgeState?, rate: Long) {
    val text = MaterialTheme.typography.bodyMedium
    NotePanel {
        FitRow(
            fill = false,
            first = { Text(name, style = MaterialTheme.typography.labelLarge) },
            second = {
                badge?.battery?.let {
                    val low = badge.batteryLow
                    Text(
                        stringResource(if (low) R.string.battery_low_level else R.string.battery_at, it),
                        style = if (low) MaterialTheme.typography.labelMedium else text, color = if (low) N88.paper.ring else MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
        )
        val fits = badge == null || plan.freeAfter(badge.freeKib) >= 0
        SpaceBar(if (badge == null) 0f else plan.share(badge.freeKib), fits || plan.freesUnknown, Modifier.padding(vertical = 4.dp))
        if (badge == null) {
            Text(stringResource(R.string.space_unknown), style = text)
            return@NotePanel
        }
        val free = formatSize(badge.freeKib * 1024)
        if (plan.isEmpty) {
            Text(stringResource(R.string.space_now, free), style = text)
            return@NotePanel
        }
        val after = plan.freeAfter(badge.freeKib)
        if (fits) {
            Text(stringResource(R.string.space_now, free) + "\u2002→\u2002" + stringResource(R.string.space_after, formatSize(after)), style = text)
            if (plan.send.isNotEmpty()) Text(stringResource(R.string.space_time, aboutLabel(plan.needBytes * 1000 / rate.coerceAtLeast(1))), style = text)
        } else {
            Text(stringResource(R.string.space_now, free), style = text)
            Text(
                stringResource(if (plan.freesUnknown) R.string.space_maybe else R.string.space_missing, formatSize(-after)),
                style = MaterialTheme.typography.labelMedium, color = N88.paper.ring,
            )
        }
    }
}
