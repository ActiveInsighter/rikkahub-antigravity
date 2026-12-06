package me.rerere.rikkahub.data.examdocs

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.LruCache
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.datastore.BackgroundEffectType
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val DEFAULT_EXAM_DOCS_BASE_URL = "https://exam.any1.tech"
private const val LEGACY_EXAM_DOCS_BASE_URL = "https://exam-docs.2212148739lbw.workers.dev"
const val DEFAULT_STUDY_DOCS_BASE_URL = "https://study-docs.any1.tech"
private const val PREFS_NAME = "exam_docs_prefs"
private const val KEY_SITES = "sites"
private const val KEY_SITES_V2_MIGRATED = "sites_v2_migrated"
private const val KEY_ACTIVE_SITE = "active_site"
private const val KEY_BASE_URL = "base_url"
private const val KEY_LAST_PAGE_URL = "last_page_url"
private const val KEY_UI_SETTINGS = "ui_settings"
internal const val ANDROID_MARKDOWN_VERSION = 2
private const val MAX_RESPONSE_BYTES = 16L * 1024 * 1024

@Serializable
data class ExamDocsSite(val name: String, val baseUrl: String)

val builtInDocsSites = listOf(
    ExamDocsSite("Exam Docs", DEFAULT_EXAM_DOCS_BASE_URL),
    ExamDocsSite("Study Docs", DEFAULT_STUDY_DOCS_BASE_URL),
)

data class ExamDocsSiteSettings(val sites: List<ExamDocsSite>, val active: ExamDocsSite)

@Serializable
data class ExamDocsUiSettings(
    val enableBlurEffect: Boolean = true,
    val backgroundEffectType: BackgroundEffectType = BackgroundEffectType.BLUR,
    val fontSizeRatio: Float = 1.0f,
    val rememberReadingPosition: Boolean = true,
)

@Serializable
data class ExamDocSourceTreeDto(
    val modules: List<ExamDocRawNodeDto>,
    val androidMarkdownVersion: Int? = null,
)

@Serializable
data class ExamDocRawNodeDto(
    val kind: String = "page",
    val name: String = "",
    val url: String? = null,
    val questions: Int = 0,
    val children: List<ExamDocRawNodeDto> = emptyList(),
)

sealed interface ExamDocNode {
    val name: String
    val questions: Int

    data class Page(
        override val name: String,
        val url: String,
        override val questions: Int = 0,
    ) : ExamDocNode

    data class Folder(
        override val name: String,
        val children: List<ExamDocNode> = emptyList(),
        override val questions: Int = 0,
    ) : ExamDocNode
}

data class ExamDocFlatEntry(
    val page: ExamDocNode.Page,
    val moduleIndex: Int,
    val moduleName: String,
    val breadcrumb: List<String>,
)

data class ExamDocsDirectory(
    val modules: List<ExamDocNode.Folder>,
    val entries: List<ExamDocFlatEntry>,
    val usesAndroidMarkdown: Boolean,
) {
    val pageIndexes = entries.mapIndexed { index, entry -> entry.page.url to index }.toMap()
}

@Serializable
internal data class DocsVersionManifest(
    val version: Int,
    val androidMarkdownVersion: Int,
    val directory: String,
    val pages: Map<String, String>,
) {
    fun pageHash(path: String): String? {
        val canonicalPath = ExamDocsRepository.normalizeDocPath(path)
        val segments = "https://docs.invalid$canonicalPath".toHttpUrl().pathSegments
        return pages[segments.joinToString("/", prefix = "/")]
    }
}

internal data class DocsVersionCheck(
    val manifest: DocsVersionManifest?,
    val checkedAt: Long = 0,
    val online: Boolean = false,
)

internal data class LoadedDocsDocument(
    val document: ExamDocsDocument,
    val revision: String,
    val canRestorePosition: Boolean,
)

private fun sha256(body: String): String =
    MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).toHexString()

private fun isFresh(timestamp: Long): Boolean =
    System.currentTimeMillis() - timestamp in 0 until TimeUnit.HOURS.toMillis(12)

data class ExamDocQuickEntry(
    val url: String,
    val title: String,
    val breadcrumb: String,
)

class ExamDocsRepository internal constructor(
    context: Context,
    okHttpClient: OkHttpClient,
    json: Json,
    database: DocsDatabase,
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val json = Json(from = json) { ignoreUnknownKeys = true }
    private val client = okHttpClient.newBuilder().callTimeout(30, TimeUnit.SECONDS).build()
    private val cacheDao = database.dao()
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val versionClient = client.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val versionLock = Mutex()
    private val resourceLocks = List(32) { Mutex() }
    private val versions = LruCache<String, VersionSnapshot>(8)
    private val directories = LruCache<String, Pair<String, ExamDocsDirectory>>(4)
    private val documents = object : LruCache<String, Pair<String, ExamDocsDocument>>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Pair<String, ExamDocsDocument>) = value.second.sourceBytes
    }
    private val pendingPositions = LruCache<Pair<String, String>, DocsReadingPosition>(32)
    private val positionLock = Mutex()

    private data class VersionSnapshot(
        val check: DocsVersionCheck,
        val etag: String? = null,
        val retryAfter: Long = 0,
    )

    private data class Resource(val url: String, val body: String, val hash: String, val currentCache: Boolean = false)
    private data class TextResponse(val body: String?, val etag: String?, val unchanged: Boolean)
    private class ResourceMissing(message: String) : IOException(message)

    fun loadSiteSettings(): ExamDocsSiteSettings {
        val saved = prefs.getString(KEY_SITES, null)
        if (saved == null) {
            val rawLegacy = parseBaseUrl(prefs.getString(KEY_BASE_URL, DEFAULT_EXAM_DOCS_BASE_URL).orEmpty())
            val legacy = if (rawLegacy == LEGACY_EXAM_DOCS_BASE_URL) DEFAULT_EXAM_DOCS_BASE_URL else rawLegacy
            val active = builtInDocsSites.firstOrNull { it.baseUrl == legacy }
                ?: legacy?.let { ExamDocsSite(it.toHttpUrl().host, it) }
                ?: builtInDocsSites.first()
            val sites = (builtInDocsSites + active).distinctBy(ExamDocsSite::baseUrl)
            val lastPage = prefs.getString(KEY_LAST_PAGE_URL, null)
            prefs.edit {
                putString(KEY_SITES, json.encodeToString(sites))
                putString(KEY_ACTIVE_SITE, active.baseUrl)
                putBoolean(KEY_SITES_V2_MIGRATED, true)
                lastPage?.let { putString(lastPageKey(active.baseUrl), normalizeDocPath(it)) }
            }
            return ExamDocsSiteSettings(sites, active)
        }

        val decoded = runCatching { json.decodeFromString<List<ExamDocsSite>>(saved) }.getOrDefault(emptyList())
        val rawActiveUrl = prefs.getString(KEY_ACTIVE_SITE, null)
        if (!prefs.getBoolean(KEY_SITES_V2_MIGRATED, false)) {
            val migratedCustom = decoded.map { site ->
                if (site.baseUrl == LEGACY_EXAM_DOCS_BASE_URL) site.copy(baseUrl = DEFAULT_EXAM_DOCS_BASE_URL) else site
            }
            val sites = (builtInDocsSites + migratedCustom).distinctBy(ExamDocsSite::baseUrl)
            val migratedActiveUrl = if (rawActiveUrl == LEGACY_EXAM_DOCS_BASE_URL) DEFAULT_EXAM_DOCS_BASE_URL else rawActiveUrl
            val active = sites.firstOrNull { it.baseUrl == migratedActiveUrl } ?: sites.first()
            prefs.edit {
                putString(KEY_SITES, json.encodeToString(sites))
                putString(KEY_ACTIVE_SITE, active.baseUrl)
                putBoolean(KEY_SITES_V2_MIGRATED, true)
            }
            return ExamDocsSiteSettings(sites, active)
        }

        val sites = decoded.distinctBy(ExamDocsSite::baseUrl).ifEmpty { builtInDocsSites }
        val active = sites.firstOrNull { it.baseUrl == rawActiveUrl } ?: sites.first()
        return ExamDocsSiteSettings(sites, active)
    }

    private val _siteSettingsFlow by lazy { MutableStateFlow(loadSiteSettings()) }
    val siteSettingsFlow: StateFlow<ExamDocsSiteSettings> get() = _siteSettingsFlow.asStateFlow()

    private val _uiSettingsFlow by lazy { MutableStateFlow(loadUiSettings()) }
    val uiSettingsFlow: StateFlow<ExamDocsUiSettings> get() = _uiSettingsFlow.asStateFlow()

    fun loadUiSettings(): ExamDocsUiSettings {
        val raw = prefs.getString(KEY_UI_SETTINGS, null) ?: return ExamDocsUiSettings()
        return runCatching { json.decodeFromString<ExamDocsUiSettings>(raw) }
            .getOrDefault(ExamDocsUiSettings())
    }

    fun saveUiSettings(settings: ExamDocsUiSettings) {
        val clamped = settings.copy(fontSizeRatio = settings.fontSizeRatio.coerceIn(0.5f, 2.0f))
        prefs.edit { putString(KEY_UI_SETTINGS, json.encodeToString(clamped)) }
        _uiSettingsFlow.value = clamped
    }

    fun saveSiteSettings(sites: List<ExamDocsSite>, active: ExamDocsSite) {
        prefs.edit {
            putString(KEY_SITES, json.encodeToString(sites))
            putString(KEY_ACTIVE_SITE, active.baseUrl)
            putBoolean(KEY_SITES_V2_MIGRATED, true)
        }
        _siteSettingsFlow.value = ExamDocsSiteSettings(sites, active)
    }

    fun switchSite(site: ExamDocsSite) {
        val current = _siteSettingsFlow.value
        if (site == current.active) return
        saveSiteSettings(current.sites, site)
    }

    fun saveSite(original: ExamDocsSite?, name: String, rawUrl: String): String? {
        val baseUrl = parseBaseUrl(rawUrl) ?: return "请输入有效的 HTTP 或 HTTPS 站点地址"
        val current = _siteSettingsFlow.value
        if (current.sites.any { it != original && it.baseUrl == baseUrl }) return "这个站点已经添加"
        val site = ExamDocsSite(name.trim().ifBlank { baseUrl.toHttpUrl().host }, baseUrl)
        val sites = if (original == null) current.sites + site else current.sites.map { if (it == original) site else it }
        val active = if (original == null || original == current.active) site else current.active
        saveSiteSettings(sites, active)
        return null
    }

    fun removeSite(site: ExamDocsSite) {
        val current = _siteSettingsFlow.value
        if (current.sites.size <= 1) return
        val sites = current.sites - site
        val active = current.active.takeUnless { it == site } ?: sites.first()
        saveSiteSettings(sites, active)
    }

    fun restoreDefaultSites() {
        val current = _siteSettingsFlow.value
        val merged = (current.sites + builtInDocsSites).distinctBy(ExamDocsSite::baseUrl)
        saveSiteSettings(merged, current.active)
    }

    fun getLastPageUrl(site: ExamDocsSite): String? = prefs.getString(lastPageKey(site.baseUrl), null)

    fun saveLastPageUrl(site: ExamDocsSite, pageUrl: String) {
        prefs.edit { putString(lastPageKey(site.baseUrl), pageUrl) }
    }

    private fun lastPageKey(baseUrl: String) = "last_page:$baseUrl"

    fun observeBookmarks(): Flow<List<ExamDocQuickEntry>> =
        cacheDao.observeBookmarks().map { list -> list.map { ExamDocQuickEntry(it.url, it.title, it.breadcrumb) } }

    fun observeRecentReads(): Flow<List<ExamDocQuickEntry>> =
        cacheDao.observeRecentReads().map { list -> list.map { ExamDocQuickEntry(it.url, it.title, it.breadcrumb) } }

    suspend fun toggleBookmark(url: String, title: String, breadcrumb: String) {
        cacheDao.toggleBookmark(DocsBookmark(url, title, breadcrumb, System.currentTimeMillis()))
    }

    suspend fun recordRecentRead(url: String, title: String, breadcrumb: String) {
        cacheDao.recordRecentRead(DocsRecentRead(url, title, breadcrumb, System.currentTimeMillis()))
    }

    internal suspend fun checkVersions(site: ExamDocsSite, force: Boolean = false): DocsVersionCheck =
        withContext(Dispatchers.IO) {
            versionLock.withLock {
                val base = site.baseUrl
                val url = "$base/doc-versions.json"
                val previous = versions.get(base)
                val now = SystemClock.elapsedRealtime()
                if (!force && previous != null && now < previous.retryAfter) return@withLock previous.check
                val snapshot = try {
                    val response = fetchText(url, "application/json", versionClient, previous?.etag)
                    val checkedAt = System.currentTimeMillis()
                    when {
                        response.unchanged -> {
                            if (previous?.check?.manifest == null) throw IOException("服务器未返回文档版本")
                            // Reuse the parsed manifest on HTTP 304; the persisted copy remains available offline.
                            cacheOperation { cacheDao.touchResource(base, "versions", checkedAt) }
                            previous.copy(check = previous.check.copy(checkedAt = checkedAt, online = true), retryAfter = 0)
                        }
                        response.body != null -> {
                            val manifest = parseVersions(response.body)
                            storeResource(site, "versions", Resource(url, response.body, sha256(response.body)))
                            VersionSnapshot(DocsVersionCheck(manifest, checkedAt, online = true), response.etag)
                        }
                        else -> {
                            cacheOperation { cacheDao.deleteResource(base, "versions") }
                            // A site without version metadata continues to use the legacy cache lifetime.
                            VersionSnapshot(DocsVersionCheck(null, online = true), retryAfter = now + 60_000)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    val last = previous?.check ?: cacheOperation {
                        cacheDao.resource(base, "versions")?.let { row ->
                            DocsVersionCheck(parseVersions(row.readBody()), row.fetchedAt)
                        }
                    } ?: DocsVersionCheck(null)
                    VersionSnapshot(last.copy(online = false), previous?.etag, retryAfter = now + 10_000)
                }
                versions.put(base, snapshot)
                snapshot.check
            }
        }

    private fun parseVersions(body: String): DocsVersionManifest {
        val manifest = json.decodeFromString<DocsVersionManifest>(body)
        val hash = Regex("[0-9a-f]{64}")
        require(manifest.version == 1 && hash.matches(manifest.directory) && manifest.pages.isNotEmpty() &&
            manifest.pages.all { (path, value) -> (path == "/docs" || path.startsWith("/docs/")) && hash.matches(value) })
        return manifest
    }

    suspend fun fetchSourceTree(site: ExamDocsSite, refresh: Boolean): ExamDocsDirectory =
        fetchSourceTree(site, checkVersions(site, force = refresh), refresh)

    internal suspend fun fetchSourceTree(
        site: ExamDocsSite,
        versions: DocsVersionCheck,
        refresh: Boolean = false,
    ): ExamDocsDirectory = withContext(Dispatchers.IO) {
        val url = "${site.baseUrl}/doc-sources.json"
        val expected = versions.manifest?.directory
        val parsed = directories.get(site.baseUrl)
        if (!refresh && expected != null && parsed?.first == expected) return@withContext parsed.second
        val source = loadResource(site, "directory", expected, refresh) {
            val body = fetchText(url, "application/json").body ?: throw ResourceMissing("站点缺少 /doc-sources.json")
            url to body
        }
        if (parsed?.first == source.hash) return@withContext parsed.second
        val directory = withContext(Dispatchers.Default) {
            val tree = json.decodeFromString<ExamDocSourceTreeDto>(source.body)
            val modules = tree.modules.mapNotNull(::convertFolder)
            ExamDocsDirectory(
                modules,
                flattenPages(modules).distinctBy { it.page.url },
                tree.androidMarkdownVersion == ANDROID_MARKDOWN_VERSION,
            )
        }
        directories.put(site.baseUrl, source.hash to directory)
        directory
    }

    internal suspend fun fetchDocument(
        site: ExamDocsSite,
        pageUrl: String,
        usesAndroidMarkdown: Boolean,
        versions: DocsVersionCheck,
        refresh: Boolean,
    ): LoadedDocsDocument = withContext(Dispatchers.IO) {
        val legacyUrl = buildMarkdownUrl(site.baseUrl, pageUrl)
        val preferredUrl = buildMarkdownUrl(site.baseUrl, pageUrl, usesAndroidMarkdown)
        val manifest = versions.manifest?.takeIf { usesAndroidMarkdown && it.androidMarkdownVersion == ANDROID_MARKDOWN_VERSION }
        val expected = manifest?.pageHash(pageUrl)
        val unlisted = manifest != null && expected == null
        val source = loadResource(site, preferredUrl, expected, refresh || unlisted, allowFallback = !unlisted) {
            downloadDocument(preferredUrl, legacyUrl, allowLegacy = expected == null)
        }
        val revision = (if (source.url == legacyUrl) "legacy:" else "android:") + source.hash
        val parsed = documents.get(preferredUrl)?.takeIf { it.first == revision }?.second
        val document = parsed ?: withContext(Dispatchers.Default) {
            prepareExamDocsDocument(source.body, source.url, legacy = source.url == legacyUrl)
        }.also { documents.put(preferredUrl, revision to it) }
        val verified = expected == null || versions.online || isFresh(versions.checkedAt)
        LoadedDocsDocument(document, revision, source.currentCache && verified)
    }

    private suspend fun downloadDocument(preferredUrl: String, legacyUrl: String, allowLegacy: Boolean): Pair<String, String> {
        val accept = "text/markdown, text/plain;q=0.9, */*;q=0.5"
        fetchText(preferredUrl, accept).body?.let { return preferredUrl to it }
        if (allowLegacy && preferredUrl != legacyUrl) {
            fetchText(legacyUrl, accept).body?.let { return legacyUrl to it }
        }
        throw ResourceMissing("未找到文档")
    }

    internal suspend fun prefetchDocument(site: ExamDocsSite, pageUrl: String, versions: DocsVersionCheck) =
        withContext(Dispatchers.IO) {
            val network = connectivity ?: return@withContext
            if (!versions.online || network.isActiveNetworkMetered ||
                network.getNetworkCapabilities(network.activeNetwork)
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
            ) return@withContext
            val manifest = versions.manifest?.takeIf { it.androidMarkdownVersion == ANDROID_MARKDOWN_VERSION } ?: return@withContext
            val expected = manifest.pageHash(pageUrl) ?: return@withContext
            val url = buildMarkdownUrl(site.baseUrl, pageUrl, android = true)
            cacheOperation {
                resourceLock(site, url).withLock {
                    if (this@ExamDocsRepository.versions.get(site.baseUrl)?.check?.manifest?.pageHash(pageUrl) != expected ||
                        cacheDao.resourceHash(site.baseUrl, url) == expected
                    ) return@withLock
                    val source = downloadResource(expected) { downloadDocument(url, url, allowLegacy = false) }
                    storeResource(site, url, source, prefetched = true)
                }
            }
            Unit
        }

    internal suspend fun readingPosition(site: ExamDocsSite, path: String, revision: String): DocsReadingPosition? =
        (pendingPositions.get(site.baseUrl to path) ?: cacheOperation { cacheDao.readingPosition(site.baseUrl, path) })
            ?.takeIf { it.revision == revision }

    internal fun saveReadingPosition(position: DocsReadingPosition) {
        if (!uiSettingsFlow.value.rememberReadingPosition) return
        val key = position.site to position.path
        pendingPositions.put(key, position)
        cacheScope.launch {
            positionLock.withLock {
                if (pendingPositions.get(key) === position) cacheOperation { cacheDao.putReadingPosition(position) }
            }
        }
    }

    private fun resourceLock(site: ExamDocsSite, key: String): Mutex {
        val hash = 31 * site.baseUrl.hashCode() + key.hashCode()
        return resourceLocks[(hash and Int.MAX_VALUE) % resourceLocks.size]
    }

    private suspend fun loadResource(
        site: ExamDocsSite,
        key: String,
        expected: String?,
        refresh: Boolean,
        allowFallback: Boolean = true,
        fetch: suspend () -> Pair<String, String>,
    ): Resource = resourceLock(site, key).withLock {
        val row = cacheOperation { cacheDao.resource(site.baseUrl, key) }
        val cached = row?.takeIf { expected == null || it.contentHash == null || it.contentHash == expected }
            ?.let { rowToRead ->
                cacheOperation {
                    val body = rowToRead.readBody()
                    val hash = rowToRead.contentHash ?: sha256(body)
                    Resource(rowToRead.sourceUrl, body, hash, currentCache = expected != null || isFresh(rowToRead.fetchedAt))
                }
            }?.takeIf { expected == null || it.hash == expected }
        if (!refresh && cached?.currentCache == true) {
            if (row.prefetched) {
                cacheOperation { cacheDao.promoteResource(site.baseUrl, key, System.currentTimeMillis()) }
            } else if (expected != null && key != "directory") {
                cacheOperation { cacheDao.touchResource(site.baseUrl, key, System.currentTimeMillis()) }
            }
            return@withLock cached
        }

        try {
            downloadResource(expected, fetch).also { storeResource(site, key, it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (missing: ResourceMissing) {
            cacheOperation { cacheDao.deleteResource(site.baseUrl, key) }
            throw missing
        } catch (error: Exception) {
            if (allowFallback && cached != null) cached else throw error
        }
    }

    private suspend fun downloadResource(expected: String?, fetch: suspend () -> Pair<String, String>): Resource {
        val (url, body) = fetch()
        val hash = sha256(body)
        if (expected != null && hash != expected) throw IOException("站点内容版本正在更新，请重试")
        return Resource(url, body, hash)
    }

    private fun DocsCachedResource.readBody(): String =
        GZIPInputStream(compressed.inputStream()).bufferedReader().use { it.readText() }

    private suspend fun storeResource(site: ExamDocsSite, key: String, source: Resource, prefetched: Boolean = false) {
        cacheOperation {
            val bytes = ByteArrayOutputStream().also { buffer ->
                GZIPOutputStream(buffer).use { it.write(source.body.toByteArray()) }
            }.toByteArray()
            // Keep each Room row comfortably within a CursorWindow on older devices.
            if (bytes.size <= 1024 * 1024) {
                cacheDao.putResource(DocsCachedResource(
                    site.baseUrl, key, source.url, bytes, System.currentTimeMillis(), source.hash, prefetched,
                ))
                if (key != "directory" && key != "versions") cacheDao.pruneResources()
            } else {
                cacheDao.deleteResource(site.baseUrl, key)
            }
        }
    }

    private suspend fun <T> cacheOperation(action: suspend () -> T): T? =
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private suspend fun fetchText(
        url: String,
        accept: String,
        http: OkHttpClient = client,
        etag: String? = null,
    ): TextResponse = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url(url).header("Accept", accept).cacheControl(CacheControl.FORCE_NETWORK)
        etag?.let { request.header("If-None-Match", it) }
        val call = http.newCall(request.build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val text = response.use {
                        when (it.code) {
                            304 -> return@use TextResponse(null, etag, unchanged = true)
                            404, 410 -> return@use TextResponse(null, null, unchanged = false)
                        }
                        if (!it.isSuccessful) throw IOException("HTTP ${it.code} ${it.message}".trim())
                        if (it.body.contentType()?.subtype?.contains("html") == true) throw IOException("服务器返回了网页")
                        val source = it.body.source()
                        if (source.request(MAX_RESPONSE_BYTES + 1)) throw IOException("文档超过大小限制")
                        TextResponse(it.body.string(), it.header("ETag"), unchanged = false)
                    }
                    continuation.resume(text)
                } catch (error: IOException) {
                    continuation.resumeWithException(error)
                }
            }
        })
    }

    private fun convertFolder(raw: ExamDocRawNodeDto): ExamDocNode.Folder? {
        if (raw.kind != "folder") return null
        val children = raw.children.mapNotNull { convertNode(it) }
        return ExamDocNode.Folder(
            name = raw.name.ifBlank { "未命名目录" },
            children = children,
            questions = raw.questions,
        )
    }

    private fun convertNode(raw: ExamDocRawNodeDto): ExamDocNode? {
        return when (raw.kind) {
            "folder" -> convertFolder(raw)
            "page" -> {
                val url = raw.url?.takeIf { it.startsWith("/docs/") || it == "/docs" } ?: return null
                ExamDocNode.Page(
                    name = raw.name.ifBlank { url.substringAfterLast('/') },
                    url = normalizeDocPath(url),
                    questions = raw.questions,
                )
            }
            else -> null
        }
    }

    companion object {
        fun parseBaseUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null
            val hasScheme = trimmed.contains("://")
            val url = (if (hasScheme) trimmed else "https://$trimmed").toHttpUrlOrNull() ?: return null
            if (url.encodedUsername.isNotEmpty() || url.encodedPassword.isNotEmpty() ||
                url.query != null || url.fragment != null
            ) return null
            return url.toString().trimEnd('/')
        }

        fun normalizeDocPath(raw: String): String {
            val bare = raw.trim().substringBefore('#').substringBefore('?').trim('/')
            val path = "/" + bare.ifEmpty { "docs" }
            return ("https://docs.invalid$path").toHttpUrl().encodedPath
                .let { if (it.startsWith("/android/docs")) it.removePrefix("/android") else it }
                .removeSuffix(".md")
        }

        fun buildMarkdownUrl(baseUrl: String, pageUrl: String, android: Boolean = false): String {
            val base = requireNotNull(parseBaseUrl(baseUrl))
            val prefix = if (android) "/android" else ""
            return "$base$prefix${normalizeDocPath(pageUrl)}.md"
        }

        fun flattenPages(modules: List<ExamDocNode.Folder>): List<ExamDocFlatEntry> {
            val entries = mutableListOf<ExamDocFlatEntry>()
            fun walk(
                nodes: List<ExamDocNode>,
                moduleIndex: Int,
                moduleName: String,
                path: List<String>,
            ) {
                for (node in nodes) {
                    when (node) {
                        is ExamDocNode.Page -> {
                            entries.add(
                                ExamDocFlatEntry(
                                    page = node,
                                    moduleIndex = moduleIndex,
                                    moduleName = moduleName,
                                    breadcrumb = path,
                                )
                            )
                        }
                        is ExamDocNode.Folder -> {
                            walk(
                                nodes = node.children,
                                moduleIndex = moduleIndex,
                                moduleName = moduleName,
                                path = path + node.name,
                            )
                        }
                    }
                }
            }

            modules.forEachIndexed { index, module ->
                walk(
                    nodes = module.children,
                    moduleIndex = index,
                    moduleName = module.name,
                    path = listOf(module.name),
                )
            }
            return entries
        }
    }
}
