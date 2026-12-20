package dev.n88badge.app.ui.folders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R
import dev.n88badge.app.data.FolderEntity
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.PaperDialog
import dev.n88badge.app.ui.progress
import dev.n88badge.app.ui.scrollThumb
import dev.n88badge.app.ui.theme.N88

/**
 * Name a new folder, or rename one; [onDelete] (only for an existing folder) removes it, its
 * playlists stay.
 */
@Composable
fun FolderDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit, onDelete: (() -> Unit)? = null) {
    var text by remember { mutableStateOf(initial) }
    PaperDialog(
        onDismissRequest = onDismiss, title = title,
        confirmButton = { TextButton({ onDone(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                text, { text = it.take(MAX_NAME) }, singleLine = true,
                placeholder = { Text(stringResource(R.string.folder_example)) },
            )
            if (onDelete != null) {
                TextButton(onClick = onDelete, contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp)) {
                    Icon(AppIcons.Delete, contentDescription = null, tint = N88.paper.ring, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.folder_delete), color = N88.paper.ring)
                }
                Hint(stringResource(R.string.folder_delete_hint))
            }
        }
    }
}

/**
 * Every folder with the number of its playlists, for when there are more than the start screen has room
 * for. The pencil edits a folder; making a new one stays in place below the list.
 */
@Composable
fun AllFoldersDialog(
    folders: List<FolderEntity>,
    playlists: List<Playlist>,
    selected: Long,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
    onEdit: (FolderEntity) -> Unit,
    onNew: () -> Unit,
) {
    PaperDialog(
        onDismissRequest = onDismiss, title = stringResource(R.string.folders_title),
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.done)) } },
        dismissButton = { NewFolderButton(onNew) },
    ) {
        val list = rememberLazyListState((folders.indexOfFirst { it.id == selected } - 2).coerceAtLeast(0))
        LazyColumn(Modifier.heightIn(max = 420.dp).scrollThumb { list.progress() }, state = list) {
            items(folders, key = { it.id }) { f ->
                val count = playlists.count { it.entity.folderId == f.id }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 60.dp).clip(MaterialTheme.shapes.small)
                            .selectable(f.id == selected, role = Role.RadioButton) { onSelect(f.id) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(if (f.id == selected) AppIcons.Check else AppIcons.Folder, contentDescription = null, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Hint(if (count == 0) stringResource(R.string.stub_empty) else pluralStringResource(R.plurals.playlists, count, count))
                        }
                    }
                    IconButton(onClick = { onEdit(f) }, modifier = Modifier.padding(end = 6.dp)) {
                        Icon(AppIcons.Edit, contentDescription = stringResource(R.string.folder_edit), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

/** Puts a playlist into a folder, or into none; [onNew] makes a new folder for it. */
@Composable
fun MoveToFolderDialog(folders: List<FolderEntity>, current: Long?, onDismiss: () -> Unit, onPick: (Long?) -> Unit, onNew: () -> Unit) {
    PaperDialog(
        onDismissRequest = onDismiss, title = stringResource(R.string.folder_move),
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.done)) } },
        // next to "Fertig", so it stays in sight however long the list is
        dismissButton = { NewFolderButton(onNew) },
    ) {
        // opens where the chosen folder is in sight
        val list = rememberLazyListState((folders.indexOfFirst { it.id == current } - 1).coerceAtLeast(0))
        LazyColumn(Modifier.heightIn(max = 420.dp).scrollThumb { list.progress() }.selectableGroup(), state = list) {
            items(listOf<FolderEntity?>(null) + folders, key = { it?.id ?: ALL_FOLDERS }) { f ->
                val on = f?.id == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small)
                        .selectable(on, role = Role.RadioButton) { onPick(f?.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = on, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
                    Text(f?.name ?: stringResource(R.string.folder_none), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun NewFolderButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(AppIcons.Add, contentDescription = null, tint = N88.paper.ring, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.folder_new_title), color = N88.paper.ring)
    }
}

private const val MAX_NAME = 30
