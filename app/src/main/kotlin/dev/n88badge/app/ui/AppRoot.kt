package dev.n88badge.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.container
import dev.n88badge.app.data.Tape
import dev.n88badge.app.data.TapeColor
import dev.n88badge.app.ui.badge.BadgeScreen
import dev.n88badge.app.ui.cover.BadgePictureScreen
import dev.n88badge.app.ui.cover.CoverScreen
import dev.n88badge.app.ui.icon.IconScreen
import dev.n88badge.app.ui.photo.PhotoEditorScreen
import dev.n88badge.app.ui.playlist.PlaylistScreen
import dev.n88badge.app.ui.playlist.PreviewScreen
import dev.n88badge.app.ui.playlists.PlaylistsScreen
import dev.n88badge.app.ui.settings.BadgeSettingsScreen
import dev.n88badge.app.ui.settings.PrivacyScreen
import dev.n88badge.app.ui.settings.SettingsScreen
import dev.n88badge.app.ui.settings.TapeSettingsScreen
import dev.n88badge.app.ui.gift.GiftOpenScreen
import dev.n88badge.app.ui.gift.GiftPackScreen
import dev.n88badge.app.ui.sync.SyncScreen
import dev.n88badge.app.ui.upload.UploadScreen
import dev.n88badge.app.ui.video.VideoEditorScreen
import dev.n88badge.app.ui.welcome.IntroScreen
import dev.n88badge.app.ui.welcome.WelcomeScreen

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
    /** The sync page with the playlists [add] checked as well, e.g. the ones of a gift that just came. */
    data class SyncWith(val add: List<Long>) : Route
    /** A gift that another app handed over (see [dev.n88badge.app.gift.Gifts.receive]). */
    data object Gift : Route
    /** Packing a gift; [playlistId] is checked at the start instead of what is on the badge. */
    data class GiftPack(val playlistId: Long? = null) : Route
    data object BadgeSettings : Route
    data object TapeSettings : Route
    data object Privacy : Route
    /** The cards on how the badge works, again. */
    data object Intro : Route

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
        is SyncWith -> "sync:" + add.joinToString(",")
        // when the app was closed meanwhile, the gift screen goes back to the list, where the gift is
        Gift -> "gift"
        is GiftPack -> "gift-pack:" + (playlistId ?: "")
        BadgeSettings -> "badge-settings"
        TapeSettings -> "tape-settings"
        Privacy -> "privacy"
        Intro -> "intro"
    }

    companion object {
        fun decode(s: String): Route = when {
            s == "badge" -> Badge
            s == "settings" -> Settings
            s == "sync" -> Sync
            s == "gift" -> Gift
            s == "badge-settings" -> BadgeSettings
            s == "tape-settings" -> TapeSettings
            s == "privacy" -> Privacy
            s == "intro" -> Intro
            s.startsWith("playlist:") -> Playlist(s.substringAfter(':').toLong())
            s.startsWith("preview:") -> Preview(s.substringAfter(':').toLong())
            s.startsWith("photo:") -> Photo(s.substringAfter(':').toLong())
            s.startsWith("video:") -> Video(s.substringAfter(':').toLong())
            s.startsWith("upload:") -> Upload(s.substringAfter(':').toLong())
            s.startsWith("sync:") -> SyncWith(s.substringAfter(':').split(',').mapNotNull { it.toLongOrNull() })
            s.startsWith("gift-pack:") -> GiftPack(s.substringAfter(':').toLongOrNull())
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

@Composable
fun AppRoot(giftsArrived: Int = 0) {
    val stack = rememberSaveable(
        saver = listSaver<SnapshotStateList<Route>, String>({ it.map(Route::encode) }, { mutableStateListOf(*it.map(Route::decode).toTypedArray()) }),
    ) { mutableStateListOf<Route>(Route.Playlists) }
    val saved = rememberSaveableStateHolder()
    val nav = remember(stack, saved) { Navigator(stack, saved) }
    val snackbar = remember { SnackbarHostState() }
    val bottom = remember { BottomArea() }
    BackHandler(enabled = nav.canGoBack) { nav.back() }
    val app = LocalContext.current.container
    val welcomeDone by app.settings.welcomeDone.collectAsStateWithLifecycle(null)
    val address by app.settings.badgeAddress.collectAsStateWithLifecycle("")
    val tape by app.settings.tape.collectAsStateWithLifecycle(Tape.PLAIN)
    val tapeColor by app.settings.tapeColor.collectAsStateWithLifecycle(TapeColor.SAGE.ordinal)
    // a gift from another app is shown right away, over whatever was open
    LaunchedEffect(giftsArrived) { if (giftsArrived > 0 && nav.current != Route.Gift) nav.go(Route.Gift) }
    CompositionLocalProvider(
        LocalNavigator provides nav, LocalSnackbar provides snackbar, LocalBottomArea provides bottom, LocalTape provides TapeStyle(tape, tapeColor),
    ) {
        Surface(Modifier.fillMaxSize()) {
            // first start: welcome until a badge is paired (and that is seen) or the user skips it
            val paired by app.paired.collectAsStateWithLifecycle()
            val welcome = welcomeDone == false && (address == null || paired?.welcome == true) && nav.current != Route.Gift
            // system bars, cutout and keyboard are kept clear here, once for every screen; only the
            // picture of the welcome screen reaches up behind the status bar
            val free = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            Box(Modifier.fillMaxSize().then(if (welcome) Modifier.windowInsetsPadding(free) else Modifier.safeDrawingPadding())) {
                when {
                    welcomeDone == null -> Unit
                    welcome -> WelcomeScreen()
                    else -> saved.SaveableStateProvider(nav.entry) { Screen(nav.current) }
                }
                // just above the main buttons, on the same margins (the message itself keeps 12 dp around it)
                val above = with(LocalDensity.current) { bottom.heightPx.toDp() }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(start = 4.dp, end = 4.dp, bottom = above)) {
                    Snackbar(it, shape = MaterialTheme.shapes.medium)
                }
            }
        }
    }
}

@Composable
private fun Screen(route: Route) = when (route) {
    Route.Playlists -> PlaylistsScreen()
    Route.Badge -> BadgeScreen()
    Route.Settings -> SettingsScreen()
    Route.Intro -> IntroScreen()
    is Route.Playlist -> PlaylistScreen(route.id)
    is Route.Preview -> PreviewScreen(route.playlistId, route.from)
    is Route.Photo -> PhotoEditorScreen(route.itemId)
    is Route.Video -> VideoEditorScreen(route.itemId)
    is Route.Upload -> UploadScreen(route.playlistId)
    is Route.Icon -> IconScreen(route.uri)
    is Route.Cover -> CoverScreen(route.playlistId, route.uri)
    is Route.BadgePicture -> BadgePictureScreen(route.uri)
    Route.Sync -> SyncScreen()
    is Route.SyncWith -> SyncScreen(route.add.toSet())
    Route.Gift -> GiftOpenScreen()
    is Route.GiftPack -> GiftPackScreen(route.playlistId)
    Route.BadgeSettings -> BadgeSettingsScreen()
    Route.TapeSettings -> TapeSettingsScreen()
    Route.Privacy -> PrivacyScreen()
}
