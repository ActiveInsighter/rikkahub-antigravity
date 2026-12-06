package me.rerere.rikkahub.data.examdocs

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(primaryKeys = ["site", "resource"], indices = [Index("fetchedAt")])
internal data class DocsCachedResource(
    val site: String,
    val resource: String,
    val sourceUrl: String,
    val compressed: ByteArray,
    val fetchedAt: Long,
    val contentHash: String? = null,
    @ColumnInfo(defaultValue = "0") val prefetched: Boolean = false,
)

@Entity(primaryKeys = ["site", "path"])
internal data class DocsReadingPosition(
    val site: String,
    val path: String,
    val revision: String,
    val itemKey: String,
    val offset: Int,
)

@Entity(
    primaryKeys = ["site", "account", "kind", "recordId"],
    indices = [Index("site", "account", "path", "kind")],
)
internal data class DocsRecord(
    val site: String,
    val account: String,
    val kind: String,
    val recordId: String,
    val path: String,
    val timestamp: Long,
    val payload: String,
    val draft: String = "",
)

@Entity(primaryKeys = ["site", "account", "kind", "recordId"])
internal data class DocsPendingRecord(
    val site: String,
    val account: String,
    val kind: String,
    val recordId: String,
    val timestamp: Long,
    val payload: String,
)

@Entity(primaryKeys = ["site", "account"])
internal data class DocsSyncPosition(
    val site: String,
    val account: String,
    val cursor: String,
    val syncedAt: Long,
)

@Entity
internal data class DocsBookmark(
    @PrimaryKey val url: String,
    val title: String,
    val breadcrumb: String = "",
    val createdAt: Long,
)

@Entity
internal data class DocsRecentRead(
    @PrimaryKey val url: String,
    val title: String,
    val breadcrumb: String = "",
    val readAt: Long,
)

@Dao
internal interface DocsDao {
    @Query("SELECT * FROM DocsCachedResource WHERE site = :site AND resource = :resource")
    suspend fun resource(site: String, resource: String): DocsCachedResource?

    @Query("SELECT contentHash FROM DocsCachedResource WHERE site = :site AND resource = :resource")
    suspend fun resourceHash(site: String, resource: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putResource(resource: DocsCachedResource)

    @Query("""
        DELETE FROM DocsCachedResource WHERE resource NOT IN ('directory', 'versions') AND rowid NOT IN (
            SELECT rowid FROM (
                SELECT rowid FROM DocsCachedResource WHERE resource NOT IN ('directory', 'versions') AND prefetched = 0
                ORDER BY fetchedAt DESC, rowid DESC LIMIT 160
            )
            UNION ALL
            SELECT rowid FROM (
                SELECT rowid FROM DocsCachedResource WHERE resource NOT IN ('directory', 'versions') AND prefetched = 1
                ORDER BY fetchedAt DESC, rowid DESC LIMIT 16
            )
        )
    """)
    suspend fun pruneResources()

    @Query("UPDATE DocsCachedResource SET prefetched = 0, fetchedAt = :accessedAt WHERE site = :site AND resource = :resource")
    suspend fun markResourceRead(site: String, resource: String, accessedAt: Long)

    @Transaction
    suspend fun promoteResource(site: String, resource: String, accessedAt: Long) {
        markResourceRead(site, resource, accessedAt)
        pruneResources()
    }

    @Query("UPDATE DocsCachedResource SET fetchedAt = :checkedAt WHERE site = :site AND resource = :resource")
    suspend fun touchResource(site: String, resource: String, checkedAt: Long)

    @Query("DELETE FROM DocsCachedResource WHERE site = :site AND resource = :resource")
    suspend fun deleteResource(site: String, resource: String)

    @Query("SELECT * FROM DocsReadingPosition WHERE site = :site AND path = :path")
    suspend fun readingPosition(site: String, path: String): DocsReadingPosition?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putReadingPosition(position: DocsReadingPosition)

    @Query("SELECT * FROM DocsRecord WHERE site = :site AND account = :account AND kind = :kind AND recordId = :id")
    suspend fun record(site: String, account: String, kind: String, id: String): DocsRecord?

    @Query("SELECT * FROM DocsRecord WHERE site = :site AND account = :account")
    suspend fun records(site: String, account: String): List<DocsRecord>

    @Query("SELECT * FROM DocsRecord WHERE site = :site AND account = :account")
    fun observeRecords(site: String, account: String): Flow<List<DocsRecord>>

    @Query("""
        SELECT * FROM DocsRecord WHERE site = :site AND account = :account
        AND path = :path AND kind = 'answers'
    """)
    fun observePage(site: String, account: String, path: String): Flow<List<DocsRecord>>

    @Query("DELETE FROM DocsRecord WHERE site = :site AND account = :account AND kind = :kind AND recordId = :id")
    suspend fun deleteRecord(site: String, account: String, kind: String, id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRecord(record: DocsRecord)

    @Query("SELECT * FROM DocsPendingRecord WHERE site = :site AND account = :account ORDER BY timestamp LIMIT :limit")
    suspend fun pending(site: String, account: String, limit: Int): List<DocsPendingRecord>

    @Query("SELECT COUNT(*) FROM DocsPendingRecord WHERE site = :site AND account = :account")
    fun observePendingCount(site: String, account: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(record: DocsPendingRecord)

    @Query("""
        DELETE FROM DocsPendingRecord WHERE site = :site AND account = :account
        AND kind = :kind AND recordId = :id AND timestamp = :timestamp
    """)
    suspend fun acknowledge(site: String, account: String, kind: String, id: String, timestamp: Long)

    @Query("SELECT * FROM DocsSyncPosition WHERE site = :site AND account = :account")
    suspend fun position(site: String, account: String): DocsSyncPosition?

    @Query("SELECT * FROM DocsSyncPosition WHERE site = :site AND account = :account")
    fun observePosition(site: String, account: String): Flow<DocsSyncPosition?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPosition(position: DocsSyncPosition)

    @Query("SELECT * FROM DocsBookmark ORDER BY createdAt DESC, rowid DESC LIMIT 5")
    fun observeBookmarks(): Flow<List<DocsBookmark>>

    @Query("DELETE FROM DocsBookmark WHERE url = :url")
    suspend fun deleteBookmark(url: String): Int

    @Insert
    suspend fun putBookmark(bookmark: DocsBookmark)

    @Query("""
        DELETE FROM DocsBookmark WHERE rowid NOT IN (
            SELECT rowid FROM DocsBookmark ORDER BY createdAt DESC, rowid DESC LIMIT 5
        )
    """)
    suspend fun pruneBookmarks()

    @Transaction
    suspend fun toggleBookmark(bookmark: DocsBookmark) {
        if (deleteBookmark(bookmark.url) == 0) {
            putBookmark(bookmark)
            pruneBookmarks()
        }
    }

    @Query("SELECT * FROM DocsRecentRead ORDER BY readAt DESC, rowid DESC LIMIT 5")
    fun observeRecentReads(): Flow<List<DocsRecentRead>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRecentRead(recent: DocsRecentRead)

    @Query("""
        DELETE FROM DocsRecentRead WHERE rowid NOT IN (
            SELECT rowid FROM DocsRecentRead ORDER BY readAt DESC, rowid DESC LIMIT 5
        )
    """)
    suspend fun pruneRecentReads()

    @Transaction
    suspend fun recordRecentRead(recent: DocsRecentRead) {
        putRecentRead(recent)
        pruneRecentReads()
    }
}

@Database(
    entities = [
        DocsCachedResource::class,
        DocsReadingPosition::class,
        DocsRecord::class,
        DocsPendingRecord::class,
        DocsSyncPosition::class,
        DocsBookmark::class,
        DocsRecentRead::class,
    ],
    version = 4,
    exportSchema = false,
)
internal abstract class DocsDatabase : RoomDatabase() {
    abstract fun dao(): DocsDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `DocsBookmark` (
                        `site` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `breadcrumb` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`site`, `url`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_DocsBookmark_site_createdAt` ON `DocsBookmark` (`site`, `createdAt`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `DocsRecentRead` (
                        `site` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `breadcrumb` TEXT NOT NULL,
                        `readAt` INTEGER NOT NULL,
                        PRIMARY KEY(`site`, `url`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_DocsRecentRead_site_readAt` ON `DocsRecentRead` (`site`, `readAt`)",
                )
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateQuickEntries(db, "DocsBookmark", "createdAt")
                migrateQuickEntries(db, "DocsRecentRead", "readAt")
            }

            private fun migrateQuickEntries(db: SupportSQLiteDatabase, table: String, timestamp: String) {
                db.execSQL("ALTER TABLE `$table` RENAME TO `${table}_v2`")
                db.execSQL(
                    """
                    CREATE TABLE `$table` (
                        `url` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL,
                        `breadcrumb` TEXT NOT NULL, `$timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                // Version 2 stored a normalized base URL and a normalized site-relative page path.
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `$table` (url, title, breadcrumb, `$timestamp`)
                    SELECT site || url, title, breadcrumb, `$timestamp` FROM `${table}_v2`
                    ORDER BY `$timestamp`, rowid
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    DELETE FROM `$table` WHERE rowid NOT IN (
                        SELECT rowid FROM `$table` ORDER BY `$timestamp` DESC, rowid DESC LIMIT 5
                    )
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `${table}_v2`")
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE DocsCachedResource ADD COLUMN contentHash TEXT")
                db.execSQL("ALTER TABLE DocsCachedResource ADD COLUMN prefetched INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE DocsReadingPosition (
                        site TEXT NOT NULL, path TEXT NOT NULL, revision TEXT NOT NULL,
                        itemKey TEXT NOT NULL, offset INTEGER NOT NULL, PRIMARY KEY (site, path)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): DocsDatabase =
            Room.databaseBuilder(context, DocsDatabase::class.java, "docs-reader.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
