package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "offline_actions",
    indices = [Index(value = ["dedupeKey"], unique = true)]
)
data class OfflineActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "location" | "task_status"
    val dedupeKey: String,
    val targetId: String? = null,
    val status: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Double? = null,
    val notes: String? = null,
    val attempts: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface OfflineActionDao {
    @Query("SELECT * FROM offline_actions ORDER BY createdAtMs ASC")
    suspend fun getPendingActions(): List<OfflineActionEntity>

    @Query("SELECT COUNT(*) FROM offline_actions")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAction(action: OfflineActionEntity)

    @Query("UPDATE offline_actions SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementAttempts(id: Long)

    @Query("DELETE FROM offline_actions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM offline_actions")
    suspend fun clearAll()
}

@Database(entities = [OfflineActionEntity::class], version = 1, exportSchema = false)
abstract class NammaNagaraDatabase : RoomDatabase() {
    abstract fun offlineActionDao(): OfflineActionDao

    companion object {
        @Volatile
        private var instance: NammaNagaraDatabase? = null

        fun getInstance(context: Context): NammaNagaraDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NammaNagaraDatabase::class.java,
                    "namma_nagara_offline_queue.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
