package com.example.data.repository

import com.example.data.local.AlertHistoryDao
import com.example.data.local.AlertHistoryEntity
import com.example.data.local.PriceAlertDao
import com.example.data.local.PriceAlertEntity
import com.example.domain.AlertStatus
import com.example.domain.MarketSource
import com.example.domain.TriggeredAlertEvent
import kotlinx.coroutines.flow.Flow

class AlertRepository(
    private val alertDao: PriceAlertDao,
    private val historyDao: AlertHistoryDao
) {
    val alerts: Flow<List<PriceAlertEntity>> = alertDao.observeAll()
    val activeCount: Flow<Int> = alertDao.observeActiveCount()
    val history: Flow<List<AlertHistoryEntity>> = historyDao.observeAll()
    val historyCount: Flow<Int> = historyDao.observeCount()

    suspend fun getAllSnapshot(): List<PriceAlertEntity> = alertDao.getAllSnapshot()

    suspend fun upsertAlert(alert: PriceAlertEntity): Long = alertDao.insert(alert)

    suspend fun updateAlert(alert: PriceAlertEntity) = alertDao.update(alert)

    suspend fun updateAlerts(alerts: List<PriceAlertEntity>) {
        if (alerts.isNotEmpty()) alertDao.updateAll(alerts)
    }

    suspend fun deleteAlert(id: Long) = alertDao.deleteById(id)

    suspend fun setAlertActive(id: Long, active: Boolean, isArmed: Boolean = true) {
        val status = if (active) AlertStatus.ACTIVE.id else AlertStatus.PAUSED.id
        alertDao.updateStatus(id, status, isArmed)
    }

    suspend fun pauseAlert(id: Long) {
        alertDao.updateStatus(id, AlertStatus.PAUSED.id, false)
    }

    suspend fun pauseAllActive() = alertDao.pauseAllActive()

    suspend fun resumeAllPaused() = alertDao.resumeAllPaused()

    suspend fun recordTriggeredEvent(event: TriggeredAlertEvent) {
        if (event.isSimulation) return
        val alert = event.alert
        historyDao.insert(
            AlertHistoryEntity(
                alertId = alert.id,
                label = alert.label,
                direction = alert.direction,
                targetPrice = alert.targetPrice,
                triggeredPrice = event.triggeredPrice.stripTrailingZeros().toPlainString(),
                marketPair = MarketSource.fromId(alert.marketSource).pairLabel,
                quoteCurrency = alert.quoteCurrency,
                triggeredAtMillis = System.currentTimeMillis(),
                detectedAfterReconnect = event.detectedAfterReconnect
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)

    suspend fun clearHistory() = historyDao.clearAll()
}
