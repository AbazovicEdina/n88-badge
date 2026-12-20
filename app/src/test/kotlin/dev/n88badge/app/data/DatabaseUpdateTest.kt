package dev.n88badge.app.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import dev.n88badge.media.Motion
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Playlists made with an older version of the app are still there, unchanged, after an update. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DatabaseUpdateTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** A database as that [version] made it, from the schema kept in app/schemas. */
    private fun old(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val schema = JSONObject(File("schemas/dev.n88badge.app.data.AppDatabase/$version.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("n88.db").apply { parentFile!!.mkdirs(); delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val sql = mutableListOf(e.getString("createSql"))
                e.optJSONArray("indices")?.let { list -> for (n in 0 until list.length()) sql += list.getJSONObject(n).getString("createSql") }
                sql.forEach { db.execSQL(it.replace("\${TABLE_NAME}", e.getString("tableName"))) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            fill(db)
            db.version = version
        }
    }

    @Test
    fun `from version 7, before sent versions were kept`() = runBlocking {
        old(7) { db ->
            db.execSQL("INSERT INTO folders (id, name, createdAt) VALUES (4, 'Reisen', 1)")
            db.execSQL(
                "INSERT INTO playlists (id, name, motion, createdAt, badgeFileName, uploadedAt, clipBytes, clipFingerprint, coverAt, color, folderId) " +
                    "VALUES (7, 'Sommer', 'CALM', 11, 'v_1.avi', 12, 900000, 'abc', 13, 3, 4)",
            )
            db.execSQL(
                "INSERT INTO items (id, playlistId, position, uri, kind, seconds, cropX, cropY, zoom, fill, startMs, endMs, durationMs) " +
                    "VALUES (21, 7, 0, 'content://a', 'VIDEO', 10, 0.25, 0.5, 0.75, 1, 500, 4500, 9000)",
            )
            db.execSQL("INSERT INTO frame_sizes (frameKey, still, calm, normal, fast) VALUES ('k', 1, 2, 3, 4)")
        }
        val database = AppDatabase.open(context)
        val dao = database.playlists()
        val p = PlaylistRepository(context, dao).playlists.first().single()
        assertEquals(PlaylistEntity(7, "Sommer", Motion.CALM, 11, "v_1.avi", 12, 900_000, "abc", coverAt = 13, color = 3, folderId = 4), p.entity)
        assertEquals(listOf(ItemEntity(21, 7, 0, "content://a", MediaKind.VIDEO, 10, 0.25f, 0.5f, 0.75f, 1, 500, 4_500, 9_000)), p.items)
        assertEquals(listOf("k"), dao.frameKeysNow())
        assertEquals("Reisen", dao.folders().first().single().name)
        assertNull(p.entity.sentMotion)
        assertTrue(dao.allSentItemsNow().isEmpty())
        database.close()
    }
}
