package dev.n88badge.app

import android.app.Application
import android.content.Context
import dev.n88badge.app.badge.BadgeException
import dev.n88badge.app.badge.BadgeManager
import dev.n88badge.app.badge.ClipRenderer
import dev.n88badge.app.badge.FrameMeter
import dev.n88badge.app.badge.PreviewClips
import dev.n88badge.app.badge.Problem
import dev.n88badge.app.badge.UploadService
import dev.n88badge.app.badge.Uploads
import dev.n88badge.app.data.AppDatabase
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.PlaylistRepository
import dev.n88badge.app.data.Settings
import dev.n88badge.app.gift.Gifts
import dev.n88badge.app.ui.Thumbnails
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Everything the screens share. Created once per process. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext
    /** For work that must finish even when the user leaves the screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val debugLog = DebugLog(context)
    val database = AppDatabase.open(context)
    val playlists = PlaylistRepository(context, database.playlists())
    val settings = Settings(context)
    val badge = BadgeManager(context, settings, scope, debugLog::log)
    val meter = FrameMeter(context, playlists, debugLog::log)
    private val renderer = ClipRenderer(context)
    val uploads = Uploads(scope, playlists, renderer, badge, debugLog::log)
    val previews = PreviewClips(context, renderer)
    val gifts = Gifts(appContext, playlists, renderer, settings, scope, debugLog::log)

    /** Asked for notifications in this run already; Android itself limits how often it shows the dialog. */
    val notificationsAsked = java.util.concurrent.atomic.AtomicBoolean(false)

    private val _problems = MutableSharedFlow<Problem>(extraBufferCapacity = 4)
    /** Problems of badge actions started from the badge screen, shown as a short message. */
    val problems: SharedFlow<Problem> = _problems
    private var badgeJob: Job? = null

    private val _paired = MutableStateFlow<Paired?>(null)
    /** How the last pairing ended, until the screen that shows it lets go. */
    val paired: StateFlow<Paired?> = _paired

    /** Looks for a badge and remembers it. [welcome]: started on the first start, whose screen stays for the result. */
    fun pairBadge(welcome: Boolean = false) = badgeAction {
        _paired.value = null
        try {
            badge.pair()
            _paired.value = Paired(found = true, welcome = welcome)
        } catch (e: BadgeException) {
            if (e.problem != Problem.NOT_FOUND) throw e
            debugLog.log("no badge found for pairing")
            _paired.value = Paired(found = false, welcome = welcome)
        }
    }

    fun clearPaired() { _paired.value = null }

    /** Removes every clip from the badge, also those of other phones. */
    fun deleteAllClips() = badgeAction { badge.deleteAll() }

    /** Runs one badge action (pair, refresh, delete) in the background; one at a time. */
    fun badgeAction(block: suspend () -> Unit) {
        if (badgeJob?.isActive == true) return
        badgeJob = scope.launch {
            try {
                block()
                playlists.forgetMissing(badge.snapshot.value?.files?.map { it.name }?.toSet())
            } catch (e: BadgeException) {
                debugLog.log("badge action stopped: ${e.problem} ${e.message}")
                _problems.emit(e.problem)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                debugLog.log("badge action failed: ${e.javaClass.simpleName}: ${e.message}")
                _problems.emit(Problem.FAILED)
            }
        }
    }

    /**
     * Sends [list] to the badge; first deletes the clips in [remove] (by file name on the badge). A
     * foreground service keeps it going when the user leaves the app.
     */
    fun startUpload(list: List<Playlist>, remove: List<String> = emptyList()) {
        if (uploads.busy || (list.isEmpty() && remove.isEmpty())) return
        uploads.start(list, remove)
        UploadService.start(appContext)
    }

    fun cancelBadgeAction() {
        badgeJob?.cancel()
        uploads.cancel()
    }
}

/** The end of a pairing: [found] a badge or not. */
data class Paired(val found: Boolean, val welcome: Boolean)

class N88App : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.scope.launch {
            container.previews.clear()
            container.playlists.completeSent()
            // access to photos that were removed while the app was closed before "undo" ran out
            container.playlists.releaseUnused()
            container.meter.run()
        }
    }

    /** The app is out of sight and the phone looks for memory: pictures in lists load again when needed. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) Thumbnails.clear()
    }
}

val Context.container: AppContainer get() = (applicationContext as N88App).container
