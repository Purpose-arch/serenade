package dev.purpose.serenade.data.repository

import android.content.Context
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.db.ClosedTabEntity
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.data.db.FilterListEntity
import dev.purpose.serenade.data.db.HistoryEntryEntity
import dev.purpose.serenade.data.db.SerenadeDatabase
import dev.purpose.serenade.data.db.OpenTabEntity
import dev.purpose.serenade.data.db.SitePreferenceEntity
import dev.purpose.serenade.data.db.UserElementRuleEntity
import dev.purpose.serenade.data.db.UserscriptEntity
import dev.purpose.serenade.data.db.UserscriptValueEntity
import dev.purpose.serenade.data.prefs.BrowserPreferences
import dev.purpose.serenade.data.prefs.BrowserSettings
import dev.purpose.serenade.data.search.SearchResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class OmniboxSuggestion(
    val url: String,
    val title: String,
    val isBookmark: Boolean,
)

class BrowserRepository(context: Context) {
    private val db = SerenadeDatabase.getInstance(context)
    val prefs = BrowserPreferences(context)

    val settings: Flow<BrowserSettings> = prefs.settings
    val history: Flow<List<HistoryEntryEntity>> = db.historyDao().observeRecent()
    val bookmarks: Flow<List<BookmarkEntity>> = db.bookmarkDao().observeAll()
    val closedTabs: Flow<List<ClosedTabEntity>> = db.closedTabDao().observeAll()
    val sitePreferences: Flow<List<SitePreferenceEntity>> = db.sitePreferenceDao().observeAll()
    val userscripts: Flow<List<UserscriptEntity>> = db.userscriptDao().observeAll()
    val filterLists: Flow<List<FilterListEntity>> = db.filterListDao().observeAll()
    val downloads: Flow<List<DownloadEntity>> = db.downloadDao().observeAll()
    val userElementRules: Flow<List<UserElementRuleEntity>> = db.userElementRuleDao().observeAll()

    suspend fun ensureDefaultFilterLists() = filterInitMutex.withLock {
        if (db.filterListDao().count() > 0) return@withLock
        val defaults = listOf(
            FilterListEntity(
                name = "easylist",
                url = "https://" + "easylist.to/easylist/easylist.txt",
                isCustom = false,
                enabled = true,
            ),
            FilterListEntity(
                name = "easyprivacy",
                url = "https://" + "easylist.to/easylist/easyprivacy.txt",
                isCustom = false,
                enabled = true,
            ),
            FilterListEntity(
                name = "adguard russian / ru adlist",
                url = "https://" + "easylist-downloads.adblockplus.org/ruadlist.txt",
                isCustom = false,
                enabled = true,
            ),
            FilterListEntity(
                name = "ublock origin filters",
                url = "https://" + "raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
                isCustom = false,
                enabled = true,
            ),
            FilterListEntity(
                name = "cookie banners / annoyances",
                url = "https://" + "secure.fanboy.co.nz/fanboy-cookiemonster.txt",
                isCustom = false,
                enabled = true,
            ),
        )
        defaults.forEach { db.filterListDao().upsert(it) }
    }

    suspend fun recordVisit(url: String, title: String) {
        if (url.isBlank() || (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true))) {
            return
        }
        val host = SearchResolver.extractDisplayDomain(url)
        val existing = db.historyDao().findByUrl(url)
        db.historyDao().insert(
            HistoryEntryEntity(
                id = existing?.id ?: 0,
                url = url,
                title = title.ifBlank { host },
                host = host,
                visitedAt = System.currentTimeMillis(),
                visitCount = (existing?.visitCount ?: 0) + 1,
            ),
        )
    }

    suspend fun searchSuggestions(query: String): List<OmniboxSuggestion> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val ftsTokens = q.split(WHITESPACE_REGEX)
            .map { it.replace(FTS_STRIP_REGEX, "") }
            .filter { it.isNotEmpty() }
        val bookmarkHits = db.bookmarkDao().search(q, 5).map {
            OmniboxSuggestion(url = it.url, title = it.title, isBookmark = true)
        }
        val historyHits = if (ftsTokens.isNotEmpty()) {
            val ftsQuery = ftsTokens.joinToString(" ") { "\"$it\"*" }
            runCatching { db.historyDao().searchFts(ftsQuery, 8) }
                .getOrDefault(emptyList())
                .map { OmniboxSuggestion(url = it.url, title = it.title, isBookmark = false) }
        } else {
            emptyList()
        }
        return (bookmarkHits + historyHits).distinctBy { it.url }.take(10)
    }

    suspend fun clearHistory() = db.historyDao().clearAll()

    suspend fun toggleBookmark(url: String, title: String): Boolean {
        if (url.isBlank() || url.startsWith("serenade://", ignoreCase = true)) return false
        return if (db.bookmarkDao().isBookmarked(url)) {
            db.bookmarkDao().deleteByUrl(url)
            false
        } else {
            val host = SearchResolver.extractDisplayDomain(url)
            db.bookmarkDao().upsert(
                BookmarkEntity(
                    url = url,
                    title = title.ifBlank { host },
                    host = host,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            true
        }
    }

    suspend fun removeBookmark(url: String) {
        if (url.isBlank()) return
        db.bookmarkDao().deleteByUrl(url)
    }

    suspend fun isBookmarked(url: String): Boolean =
        if (url.isBlank() || url.startsWith("serenade://", ignoreCase = true)) false else db.bookmarkDao().isBookmarked(url)

    suspend fun archiveClosedTab(url: String, title: String): Long {
        if (url.isBlank() || (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true))) {
            return 0L
        }
        return db.closedTabDao().insert(
            ClosedTabEntity(
                url = url,
                title = title.ifBlank { SearchResolver.extractDisplayDomain(url) },
                host = SearchResolver.extractDisplayDomain(url),
                closedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeClosedTab(id: Long) = db.closedTabDao().deleteById(id)

    suspend fun clearClosedTabs() = db.closedTabDao().clearAll()

    suspend fun getSitePreference(host: String): SitePreferenceEntity? =
        db.sitePreferenceDao().get(host.lowercase())

    suspend fun upsertSitePreference(pref: SitePreferenceEntity) =
        db.sitePreferenceDao().upsert(pref.copy(host = pref.host.lowercase()))

    suspend fun getEnabledUserscripts(): List<UserscriptEntity> = db.userscriptDao().getEnabled()

    suspend fun saveUserscript(name: String, matchPatterns: String, source: String): Long =
        db.userscriptDao().upsert(
            UserscriptEntity(
                name = name.lowercase(),
                matchPatterns = matchPatterns,
                source = source,
                enabled = true,
                updatedAt = System.currentTimeMillis(),
            ),
        )

    suspend fun setUserscriptEnabled(id: Long, enabled: Boolean) =
        db.userscriptDao().setEnabled(id, enabled)

    suspend fun deleteUserscript(id: Long) = db.userscriptDao().deleteById(id)

    suspend fun getScriptValue(scriptId: Long, key: String): String? =
        db.userscriptDao().getValue(scriptId, key)

    suspend fun setScriptValue(scriptId: Long, key: String, value: String) =
        db.userscriptDao().setValue(UserscriptValueEntity(scriptId, key, value))

    suspend fun getEnabledFilterLists(): List<FilterListEntity> = db.filterListDao().getEnabled()

    suspend fun addCustomFilterList(name: String, url: String) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return
        }
        db.filterListDao().upsert(
            FilterListEntity(
                name = name.ifBlank { trimmed.substringAfterLast('/') }.lowercase(),
                url = trimmed,
                isCustom = true,
                enabled = true,
            ),
        )
    }

    suspend fun setFilterListEnabled(id: Long, enabled: Boolean) =
        db.filterListDao().setEnabled(id, enabled)

    suspend fun updateFilterListMeta(id: Long, ruleCount: Int) =
        db.filterListDao().updateMetadata(id, System.currentTimeMillis(), ruleCount)

    suspend fun deleteCustomFilterList(id: Long) = db.filterListDao().deleteCustomById(id)

    suspend fun recordDownload(url: String, fileName: String, mimeType: String): Long =
        db.downloadDao().insert(
            DownloadEntity(
                url = url,
                fileName = fileName,
                mimeType = mimeType,
                status = "queued",
                createdAt = System.currentTimeMillis(),
            ),
        )

    suspend fun updateDownload(
        id: Long,
        downloaded: Long,
        total: Long,
        status: String,
        localUri: String? = null,
    ) = db.downloadDao().updateProgress(id, downloaded, total, status, localUri)

    suspend fun deleteDownload(id: Long) = db.downloadDao().deleteById(id)

    suspend fun getOpenTabs(): List<OpenTabEntity> = db.openTabDao().getAll()

    suspend fun saveOpenTabs(tabs: List<OpenTabEntity>) {
        db.openTabDao().clearAll()
        if (tabs.isNotEmpty()) db.openTabDao().insertAll(tabs)
    }

    suspend fun getAllElementRules(): List<UserElementRuleEntity> =
        db.userElementRuleDao().getAll()

    suspend fun getElementRulesForHost(host: String): List<UserElementRuleEntity> =
        if (host.isBlank()) emptyList() else db.userElementRuleDao().getForHost(host.lowercase())

    suspend fun addElementRule(host: String, selector: String) {
        val cleanHost = host.trim().lowercase()
        val cleanSel = selector.trim()
        if (cleanHost.isEmpty() || cleanSel.isEmpty()) return
        db.userElementRuleDao().insert(
            UserElementRuleEntity(
                host = cleanHost,
                selector = cleanSel,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteElementRule(id: Long) = db.userElementRuleDao().deleteById(id)

    suspend fun clearElementRulesForHost(host: String): Int {
        val cleanHost = host.trim().lowercase()
        if (cleanHost.isEmpty()) return 0
        val count = db.userElementRuleDao().getForHost(cleanHost).size
        db.userElementRuleDao().clearHost(cleanHost)
        return count
    }

    companion object {
        private val filterInitMutex = Mutex()
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val FTS_STRIP_REGEX = Regex("[^\\p{L}\\p{N}_.-]")
    }
}
