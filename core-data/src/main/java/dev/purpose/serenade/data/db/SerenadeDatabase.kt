package dev.purpose.serenade.data.db

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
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
    ],
    version = 1,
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

    companion object {
        @Volatile
        private var instance: SerenadeDatabase? = null

        fun getInstance(context: Context): SerenadeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder<SerenadeDatabase>(
                    context = context.applicationContext,
                    name = context.applicationContext.getDatabasePath("serenade.db").absolutePath,
                )
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
