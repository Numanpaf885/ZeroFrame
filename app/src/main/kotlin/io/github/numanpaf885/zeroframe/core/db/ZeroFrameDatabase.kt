package io.github.numanpaf885.zeroframe.core.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/** Cached perceptual hash, valid only while the file's size and modification date are unchanged. */
@Entity(tableName = "phash", primaryKeys = ["item", "size", "dateModified"])
data class HashEntry(val item: String, val size: Long, val dateModified: Long, val hash: Long)

@Dao
interface HashDao {
    @Query("SELECT hash FROM phash WHERE item = :item AND size = :size AND dateModified = :dateModified LIMIT 1")
    suspend fun get(item: String, size: Long, dateModified: Long): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: HashEntry)

    @Query("DELETE FROM phash WHERE item = :item")
    suspend fun forget(item: String)
}

/** A scanner finding the user chose to ignore. */
@Entity(tableName = "ignored")
data class IgnoredFinding(@androidx.room.PrimaryKey val key: String)

@Dao
interface IgnoredDao {
    @Query("SELECT `key` FROM ignored")
    suspend fun all(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(items: List<IgnoredFinding>)
}

@Database(entities = [HashEntry::class, IgnoredFinding::class], version = 2, exportSchema = false)
abstract class ZeroFrameDatabase : RoomDatabase() {
    abstract fun hashDao(): HashDao
    abstract fun ignoredDao(): IgnoredDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): ZeroFrameDatabase =
        // noBackupFilesDir: never part of any backup.
        Room.databaseBuilder(context, ZeroFrameDatabase::class.java, File(context.noBackupFilesDir, "zeroframe.db").path)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun hashDao(db: ZeroFrameDatabase): HashDao = db.hashDao()

    @Provides
    fun ignoredDao(db: ZeroFrameDatabase): IgnoredDao = db.ignoredDao()
}
