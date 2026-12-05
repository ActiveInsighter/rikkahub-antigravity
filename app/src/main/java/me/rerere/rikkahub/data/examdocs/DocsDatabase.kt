package me.rerere.rikkahub.data.examdocs

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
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

@Entity(
    primaryKeys = ["site", "url"],
    indices = [Index("site", "createdAt")],
)
internal data class DocsBookmark(
    val site: String,
    val url: String,
    val title: String,
    val breadcrumb: String = "",
    val createdAt: Long,
)

@Entity(
    primaryKeys = ["site", "url"],
    indices = [Index("site", "readAt")],
)
internal data class DocsRecentRead(
    val site: String,
    val url: String,
    val title: String,
    val breadcrumb: String = "",
    val readAt: Long,
)

@Dao
internal interface DocsDao {
    @Query("SELECT * FROM DocsCachedResource WHERE site = :site AND resource = :resource")
    suspend fun resource(site: String, resource: String): DocsCachedResource?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putResource(resource: DocsCachedResource)

    @Query("""
        DELETE FROM DocsCachedResource WHERE resource != 'directory' AND rowid NOT IN (
            SELECT rowid FROM DocsCachedResource WHERE resource != 'directory' ORDER BY fetchedAt DESC LIMIT 160
        )
    """)
    suspend fun pruneResources()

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

    @Query("SELECT * FROM DocsBookmark WHERE site = :site ORDER BY createdAt DESC, rowid DESC LIMIT 5")
    fun observeBookmarks(site: String): Flow<List<DocsBookmark>>

    @Query("SELECT * FROM DocsBookmark WHERE site = :site ORDER BY createdAt DESC, rowid DESC LIMIT 5")
    suspend fun getBookmarks(site: String): List<DocsBookmark>

    @Query("SELECT EXISTS(SELECT 1 FROM DocsBookmark WHERE site = :site AND url = :url)")
    suspend fun isBookmarked(site: String, url: String): Boolean

    @Query("SELECT COUNT(*) FROM DocsBookmark WHERE site = :site")
    suspend fun countBookmarks(site: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBookmark(bookmark: DocsBookmark)

    @Query("DELETE FROM DocsBookmark WHERE site = :site AND url = :url")
    suspend fun deleteBookmark(site: String, url: String)

    @Query("""
        DELETE FROM DocsBookmark WHERE site = :site AND url NOT IN (
            SELECT url FROM DocsBookmark WHERE site = :site ORDER BY createdAt DESC, rowid DESC LIMIT 5
        )
    """)
    suspend fun pruneBookmarks(site: String)

    @Transaction
    suspend fun addBookmarkAndPrune(bookmark: DocsBookmark): Boolean {
        val existed = isBookmarked(bookmark.site, bookmark.url)
        val countBefore = if (existed) 0 else countBookmarks(bookmark.site)
        putBookmark(bookmark)
        pruneBookmarks(bookmark.site)
        return !existed && countBefore >= 5
    }

    @Query("SELECT * FROM DocsRecentRead WHERE site = :site ORDER BY readAt DESC, rowid DESC LIMIT 5")
    fun observeRecentReads(site: String): Flow<List<DocsRecentRead>>

    @Query("SELECT * FROM DocsRecentRead WHERE site = :site ORDER BY readAt DESC, rowid DESC LIMIT 5")
    suspend fun getRecentReads(site: String): List<DocsRecentRead>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRecentRead(recent: DocsRecentRead)

    @Query("""
        DELETE FROM DocsRecentRead WHERE site = :site AND url NOT IN (
            SELECT url FROM DocsRecentRead WHERE site = :site ORDER BY readAt DESC, rowid DESC LIMIT 20
        )
    """)
    suspend fun pruneRecentReads(site: String)

    @Transaction
    suspend fun recordRecentRead(recent: DocsRecentRead) {
        putRecentRead(recent)
        pruneRecentReads(recent.site)
    }
}

@Database(
    entities = [
        DocsCachedResource::class,
        DocsRecord::class,
        DocsPendingRecord::class,
        DocsSyncPosition::class,
        DocsBookmark::class,
        DocsRecentRead::class,
    ],
    version = 2,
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

        fun create(context: Context): DocsDatabase =
            Room.databaseBuilder(context, DocsDatabase::class.java, "docs-reader.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
