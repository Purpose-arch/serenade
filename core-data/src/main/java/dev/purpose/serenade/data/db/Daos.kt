package dev.purpose.serenade.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntryEntity): Long

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<HistoryEntryEntity>>

    @Query(
        """
        SELECT history.* FROM history
        JOIN history_fts ON history.id = history_fts.rowid
        WHERE history_fts MATCH :query
        ORDER BY history.visitedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun searchFts(query: String, limit: Int = 12): List<HistoryEntryEntity>

    @Query("SELECT * FROM history WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): HistoryEntryEntity?

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface BookmarkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity): Long

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT :limit")
    suspend fun search(query: String, limit: Int = 8): List<BookmarkEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    suspend fun isBookmarked(url: String): Boolean

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)
}

@Dao
interface ClosedTabDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tab: ClosedTabEntity): Long

    @Query("SELECT * FROM closed_tabs ORDER BY closedAt DESC LIMIT :limit")
    fun observeAll(limit: Int = 100): Flow<List<ClosedTabEntity>>

    @Query("DELETE FROM closed_tabs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM closed_tabs")
    suspend fun clearAll()
}

@Dao
interface SitePreferenceDao {
    @Query("SELECT * FROM site_preferences WHERE host = :host LIMIT 1")
    suspend fun get(host: String): SitePreferenceEntity?

    @Query("SELECT * FROM site_preferences")
    fun observeAll(): Flow<List<SitePreferenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: SitePreferenceEntity)
}

@Dao
interface UserscriptDao {
    @Query("SELECT * FROM userscripts ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<UserscriptEntity>>

    @Query("SELECT * FROM userscripts WHERE enabled = 1")
    suspend fun getEnabled(): List<UserscriptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(script: UserscriptEntity): Long

    @Query("UPDATE userscripts SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM userscripts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT value FROM userscript_values WHERE scriptId = :scriptId AND key = :key LIMIT 1")
    suspend fun getValue(scriptId: Long, key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setValue(entry: UserscriptValueEntity)
}

@Dao
interface FilterListDao {
    @Query("SELECT * FROM filter_lists ORDER BY isCustom ASC, id ASC")
    fun observeAll(): Flow<List<FilterListEntity>>

    @Query("SELECT * FROM filter_lists WHERE enabled = 1")
    suspend fun getEnabled(): List<FilterListEntity>

    @Query("SELECT COUNT(*) FROM filter_lists")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(list: FilterListEntity): Long

    @Query("UPDATE filter_lists SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE filter_lists SET lastUpdatedAt = :updatedAt, ruleCount = :ruleCount WHERE id = :id")
    suspend fun updateMetadata(id: Long, updatedAt: Long, ruleCount: Int)

    @Query("DELETE FROM filter_lists WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomById(id: Long)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DownloadEntity): Long

    @Query("UPDATE downloads SET downloadedBytes = :downloaded, totalBytes = :total, status = :status, localUri = :localUri WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        status: String,
        localUri: String?,
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface OpenTabDao {
    @Query("SELECT * FROM open_tabs ORDER BY sortOrder ASC")
    suspend fun getAll(): List<OpenTabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tabs: List<OpenTabEntity>)

    @Query("DELETE FROM open_tabs")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(tabs: List<OpenTabEntity>) {
        clearAll()
        if (tabs.isNotEmpty()) insertAll(tabs)
    }
}

@Dao
interface UserElementRuleDao {
    @Query("SELECT * FROM user_element_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<UserElementRuleEntity>>

    @Query("SELECT * FROM user_element_rules")
    suspend fun getAll(): List<UserElementRuleEntity>

    @Query("SELECT * FROM user_element_rules WHERE host = :host ORDER BY createdAt ASC")
    suspend fun getForHost(host: String): List<UserElementRuleEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rule: UserElementRuleEntity): Long

    @Query("DELETE FROM user_element_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM user_element_rules WHERE host = :host")
    suspend fun clearHost(host: String)
}
