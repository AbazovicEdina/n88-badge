package dev.n88badge.app.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

/** Where the user is. Encoded as short strings so the back stack survives process death. */
sealed interface Route {
    data object Playlists : Route
    data object Badge : Route
    data object Settings : Route
    data class Playlist(val id: Long) : Route
    /** [from]: where the cover was on the screen, for the preview to grow out of. */
    data class Preview(val playlistId: Long, val from: Rect? = null) : Route
    data class Photo(val itemId: Long) : Route
    data class Video(val itemId: Long) : Route
    data class Upload(val playlistId: Long) : Route
    data class Icon(val uri: String) : Route
    data class Cover(val playlistId: Long, val uri: String) : Route
    data class BadgePicture(val uri: String) : Route
    data object Sync : Route
    data object BadgeSettings : Route
    data object TapeSettings : Route

    fun encode(): String = when (this) {
        Playlists -> "playlists"
        Badge -> "badge"
        Settings -> "settings"
        is Playlist -> "playlist:$id"
        is Preview -> "preview:$playlistId"
        is Photo -> "photo:$itemId"
        is Video -> "video:$itemId"
        is Upload -> "upload:$playlistId"
        // the picked picture may only be read in this run, so a restored app goes back to the settings
        is Icon -> "settings"
        is Cover -> "playlist:$playlistId"
        is BadgePicture -> "badge-settings"
        Sync -> "sync"
        BadgeSettings -> "badge-settings"
        TapeSettings -> "tape-settings"
    }

    companion object {
        fun decode(s: String): Route = when {
            s == "badge" -> Badge
            s == "settings" -> Settings
            s == "sync" -> Sync
            s == "badge-settings" -> BadgeSettings
            s == "tape-settings" -> TapeSettings
            s.startsWith("playlist:") -> Playlist(s.substringAfter(':').toLong())
            s.startsWith("preview:") -> Preview(s.substringAfter(':').toLong())
            s.startsWith("photo:") -> Photo(s.substringAfter(':').toLong())
            s.startsWith("video:") -> Video(s.substringAfter(':').toLong())
            s.startsWith("upload:") -> Upload(s.substringAfter(':').toLong())
            else -> Playlists
        }
    }
}

/**
 * The back stack; the start screen is always its first entry. Every entry keeps its scroll position and
 * choices (like the open folder) in [saved] until it is left for good.
 */
class Navigator(private val stack: SnapshotStateList<Route>, private val saved: SaveableStateHolder) {
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
    /** Names this entry, not only its route: the same screen can be open twice. */
    val entry: String get() = "${stack.size}/${stack.last().encode()}"

    fun go(route: Route) { stack.add(route) }
    fun back() {
        if (!canGoBack) return
        val left = entry
        stack.removeAt(stack.lastIndex)
        saved.removeState(left)
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("no navigator") }
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("no snackbar host") }
