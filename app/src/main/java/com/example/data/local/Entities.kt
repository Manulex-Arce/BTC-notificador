package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "price_alerts")
data class PriceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val direction: String, // "UP" or "DOWN"
    val targetPrice: String, // Stored as exact BigDecimal string
    val marketSource: String, // "BINANCE" or "COINBASE"
    val quoteCurrency: String, // "USDT" or "USD"
    val isRepeating: Boolean = false,
    val cooldownSeconds: Int = 300,
    val pushEnabled: Boolean = true,
    val status: String = "ACTIVE", // "ACTIVE", "PAUSED", "TRIGGERED"
    val isArmed: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastTriggeredAtMillis: Long? = null
)

@Entity(tableName = "alert_history")
data class AlertHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alertId: Long,
    val label: String,
    val direction: String,
    val targetPrice: String,
    val triggeredPrice: String,
    val marketPair: String,
    val quoteCurrency: String,
    val triggeredAtMillis: Long = System.currentTimeMillis(),
    val detectedAfterReconnect: Boolean = false
)

@Entity(tableName = "cached_tickers")
data class CachedTickerEntity(
    @PrimaryKey val marketSource: String,
    val activeEndpointLabel: String,
    val price: String,
    val changePercent24h: Double,
    val changeAmount24h: String,
    val high24h: String,
    val low24h: String,
    val open24h: String,
    val volumeBtc24h: Double,
    val updatedAtMillis: Long
)
