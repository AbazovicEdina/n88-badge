package dev.n88badge.app.badge

import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.PlaylistRepository
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [playlistId]: the playlist that is being worked on (for [Done], the last one of the run). */
sealed interface UploadState {
    val playlistId: Long

    data class Rendering(override val playlistId: Long, val progress: Int) : UploadState
    data class Transferring(override val playlistId: Long, val clipBytes: Long) : UploadState
    /** Not enough space: the user picks a clip that may go, or cancels. */
    data class Choosing(
        override val playlistId: Long,
        val needKib: Long,
        val snapshot: BadgeSnapshot,
        val answer: CompletableDeferred<String?>,
    ) : UploadState
    data class Done(override val playlistId: Long) : UploadState
    data class Failed(override val playlistId: Long, val problem: Problem) : UploadState
}

/**
 * One run: playlists sent together, in order, and clips deleted before ([remove], by file name on the
 * badge). [sent] and [removed] are done already.
 */
data class UploadRun(
    val ids: List<Long>,
    val sent: Set<Long> = emptySet(),
    val remove: List<String> = emptyList(),
    val removed: Set<String> = emptySet(),
)

/**
 * Runs "make the clips, then send them to the badge" outside of any screen, so it keeps going when
 * the user looks elsewhere. All clips are made first, then sent in one connection. One run at a time.
 */
class Uploads(
    private val scope: CoroutineScope,
    private val playlists: PlaylistRepository,
    private val renderer: ClipRenderer,
    private val badge: BadgeManager,
    private val log: (String) -> Unit,
) {
    private val _state = MutableStateFlow<UploadState?>(null)
    val state: StateFlow<UploadState?> = _state
    private val _run = MutableStateFlow<UploadRun?>(null)
    val run: StateFlow<UploadRun?> = _run
    private var job: Job? = null

    val busy: Boolean get() = job?.isActive == true

    /** A screen that shows the run is in front, so asking for the button needs no notification. */
    @Volatile var watched = false

    /** Makes and sends [list]; first deletes the clips in [remove] (by file name on the badge). */
    fun start(list: List<Playlist>, remove: List<String> = emptyList()) {
        if (busy || (list.isEmpty() && remove.isEmpty())) return
        val ids = list.map { it.id }
        // set before the work starts, so whoever watches sees a running upload right away
        _run.value = UploadRun(ids, remove = remove)
        _state.value = if (ids.isEmpty()) UploadState.Transferring(NO_PLAYLIST, 0) else UploadState.Rendering(ids.first(), 0)
        job = scope.launch {
            var current = ids.firstOrNull() ?: NO_PLAYLIST
            val made = mutableListOf<Triple<Playlist, File, Long>>()
            try {
                for (p in list) {
                    current = p.id
                    _state.value = UploadState.Rendering(p.id, 0)
                    if (playlists.missing(p.items).isNotEmpty()) throw BadgeException(Problem.MEDIA_MISSING)
                    val clip = renderer.render(p) { _state.value = UploadState.Rendering(p.id, it) }
                    log("clip rendered: ${clip.frames} frames, ${clip.bytes} bytes (expected ${p.estimatedBytes}), largest ${clip.largest}")
                    made += Triple(p, clip.file, clip.bytes)
                }
                // from here on the badge is needed: the screens and the notification now ask for its button
                current = made.firstOrNull()?.first?.id ?: NO_PLAYLIST
                _state.value = UploadState.Transferring(current, made.firstOrNull()?.third ?: 0)
                badge.upload(
                    made.map { (p, file, _) -> ClipUpload(file, p.entity.badgeFileName, p.entity.clipBytes ?: 0) },
                    remove = remove,
                    // only this phone's clips are offered to make room
                    offerable = playlists.badgeClips.first().keys,
                    onRemoved = { name -> _run.update { it?.copy(removed = it.removed + name) } },
                    chooseVictim = { needKib, snapshot ->
                        val answer = CompletableDeferred<String?>()
                        val back = _state.value
                        _state.value = UploadState.Choosing(current, needKib, snapshot, answer)
                        answer.await().also { _state.value = back }
                    },
                    onStart = { i ->
                        current = made[i].first.id
                        _state.value = UploadState.Transferring(current, made[i].third)
                    },
                    onSent = { i, name ->
                        val (p, file, bytes) = made[i]
                        playlists.markUploaded(p, name, bytes)
                        file.delete()
                        _run.update { it?.copy(sent = it.sent + p.id) }
                    },
                )
                _state.value = UploadState.Done(current)
            } catch (e: BadgeException) {
                log("upload stopped: ${e.problem} ${e.message}")
                _state.value = UploadState.Failed(current, e.problem)
            } catch (e: CancellationException) {
                _state.value = null
                _run.value = null
                throw e
            } catch (e: Exception) {
                log("upload failed: ${e.javaClass.simpleName}: ${e.message}")
                _state.value = UploadState.Failed(current, Problem.FAILED)
            } finally {
                made.forEach { it.second.delete() }
                // playlists whose clip had to make room lose their mark (the snapshot is read after every change)
                withContext(NonCancellable) {
                    runCatching { playlists.forgetMissing(badge.snapshot.value?.files?.map { it.name }?.toSet()) }
                }
            }
        }
    }

    fun cancel() {
        (state.value as? UploadState.Choosing)?.answer?.complete(null)
        job?.cancel()
        _state.value = null
        _run.value = null
    }

    companion object {
        /** In [UploadState.playlistId] while only clips are deleted. */
        const val NO_PLAYLIST = -1L
    }

    /** Forgets a finished or failed run. */
    fun clear() {
        if (!busy) {
            _state.value = null
            _run.value = null
        }
    }
}
