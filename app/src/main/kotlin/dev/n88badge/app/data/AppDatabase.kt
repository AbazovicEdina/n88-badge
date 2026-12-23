package dev.n88badge.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec

@Database(
    entities = [PlaylistEntity::class, ItemEntity::class, FolderEntity::class, FrameSize::class, SentItem::class],
    version = 9,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = AppDatabase.CoverIsAPicture::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao

    /** The cover was an item of the playlist; now it is an own picture stored by the app. */
    @DeleteColumn(tableName = "playlists", columnName = "coverItemId")
    class CoverIsAPicture : AutoMigrationSpec

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "n88.db").build()
    }
}
