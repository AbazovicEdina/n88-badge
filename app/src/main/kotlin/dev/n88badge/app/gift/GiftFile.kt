package dev.n88badge.app.gift

import dev.n88badge.media.AviMjpegReader
import dev.n88badge.media.AviMjpegWriter
import dev.n88badge.media.JpegCheck
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Why a gift file cannot be opened. */
class GiftException(val newer: Boolean = false, message: String) : Exception(message)

/** One playlist of a gift: its name, its finished clip and how long it plays; [cover] only when the sender chose an own picture. */
class GiftPart(val name: String, val clip: File, val ms: Long, val cover: File? = null)

/**
 * The gift file: a ZIP whose first entry, `gift.json`, holds the card and the names; then the clips as the
 * badge plays them and the own covers. Everything read from it is checked and limited, and entry names are
 * never used as paths.
 */
object GiftFile {
    /** The type the file is shared as; any app that sends files takes it. */
    const val SHARE_TYPE = "application/octet-stream"
    const val EXTENSION = "n88"

    private const val MANIFEST = "gift.json"
    private const val APP = "n88badge"
    private const val FORMAT = 1

    // what a gift may hold at most; the badge itself has about 12 MB
    const val MAX_PLAYLISTS = 50
    const val MAX_CLIP = 16L shl 20
    const val MAX_COVER = 1L shl 20
    const val MAX_TOTAL = 128L shl 20
    private const val MAX_MANIFEST = 64L shl 10
    const val MAX_NAME = 60
    const val MAX_FROM = 40
    const val MAX_NOTE = 500
    private const val MAX_MS = 24L * 3600 * 1000
    private const val MAX_FRAMES = 40_000
    private val ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    /** The card and the list of a gift. [id] is the same for everyone who gets this file. */
    class Manifest(val id: String, val from: String, val note: String, val playlists: List<Entry>)

    class Entry(val name: String, val clip: String, val cover: String?, val ms: Long)

    /** A clip as the app will keep it: rebuilt, with its size and length. */
    class Clip(val file: File, val bytes: Long, val ms: Long)

    fun write(out: OutputStream, id: String, from: String, note: String, parts: List<GiftPart>) {
        require(ID.matches(id) && parts.size in 1..MAX_PLAYLISTS)
        ZipOutputStream(out.buffered()).use { zip ->
            // frames are JPEG already; packing them harder only takes time
            zip.setLevel(Deflater.BEST_SPEED)
            val list = JSONArray()
            parts.forEachIndexed { i, p ->
                list.put(JSONObject().put("name", clean(p.name, MAX_NAME)).put("clip", clipEntry(i)).put("ms", p.ms).apply {
                    if (p.cover != null) put("cover", coverEntry(i))
                })
            }
            val manifest = JSONObject().put("app", APP).put("format", FORMAT).put("id", id)
                .put("from", clean(from, MAX_FROM)).put("note", clean(note, MAX_NOTE, lines = true)).put("playlists", list)
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            parts.forEachIndexed { i, p ->
                zip.putNextEntry(ZipEntry(clipEntry(i)))
                p.clip.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                if (p.cover != null) {
                    zip.putNextEntry(ZipEntry(coverEntry(i)))
                    p.cover.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /** Reads only the card and the list, to see whether this gift is here already. */
    fun readManifest(input: InputStream): Manifest = ZipInputStream(input.buffered()).use { zip -> manifest(zip) }

    /** Reads the whole gift; the clips and covers land in [dir] under names of the app's own, keyed by entry name. */
    fun read(input: InputStream, dir: File): Pair<Manifest, Map<String, File>> = ZipInputStream(input.buffered()).use { zip ->
        val manifest = manifest(zip)
        val limits = manifest.playlists.flatMap { e -> listOfNotNull(e.clip to MAX_CLIP, e.cover?.let { it to MAX_COVER }) }.toMap()
        val files = HashMap<String, File>()
        var total = 0L
        while (true) {
            val entry = zip.nextEntry ?: break
            val limit = limits[entry.name] ?: throw GiftException(message = "unexpected entry")
            if (entry.name in files) throw GiftException(message = "entry twice")
            val file = File(dir, "part${files.size}")
            val bytes = file.outputStream().use { copy(zip, it, limit) }
            total += bytes
            if (total > MAX_TOTAL) throw GiftException(message = "gift too large")
            files[entry.name] = file
        }
        if (manifest.playlists.any { it.clip !in files }) throw GiftException(message = "clip missing")
        manifest to files
    }

    /**
     * Rebuilds a received clip with the app's own writer, frame by frame: only frames the badge is known to play
     * get through, and the file around them is always the app's own layout. Throws [GiftException] otherwise.
     */
    fun rebuild(source: File, target: File): Clip = try {
        val reader = AviMjpegReader(source)
        // the frame rates the app itself writes: whole frames per second, or one frame every few seconds
        val rateOk = (reader.scale == 1 && reader.rate in 1..30) || (reader.rate == 1 && reader.scale in 1..600)
        if (!rateOk || reader.frameCount > MAX_FRAMES) throw GiftException(message = "unusual frame rate")
        val bytes = AviMjpegWriter(target, rate = reader.rate, scale = reader.scale).use { writer ->
            for (i in 0 until reader.frameCount) {
                // the layout of the app's own frames, without metadata; the picture itself stays as it is
                val frame = JpegCheck.normalizeLayout(reader.frame(i))
                JpegCheck.badgeProblem(frame)?.let { throw GiftException(message = "frame $i: $it") }
                writer.addFrame(frame)
            }
            writer.finish()
        }
        if (bytes > MAX_CLIP) throw GiftException(message = "clip too large")
        Clip(target, bytes, reader.lengthMs)
    } catch (e: GiftException) {
        target.delete()
        throw e
    } catch (e: Exception) {
        target.delete()
        throw GiftException(message = "not a clip: ${e.javaClass.simpleName}")
    }

    /**
     * Text from someone else: no control characters and no marks that turn the writing direction (they could
     * make a name look like another), no surrounding space, not longer than [max].
     */
    fun clean(text: String, max: Int, lines: Boolean = false): String =
        text.filter { (!it.isISOControl() || (lines && it == '\n')) && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }.trim().take(max)
            // not half an emoji at the end
            .let { if (it.isNotEmpty() && it.last().isHighSurrogate()) it.dropLast(1) else it }.trim()

    private fun manifest(zip: ZipInputStream): Manifest {
        val first = zip.nextEntry ?: throw GiftException(message = "empty")
        if (first.name != MANIFEST) throw GiftException(message = "no card first")
        val text = java.io.ByteArrayOutputStream().also { copy(zip, it, MAX_MANIFEST) }.toString(Charsets.UTF_8.name())
        try {
            val json = JSONObject(text)
            if (json.optString("app") != APP) throw GiftException(message = "not a gift of this app")
            val format = json.optInt("format", -1)
            if (format > FORMAT) throw GiftException(newer = true, message = "format $format")
            if (format != FORMAT) throw GiftException(message = "format $format")
            val id = json.getString("id")
            if (!ID.matches(id)) throw GiftException(message = "bad id")
            val list = json.getJSONArray("playlists")
            if (list.length() !in 1..MAX_PLAYLISTS) throw GiftException(message = "${list.length()} playlists")
            val entries = (0 until list.length()).map { i ->
                val e = list.getJSONObject(i)
                val clip = e.getString("clip")
                val cover = if (e.has("cover")) e.getString("cover") else null
                if (clip != clipEntry(i) || (cover != null && cover != coverEntry(i))) throw GiftException(message = "bad entry names")
                val ms = e.optLong("ms", 0)
                if (ms !in 0..MAX_MS) throw GiftException(message = "bad length")
                Entry(clean(e.optString("name"), MAX_NAME), clip, cover, ms)
            }
            return Manifest(id, clean(json.optString("from"), MAX_FROM), clean(json.optString("note"), MAX_NOTE, lines = true), entries)
        } catch (e: JSONException) {
            throw GiftException(message = "card unreadable")
        }
    }

    /** Copies at most [limit] bytes; more means the file is not what it claims. */
    private fun copy(input: InputStream, out: OutputStream, limit: Long): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return total
            total += n
            if (total > limit) throw GiftException(message = "entry too large")
            out.write(buffer, 0, n)
        }
    }

    private fun clipEntry(i: Int) = "clip${i + 1}.avi"
    private fun coverEntry(i: Int) = "cover${i + 1}.jpg"
}
