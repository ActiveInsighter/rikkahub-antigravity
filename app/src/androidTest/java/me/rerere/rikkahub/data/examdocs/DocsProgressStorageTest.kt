package me.rerere.rikkahub.data.examdocs

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.rerere.rikkahub.ui.pages.examdocs.ExamDocsVM
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DocsProgressStorageTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, DocsDatabase::class.java).build()
    private val dao = database.dao()
    private val exam = builtInDocsSites[0]
    private val study = builtInDocsSites[1]
    private val cloud = DocsCloudClient(OkHttpClient())
    private val progress = DocsProgressRepository(context, database, DocsAccountRepository(context, cloud), cloud)
    private val question = DocsQuestionKey("/docs/same", "common-id", "aa123456")

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun readsExamAndStudyFromSeparatePersistentCachesWithoutNetwork() = runBlocking {
        var available = true
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (!available) throw IOException("offline")
            val request = chain.request()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("# ${request.url.host}".toResponseBody("text/markdown".toMediaType())).build()
        }.build()
        val legacy = DocsVersionCheck(null)
        val online = ExamDocsRepository(context, client, docsJson, database)
        online.fetchDocument(exam, question.documentPath, true, legacy, false)
        online.fetchDocument(study, question.documentPath, true, legacy, false)

        available = false
        val reopened = ExamDocsRepository(context, client, docsJson, database)
        assertEquals(exam.baseUrl.substringAfter("https://"), reopened.fetchDocument(exam, question.documentPath, true, legacy, false).document.headings.single().title)
        assertEquals(study.baseUrl.substringAfter("https://"), reopened.fetchDocument(study, question.documentPath, true, legacy, true).document.headings.single().title)
    }

    @Test
    fun validatesDirectoryAndPageHashesAndOnlyRestoresTheMatchingCachedRevision() = runBlocking {
        val path = "/docs/中文"
        val encodedPath = ExamDocsRepository.normalizeDocPath(path)
        fun hash(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHexString()
        fun directory(title: String) =
            """{"androidMarkdownVersion":2,"modules":[{"kind":"folder","name":"$title","children":[{"url":"$path"}]}]}"""
        var tree = directory("Original")
        var markdown = "# Original"
        var advertisedMarkdown = markdown
        var etag = "initial"
        var offline = false
        var directoryRequests = 0
        var markdownRequests = 0

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (offline) throw IOException("offline")
            val request = chain.request()
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            val body = when (request.url.encodedPath) {
                "/doc-versions.json" -> {
                    if (request.header("If-None-Match") == etag) {
                        return@addInterceptor response.code(304).message("Not Modified").body("".toResponseBody()).build()
                    }
                    response.header("ETag", etag)
                    docsJson.encodeToString(DocsVersionManifest(1, 2, hash(tree), mapOf(path to hash(advertisedMarkdown))))
                }
                "/doc-sources.json" -> tree.also { directoryRequests++ }
                else -> markdown.also { markdownRequests++ }
            }
            response.code(200).message("OK").body(body.toResponseBody()).build()
        }.build()

        val repository = ExamDocsRepository(context, client, docsJson, database)
        suspend fun open(repo: ExamDocsRepository, check: DocsVersionCheck) =
            repo.fetchDocument(exam, encodedPath, true, check, false)

        val first = repository.checkVersions(exam)
        assertEquals("Original", repository.fetchSourceTree(exam, first).modules.single().name)
        val original = open(repository, first)
        assertFalse(original.canRestorePosition)
        val position = DocsReadingPosition(exam.baseUrl, encodedPath, original.revision, "7", 32)
        dao.putReadingPosition(position)

        val unchanged = repository.checkVersions(exam)
        assertEquals("Original", repository.fetchSourceTree(exam, unchanged).modules.single().name)
        assertTrue(open(repository, unchanged).canRestorePosition)
        assertEquals(position, repository.readingPosition(exam, encodedPath, original.revision))
        assertEquals(1, directoryRequests)
        assertEquals(1, markdownRequests)

        tree = directory("Renamed")
        advertisedMarkdown = "# Updated"
        etag = "updated"
        val updated = repository.checkVersions(exam)
        assertEquals("Renamed", repository.fetchSourceTree(exam, updated).modules.single().name)
        try {
            open(repository, updated)
            throw AssertionError("A response that disagrees with the manifest must not become readable")
        } catch (_: IOException) {
            // The server still serves the previous body while advertising an updated hash.
        }
        markdown = advertisedMarkdown
        val replacement = open(repository, updated)
        assertEquals("Updated", replacement.document.headings.single().title)
        assertFalse(replacement.canRestorePosition)
        assertNull(repository.readingPosition(exam, encodedPath, replacement.revision))

        offline = true
        val reopened = ExamDocsRepository(context, client, docsJson, database)
        val offlineCheck = reopened.checkVersions(exam)
        assertFalse(offlineCheck.online)
        assertEquals(replacement.revision, open(reopened, offlineCheck).revision)
        assertEquals(2, directoryRequests)
        assertEquals(3, markdownRequests)
    }

    @Test
    fun keepsPrefetchSpaceAfterFillingTheReadCache() = runBlocking {
        val site = exam.baseUrl
        for (number in 1..160) {
            dao.putResource(DocsCachedResource(site, "read/$number", "", byteArrayOf(0), number.toLong()))
        }
        dao.putResource(DocsCachedResource(site, "prefetched", "", byteArrayOf(0), 161, prefetched = true))
        dao.pruneResources()
        assertTrue(dao.resource(site, "prefetched")?.prefetched == true)
        assertTrue(dao.resource(site, "read/1") != null)

        dao.promoteResource(site, "prefetched", 162)
        assertFalse(requireNotNull(dao.resource(site, "prefetched")).prefetched)
        assertNull(dao.resource(site, "read/1"))
    }

    @Test
    fun savesGuestDraftsIndependentlyPerSiteAndHidesThemFromSignedInReaders() = runBlocking {
        val examPage = DocsPageKey(exam.baseUrl, DOCS_GUEST, question.documentPath)
        val studyPage = examPage.copy(site = study.baseUrl)
        progress.saveAnswer(examPage, question, DocsAnswerState(selected = listOf("A")), "", DocsWrite.Draft, 0)
        progress.saveAnswer(studyPage, question, DocsAnswerState(selected = listOf("B")), "", DocsWrite.Draft, 0)
        withTimeout(5_000) {
            assertEquals(listOf("A"), progress.page(examPage).first { it.answers.isNotEmpty() }.answers.values.single().state.selected)
            assertEquals(listOf("B"), progress.page(studyPage).first { it.answers.isNotEmpty() }.answers.values.single().state.selected)
        }
        assertTrue(progress.page(examPage.copy(account = "another-account")).first().answers.isEmpty())
        assertTrue(dao.pending(exam.baseUrl, DOCS_GUEST, 10).isEmpty())
    }

    @Test
    fun cloudAcknowledgementPreservesNewerLocalCommitAndOtherPartitions() = runBlocking {
        val user = "account-a"
        val initial = DocsPendingRecord(exam.baseUrl, user, "answers", question.answerId, 1000, "{}")
        val newer = DocsAnswer(
            question.documentPath, question.questionId, question.questionRevision,
            DocsAnswerState(selected = listOf("B"), submitted = true, attempt = 2), "1970-01-01T00:00:02Z",
        )
        val record = DocsRecord(
            exam.baseUrl, user, "answers", question.answerId, question.documentPath, 2000, docsJson.encodeToString(newer),
        )
        dao.putRecord(record)
        dao.enqueue(initial.copy(timestamp = 2000, payload = record.payload))
        val remote = newer.copy(state = DocsAnswerState(submitted = true, attempt = 1), updatedAt = "1970-01-01T00:00:01Z")
        val response = DocsSyncResponse(listOf(remote), emptyList(), emptyList(), emptyList(), emptyList(), "80", false)

        progress.applyExchange(exam.baseUrl, user, listOf(initial), response)
        assertEquals(2000L, dao.pending(exam.baseUrl, user, 10).single().timestamp)
        assertEquals("80", dao.position(exam.baseUrl, user)?.cursor)
        assertEquals(record, dao.record(exam.baseUrl, user, "answers", question.answerId))
        assertTrue(progress.page(DocsPageKey(study.baseUrl, user, question.documentPath)).first().answers.isEmpty())

        progress.applyExchange(exam.baseUrl, "account-b", emptyList(), response)
        assertEquals(remote.state, progress.page(DocsPageKey(exam.baseUrl, "account-b", question.documentPath))
            .first().answers[question.answerId]?.state)
        assertEquals(record, dao.record(exam.baseUrl, user, "answers", question.answerId))
    }

    @Test
    fun bookmarksShareOneLimitAndKeepSamePathOnDifferentHosts() = runBlocking {
        val repo = ExamDocsRepository(context, OkHttpClient(), docsJson, database)
        val examUrl = examDocsPageUrl(exam, "/docs/same")
        val studyUrl = examDocsPageUrl(study, "/docs/same")
        val urls = listOf(examUrl, studyUrl) + (1..4).map { examDocsPageUrl(exam, "/docs/p$it") }

        urls.dropLast(1).forEach { repo.toggleBookmark(it, "Page", "") }
        assertEquals(urls.dropLast(1).reversed(), repo.observeBookmarks().first().map { it.url })

        repo.toggleBookmark(urls.last(), "Page", "")
        assertEquals(urls.drop(1).reversed(), repo.observeBookmarks().first().map { it.url })

        repo.toggleBookmark(studyUrl, "Page", "")
        assertEquals(urls.drop(2).reversed(), repo.observeBookmarks().first().map { it.url })
    }

    @Test
    fun recentReadsKeepFiveMostRecentAcrossSites() = runBlocking {
        val repo = ExamDocsRepository(context, OkHttpClient(), docsJson, database)
        val urls = (1..6).map { examDocsPageUrl(if (it % 2 == 0) exam else study, "/docs/r$it") }
        urls.forEach { repo.recordRecentRead(it, "Recent", "") }
        assertEquals(urls.takeLast(5).reversed(), repo.observeRecentReads().first().map { it.url })

        repo.recordRecentRead(urls[2], "Recent", "")
        assertEquals(
            listOf(urls[2]) + urls.takeLast(5).filterNot { it == urls[2] }.reversed(),
            repo.observeRecentReads().first().map { it.url },
        )
    }

    @Test
    fun migratesOlderSiteListsIntoOneUrlListWithoutLosingProgress() = runBlocking {
        val name = "docs-migration-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, DocsDatabase::class.java, name)
            .addMigrations(DocsDatabase.MIGRATION_2_3, DocsDatabase.MIGRATION_3_4)
            .build()

        val draft = DocsRecord(exam.baseUrl, DOCS_GUEST, "answers", "answer", "/docs/same", 1, "{}")
        try {
            val initial = open()
            try {
                initial.dao().putRecord(draft)
            } finally {
                initial.close()
            }
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
                old.execSQL("DROP TABLE DocsReadingPosition")
                old.execSQL("ALTER TABLE DocsCachedResource DROP COLUMN contentHash")
                old.execSQL("ALTER TABLE DocsCachedResource DROP COLUMN prefetched")
                for ((table, timestamp) in listOf("DocsBookmark" to "createdAt", "DocsRecentRead" to "readAt")) {
                    old.execSQL("DROP TABLE $table")
                    old.execSQL(
                        """CREATE TABLE $table (
                           site TEXT NOT NULL, url TEXT NOT NULL, title TEXT NOT NULL,
                           breadcrumb TEXT NOT NULL, $timestamp INTEGER NOT NULL, PRIMARY KEY(site, url)
                        )""",
                    )
                    for (i in 1..6) {
                        val site = if (i % 2 == 0) study else exam
                        old.execSQL(
                            "INSERT INTO $table VALUES (?, ?, ?, ?, ?)",
                            arrayOf<Any>(site.baseUrl, "/docs/p$i", "Page $i", "Folder", i),
                        )
                    }
                }
                old.version = 2
            }

            val upgraded = open()
            try {
                val expected = (6 downTo 2).map { i ->
                    examDocsPageUrl(if (i % 2 == 0) study else exam, "/docs/p$i")
                }
                assertEquals(expected, upgraded.dao().observeBookmarks().first().map { it.url })
                assertEquals(expected, upgraded.dao().observeRecentReads().first().map { it.url })
                assertEquals(draft, upgraded.dao().record(draft.site, draft.account, draft.kind, draft.recordId))
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun opensExactSavedPageAcrossSitesEvenWhenTheyShareTheSamePath() = runBlocking {
        val prefsPrefix = "reader-test-${UUID.randomUUID()}"
        val testContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("$prefsPrefix-$name", mode)
        }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val isDirectory = request.url.encodedPath == "/doc-sources.json"
            val body = if (isDirectory) {
                """{"modules":[{"kind":"folder","name":"Module","children":[
                    {"name":"Home","url":"/docs/home"},
                    {"name":"Shared","url":"/docs/same"}
                ]}]}"""
            } else {
                "# ${request.url.host} ${request.url.encodedPath}"
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody((if (isDirectory) "application/json" else "text/markdown").toMediaType()))
                .build()
        }.build()
        val repo = ExamDocsRepository(testContext, client, docsJson, database)
        val vmStore = ViewModelStore()
        try {
            val examUrl = examDocsPageUrl(exam, "/docs/same")
            val studyUrl = examDocsPageUrl(study, "/docs/same")
            repo.toggleBookmark(studyUrl, "Shared", "")
            val vm = withContext(Dispatchers.Main) { ExamDocsVM(examUrl, repo).also { vmStore.put("reader", it) } }
            val firstPage = withTimeout(10_000) { vm.uiState.first { it.document != null && it.bookmarks.isNotEmpty() && it.recentReads.isNotEmpty() } }
            assertEquals(examUrl, firstPage.currentPageUrl)
            assertTrue(!firstPage.isCurrentPageBookmarked)

            withContext(Dispatchers.Main) { assertTrue(vm.openQuickEntry(firstPage.bookmarks.single())) }
            val switched = withTimeout(10_000) {
                vm.uiState.first { it.currentPageUrl == studyUrl && it.document != null }
            }
            assertEquals(study, switched.activeSite)
            assertTrue(switched.isCurrentPageBookmarked)
            assertEquals("study-docs.any1.tech /docs/same.md", switched.document?.headings?.single()?.title)
            val recent = withTimeout(10_000) { repo.observeRecentReads().first { it.firstOrNull()?.url == studyUrl } }
            assertEquals(listOf(studyUrl, examUrl), recent.map { it.url })
        } finally {
            withContext(Dispatchers.Main) { vmStore.clear() }
            context.deleteSharedPreferences("$prefsPrefix-exam_docs_prefs")
        }
    }
}
