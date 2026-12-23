package dev.n88badge.app.badge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.SystemClock
import dev.n88badge.app.BuildConfig
import dev.n88badge.app.data.BadgeState
import dev.n88badge.app.data.Settings
import dev.n88badge.badge.BadgeSession
import dev.n88badge.badge.BleLink
import dev.n88badge.protocol.BrowseEntry
import dev.n88badge.protocol.RcspAuth
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the app is doing with the badge right now; drives the connection sheet. */
sealed interface BadgeStep {
    data object Idle : BadgeStep
    /** Waiting for the badge to advertise: the user has to show the pairing or QR screen. */
    data object Searching : BadgeStep
    data object Connecting : BadgeStep
    data class Working(val what: Work, val progress: Int? = null) : BadgeStep
}

enum class Work { READING, DELETING, UPLOADING }

/**
 * Why a badge action stopped. Each has a short text in the UI. [MEDIA_MISSING]: a photo or video of the
 * playlist cannot be read any more; nothing was sent. [LOST]: the badge ended the connection in the
 * middle of the work, mostly because its pairing screen was left. [SPACE_PENDING]: a clip is gone from
 * the list, but the badge does not report the space as free yet.
 */
enum class Problem { BLUETOOTH_OFF, NOT_FOUND, NOT_CONNECTED, REFUSED, NO_SPACE, FAILED, NOT_CONFIGURED, MEDIA_MISSING, LOST, SPACE_PENDING }

/** One clip to send; [replace] is the file name of the older clip it takes the place of, [replaceBytes] its size. */
class ClipUpload(val clip: File, val replace: String?, val replaceBytes: Long = 0)

class BadgeException(val problem: Problem, message: String? = null) : Exception(message ?: problem.name)

/** The last known state of the badge: free space and the clips in its folder. */
data class BadgeSnapshot(val freeKib: Long, val files: List<BrowseEntry>, val at: Long, val battery: Int? = null)

/**
 * All talking to the badge. Every action is one short session: find the badge (it is only reachable
 * while it shows its pairing or QR screen), connect, bind, authenticate, do the work, unbind and
 * disconnect. Only one session runs at a time.
 */
@SuppressLint("MissingPermission")  // callers ask for the Bluetooth permissions first
class BadgeManager(
    private val context: Context,
    private val settings: Settings,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
) {
    private val adapter get() = context.getSystemService(BluetoothManager::class.java).adapter
    private val lock = Mutex()

    private val _step = MutableStateFlow<BadgeStep>(BadgeStep.Idle)
    val step: StateFlow<BadgeStep> = _step

    private val _snapshot = MutableStateFlow<BadgeSnapshot?>(null)
    val snapshot: StateFlow<BadgeSnapshot?> = _snapshot

    val isBluetoothOn: Boolean get() = adapter?.isEnabled == true

    /** First connection: finds the nearest badge on its pairing screen, remembers it and reads its state. */
    suspend fun pair(): BadgeSnapshot = exclusive {
        // the search for any badge comes first and takes up to a minute: show it, or nothing seems to happen
        _step.value = BadgeStep.Searching
        val address = scan(null, SEARCH_MS) ?: throw BadgeException(Problem.NOT_FOUND)
        settings.setBadgeAddress(address)
        log("paired with a badge")
        sessionWith(address, Work.READING) { s -> read(s) }
    }

    /** Reads free space and the list of clips. */
    suspend fun refresh(): BadgeSnapshot = session(Work.READING) { s -> read(s) }

    /**
     * Deletes one clip. The listing before and after must differ by exactly that file; anything else
     * stops further changes.
     */
    suspend fun delete(name: String): BadgeSnapshot = session(Work.DELETING) { s -> deleteAndCheck(s, name, read(s)) }

    /**
     * Deletes every clip on the badge, also those of other phones and those the app has not seen yet:
     * the list is read again inside the session and after each clip, until it is empty.
     */
    suspend fun deleteAll(): BadgeSnapshot = session(Work.DELETING) { s ->
        var snap = read(s)
        val total = snap.files.size
        var done = 0
        while (snap.files.isNotEmpty()) {
            _step.value = BadgeStep.Working(Work.DELETING, done * 100 / maxOf(total, done + snap.files.size))
            snap = deleteAndCheck(s, snap.files.first().name, snap)
            done++
        }
        log("deleted all clips: $done")
        snap
    }

    /**
     * In one session: first deletes the clips named in [remove] (the user unchecked them), then sends
     * [uploads] one after the other. Before the first transfer there must be room for all of them, else
     * [chooseVictim] is asked; nobody should wait minutes for one clip to learn that the next does not
     * fit. Each clip takes the place of its older clip, which goes first only when space is short.
     * [onRemoved] and [onSent] run after each step, so a later failure keeps the earlier ones.
     * Only clips named in [offerable] are offered to make room: clips of other phones go only when the
     * user unchecks them or deletes them on the badge page, never as an answer to "which may go?".
     */
    suspend fun upload(
        uploads: List<ClipUpload>,
        chooseVictim: suspend (needKib: Long, snapshot: BadgeSnapshot) -> String?,
        offerable: Set<String>,
        remove: List<String> = emptyList(),
        onRemoved: suspend (name: String) -> Unit = {},
        onStart: (index: Int) -> Unit = {},
        onSent: suspend (index: Int, name: String) -> Unit = { _, _ -> },
    ): List<String> = session(Work.UPLOADING) { s ->
        var snap = read(s)
        for (name in remove) {
            // a clip that is gone already (deleted elsewhere) is simply done
            if (snap.files.any { it.name == name }) snap = deleteAndCheck(s, name, snap)
            onRemoved(name)
        }
        /** Uploads from [from] on whose older clip is still there; those clips go in any case. */
        fun replacing(from: Int) = uploads.drop(from).filter { u -> snap.files.any { it.name == u.replace } }
        while (true) {
            val short = missingKib(snap.freeKib, uploads.map { it.clip.length() }, replacing(0).sumOf { it.replaceBytes })
            if (uploads.isEmpty() || short <= 0) break
            val goes = replacing(0).map { it.replace }
            val offer = snap.copy(files = snap.files.filter { it.name !in goes && it.name in offerable })
            if (offer.files.isEmpty()) throw BadgeException(Problem.NO_SPACE, "$short KiB short, nothing to delete")
            val victim = keepingAwake(s) { chooseVictim(snap.freeKib + short, offer) } ?: throw BadgeException(Problem.NO_SPACE, "$short KiB short")
            snap = deleteAndCheck(s, victim, snap)
        }
        val sent = mutableListOf<String>()
        uploads.forEachIndexed { i, u ->
            onStart(i)
            val needKib = u.clip.length() / 1024 + RESERVE_KIB
            val old = u.replace?.takeIf { name -> snap.files.any { it.name == name } }
            // its own older clip first, then those of the clips that follow
            while (snap.freeKib < needKib) {
                val goes = replacing(i).firstOrNull()?.replace ?: throw BadgeException(Problem.NO_SPACE, "${needKib - snap.freeKib} KiB short")
                snap = deleteAndCheck(s, goes, snap)
            }
            _step.value = BadgeStep.Working(Work.UPLOADING, 0)
            val data = u.clip.readBytes()
            val t0 = SystemClock.elapsedRealtime()
            val name = s.upload(data) { pct -> _step.value = BadgeStep.Working(Work.UPLOADING, pct) }
            val millis = SystemClock.elapsedRealtime() - t0
            if (millis > 2_000) settings.setUploadRate(data.size * 1000L / millis)
            if (old != null && snap.files.any { it.name == old }) runCatching { deleteChecked(s, old) }
            snap = read(s)
            sent += name
            onSent(i, name)
        }
        sent
    }

    /** The badge ended a connection after 10 s of silence, so it is asked something now and then. */
    private suspend fun <T> keepingAwake(s: BadgeSession, block: suspend () -> T): T = coroutineScope {
        val answer = async { block() }
        while (withTimeoutOrNull(KEEP_AWAKE_MS) { answer.join() } == null) s.badgeInfo()
        answer.await()
    }

    // ------------------------------------------------------------------ sessions

    private suspend fun <T> session(work: Work, block: suspend (BadgeSession) -> T): T = exclusive {
        val address = settings.badgeAddress.first() ?: throw BadgeException(Problem.NOT_FOUND)
        sessionWith(address, work, block)
    }

    private suspend fun <T> exclusive(block: suspend () -> T): T = lock.withLock {
        if (!isBluetoothOn) throw BadgeException(Problem.BLUETOOTH_OFF)
        if (BuildConfig.RCSP_KEY.isBlank() || BuildConfig.RCSP_ADDRESS.isBlank()) throw BadgeException(Problem.NOT_CONFIGURED)
        try {
            block()
        } finally {
            _step.value = BadgeStep.Idle
        }
    }

    private suspend fun <T> sessionWith(address: String, work: Work, block: suspend (BadgeSession) -> T): T {
        _step.value = BadgeStep.Searching
        // making the clips takes a while, so whoever sends them may have to come back to the badge first
        scan(address, if (work == Work.UPLOADING) SEARCH_UPLOAD_MS else SEARCH_MS) ?: throw BadgeException(Problem.NOT_FOUND)
        _step.value = BadgeStep.Connecting
        val auth = RcspAuth.fromHex(BuildConfig.RCSP_KEY, BuildConfig.RCSP_ADDRESS)
        val language = settings.badgeLanguage.first()
        var lastError: Exception? = null
        for (attempt in 1..CONNECT_ATTEMPTS) {
            val link = BleLink(context, log)
            val session = BadgeSession(link, scope, log, auth, language)
            // connecting may be retried; the work itself never is, so nothing is deleted or uploaded twice
            try {
                // right after a disconnect Android may hand out the old, half-closed link; give it time
                val wait = lastClosedAt + RECONNECT_PAUSE_MS - SystemClock.elapsedRealtime()
                if (wait > 0) delay(wait)
                session.start()
                link.connect(adapter.getRemoteDevice(address), autoConnect = false, timeoutMs = CONNECT_TIMEOUT_MS)
                delay(BIND_DELAY_MS)  // the vendor app waits about 1.5 s before binding
                val state = session.bind()
                if (state != 0) throw BadgeException(Problem.REFUSED, "bind state $state")
                session.authenticate()
            } catch (e: Exception) {
                closeQuietly(session)
                if (e is BadgeException || (e is CancellationException && e !is TimeoutCancellationException)) throw e
                log("attempt $attempt: ${e.javaClass.simpleName}: ${e.message}")
                lastError = e
                continue
            }
            try {
                _step.value = BadgeStep.Working(work)
                return block(session)
            } catch (e: TimeoutCancellationException) {
                throw BadgeException(if (link.lost.isCompleted) Problem.LOST else Problem.FAILED, "badge did not answer in time")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // whatever failed, a link the badge ended is the reason the user can do something about
                if (link.lost.isCompleted && (e !is BadgeException || e.problem == Problem.FAILED)) throw BadgeException(Problem.LOST, e.message)
                if (e is BadgeException) throw e
                throw BadgeException(Problem.FAILED, e.message)
            } finally {
                closeQuietly(session)
            }
        }
        throw BadgeException(Problem.NOT_CONNECTED, lastError?.message)
    }

    /** Unbinds and disconnects, also when the user cancelled. */
    private suspend fun closeQuietly(session: BadgeSession) = withContext(NonCancellable) {
        runCatching { session.close() }
        lastClosedAt = SystemClock.elapsedRealtime()
    }

    @Volatile private var lastClosedAt = 0L

    private suspend fun read(s: BadgeSession): BadgeSnapshot {
        val info = s.badgeInfo()
        val files = s.listBag().filter { it.isFile }
        val battery = s.batteryLevel()
        log("battery level: ${battery?.let { "$it %" } ?: "not reported"}")
        return BadgeSnapshot(info.freeKib, files, System.currentTimeMillis(), battery).also {
            _snapshot.value = it
            settings.setBadgeState(BadgeState(it.freeKib, it.files.map { f -> f.name }, it.at, it.battery))
        }
    }

    /**
     * Deletes [name] like [deleteChecked], then reads the badge again: the free space must have grown
     * compared with [before]. Otherwise nothing more is deleted, so a slow report of the space can never
     * make the app ask for one clip after the other.
     */
    private suspend fun deleteAndCheck(s: BadgeSession, name: String, before: BadgeSnapshot): BadgeSnapshot {
        if (!deleteChecked(s, name)) return read(s)
        val after = read(s)
        if (after.freeKib <= before.freeKib) {
            log("delete freed no space: ${before.freeKib} -> ${after.freeKib} KiB")
            throw BadgeException(Problem.SPACE_PENDING, "no space came back")
        }
        return after
    }

    /** Deletes [name]; false when it was not there. The listing before and after must differ by exactly that file. */
    private suspend fun deleteChecked(s: BadgeSession, name: String): Boolean {
        val before = s.listBag()
        val entry = before.firstOrNull { it.isFile && it.name == name } ?: return false
        // deleting all clips shows its own progress
        if ((_step.value as? BadgeStep.Working)?.what != Work.DELETING) _step.value = BadgeStep.Working(Work.DELETING)
        val status = s.deleteFile(entry)
        val after = s.listBag()
        val gone = before.map { it.name }.toSet() - after.map { it.name }.toSet()
        val added = after.map { it.name }.toSet() - before.map { it.name }.toSet()
        if (status != 0 || gone != setOf(name) || added.isNotEmpty()) {
            log("delete check failed: status $status, gone $gone, new $added")
            throw BadgeException(Problem.FAILED, "delete did not work as expected")
        }
        return true
    }

    /** Scans for the badge (by [address], or any badge named N88). Returns its address, or null. */
    private suspend fun scan(address: String?, timeoutMs: Long): String? {
        val scanner = adapter?.bluetoothLeScanner ?: throw BadgeException(Problem.BLUETOOTH_OFF)
        val found = LinkedHashMap<String, Int>()
        val first = CompletableDeferred<Unit>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val seen = result.device.address
                // the name filter does the work; a filter by address would only match public addresses
                if (address != null && !seen.equals(address, ignoreCase = true)) return
                synchronized(found) { found[seen] = maxOf(found[seen] ?: Int.MIN_VALUE, result.rssi) }
                first.complete(Unit)
            }

            override fun onScanFailed(errorCode: Int) {
                log("scan failed: $errorCode")
                first.completeExceptionally(BadgeException(Problem.FAILED, "scan failed $errorCode"))
            }
        }
        val filter = ScanFilter.Builder().setDeviceName(BADGE_NAME).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, callback)
        try {
            withTimeoutOrNull(timeoutMs) { first.await() } ?: return null
            // when pairing, listen a moment longer and take the strongest signal (the nearest badge)
            if (address == null) delay(1_500)
        } finally {
            runCatching { scanner.stopScan(callback) }
        }
        return synchronized(found) { found.maxByOrNull { it.value }?.key }
    }

    companion object {
        const val BADGE_NAME = "N88"
        private const val SEARCH_MS = 60_000L
        private const val SEARCH_UPLOAD_MS = 120_000L
        private const val KEEP_AWAKE_MS = 4_000L
        private const val CONNECT_TIMEOUT_MS = 15_000L
        private const val CONNECT_ATTEMPTS = 3
        private const val BIND_DELAY_MS = 1_600L
        private const val RECONNECT_PAUSE_MS = 1_500L
        /** Free space kept on the badge after an upload. */
        const val RESERVE_KIB = 200

        /**
         * How much room is missing for all of [clipBytes] when [freeKib] are free and older clips of
         * [replacedBytes] go; 0 or less when everything fits.
         */
        fun missingKib(freeKib: Long, clipBytes: List<Long>, replacedBytes: Long): Long =
            clipBytes.sumOf { (it + 1023) / 1024 } + RESERVE_KIB - freeKib - replacedBytes / 1024
    }
}
