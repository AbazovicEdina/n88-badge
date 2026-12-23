package dev.n88badge.app.ui.playlist

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeManager
import dev.n88badge.app.container
import dev.n88badge.app.data.BadgeState
import dev.n88badge.app.data.ItemEntity
import dev.n88badge.app.data.MediaKind
import dev.n88badge.app.data.OnBadge
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.CheckMark
import dev.n88badge.app.ui.FitRow
import dev.n88badge.app.ui.GhostButton
import dev.n88badge.app.ui.HandText
import dev.n88badge.app.ui.HeaderIcon
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.MenuRow
import dev.n88badge.app.ui.NotePanel
import dev.n88badge.app.ui.OnBadgeMark
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PlaylistCover
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.ROW_ICON_INSET
import dev.n88badge.app.ui.Route
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.Segmented
import dev.n88badge.app.ui.SpaceBar
import dev.n88badge.app.ui.Swatches
import dev.n88badge.app.ui.TapedNote
import dev.n88badge.app.ui.Thumbnail
import dev.n88badge.app.ui.badge.aboutLabel
import dev.n88badge.app.ui.contentsLabel
import dev.n88badge.app.ui.folders.FolderDialog
import dev.n88badge.app.ui.folders.MoveToFolderDialog
import dev.n88badge.app.ui.formatLength
import dev.n88badge.app.ui.gift.GiftScreen
import dev.n88badge.app.ui.formatSize
import dev.n88badge.app.ui.lastInCard
import dev.n88badge.app.ui.rememberRemover
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.STUB_COLORS
import dev.n88badge.app.ui.theme.stubColor
import dev.n88badge.media.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PlaylistScreen(id: Long) {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val playlist by app.playlists.playlist(id).collectAsStateWithLifecycle(app.playlists.lastSeen(id))
    val badge by app.settings.badgeState.collectAsStateWithLifecycle(null)
    val rate by app.settings.uploadRate.collectAsStateWithLifecycle(18_000L)
    val giftsOn by app.settings.giftsOn.collectAsStateWithLifecycle(false)
    val p = playlist ?: return
    // a gift is a finished clip: it has its own page
    if (p.isGift) {
        GiftScreen(p)
        return
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) app.scope.launch { app.playlists.addMedia(id, uris) }
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) nav.go(Route.Cover(id, uri.toString()))
    }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var coloring by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    val folders by app.playlists.folders.collectAsStateWithLifecycle(emptyList())
    val remover = rememberRemover()
    val copyName = stringResource(R.string.copy_name, p.name)
    // choosing several items to remove them at once
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(p.items) { selected = selected intersect p.items.map { it.id }.toSet() }
    // photos and videos that were deleted from the gallery since
    val missing by produceState(emptySet<Long>(), p.items) { value = app.playlists.missing(p.items) }
    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val stopSelecting = { selecting = false; selected = emptySet() }
    BackHandler(selecting) { stopSelecting() }

    PaperScreen(
        top = {
            if (selecting) ScreenHeader(
                pluralStringResource(R.plurals.selected_count, selected.size, selected.size),
                onBack = stopSelecting, backIcon = Icons.Rounded.Close, backLabel = stringResource(R.string.cancel),
            ) {
                val all = selected.size == p.items.size
                TextButton(onClick = { selected = if (all) emptySet() else p.items.map { it.id }.toSet() }) {
                    Text(stringResource(if (all) R.string.select_none else R.string.select_all))
                }
            } else ScreenHeader(p.name, onBack = { nav.back() }, onTitleClick = { renaming = true }, titleClickLabel = stringResource(R.string.rename)) {
                Box {
                    HeaderIcon(AppIcons.More, stringResource(R.string.more)) { menu = true }
                    PlaylistMenu(
                        menu, p, onClose = { menu = false },
                        onDiscard = { remover.changes(p) },
                        onRename = { renaming = true },
                        onSelect = { selecting = true },
                        onColor = { coloring = true },
                        onMove = { moving = true },
                        onCover = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onResetCover = { app.scope.launch { app.playlists.setCover(p.id, null) } },
                        onGift = if (giftsOn) { { nav.go(Route.GiftPack(p.id)) } } else null,
                        onCopy = {
                            app.scope.launch {
                                val taken = app.playlists.playlists.first().map { it.name }.toSet()
                                val name = generateSequence(1) { it + 1 }.map { if (it == 1) copyName else "$copyName $it" }.first { it !in taken }
                                val copy = app.playlists.duplicate(p, name)
                                withContext(Dispatchers.Main) { nav.go(Route.Playlist(copy)) }
                            }
                        },
                        onDelete = { nav.back(); remover.playlist(p) },
                    )
                }
            }
        },
        bottom = {
            if (selecting) {
                PrimaryButton(
                    stringResource(R.string.remove), icon = AppIcons.Delete,
                    enabled = selected.isNotEmpty(), onClick = {
                        remover.items(p.items.filter { it.id in selected })
                        stopSelecting()
                    },
                )
            } else {
                val ready = p.items.isNotEmpty() && missing.isEmpty()
                val upload = { nav.go(Route.Upload(p.id)) }
                FitRow(
                    first = { if (p.items.isNotEmpty()) SizeAndFree(p, badge) },
                    second = {
                        when (p.onBadge) {
                            OnBadge.NO -> PrimaryButton(stringResource(R.string.to_badge), icon = AppIcons.Upload, enabled = ready, onClick = upload)
                            OnBadge.CHANGED -> PrimaryButton(stringResource(R.string.to_badge_update), icon = AppIcons.Upload, enabled = ready, onClick = upload)
                            OnBadge.CURRENT -> GhostButton(stringResource(R.string.to_badge_again), icon = AppIcons.Upload, enabled = ready, onClick = upload)
                        }
                    },
                )
            }
        },
        scroll = scroll,
        onViewport = { viewport = it },
        dimmed = menu,
    ) {
        // stays while choosing, so the rows do not jump away under the finger
        Hero(
            p, folders.firstOrNull { it.id == p.entity.folderId }?.name, onMove = { moving = true },
            onPreview = if (p.items.isNotEmpty() && missing.isEmpty() && !selecting) { from -> nav.go(Route.Preview(p.id, from)) } else null,
        )
        GhostButton(stringResource(R.string.add_media), icon = AppIcons.Add, minHeight = 50.dp, enabled = !selecting, onClick = pick)
        if (p.items.isEmpty()) TapedNote(Modifier.padding(top = 8.dp)) { HandText(stringResource(R.string.playlist_empty)) }

        if (missing.isNotEmpty() && !selecting) {
            PaperCard {
                Text(
                    pluralStringResource(R.plurals.missing_items, missing.size, missing.size),
                    style = MaterialTheme.typography.titleSmall, color = N88.paper.ring,
                )
                Hint(stringResource(R.string.missing_hint))
                TextButton(
                    onClick = { remover.items(p.items.filter { it.id in missing }) }, modifier = Modifier.lastInCard(),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 12.dp),
                ) { Text(stringResource(R.string.missing_remove)) }
            }
        }

        if (p.items.isNotEmpty()) {
            SectionTitle(stringResource(R.string.order))
            ReorderableItems(
                playlist = p,
                missing = missing,
                scroll = scroll,
                viewport = { viewport },
                selection = if (selecting) selected else null,
                onOpen = { item ->
                    if (selecting) selected = if (item.id in selected) selected - item.id else selected + item.id
                    else nav.go(if (item.kind == MediaKind.PHOTO) Route.Photo(item.id) else Route.Video(item.id))
                },
                onSelect = { item -> selecting = true; selected = selected + item.id },
                onReorder = { order -> app.scope.launch { app.playlists.reorder(order) } },
                onRemove = { item -> remover.items(listOf(item)) },
            )
        }

        if (p.hasVideos && !selecting) {
            SectionTitle(stringResource(R.string.motion))
            MotionChoice(p) { m -> app.scope.launch { app.playlists.setMotion(p.entity, m) } }
        }
        if (p.items.isNotEmpty() && !selecting) {
            SectionTitle(stringResource(R.string.space_title))
            SpacePanel(p, badge, rate) { app.scope.launch { app.playlists.shortenPhotos(p.id, ItemEntity.MIXED_PHOTO_SECONDS) } }
        }
    }

    if (coloring) {
        val names = listOf(R.string.color_kraft, R.string.fill_sage, R.string.fill_pine, R.string.fill_plum).map { stringResource(it) }
        val colors = (0 until STUB_COLORS).map { stubColor(it) to names[it] }
        PaperDialog(
            onDismissRequest = { coloring = false }, title = stringResource(R.string.color_title),
            confirmButton = { TextButton({ coloring = false }) { Text(stringResource(R.string.done)) } },
        ) { Swatches(colors, p.entity.color) { i -> app.scope.launch { app.playlists.setColor(p.entity, i) } } }
    }
    if (moving) {
        MoveToFolderDialog(
            folders, p.entity.folderId, onDismiss = { moving = false },
            onPick = { f -> app.scope.launch { app.playlists.setFolder(p.id, f) } },
            onNew = { moving = false; newFolder = true },
        )
    }
    if (newFolder) {
        FolderDialog(stringResource(R.string.folder_new_title), "", onDismiss = { newFolder = false }, onDone = { name ->
            newFolder = false
            app.scope.launch { app.playlists.setFolder(p.id, app.playlists.createFolder(name)) }
        })
    }
    if (renaming) RenameDialog(p.name, onDismiss = { renaming = false }) { name ->
        renaming = false
        app.scope.launch { app.playlists.rename(p.entity, name) }
    }
}

/**
 * The ⋯ menu. A changed playlist can go back to what is on the badge. Deleting sits apart at the end; both
 * need no question, because of "Rückgängig".
 */
@Composable
private fun PlaylistMenu(
    open: Boolean,
    p: Playlist,
    onClose: () -> Unit,
    onDiscard: () -> Unit,
    onRename: () -> Unit,
    onSelect: () -> Unit,
    onColor: () -> Unit,
    onMove: () -> Unit,
    onCover: () -> Unit,
    onResetCover: () -> Unit,
    onGift: (() -> Unit)?,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    DropdownMenu(
        open, onDismissRequest = onClose,
        modifier = Modifier.width(minOf(264.dp, screen - 24.dp)),
        offset = DpOffset((-4).dp, 12.dp),
        shape = MaterialTheme.shapes.large, containerColor = N88.paper.card, shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        val row: @Composable (ImageVector, Int, () -> Unit) -> Unit = { icon, text, action -> MenuRow(icon, stringResource(text)) { onClose(); action() } }
        if (p.canDiscard) row(AppIcons.Undo, R.string.discard_changes, onDiscard)
        row(AppIcons.Edit, R.string.rename, onRename)
        if (p.items.isNotEmpty()) row(AppIcons.Select, R.string.select, onSelect)
        row(AppIcons.Palette, R.string.color, onColor)
        row(AppIcons.Folder, R.string.folder_move, onMove)
        row(AppIcons.Image, R.string.cover_choose, onCover)
        if (p.entity.coverAt != null) row(AppIcons.Refresh, R.string.cover_reset, onResetCover)
        row(AppIcons.Copy, R.string.duplicate, onCopy)
        if (onGift != null && p.items.isNotEmpty()) row(AppIcons.Gift, R.string.gift_send_one, onGift)
        RowDivider(Modifier.padding(horizontal = 16.dp))
        MenuRow(AppIcons.Delete, stringResource(R.string.delete_playlist), color = N88.paper.ring) { onClose(); onDelete() }
    }
}

/**
 * The cover with what is inside, how long it plays, whether it is on the badge and which [folder] it is
 * in; a tap on the folder moves it to another one ([onMove]).
 */
@Composable
private fun Hero(p: Playlist, folder: String?, onMove: () -> Unit, onPreview: ((Rect) -> Unit)?) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        CoverWithPlay(p, onPreview)
        Column(Modifier.weight(1f)) {
            Text(if (p.items.isEmpty()) stringResource(R.string.stub_empty) else contentsLabel(p), style = MaterialTheme.typography.titleLarge)
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (p.items.isNotEmpty() && !p.isStill) Hint(formatLength(p.totalMs))
                OnBadgeMark(p.onBadge)
            }
            val label = stringResource(R.string.folder_move)
            Row(
                // the name lines up with the text above, the touch area reaches further
                Modifier.offset(x = (-8).dp).clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = label, role = Role.Button, onClick = onMove)
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val color = if (folder == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                Icon(AppIcons.Folder, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Text(
                    folder ?: stringResource(R.string.folder_none), style = MaterialTheme.typography.labelMedium, color = color,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Size of the cover on the playlist's page; the preview grows out of it. */
internal val HERO_COVER = 104.dp

/** The cover. Tapping it opens the preview, which gets the place of the cover on the screen. */
@Composable
private fun CoverWithPlay(p: Playlist, onPreview: ((Rect) -> Unit)?) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val label = stringResource(R.string.preview_open)
    Box(Modifier.size(HERO_COVER).onGloballyPositioned { bounds = Rect(it.positionInRoot(), it.size.toSize()) }) {
        Box(
            Modifier.clip(CircleShape).then(
                if (onPreview == null) Modifier
                else Modifier.clickable(role = Role.Button) { onPreview(bounds) }.semantics { contentDescription = label },
            ),
        ) { PlaylistCover(p, HERO_COVER) }
        if (onPreview != null) Box(
            Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background)
                .padding(2.dp).clip(CircleShape).background(N88.paper.action),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = N88.paper.onAction, modifier = Modifier.size(20.dp)) }
    }
}

/** Next to the upload button: how large the clip gets and how much room the badge has. */
@Composable
private fun SizeAndFree(p: Playlist, badge: BadgeState?) {
    Column(Modifier.padding(end = 4.dp)) {
        Text("≈\u00A0" + formatSize(p.estimatedBytes), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        val room = roomFor(p, badge)
        if (room != null) Text(
            stringResource(R.string.space_room, formatSize(room)), maxLines = 1,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Room for this playlist's clip: what is free on the badge plus its older clip, which the upload replaces. */
private fun roomFor(p: Playlist, badge: BadgeState?): Long? {
    if (badge == null) return null
    val old = p.entity.badgeFileName?.takeIf { it in badge.files }?.let { p.entity.clipBytes ?: 0 } ?: 0
    return (badge.freeKib * 1024 + old - BadgeManager.RESERVE_KIB * 1024).coerceAtLeast(0)
}

/** How much of the room on the badge the clip needs, and how long the transfer takes. */
@Composable
private fun SpacePanel(p: Playlist, badge: BadgeState?, rate: Long, onShortenPhotos: () -> Unit) {
    val needs = p.estimatedBytes
    val available = roomFor(p, badge)
    val fits = available == null || needs <= available
    val text = MaterialTheme.typography.bodyMedium
    NotePanel {
        FitRow(
            fill = false,
            first = { Text("≈\u00A0" + formatSize(needs), style = MaterialTheme.typography.labelLarge) },
            second = { if (available != null) Text(stringResource(R.string.space_room, formatSize(available)), style = text) },
        )
        SpaceBar(if (available == null) 0f else if (available == 0L) 1f else needs.toFloat() / available, fits, Modifier.padding(vertical = 4.dp))
        Text(
            when {
                available == null -> stringResource(R.string.space_unknown)
                fits -> stringResource(R.string.space_fits, aboutLabel(needs * 1000 / rate.coerceAtLeast(1)))
                else -> stringResource(R.string.space_too_big)
            },
            style = text,
        )
        val longPhotos = p.hasVideos && p.items.any { it.kind == MediaKind.PHOTO && it.seconds > ItemEntity.MIXED_PHOTO_SECONDS }
        if (longPhotos) {
            Text(stringResource(R.string.space_mixed_hint), style = text)
            TextButton(onClick = onShortenPhotos, modifier = Modifier.lastInCard(), contentPadding = PaddingValues(horizontal = 0.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.shorten_photos, ItemEntity.MIXED_PHOTO_SECONDS))
            }
        }
        if (badge?.batteryLow == true) Text(stringResource(R.string.battery_low), style = text, color = N88.paper.ring)
    }
}

/**
 * Items with a drag handle. The order is changed locally while dragging and saved when the finger
 * lifts. Each row keeps its identity while it moves, so the gesture and the thumbnail stay with it.
 * A long press starts choosing items; with a [selection] the rows show check boxes instead of handles.
 * TalkBack users get "move up", "move down" and "remove" as actions on each row. All rows have the same
 * height, which follows the text size, so a row's place can be worked out from the distance it was pulled.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableItems(
    playlist: Playlist,
    missing: Set<Long>,
    scroll: ScrollState,
    viewport: () -> Rect,
    selection: Set<Long>?,
    onOpen: (ItemEntity) -> Unit,
    onSelect: (ItemEntity) -> Unit,
    onReorder: (List<ItemEntity>) -> Unit,
    onRemove: (ItemEntity) -> Unit,
) {
    val items = playlist.items
    var order by remember { mutableStateOf(items) }
    var dragged by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(items) { if (dragged < 0) order = items }
    val rowHeight = with(LocalDensity.current) {
        maxOf(76.dp, MaterialTheme.typography.bodyLarge.lineHeight.toDp() + MaterialTheme.typography.bodyMedium.lineHeight.toDp() + 24.dp)
    }
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val remove = stringResource(R.string.remove)
    val selectLabel = stringResource(R.string.select)
    val line = MaterialTheme.colorScheme.outlineVariant
    val paper = MaterialTheme.colorScheme.background

    fun move(from: Int, to: Int) {
        if (to !in order.indices) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        onReorder(order)
    }

    /** Moves the dragged row to the place it was pulled to. */
    fun settle() {
        val target = (dragged + (offset / rowPx).roundToInt()).coerceIn(0, order.lastIndex)
        if (target != dragged) {
            order = order.toMutableList().apply { add(target, removeAt(dragged)) }
            offset -= (target - dragged) * rowPx
            dragged = target
        }
    }

    // while a row is held near the top or bottom edge, the screen scrolls along
    var columnTop by remember { mutableFloatStateOf(0f) }
    val maxStep = with(LocalDensity.current) { 14.dp.toPx() }
    val dragging = dragged >= 0
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        val edge = rowPx * 0.75f
        while (true) {
            withFrameNanos { }
            val port = viewport()
            if (dragged < 0 || port.height <= 0f) continue
            val top = columnTop + dragged * rowPx + offset
            val bottom = top + rowPx
            val step = when {
                top < port.top + edge -> -maxStep * ((port.top + edge - top) / edge).coerceAtMost(1f)
                bottom > port.bottom - edge -> maxStep * ((bottom - port.bottom + edge) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (step != 0f) {
                offset += scroll.scrollBy(step)
                settle()
            }
        }
    }

    Column(Modifier.onGloballyPositioned { columnTop = it.positionInRoot().y }) {
        order.forEachIndexed { index, item -> key(item.id) {
            val isDragged = index == dragged
            Row(
                Modifier.zIndex(if (isDragged) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragged) offset else 0f; shadowElevation = if (isDragged) 12f else 0f }
                    .background(paper)
                    .drawBehind { if (index > 0 && !isDragged) drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(up) { move(index, index - 1); true },
                            CustomAccessibilityAction(down) { move(index, index + 1); true },
                            CustomAccessibilityAction(remove) { onRemove(item); true },
                        )
                    }
                    .fillMaxWidth().height(rowHeight)
                    .combinedClickable(
                        role = if (selection != null) Role.Checkbox else Role.Button,
                        onLongClickLabel = selectLabel, onLongClick = { if (selection == null) onSelect(item) },
                    ) { onOpen(item) }
                    .then(if (selection != null) Modifier.semantics { toggleableState = ToggleableState(item.id in selection) } else Modifier),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (selection != null) CheckMark(item.id in selection)
                Thumbnail(item.uri, 48.dp, isVideo = item.kind.moves)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(kindLabel(item.kind)), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    if (item.id in missing) {
                        Text(stringResource(R.string.item_missing), style = MaterialTheme.typography.labelMedium, color = N88.paper.ring, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text(
                            itemMeta(item, playlist), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (selection == null) Icon(
                    AppIcons.Drag, contentDescription = stringResource(R.string.reorder_handle),
                    modifier = Modifier.offset(x = ROW_ICON_INSET).size(48.dp).padding(12.dp).pointerInput(item.id) {
                        detectDragGestures(
                            onDragStart = { dragged = order.indexOfFirst { it.id == item.id }; offset = 0f },
                            onDragEnd = { dragged = -1; offset = 0f; onReorder(order) },
                            onDragCancel = { dragged = -1; offset = 0f; order = items },
                        ) { change, amount ->
                            change.consume()
                            offset += amount.y
                            settle()
                        }
                    },
                )
            }
        } }
    }
}

/** "10 Sek.", with videos around also its size: "3 Sek. · 540 KB". A single photo just stays. */
@Composable
private fun itemMeta(item: ItemEntity, p: Playlist): String = when {
    p.isStill -> stringResource(R.string.still)
    // without videos a photo is stored once, however long it shows
    !p.hasVideos -> formatLength(item.usedMs)
    else -> formatLength(item.usedMs) + " · " + formatSize(p.bytesOf(item))
}

@Composable
internal fun MotionChoice(p: Playlist, onChange: (Motion) -> Unit) {
    val motions = listOf(Motion.CALM, Motion.NORMAL, Motion.FAST)
    Segmented(
        listOf(stringResource(R.string.motion_calm), stringResource(R.string.motion_normal), stringResource(R.string.motion_fast)),
        motions.indexOf(p.entity.motion),
    ) { onChange(motions[it]) }
    val hint = stringResource(
        when (p.entity.motion) {
            Motion.CALM -> R.string.motion_calm_hint
            Motion.NORMAL -> R.string.motion_normal_hint
            Motion.FAST -> R.string.motion_fast_hint
        },
    )
    // the badge plays a clip at one speed, so this cannot differ from video to video
    Hint(if (p.videos > 1) hint + " " + stringResource(R.string.motion_all) else hint)
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    PaperDialog(
        onDismissRequest = onDismiss, title = stringResource(R.string.rename),
        confirmButton = { TextButton({ onSave(text) }) { Text(stringResource(R.string.done)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true) }
}

private fun kindLabel(kind: MediaKind) = when (kind) {
    MediaKind.PHOTO -> R.string.item_photo
    MediaKind.VIDEO -> R.string.item_video
    MediaKind.GIF -> R.string.item_gif
}
