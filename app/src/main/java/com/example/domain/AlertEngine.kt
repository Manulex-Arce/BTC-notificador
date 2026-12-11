package com.example.domain

import com.example.data.local.PriceAlertEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

data class TriggeredAlertEvent(
    val alert: PriceAlertEntity,
    val triggeredPrice: BigDecimal,
    val detectedAfterReconnect: Boolean,
    val isSimulation: Boolean = false
)

data class AlertEvaluationResult(
    val updatedAlerts: List<PriceAlertEntity>,
    val triggeredEvents: List<TriggeredAlertEvent>
)

/**
 * Pure BigDecimal price-crossing evaluator supporting gap crossings,
 * duplicate prevention, configurable cooldowns, and hysteresis re-arming.
 */
object AlertEngine {
    private val HYSTERESIS_RATIO = BigDecimal("0.0005") // 0.05%

    fun isConditionAlreadyMet(
        direction: AlertDirection,
        targetPrice: BigDecimal,
        currentPrice: BigDecimal
    ): Boolean = when (direction) {
        AlertDirection.UP -> currentPrice >= targetPrice
        AlertDirection.DOWN -> currentPrice <= targetPrice
    }

    fun isWithinQuietHours(nowMillis: Long, quietHoursEnabled: Boolean): Boolean {
        if (!quietHoursEnabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return hour >= 23 || hour < 7
    }

    fun evaluate(
        alerts: List<PriceAlertEntity>,
        source: MarketSource,
        previousPrice: BigDecimal?,
        currentPrice: BigDecimal,
        nowMillis: Long,
        allMuted: Boolean,
        quietHoursEnabled: Boolean,
        detectedAfterReconnect: Boolean,
        isSimulation: Boolean = false
    ): AlertEvaluationResult {
        if (currentPrice <= BigDecimal.ZERO || previousPrice == null || previousPrice <= BigDecimal.ZERO) {
            return AlertEvaluationResult(emptyList(), emptyList())
        }
        val quietBlocked = !isSimulation && (allMuted || isWithinQuietHours(nowMillis, quietHoursEnabled))

        val updated = mutableListOf<PriceAlertEntity>()
        val triggered = mutableListOf<TriggeredAlertEvent>()

        for (alert in alerts) {
            if (alert.status != AlertStatus.ACTIVE.id) continue
            if (alert.marketSource != source.id) continue
            if (!alert.pushEnabled && !isSimulation) continue

            val target = alert.targetPrice.toBigDecimalOrNull() ?: continue
            if (target <= BigDecimal.ZERO) continue
            val direction = AlertDirection.fromId(alert.direction)
            val hysteresisDelta = target.multiply(HYSTERESIS_RATIO)

            // Re-arm repeating or wait-for-cross alert once price clearly retreats past hysteresis band
            if (!alert.isArmed) {
                val shouldRearm = when (direction) {
                    AlertDirection.UP -> currentPrice <= target.subtract(hysteresisDelta)
                    AlertDirection.DOWN -> currentPrice >= target.add(hysteresisDelta)
                }
                if (shouldRearm) {
                    updated.add(alert.copy(isArmed = true))
                }
                continue
            }

            if (quietBlocked) continue

            val crossed = when (direction) {
                AlertDirection.UP -> previousPrice < target && currentPrice >= target
                AlertDirection.DOWN -> previousPrice > target && currentPrice <= target
            }

            if (!crossed) continue

            val cooldownElapsed = alert.lastTriggeredAtMillis == null ||
                (nowMillis - alert.lastTriggeredAtMillis) >= alert.cooldownSeconds * 1_000L
            if (!cooldownElapsed) continue

            triggered.add(
                TriggeredAlertEvent(
                    alert = alert,
                    triggeredPrice = currentPrice,
                    detectedAfterReconnect = detectedAfterReconnect,
                    isSimulation = isSimulation
                )
            )

            val nextAlert = if (alert.isRepeating) {
                alert.copy(
                    isArmed = false,
                    lastTriggeredAtMillis = nowMillis
                )
            } else {
                alert.copy(
                    status = AlertStatus.TRIGGERED.id,
                    isArmed = false,
                    lastTriggeredAtMillis = nowMillis
                )
            }
            updated.add(nextAlert)
        }

        return AlertEvaluationResult(updatedAlerts = updated, triggeredEvents = triggered)
    }

    fun computeDistancePercent(currentPrice: BigDecimal, targetPrice: BigDecimal): Double {
        if (currentPrice <= BigDecimal.ZERO) return 0.0
        return targetPrice.subtract(currentPrice)
            .divide(currentPrice, 6, RoundingMode.HALF_UP)
            .multiply(BigDecimal(100))
            .toDouble()
    }
}
