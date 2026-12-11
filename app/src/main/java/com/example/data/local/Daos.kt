package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PriceAlertDao {
    @Query("SELECT * FROM price_alerts ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<PriceAlertEntity>>

    @Query("SELECT * FROM price_alerts")
    suspend fun getAllSnapshot(): List<PriceAlertEntity>

    @Query("SELECT COUNT(*) FROM price_alerts WHERE status = 'ACTIVE'")
    fun observeActiveCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alert: PriceAlertEntity): Long

    @Update
    suspend fun update(alert: PriceAlertEntity)

    @Update
    suspend fun updateAll(alerts: List<PriceAlertEntity>)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE price_alerts SET status = :status, isArmed = :isArmed WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, isArmed: Boolean)

    @Query("UPDATE price_alerts SET status = 'PAUSED' WHERE status = 'ACTIVE'")
    suspend fun pauseAllActive()

    @Query("UPDATE price_alerts SET status = 'ACTIVE', isArmed = 1 WHERE status = 'PAUSED'")
    suspend fun resumeAllPaused()
}

@Dao
interface AlertHistoryDao {
    @Query("SELECT * FROM alert_history ORDER BY triggeredAtMillis DESC")
    fun observeAll(): Flow<List<AlertHistoryEntity>>

    @Query("SELECT COUNT(*) FROM alert_history")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AlertHistoryEntity): Long

    @Query("DELETE FROM alert_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM alert_history")
    suspend fun clearAll()
}

@Dao
interface CachedTickerDao {
    @Query("SELECT * FROM cached_tickers WHERE marketSource = :source LIMIT 1")
    suspend fun getBySource(source: String): CachedTickerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ticker: CachedTickerEntity)
}
