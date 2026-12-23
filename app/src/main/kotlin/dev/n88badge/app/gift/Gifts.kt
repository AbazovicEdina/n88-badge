package dev.n88badge.app.gift

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import dev.n88badge.app.R
import dev.n88badge.app.badge.ClipRenderer
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.data.PlaylistEntity
import dev.n88badge.app.data.PlaylistRepository
import dev.n88badge.app.data.Settings
import dev.n88badge.media.AviMjpegReader
import java.io.File
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gifts: playlists as one file that the user sends with any app they like (WhatsApp, mail …); this app
 * itself never goes online. Receiving always works; sending is turned on in the settings.
 */
class Gifts(
    private val context: Context,
    private val playlists: PlaylistRepository,
    private val renderer: ClipRenderer,
    private val settings: Settings,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
) {
    /** A gift being opened. */
    sealed interface Opening {
        data object Busy : Opening
        /** [again]: the same gift was opened before, nothing new was added. */
        data class Ready(val from: String, val note: String, val ids: List<Long>, val again: Boolean) : Opening
        data class Failed(val newer: Boolean) : Opening
    }

    /** A gift being packed. */
    sealed interface Packing {
        data class Busy(val done: Int, val of: Int) : Packing
        data class Ready(val file: File) : Packing
        data object Failed : Packing
    }

    private val _opening = MutableStateFlow<Opening?>(null)
    val opening: StateFlow<Opening?> = _opening
    private val _packing = MutableStateFlow<Packing?>(null)
    val packing: StateFlow<Packing?> = _packing
    private var openJob: Job? = null
    private var packJob: Job? = null

    // ------------------------------------------------------------------ receiving

    /** Opens the gift file at [uri] and keeps its playlists, wrapped. The file itself is read once and not kept. */
    fun receive(uri: Uri) {
        openJob?.cancel()
        _opening.value = Opening.Busy
        openJob = scope.launch {
            _opening.value = try {
                open(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GiftException) {
                log("gift not opened: ${e.message}")
                Opening.Failed(e.newer)
            } catch (e: Exception) {
                log("gift not opened: ${e.javaClass.simpleName}")
                Opening.Failed(newer = false)
            }
        }
    }

    private suspend fun open(uri: Uri): Opening = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val manifest = resolver.openInputStream(uri)?.use { GiftFile.readManifest(it) } ?: throw GiftException(message = "no file")
        val known = playlists.giftPlaylists(manifest.id)
        if (known.isNotEmpty()) return@withContext Opening.Ready(manifest.from, manifest.note, known.map { it.id }, again = true)

        val dir = File(context.cacheDir, "gift-in/${System.nanoTime()}").apply { mkdirs() }
        try {
            val (card, files) = resolver.openInputStream(uri)?.use { GiftFile.read(it, dir) } ?: throw GiftException(message = "no file")
            // everything is checked before anything is kept: a gift comes whole or not at all
            val clips = card.playlists.mapIndexed { i, e -> GiftFile.rebuild(files.getValue(e.clip), File(dir, "clip$i.avi")) }
            val folder = playlists.folderNamed(context.getString(R.string.gifts_folder))
            val now = System.currentTimeMillis()
            val ids = card.playlists.mapIndexed { i, e ->
                val clip = clips[i]
                val cover = e.cover?.let { files[it] }?.let(::coverOf) ?: firstFrame(clip.file)
                val entity = PlaylistEntity(
                    name = context.getString(R.string.gift_wrapped_name, settings.nextGiftNumber()),
                    // the first one on top
                    createdAt = now - i, folderId = folder,
                    giftKey = "${card.id}/$i", giftName = e.name.ifEmpty { context.getString(R.string.gift_name_fallback, i + 1) },
                    giftFrom = card.from, giftNote = card.note, wrapped = true, giftBytes = clip.bytes, giftMs = clip.ms,
                )
                playlists.addGift(entity, clip.file, cover).also { cover?.recycle() }
            }
            log("gift opened: ${ids.size} playlists")
            Opening.Ready(card.from, card.note, ids, again = false)
        } finally {
            dir.deleteRecursively()
        }
    }

    /** An own cover sent along; only a plain, not too large picture. */
    private fun coverOf(file: File): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth !in 16..2048 || bounds.outHeight !in 16..2048) return null
        BitmapFactory.decodeFile(file.path)?.let(::square)
    }.getOrNull()

    /** Without an own cover the gift shows how its clip starts. */
    private fun firstFrame(clip: File): Bitmap? = runCatching {
        val jpeg = AviMjpegReader(clip).frame(0)
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
    }.getOrNull()

    private fun square(b: Bitmap): Bitmap {
        if (b.width == b.height) return b
        val side = minOf(b.width, b.height)
        return Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side).also { if (it !== b) b.recycle() }
    }

    fun clearOpening() {
        if (_opening.value !is Opening.Busy) _opening.value = null
    }

    // ------------------------------------------------------------------ sending

    /** Packs [list] with the card into one file, ready to share. The clips are made as for the badge. */
    fun pack(list: List<Playlist>, from: String, note: String) {
        if (packJob?.isActive == true || list.isEmpty()) return
        _packing.value = Packing.Busy(0, list.size)
        packJob = scope.launch {
            val work = File(context.cacheDir, "gift-work").apply { deleteRecursively(); mkdirs() }
            _packing.value = try {
                withContext(Dispatchers.IO) {
                    val parts = list.mapIndexed { i, p ->
                        _packing.value = Packing.Busy(i, list.size)
                        val clip = renderer.render(p, File(work, "$i.avi")) {}.file
                        val cover = playlists.covers.file(p.id).takeIf { p.entity.coverAt != null && it.exists() }
                        val name = if (p.isGift) p.entity.giftName ?: p.name else p.name
                        GiftPart(name, clip, AviMjpegReader(clip).lengthMs, cover)
                    }
                    val out = File(context.cacheDir, OUT_DIR).apply { deleteRecursively(); mkdirs() }.resolve(fileName(from))
                    out.outputStream().use { GiftFile.write(it, UUID.randomUUID().toString(), from, note, parts) }
                    log("gift packed: ${parts.size} playlists, ${out.length()} bytes")
                    Packing.Ready(out)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("gift not packed: ${e.javaClass.simpleName}: ${e.message}")
                Packing.Failed
            } finally {
                work.deleteRecursively()
            }
        }
    }

    fun clearPacking() {
        if (_packing.value !is Packing.Busy) _packing.value = null
    }

    /** Opens the share sheet for a packed gift; the app the user picks sends it. */
    fun share(from: Context, file: File) {
        val uri = FileProvider.getUriForFile(from, from.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType(GiftFile.SHARE_TYPE)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        from.startActivity(Intent.createChooser(send, from.getString(R.string.gift_share_title)))
    }

    /** "Geschenk von Mina.n88" when a name is given; only letters, digits and a few signs. */
    private fun fileName(from: String): String {
        val name = from.filter { it.isLetterOrDigit() || it in " -_" }.trim().take(GiftFile.MAX_FROM)
        val base = if (name.isEmpty()) context.getString(R.string.gift_file) else context.getString(R.string.gift_file_from, name)
        return base + "." + GiftFile.EXTENSION
    }

    companion object {
        /** Where packed gifts wait to be shared; also named in res/xml/shared_files.xml. */
        const val OUT_DIR = "gift-out"

        /** The gift file of an intent from another app (opened or shared to this one). */
        fun uriOf(intent: Intent?): Uri? = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
    }
}
