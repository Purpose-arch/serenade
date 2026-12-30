package dev.purpose.serenade.data.db

import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Local browsing history stored indefinitely until cleared by the user.
 */
@Entity(
    tableName = "history",
    indices = [Index(value = ["url"]), Index(value = ["visitedAt"])],
)
data class HistoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val host: String,
    val visitedAt: Long,
    val visitCount: Int = 1,
)

/**
 * Room 3.0 @Fts5 index for fast local history autocomplete (only queried when
 * `suggestionsEnabled == true`, which is OFF by default).
 */
@Fts5(contentEntity = HistoryEntryEntity::class)
@Entity(tableName = "history_fts")
data class HistoryFtsEntity(
    val url: String,
    val title: String,
    val host: String,
)

/**
 * Strictly flat bookmarks list — NO folders allowed by specification.
 */
@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["url"], unique = true)],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val host: String,
    val createdAt: Long,
)

/**
 * Closed tabs archive — accessible exclusively inside `DepthStackTabSwitcher`.
 */
@Entity(
    tableName = "closed_tabs",
    indices = [Index(value = ["closedAt"])],
)
data class ClosedTabEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val host: String,
    val closedAt: Long,
)

@Entity(tableName = "site_preferences")
data class SitePreferenceEntity(
    @PrimaryKey val host: String,
    val darkModeOverride: Boolean? = null,
    val thirdPartyCookiesAllowed: Boolean = false,
    val desktopMode: Boolean = false,
    val adblockDisabled: Boolean = false,
)

@Entity(tableName = "userscripts")
data class UserscriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val matchPatterns: String,
    val source: String,
    val enabled: Boolean = true,
    val version: String = "1.0",
    val updatedAt: Long,
)

@Entity(
    tableName = "userscript_values",
    primaryKeys = ["scriptId", "key"],
)
data class UserscriptValueEntity(
    val scriptId: Long,
    val key: String,
    val value: String,
)

@Entity(
    tableName = "filter_lists",
    indices = [Index(value = ["url"], unique = true)],
)
data class FilterListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    val isCustom: Boolean = false,
    val enabled: Boolean = true,
    val lastUpdatedAt: Long = 0L,
    val ruleCount: Int = 0,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: String,
    val localUri: String? = null,
    val createdAt: Long,
)

/**
 * Persisted open non-private tabs restored across restarts and app updates.
 */
@Entity(tableName = "open_tabs")
data class OpenTabEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val isDesktopMode: Boolean = false,
    val isActive: Boolean = false,
    val sortOrder: Int = 0,
    val lastActiveAtMs: Long = 0L,
)

/**
 * User-picked CSS element hiding rules (uBlock-style element picker), scoped per host.
 */
@Entity(
    tableName = "user_element_rules",
    indices = [Index(value = ["host", "selector"], unique = true), Index(value = ["host"])],
)
data class UserElementRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val host: String,
    val selector: String,
    val createdAt: Long,
)
