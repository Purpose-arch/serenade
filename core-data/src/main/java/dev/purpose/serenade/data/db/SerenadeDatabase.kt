package dev.purpose.serenade.data.db

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [
        HistoryEntryEntity::class,
        HistoryFtsEntity::class,
        BookmarkEntity::class,
        ClosedTabEntity::class,
        SitePreferenceEntity::class,
        UserscriptEntity::class,
        UserscriptValueEntity::class,
        FilterListEntity::class,
        DownloadEntity::class,
        OpenTabEntity::class,
        UserElementRuleEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class SerenadeDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun closedTabDao(): ClosedTabDao
    abstract fun sitePreferenceDao(): SitePreferenceDao
    abstract fun userscriptDao(): UserscriptDao
    abstract fun filterListDao(): FilterListDao
    abstract fun downloadDao(): DownloadDao
    abstract fun openTabDao(): OpenTabDao
    abstract fun userElementRuleDao(): UserElementRuleDao

    companion object {
        @Volatile
        private var instance: SerenadeDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `open_tabs` (
                        `id` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `isDesktopMode` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `lastActiveAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_element_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `host` TEXT NOT NULL,
                        `selector` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_user_element_rules_host_selector` ON `user_element_rules` (`host`, `selector`)",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_user_element_rules_host` ON `user_element_rules` (`host`)",
                )
            }
        }

        fun getInstance(context: Context): SerenadeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder<SerenadeDatabase>(
                    context = context.applicationContext,
                    name = context.applicationContext.getDatabasePath("serenade.db").absolutePath,
                )
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
