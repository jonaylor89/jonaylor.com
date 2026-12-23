package com.theglobe.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_items WHERE serviceType = :serviceType ORDER BY sortTitle ASC")
    fun observeByServiceType(serviceType: String): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library_items WHERE instanceId = :instanceId ORDER BY sortTitle ASC")
    fun observeByInstance(instanceId: String): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library_items WHERE compositeId = :compositeId LIMIT 1")
    fun observeById(compositeId: String): Flow<LibraryItemEntity?>

    @Query("SELECT compositeId FROM library_items WHERE instanceId = :instanceId")
    suspend fun getIdsForInstance(instanceId: String): List<String>

    @Query("SELECT * FROM library_items WHERE instanceId = :instanceId")
    suspend fun getItemsForInstance(instanceId: String): List<LibraryItemEntity>

    @Query("SELECT * FROM library_items WHERE title LIKE '%' || :query || '%' ORDER BY sortTitle ASC LIMIT 100")
    suspend fun searchLocal(query: String): List<LibraryItemEntity>

    @Upsert
    suspend fun upsertAll(items: List<LibraryItemEntity>)

    @Upsert
    suspend fun upsert(item: LibraryItemEntity)

    @Query("DELETE FROM library_items WHERE compositeId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM library_items WHERE instanceId = :instanceId")
    suspend fun deleteForInstance(instanceId: String)

    @Transaction
    suspend fun syncInstanceDiff(instanceId: String, incoming: List<LibraryItemEntity>): DiffStats {
        val existingById = getItemsForInstance(instanceId).associateBy { it.compositeId }
        val incomingIds = HashSet<String>(incoming.size)
        val toUpsert = ArrayList<LibraryItemEntity>(incoming.size)

        for (item in incoming) {
            incomingIds.add(item.compositeId)
            if (existingById[item.compositeId] != item) {
                toUpsert.add(item)
            }
        }
        val toDelete = existingById.keys.filter { it !in incomingIds }
        if (toDelete.isNotEmpty()) {
            toDelete.chunked(500).forEach { deleteByIds(it) }
        }
        if (toUpsert.isNotEmpty()) {
            toUpsert.chunked(500).forEach { upsertAll(it) }
        }
        return DiffStats(upserted = toUpsert.size, deleted = toDelete.size, unchanged = incoming.size - toUpsert.size)
    }
}

data class DiffStats(
    val upserted: Int,
    val deleted: Int,
    val unchanged: Int,
)

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items ORDER BY status ASC, title ASC")
    fun observeAll(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items ORDER BY status ASC, title ASC")
    suspend fun getAllSnapshot(): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items WHERE instanceId = :instanceId")
    suspend fun getForInstance(instanceId: String): List<QueueItemEntity>

    @Upsert
    suspend fun upsertAll(items: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM queue_items")
    suspend fun clearAll()

    @Transaction
    suspend fun syncAllDiff(incoming: List<QueueItemEntity>) {
        val existingById = getAllSnapshot().associateBy { it.id }
        val incomingIds = incoming.mapTo(HashSet()) { it.id }
        val toUpsert = incoming.filter { existingById[it.id] != it }
        val toDelete = existingById.keys.filter { it !in incomingIds }
        if (toDelete.isNotEmpty()) deleteByIds(toDelete)
        if (toUpsert.isNotEmpty()) upsertAll(toUpsert)
    }
}

@Dao
interface DashboardDao {
    @Query("SELECT * FROM health_issues")
    fun observeHealthIssues(): Flow<List<HealthIssueEntity>>

    @Upsert
    suspend fun upsertHealthIssues(items: List<HealthIssueEntity>)

    @Query("DELETE FROM health_issues")
    suspend fun clearHealthIssues()

    @Transaction
    suspend fun replaceHealthIssues(items: List<HealthIssueEntity>) {
        clearHealthIssues()
        if (items.isNotEmpty()) upsertHealthIssues(items)
    }

    @Query("SELECT * FROM disk_space ORDER BY path ASC")
    fun observeDiskSpace(): Flow<List<DiskSpaceEntity>>

    @Upsert
    suspend fun upsertDiskSpace(items: List<DiskSpaceEntity>)

    @Query("DELETE FROM disk_space")
    suspend fun clearDiskSpace()

    @Transaction
    suspend fun replaceDiskSpace(items: List<DiskSpaceEntity>) {
        clearDiskSpace()
        if (items.isNotEmpty()) upsertDiskSpace(items)
    }

    @Query("SELECT * FROM history_events ORDER BY dateIso DESC LIMIT 50")
    fun observeRecentHistory(): Flow<List<HistoryEventEntity>>

    @Upsert
    suspend fun upsertHistory(items: List<HistoryEventEntity>)

    @Query("SELECT * FROM media_sessions")
    fun observeMediaSessions(): Flow<List<MediaSessionEntity>>

    @Query("SELECT * FROM media_sessions")
    suspend fun getMediaSessionsSnapshot(): List<MediaSessionEntity>

    @Upsert
    suspend fun upsertMediaSessions(items: List<MediaSessionEntity>)

    @Query("DELETE FROM media_sessions")
    suspend fun clearMediaSessions()

    @Transaction
    suspend fun replaceMediaSessions(items: List<MediaSessionEntity>) {
        clearMediaSessions()
        if (items.isNotEmpty()) upsertMediaSessions(items)
    }

    @Query("SELECT * FROM sync_metadata WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getSyncMetadata(cacheKey: String): SyncMetadataEntity?

    @Upsert
    suspend fun upsertSyncMetadata(metadata: SyncMetadataEntity)
}

@Database(
    entities = [
        LibraryItemEntity::class,
        QueueItemEntity::class,
        HealthIssueEntity::class,
        DiskSpaceEntity::class,
        HistoryEventEntity::class,
        MediaSessionEntity::class,
        SyncMetadataEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class GlobeDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun queueDao(): QueueDao
    abstract fun dashboardDao(): DashboardDao

    companion object {
        fun create(context: Context): GlobeDatabase =
            Room.databaseBuilder(context, GlobeDatabase::class.java, "theglobe.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()

        fun createInMemory(context: Context): GlobeDatabase =
            Room.inMemoryDatabaseBuilder(context, GlobeDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}

val databaseModule = module {
    single { GlobeDatabase.create(androidContext()) }
    single { get<GlobeDatabase>().libraryDao() }
    single { get<GlobeDatabase>().queueDao() }
    single { get<GlobeDatabase>().dashboardDao() }
}
