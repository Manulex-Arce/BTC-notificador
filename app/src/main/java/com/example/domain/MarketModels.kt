package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MarketSource(
    val id: String,
    val displayName: String,
    val pairLabel: String,
    val quoteCurrency: String
) {
    BINANCE(
        id = "BINANCE",
        displayName = "Binance",
        pairLabel = "BTC / USDT",
        quoteCurrency = "USDT"
    ),
    COINBASE(
        id = "COINBASE",
        displayName = "Coinbase",
        pairLabel = "BTC / USD",
        quoteCurrency = "USD"
    );

    companion object {
        fun fromId(id: String?): MarketSource =
            entries.firstOrNull { it.id == id } ?: BINANCE
    }
}

enum class Timeframe(
    val label: String,
    val binanceInterval: String,
    val candleIntervalMs: Long,
    val candleLimit: Int,
    val coinbaseGranularitySec: Int,
    val timePattern: String,
    val primaryRow: Boolean = true
) {
    M15("15M", "1m", 60_000L, 120, 60, "HH:mm"),
    H1("1H", "3m", 180_000L, 120, 300, "HH:mm"),
    H4("4H", "15m", 900_000L, 120, 900, "HH:mm"),
    H24("24H", "30m", 1_800_000L, 120, 3600, "HH:mm"),
    D7("7D", "4h", 14_400_000L, 120, 21600, "dd/MM"),
    M1("1M", "1d", 86_400_000L, 120, 86400, "dd/MM"),
    M3("3M", "1d", 86_400_000L, 120, 86400, "dd/MM", primaryRow = false),
    Y1("1A", "1w", 604_800_000L, 80, 86400, "MM/yy", primaryRow = false)
}

enum class ChartMode(val id: String) {
    CANDLES("CANDLES"),
    LINE("LINE");

    companion object {
        fun fromId(id: String?): ChartMode =
            entries.firstOrNull { it.id == id } ?: CANDLES
    }
}

enum class ConnectionStatus {
    CONNECTING,
    CONNECTED,
    POLLING,
    RECONNECTING,
    OFFLINE,
    STALE,
    STOPPED
}

enum class MonitoringInterval(val id: String, val pollIntervalMs: Long) {
    REALTIME("REALTIME", 0L),
    ONE_MIN("ONE_MIN", 60_000L),
    FIVE_MIN("FIVE_MIN", 300_000L);

    companion object {
        fun fromId(id: String?): MonitoringInterval =
            entries.firstOrNull { it.id == id } ?: REALTIME
    }
}

enum class AlertDirection(val id: String) {
    UP("UP"),
    DOWN("DOWN");

    companion object {
        fun fromId(id: String?): AlertDirection =
            entries.firstOrNull { it.id == id } ?: UP
    }
}

enum class AlertStatus(val id: String) {
    ACTIVE("ACTIVE"),
    PAUSED("PAUSED"),
    TRIGGERED("TRIGGERED");

    companion object {
        fun fromId(id: String?): AlertStatus =
            entries.firstOrNull { it.id == id } ?: ACTIVE
    }
}

enum class AlertFilter {
    ALL,
    ACTIVE,
    UP,
    DOWN,
    TRIGGERED,
    PAUSED
}

enum class AlertSort {
    PROXIMITY,
    NEWEST,
    PRICE
}

data class TickerSnapshot(
    val source: MarketSource,
    val activeEndpointLabel: String,
    val price: BigDecimal,
    val changePercent24h: Double,
    val changeAmount24h: BigDecimal,
    val high24h: BigDecimal,
    val low24h: BigDecimal,
    val open24h: BigDecimal,
    val volumeBtc24h: Double,
    val updatedAtMillis: Long,
    val isFromCache: Boolean = false
)

data class TradeTick(
    val source: MarketSource,
    val activeEndpointLabel: String,
    val price: BigDecimal,
    val quantityBtc: Double,
    val tradeTimeMillis: Long
)

data class Candle(
    val openTimeMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val isClosed: Boolean = true
)

enum class TickDirection {
    UP,
    DOWN,
    FLAT
}

object PriceFormatter {
    private val usSymbols = DecimalFormatSymbols(Locale.US)

    fun formatCurrency(value: BigDecimal, decimals: Int = 2): String {
        val pattern = if (decimals <= 0) "#,##0" else "#,##0.${"0".repeat(decimals)}"
        return "$${DecimalFormat(pattern, usSymbols).format(value.setScale(decimals, RoundingMode.HALF_UP))}"
    }

    fun formatCurrency(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "--"
        return formatCurrency(BigDecimal.valueOf(value), decimals)
    }

    fun formatCompactPrice(value: Double): String {
        if (!value.isFinite()) return "--"
        val decimals = if (value >= 1000.0) 0 else 2
        val pattern = if (decimals == 0) "#,##0" else "#,##0.00"
        return DecimalFormat(pattern, usSymbols).format(value)
    }

    fun formatTargetInput(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() <= 0) {
            stripped.toPlainString()
        } else {
            stripped.setScale(minOf(stripped.scale(), 2), RoundingMode.HALF_UP).toPlainString()
        }
    }

    fun formatTargetDisplay(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        val decimals = if (stripped.scale() <= 0) 0 else minOf(stripped.scale(), 2)
        return formatCurrency(value, decimals)
    }

    fun formatSignedPercent(percent: Double): String {
        if (!percent.isFinite()) return "0.00%"
        val prefix = if (percent >= 0.0) "+" else ""
        return "$prefix${String.format(Locale.US, "%.2f", percent)}%"
    }

    fun formatSignedDelta(delta: BigDecimal): String {
        val sign = if (delta >= BigDecimal.ZERO) "+" else "-"
        return "$sign${formatCurrency(delta.abs(), 2)}"
    }

    fun formatVolumeBtc(volume: Double): String {
        if (!volume.isFinite()) return "--"
        return when {
            volume >= 1_000_000 -> String.format(Locale.US, "%.2fM BTC", volume / 1_000_000.0)
            volume >= 1_000 -> String.format(Locale.US, "%.1fK BTC", volume / 1_000.0)
            else -> String.format(Locale.US, "%.0f BTC", volume)
        }
    }

    fun formatTime(millis: Long, pattern: String = "HH:mm:ss"): String {
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        return SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault()).format(Date(millis))
    }

    fun parsePositiveDecimal(raw: String): BigDecimal? {
        val cleaned = raw.trim().replace(",", "").replace("$", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toBigDecimalOrNull() ?: return null
        return if (parsed > BigDecimal.ZERO) parsed else null
    }
}
