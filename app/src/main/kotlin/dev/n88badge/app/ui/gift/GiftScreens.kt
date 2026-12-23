package dev.n88badge.app.ui.gift

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.SyncPlan
import dev.n88badge.app.container
import dev.n88badge.app.data.OnBadge
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.gift.GiftFile
import dev.n88badge.app.gift.Gifts
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.CheckMark
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.HandText
import dev.n88badge.app.ui.HeaderIcon
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.ListRow
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.MenuRow
import dev.n88badge.app.ui.OnBadgeMark
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.Route
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.TapedNote
import dev.n88badge.app.ui.formatLength
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.rememberRemover
import dev.n88badge.app.ui.summaryLabel
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * What a gift is, under its name: "eingepackt · 1,1 MB", or once unwrapped "von Mina · 40 Sek.". Without
 * [size] where the row shows the size anyway.
 */
@Composable
fun giftLabel(p: Playlist, size: Boolean = true): String {
    if (p.entity.wrapped) return stringResource(R.string.gift_wrapped) + if (size) " · " + formatSize(p.estimatedBytes) else ""
    val from = p.entity.giftFrom.orEmpty()
    return (if (from.isEmpty()) stringResource(R.string.gift_label) else stringResource(R.string.gift_from, from)) + " · " + formatLength(p.totalMs)
}

/** "von Mina · 3 Playlists", or only the number when the sender left out the name. */
@Composable
private fun fromLine(from: String, count: Int): String {
    val playlists = pluralStringResource(R.plurals.playlists, count, count)
    return if (from.isEmpty()) playlists else stringResource(R.string.gift_from, from) + " · " + playlists
}

/** A gift that another app handed over: it is kept already, wrapped, and can go on the badge right away. */
@Composable
fun GiftOpenScreen() {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val opening by app.gifts.opening.collectAsStateWithLifecycle()
    val o = opening
    // the app was closed meanwhile: the gift is in the list
    LaunchedEffect(o == null) { if (o == null) nav.back() }
    val leave = { app.gifts.clearOpening(); nav.back() }

    PaperScreen(
        top = { ScreenHeader("", onBack = leave, backIcon = AppIcons.Close, backLabel = stringResource(R.string.close)) },
        bottom = {
            when (o) {
                is Gifts.Opening.Ready -> {
                    PrimaryButton(stringResource(R.string.gift_to_badge), icon = AppIcons.Upload, onClick = {
                        app.gifts.clearOpening()
                        nav.back()
                        nav.go(Route.SyncWith(o.ids))
                    })
                    GhostButton(stringResource(R.string.gift_later), onClick = leave)
                }
                is Gifts.Opening.Failed -> PrimaryButton(stringResource(R.string.back), onClick = leave)
                else -> Unit
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (o !is Gifts.Opening.Failed) GiftBox(170.dp, Modifier.padding(bottom = 8.dp))
            when (o) {
                is Gifts.Opening.Ready -> {
                    Text(stringResource(R.string.gift_for_you), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Hint(fromLine(o.from, o.ids.size), textAlign = TextAlign.Center)
                }
                is Gifts.Opening.Failed -> {
                    Text(
                        stringResource(if (o.newer) R.string.gift_newer else R.string.gift_failed),
                        style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 24.dp),
                    )
                    if (!o.newer) Hint(stringResource(R.string.gift_failed_hint), textAlign = TextAlign.Center)
                }
                else -> {
                    Hint(stringResource(R.string.gift_opening), textAlign = TextAlign.Center)
                    CircularProgressIndicator(Modifier.padding(top = 8.dp).size(32.dp))
                }
            }
        }
        if (o is Gifts.Opening.Ready) {
            if (o.note.isNotEmpty()) TapedNote(Modifier.padding(top = 8.dp)) { HandText(o.note) }
            Hint(
                stringResource(if (o.again) R.string.gift_again else R.string.gift_surprise_hint),
                Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Packing a gift: which playlists (what is on the badge, or the one it was opened from, is checked) and a
 * card. The file then goes to the app the user picks.
 */
@Composable
fun GiftPackScreen(playlistId: Long?) {
    val context = LocalContext.current
    val app = context.container
    val nav = LocalNavigator.current
    val snackbar = LocalSnackbar.current
    val resources = LocalResources.current
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(null)
    val savedFrom by app.settings.giftFrom.collectAsStateWithLifecycle(null)
    val packing by app.gifts.packing.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<Set<Long>?>(null) }
    var from by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    // this screen asked for the file and shares it when it is ready
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(packing) {
        when (val s = packing) {
            is Gifts.Packing.Ready -> if (asked) {
                asked = false
                app.gifts.clearPacking()
                app.gifts.share(context, s.file)
            }
            Gifts.Packing.Failed -> {
                app.gifts.clearPacking()
                if (asked) {
                    asked = false
                    snackbar.showSnackbar(resources.getString(R.string.gift_pack_failed))
                }
            }
            else -> Unit
        }
    }
    val list = playlists?.filter { it.hasContent } ?: return
    val wanted = chosen ?: if (playlistId != null) setOf(playlistId) else SyncPlan.onBadgeNow(list)
    val picked = list.filter { it.id in wanted }
    val sender = from ?: savedFrom ?: return
    val busy = packing as? Gifts.Packing.Busy

    PaperScreen(
        top = { ScreenHeader(stringResource(R.string.gift_pack_title), onBack = { nav.back() }) },
        bottom = {
            if (busy != null) {
                Hint(stringResource(R.string.gift_packing, busy.done + 1, busy.of), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                LinearProgressIndicator({ (busy.done + 0.5f) / busy.of }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
            } else {
                PrimaryButton(
                    pluralStringResource(R.plurals.gift_send, picked.size, picked.size), icon = AppIcons.Share, enabled = picked.isNotEmpty(),
                    onClick = {
                        asked = true
                        app.scope.launch { app.settings.setGiftFrom(sender) }
                        app.gifts.pack(picked, sender, note)
                    },
                )
                Hint(stringResource(R.string.gift_send_how), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        },
    ) {
        if (list.isEmpty()) {
            TapedNote(Modifier.padding(top = 8.dp)) { HandText(stringResource(R.string.gift_pack_empty)) }
        } else {
            if (playlistId == null) Hint(stringResource(R.string.gift_pack_hint))
            PaperCard(padding = 0.dp) {
                Column {
                    list.forEachIndexed { i, p ->
                        if (i > 0) RowDivider(Modifier.padding(horizontal = Space.card))
                        val on = p.id in wanted
                        ListRow(
                            p.name, if (p.isGift) giftLabel(p, size = false) else summaryLabel(p),
                            Modifier.toggleable(on, enabled = busy == null, role = Role.Checkbox) { chosen = if (it) wanted + p.id else wanted - p.id }
                                .padding(horizontal = Space.card),
                            leading = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    CheckMark(on, enabled = busy == null)
                                    PlaylistCover(p, 48.dp)
                                }
                            },
                            trailing = { Hint(formatSize(p.estimatedBytes)) },
                        )
                    }
                }
            }
        }
        SectionTitle(stringResource(R.string.gift_card))
        OutlinedTextField(
            sender, { from = it.filterNot(Char::isISOControl).take(GiftFile.MAX_FROM) },
            Modifier.fillMaxWidth(), enabled = busy == null, singleLine = true, label = { Text(stringResource(R.string.gift_from_label)) },
        )
        OutlinedTextField(
            note, { note = it.take(GiftFile.MAX_NOTE) },
            Modifier.fillMaxWidth(), enabled = busy == null, minLines = 3, label = { Text(stringResource(R.string.gift_note_label)) },
        )
        Hint(stringResource(R.string.gift_card_hint))
    }
}

/**
 * A playlist that came as a gift: a finished clip, so there is nothing to edit. While it is wrapped only
 * the box shows; on the badge, or with "Auspacken", its name and picture appear.
 */
@Composable
fun GiftScreen(p: Playlist) {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val remover = rememberRemover()
    var menu by remember { mutableStateOf(false) }
    val wrapped = p.entity.wrapped
    val unwrap = { app.scope.launch { app.playlists.unwrap(p.id) }; Unit }

    PaperScreen(
        dimmed = menu,
        top = {
            ScreenHeader(p.name, onBack = { nav.back() }) {
                Box {
                    HeaderIcon(AppIcons.More, stringResource(R.string.more)) { menu = true }
                    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
                    DropdownMenu(
                        menu, onDismissRequest = { menu = false },
                        modifier = Modifier.width(minOf(264.dp, screen - 24.dp)), offset = DpOffset((-4).dp, 12.dp),
                        shape = MaterialTheme.shapes.large, containerColor = N88.paper.card, shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        if (wrapped) {
                            MenuRow(AppIcons.Gift, stringResource(R.string.gift_unwrap)) { menu = false; unwrap() }
                            RowDivider(Modifier.padding(horizontal = 16.dp))
                        }
                        MenuRow(AppIcons.Delete, stringResource(R.string.delete_playlist), color = N88.paper.ring) {
                            menu = false
                            nav.back()
                            remover.playlist(p)
                        }
                    }
                }
            }
        },
        bottom = {
            if (p.onBadge != OnBadge.CURRENT) PrimaryButton(stringResource(R.string.to_badge), icon = AppIcons.Upload, onClick = { nav.go(Route.Upload(p.id)) })
            if (wrapped) GhostButton(stringResource(R.string.gift_unwrap), icon = AppIcons.Gift, onClick = unwrap)
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (wrapped) {
                GiftBox(170.dp)
            } else {
                Box(Modifier.clickable(role = Role.Button) { nav.go(Route.Preview(p.id)) }) { PlaylistCover(p, 200.dp) }
            }
            Hint(listOf(stringResource(R.string.gift_clip), formatSize(p.estimatedBytes), formatLength(p.totalMs)).joinToString(" · "))
            OnBadgeMark(p.onBadge)
        }
        val from = p.entity.giftFrom.orEmpty()
        val note = p.entity.giftNote.orEmpty()
        if (from.isNotEmpty() || note.isNotEmpty()) {
            TapedNote(Modifier.padding(top = 8.dp)) {
                if (note.isNotEmpty()) HandText(note)
                if (from.isNotEmpty()) Hint(stringResource(R.string.gift_from, from))
            }
        }
        if (wrapped) Hint(stringResource(R.string.gift_surprise_hint) + " " + stringResource(R.string.gift_unwrap_hint))
    }
}
