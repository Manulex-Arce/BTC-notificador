package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PriceAlertEntity::class,
        AlertHistoryEntity::class,
        CachedTickerEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BtcRadarDatabase : RoomDatabase() {
    abstract fun priceAlertDao(): PriceAlertDao
    abstract fun alertHistoryDao(): AlertHistoryDao
    abstract fun cachedTickerDao(): CachedTickerDao

    companion object {
        @Volatile
        private var instance: BtcRadarDatabase? = null

        fun getInstance(context: Context): BtcRadarDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BtcRadarDatabase::class.java,
                    "btc_radar.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
