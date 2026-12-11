package com.example

import com.example.data.local.PriceAlertEntity
import com.example.domain.AlertDirection
import com.example.domain.AlertEngine
import com.example.domain.AlertStatus
import com.example.domain.MarketSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AlertEngineTest {

    private fun sampleAlert(
        id: Long = 1L,
        direction: AlertDirection = AlertDirection.UP,
        target: String = "48000",
        source: MarketSource = MarketSource.BINANCE,
        repeating: Boolean = false,
        cooldownSec: Int = 300,
        armed: Boolean = true,
        lastTriggered: Long? = null
    ) = PriceAlertEntity(
        id = id,
        direction = direction.id,
        targetPrice = target,
        marketSource = source.id,
        quoteCurrency = source.quoteCurrency,
        isRepeating = repeating,
        cooldownSeconds = cooldownSec,
        isArmed = armed,
        lastTriggeredAtMillis = lastTriggered
    )

    @Test
    fun upwardGapCrossingTriggersOneShotAndMarksTriggered() {
        val alert = sampleAlert(direction = AlertDirection.UP, target = "48000", repeating = false)
        val result = AlertEngine.evaluate(
            alerts = listOf(alert),
            source = MarketSource.BINANCE,
            previousPrice = BigDecimal("47910.25"),
            currentPrice = BigDecimal("48120.80"),
            nowMillis = 10_000L,
            allMuted = false,
            quietHoursEnabled = false,
            detectedAfterReconnect = false
        )
        assertEquals(1, result.triggeredEvents.size)
        assertEquals(AlertStatus.TRIGGERED.id, result.updatedAlerts.single().status)
        assertFalse(result.updatedAlerts.single().isArmed)
    }

    @Test
    fun downwardCrossingTriggersOnlyMatchingMarketSource() {
        val binanceAlert = sampleAlert(id = 1L, direction = AlertDirection.DOWN, target = "45500", source = MarketSource.BINANCE)
        val coinbaseAlert = sampleAlert(id = 2L, direction = AlertDirection.DOWN, target = "45500", source = MarketSource.COINBASE)
        val result = AlertEngine.evaluate(
            alerts = listOf(binanceAlert, coinbaseAlert),
            source = MarketSource.COINBASE,
            previousPrice = BigDecimal("45600"),
            currentPrice = BigDecimal("45482.30"),
            nowMillis = 10_000L,
            allMuted = false,
            quietHoursEnabled = false,
            detectedAfterReconnect = true
        )
        assertEquals(1, result.triggeredEvents.size)
        assertEquals(2L, result.triggeredEvents.single().alert.id)
        assertTrue(result.triggeredEvents.single().detectedAfterReconnect)
    }

    @Test
    fun repeatingAlertDisarmsAndRearmsAfterHysteresisRetreat() {
        val alert = sampleAlert(direction = AlertDirection.UP, target = "50000", repeating = true, cooldownSec = 60)
        val trigger = AlertEngine.evaluate(
            alerts = listOf(alert),
            source = MarketSource.BINANCE,
            previousPrice = BigDecimal("49950"),
            currentPrice = BigDecimal("50010"),
            nowMillis = 100_000L,
            allMuted = false,
            quietHoursEnabled = false,
            detectedAfterReconnect = false
        )
        assertEquals(1, trigger.triggeredEvents.size)
        val disarmed = trigger.updatedAlerts.single()
        assertEquals(AlertStatus.ACTIVE.id, disarmed.status)
        assertFalse(disarmed.isArmed)

        // Small dip inside hysteresis band (0.05% of 50000 = 25) should NOT re-arm
        val insideBand = AlertEngine.evaluate(
            alerts = listOf(disarmed),
            source = MarketSource.BINANCE,
            previousPrice = BigDecimal("50010"),
            currentPrice = BigDecimal("49990"),
            nowMillis = 120_000L,
            allMuted = false,
            quietHoursEnabled = false,
            detectedAfterReconnect = false
        )
        assertTrue(insideBand.updatedAlerts.isEmpty())

        // Retreat below 49975 should re-arm
        val rearmedRes = AlertEngine.evaluate(
            alerts = listOf(disarmed),
            source = MarketSource.BINANCE,
            previousPrice = BigDecimal("49990"),
            currentPrice = BigDecimal("49900"),
            nowMillis = 130_000L,
            allMuted = false,
            quietHoursEnabled = false,
            detectedAfterReconnect = false
        )
        assertTrue(rearmedRes.updatedAlerts.single().isArmed)
    }

    @Test
    fun mutedStatePreventsTriggeringWhenNotSimulated() {
        val alert = sampleAlert(direction = AlertDirection.UP, target = "48000")
        val muted = AlertEngine.evaluate(
            alerts = listOf(alert),
            source = MarketSource.BINANCE,
            previousPrice = BigDecimal("47000"),
            currentPrice = BigDecimal("49000"),
            nowMillis = 10_000L,
            allMuted = true,
            quietHoursEnabled = false,
            detectedAfterReconnect = false,
            isSimulation = false
        )
        assertTrue(muted.triggeredEvents.isEmpty())
    }
}
