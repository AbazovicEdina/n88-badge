package dev.n88badge.app.ui.playlists

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.data.BadgeState
import dev.n88badge.app.data.FolderEntity
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.BadgePicture
import dev.n88badge.app.ui.FloatingButton
import dev.n88badge.app.ui.HandText
import dev.n88badge.app.ui.HeaderIcon
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.PaperListScreen
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.PrimaryIconButton
import dev.n88badge.app.ui.Route
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.TapedNote
import dev.n88badge.app.ui.Ticket
import dev.n88badge.app.ui.folders.ALL_FOLDERS
import dev.n88badge.app.ui.folders.AllFoldersDialog
import dev.n88badge.app.ui.folders.FolderChips
import dev.n88badge.app.ui.folders.FolderDialog
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.gift.giftLabel
import dev.n88badge.app.ui.summaryLabel
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.stubColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The start screen: the badge as a taped note, the folders, and every playlist as a ticket. A new
 * playlist starts with the button that hovers at the bottom right, sending to the badge at the top.
 */
@Composable
fun PlaylistsScreen() {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(null)
    val address by app.settings.badgeAddress.collectAsStateWithLifecycle(null)
    val badge by app.settings.badgeState.collectAsStateWithLifecycle(null)
    val badgeName by app.settings.badgeName.collectAsStateWithLifecycle(null)
    val folders by app.playlists.folders.collectAsStateWithLifecycle(null)
    val newName = stringResource(R.string.new_playlist_name)
    var folder by rememberSaveable { mutableLongStateOf(ALL_FOLDERS) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FolderEntity?>(null) }
    var listing by remember { mutableStateOf(false) }
    // a folder that was deleted is no longer shown
    LaunchedEffect(folders, folder) { if (folder != ALL_FOLDERS && folders?.none { it.id == folder } == true) folder = ALL_FOLDERS }

    // a new playlist starts with picking: it is only created when something was picked
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        app.scope.launch {
            val taken = playlists.orEmpty().map { it.name }.toSet()
            val name = generateSequence(1) { it + 1 }.map { if (it == 1) newName else "$newName $it" }.first { it !in taken }
            val id = app.playlists.create(name, folder.takeIf { it != ALL_FOLDERS })
            app.playlists.addMedia(id, uris)
            withContext(Dispatchers.Main) { nav.go(Route.Playlist(id)) }
        }
    }

    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    val canSend = playlists.orEmpty().any { it.hasContent }
    val listState = rememberLazyListState()
    val list = playlists
    val known = folders
    PaperListScreen(
        state = listState,
        top = {
            if (searching) {
                SearchField(query, { query = it }, onClose = { searching = false; query = "" })
            } else {
                ScreenHeader(stringResource(R.string.playlists_title)) {
                    if (!list.isNullOrEmpty()) HeaderIcon(AppIcons.Search, stringResource(R.string.search)) { searching = true }
                    HeaderIcon(AppIcons.Settings, stringResource(R.string.settings)) { nav.go(Route.Settings) }
                    if (canSend) PrimaryIconButton(AppIcons.Upload, stringResource(R.string.to_badge), { nav.go(Route.Sync) }, Modifier.padding(start = 4.dp, end = 8.dp))
                }
            }
        },
        // while searching, the keyboard needs the room
        floating = if (searching) null else {
            { FloatingButton(stringResource(R.string.new_playlist), AppIcons.Add, onClick = pick) }
        },
    ) {
        // nothing is drawn before the playlists are read, so going back finds the old scroll position
        if (list == null || known == null) return@PaperListScreen
        if (!searching) {
            item("note") { BadgeNote(address != null, badgeName, badge, list) { nav.go(Route.Badge) } }
        }
        if (list.isEmpty() && known.isEmpty()) {
            item("empty") { TapedNote(Modifier.padding(top = 12.dp)) { HandText(stringResource(R.string.playlists_empty)) } }
            return@PaperListScreen
        }
        item("folders") {
            FolderChips(known, folder, onSelect = { folder = it }, onEdit = { editing = it }, onNew = { naming = true }, onMore = { listing = true })
        }
        val words = query.trim()
        val shown = list.filter { (folder == ALL_FOLDERS || it.entity.folderId == folder) && (words.isEmpty() || it.name.contains(words, ignoreCase = true)) }
        when {
            shown.isEmpty() && words.isNotEmpty() -> item("none") { Hint(stringResource(R.string.search_none), Modifier.padding(top = 8.dp)) }
            shown.isEmpty() -> item("empty-folder") { TapedNote(Modifier.padding(top = 8.dp)) { HandText(stringResource(R.string.folder_empty)) } }
            else -> items(shown, key = { it.id }) { p -> PlaylistTicket(p) { nav.go(Route.Playlist(p.id)) } }
        }
    }

    if (listing) {
        AllFoldersDialog(
            folders.orEmpty(), playlists.orEmpty(), folder, onDismiss = { listing = false },
            onSelect = { folder = it; listing = false }, onEdit = { editing = it }, onNew = { naming = true },
        )
    }
    if (naming) {
        FolderDialog(stringResource(R.string.folder_new_title), "", onDismiss = { naming = false }, onDone = { name ->
            naming = false
            listing = false
            app.scope.launch { folder = app.playlists.createFolder(name) }
        })
    }
    editing?.let { f ->
        FolderDialog(
            stringResource(R.string.folder_edit), f.name, onDismiss = { editing = null },
            onDone = { name -> editing = null; app.scope.launch { app.playlists.renameFolder(f, name) } },
            onDelete = {
                editing = null
                if (folder == f.id) folder = ALL_FOLDERS
                app.scope.launch { app.playlists.deleteFolder(f.id) }
            },
        )
    }
}

/** Search in place of the title: filters the playlists by name while typing. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        OutlinedTextField(
            query, onChange, singleLine = true, shape = CircleShape,
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
            trailingIcon = {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.search_close)) }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
    BackHandler(onBack = onClose)
}

/**
 * The badge as a taped note: its name by hand, what is on it, battery and free space. Opens the badge's
 * page, also while nothing is connected. A low battery is mentioned in plum.
 */
@Composable
private fun BadgeNote(paired: Boolean, name: String?, state: BadgeState?, playlists: List<Playlist>, onClick: () -> Unit) {
    val on = playlists.filter { it.entity.badgeFileName != null }
    val what = when {
        !paired -> stringResource(R.string.line_not_paired)
        on.isEmpty() -> stringResource(R.string.note_nothing)
        else -> stringResource(R.string.note_on_badge, on.first().name) + if (on.size > 1) " + ${on.size - 1}" else ""
    }
    TapedNote(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BadgePicture(on.firstOrNull(), 68.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HandText(name ?: stringResource(R.string.badge_default_name))
                Text(what, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (paired) BadgeFacts(state)
            }
            Icon(AppIcons.Next, contentDescription = null)
        }
    }
}

/** "82 % · 64 MB frei" with a battery in front; the battery is plum when it needs charging. */
@Composable
private fun BadgeFacts(state: BadgeState?) {
    val style = MaterialTheme.typography.bodyMedium
    if (state == null) { Text(stringResource(R.string.note_unknown), style = style); return }
    val free = stringResource(R.string.note_free, formatSize(state.freeKib * 1024))
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        state.battery?.let { level ->
            val low = state.batteryLow
            val color = if (low) N88.paper.ring else MaterialTheme.colorScheme.onSurface
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(AppIcons.Battery, contentDescription = stringResource(R.string.battery_label), tint = color, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(if (low) R.string.battery_low_level else R.string.battery_level, level),
                    style = if (low) MaterialTheme.typography.labelMedium else style, color = color,
                )
                // the low battery note may push the free space to its own line, where a dot would dangle
                if (!low) Text("·", style = style)
            }
        }
        Text(free, style = style)
    }
}

@Composable
internal fun PlaylistTicket(p: Playlist, onClick: () -> Unit) {
    val meta = when {
        p.isGift -> giftLabel(p)
        p.items.isEmpty() -> stringResource(R.string.stub_empty)
        else -> summaryLabel(p)
    }
    Ticket(stubColor(p.entity.color), title = p.name, meta = meta, status = p.onBadge, onClick = onClick) { size -> PlaylistCover(p, size) }
}
