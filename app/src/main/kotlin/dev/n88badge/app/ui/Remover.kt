package dev.n88badge.app.ui

import android.content.res.Resources
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import dev.n88badge.app.AppContainer
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.data.ItemEntity
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.Removed
import kotlinx.coroutines.launch

/**
 * Removes items or playlists and discards changes right away and offers "Rückgängig" for a while, instead
 * of asking first. Only when the message is gone is it final.
 */
class Remover(private val app: AppContainer, private val snackbar: SnackbarHostState, private val resources: Resources) {
    fun items(items: List<ItemEntity>) {
        if (items.isEmpty()) return
        val one = items.singleOrNull()?.kind
        val message = when {
            one == null -> resources.getString(R.string.removed_items, items.size)
            else -> resources.getString(if (one.moves) R.string.removed_video else R.string.removed_photo)
        }
        offerRemoved(message) { app.playlists.removeItems(items) }
    }

    fun playlist(playlist: Playlist) = offerRemoved(resources.getString(R.string.playlist_deleted, playlist.name)) { app.playlists.delete(playlist) }

    /** Takes the playlist back to what is on the badge. */
    fun changes(playlist: Playlist) = offer(
        resources.getString(R.string.changes_discarded), { app.playlists.discardChanges(playlist.id) }, { app.playlists.undoDiscard(it) }, { app.playlists.forget(it) },
    )

    private fun offerRemoved(message: String, remove: suspend () -> Removed) =
        offer(message, remove, { app.playlists.restore(it) }, { app.playlists.forget(it) })

    private fun <T : Any> offer(message: String, act: suspend () -> T?, undo: suspend (T) -> Unit, finish: suspend (T) -> Unit) {
        app.scope.launch {
            val before = act() ?: return@launch
            // something new ends the chance to undo what was before
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = resources.getString(R.string.undo), duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) undo(before) else finish(before)
        }
    }
}

@Composable
fun rememberRemover(): Remover {
    val app = LocalContext.current.container
    val snackbar = LocalSnackbar.current
    val resources = LocalResources.current
    return remember(app, snackbar, resources) { Remover(app, snackbar, resources) }
}
