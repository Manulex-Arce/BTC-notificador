package com.example.data.network

import com.example.domain.Candle
import com.example.domain.MarketSource
import com.example.domain.TickerSnapshot
import com.example.domain.Timeframe
import com.example.domain.TradeTick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.TimeUnit

data class StreamCallbacks(
    val onConnected: (endpointLabel: String) -> Unit,
    val onTicker: (TickerSnapshot) -> Unit,
    val onTrade: (TradeTick) -> Unit,
    val onCandleUpdate: (Candle) -> Unit,
    val onDisconnected: (reason: String) -> Unit
)

/**
 * Public REST & WebSocket market data client for Binance (using Binance's official global
 * data-api.binance.vision & data-stream.binance.vision endpoints plus api.binance.com and
 * api.binance.us fallbacks) and Coinbase Exchange. Requires no API keys or credentials.
 */
class MarketDataClient {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var lastHealthyBinanceRestHost: String = "https://data-api.binance.vision"

    suspend fun fetchTicker(source: MarketSource): Result<TickerSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                MarketSource.BINANCE -> fetchBinanceTickerWithFallback()
                MarketSource.COINBASE -> fetchCoinbaseTicker()
            }
        }
    }

    suspend fun fetchCandles(source: MarketSource, timeframe: Timeframe): Result<List<Candle>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (source) {
                    MarketSource.BINANCE -> fetchBinanceCandlesWithFallback(timeframe)
                    MarketSource.COINBASE -> fetchCoinbaseCandles(timeframe)
                }
            }
        }

    fun openStream(
        source: MarketSource,
        timeframe: Timeframe,
        callbacks: StreamCallbacks,
        attemptIndex: Int = 0
    ): WebSocket {
        return when (source) {
            MarketSource.BINANCE -> openBinanceStream(timeframe, callbacks, attemptIndex)
            MarketSource.COINBASE -> openCoinbaseStream(callbacks)
        }
    }

    private fun orderedBinanceRestHosts(): List<Pair<String, String>> {
        val all = listOf(
            "https://data-api.binance.vision" to "Binance",
            "https://api.binance.com" to "Binance",
            "https://api.binance.us" to "Binance US"
        )
        return all.sortedByDescending { it.first == lastHealthyBinanceRestHost }
    }

    private fun fetchBinanceTickerWithFallback(): TickerSnapshot {
        var lastError: Throwable? = null
        for ((baseUrl, label) in orderedBinanceRestHosts()) {
            try {
                val body = executeGet("$baseUrl/api/v3/ticker/24hr?symbol=BTCUSDT")
                lastHealthyBinanceRestHost = baseUrl
                val json = JSONObject(body)
                return TickerSnapshot(
                    source = MarketSource.BINANCE,
                    activeEndpointLabel = label,
                    price = BigDecimal(json.getString("lastPrice")),
                    changePercent24h = json.getString("priceChangePercent").toDoubleOrNull() ?: 0.0,
                    changeAmount24h = BigDecimal(json.getString("priceChange")),
                    high24h = BigDecimal(json.getString("highPrice")),
                    low24h = BigDecimal(json.getString("lowPrice")),
                    open24h = BigDecimal(json.getString("openPrice")),
                    volumeBtc24h = json.getString("volume").toDoubleOrNull() ?: 0.0,
                    updatedAtMillis = System.currentTimeMillis()
                )
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw lastError ?: IOException("No se pudo obtener cotización de Binance")
    }

    private fun fetchBinanceCandlesWithFallback(timeframe: Timeframe): List<Candle> {
        var lastError: Throwable? = null
        for ((baseUrl, _) in orderedBinanceRestHosts()) {
            try {
                val url = "$baseUrl/api/v3/klines?symbol=BTCUSDT&interval=${timeframe.binanceInterval}&limit=${timeframe.candleLimit}"
                val body = executeGet(url)
                lastHealthyBinanceRestHost = baseUrl
                val arr = JSONArray(body)
                val candles = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONArray(i)
                    candles.add(
                        Candle(
                            openTimeMillis = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble(),
                            isClosed = i < arr.length() - 1
                        )
                    )
                }
                return candles.sortedBy { it.openTimeMillis }
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw lastError ?: IOException("No se pudo obtener historial de velas")
    }

    private fun fetchCoinbaseTicker(): TickerSnapshot {
        val statsBody = executeGet("https://api.exchange.coinbase.com/products/BTC-USD/stats")
        val json = JSONObject(statsBody)
        val price = BigDecimal(json.getString("last"))
        val open = BigDecimal(json.getString("open"))
        val high = BigDecimal(json.getString("high"))
        val low = BigDecimal(json.getString("low"))
        val volume = json.optString("volume", "0").toDoubleOrNull() ?: 0.0
        val change = price.subtract(open)
        val pct = if (open > BigDecimal.ZERO) {
            change.divide(open, 6, RoundingMode.HALF_UP).multiply(BigDecimal(100)).toDouble()
        } else {
            0.0
        }
        return TickerSnapshot(
            source = MarketSource.COINBASE,
            activeEndpointLabel = "Coinbase",
            price = price,
            changePercent24h = pct,
            changeAmount24h = change,
            high24h = high,
            low24h = low,
            open24h = open,
            volumeBtc24h = volume,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun fetchCoinbaseCandles(timeframe: Timeframe): List<Candle> {
        val url = "https://api.exchange.coinbase.com/products/BTC-USD/candles?granularity=${timeframe.coinbaseGranularitySec}"
        val body = executeGet(url)
        val arr = JSONArray(body)
        val count = minOf(arr.length(), timeframe.candleLimit)
        val candles = ArrayList<Candle>(count)
        for (i in 0 until count) {
            val row = arr.getJSONArray(i)
            // Coinbase order: [timeSec, low, high, open, close, volume]
            candles.add(
                Candle(
                    openTimeMillis = row.getLong(0) * 1000L,
                    low = row.getDouble(1),
                    high = row.getDouble(2),
                    open = row.getDouble(3),
                    close = row.getDouble(4),
                    volume = row.getDouble(5),
                    isClosed = i > 0
                )
            )
        }
        return candles.sortedBy { it.openTimeMillis }
    }

    private fun openBinanceStream(
        timeframe: Timeframe,
        callbacks: StreamCallbacks,
        attemptIndex: Int
    ): WebSocket {
        // Combined live stream: 24h ticker + individual trades (sub-second ticks) + live klines
        val streams = "btcusdt@ticker/btcusdt@trade/btcusdt@kline_${timeframe.binanceInterval}"
        val candidates = listOf(
            "wss://data-stream.binance.vision:443/stream?streams=$streams" to "Binance",
            "wss://data-stream.binance.vision:9443/stream?streams=$streams" to "Binance",
            "wss://stream.binance.com:9443/stream?streams=$streams" to "Binance",
            "wss://stream.binance.com:443/stream?streams=$streams" to "Binance",
            "wss://stream.binance.us:9443/stream?streams=$streams" to "Binance US"
        )
        val (wsUrl, label) = candidates[attemptIndex % candidates.size]
        val request = Request.Builder().url(wsUrl).build()

        return httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                callbacks.onConnected(label)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val root = JSONObject(text)
                    val stream = root.optString("stream", "")
                    val data = root.optJSONObject("data") ?: root
                    val eventType = data.optString("e", "")
                    when {
                        stream.contains("@trade") || eventType == "trade" -> {
                            val tradePrice = BigDecimal(data.getString("p"))
                            val qty = data.optString("q", "0").toDoubleOrNull() ?: 0.0
                            val tradeTime = data.optLong("T", System.currentTimeMillis())
                            callbacks.onTrade(
                                TradeTick(
                                    source = MarketSource.BINANCE,
                                    activeEndpointLabel = label,
                                    price = tradePrice,
                                    quantityBtc = qty,
                                    tradeTimeMillis = tradeTime
                                )
                            )
                        }
                        stream.contains("@ticker") || eventType == "24hrTicker" -> {
                            val ticker = TickerSnapshot(
                                source = MarketSource.BINANCE,
                                activeEndpointLabel = label,
                                price = BigDecimal(data.getString("c")),
                                changePercent24h = data.getString("P").toDoubleOrNull() ?: 0.0,
                                changeAmount24h = BigDecimal(data.getString("p")),
                                high24h = BigDecimal(data.getString("h")),
                                low24h = BigDecimal(data.getString("l")),
                                open24h = BigDecimal(data.getString("o")),
                                volumeBtc24h = data.getString("v").toDoubleOrNull() ?: 0.0,
                                updatedAtMillis = data.optLong("E", System.currentTimeMillis())
                            )
                            callbacks.onTicker(ticker)
                        }
                        stream.contains("@kline") || eventType == "kline" -> {
                            val k = data.getJSONObject("k")
                            val candle = Candle(
                                openTimeMillis = k.getLong("t"),
                                open = k.getString("o").toDouble(),
                                high = k.getString("h").toDouble(),
                                low = k.getString("l").toDouble(),
                                close = k.getString("c").toDouble(),
                                volume = k.getString("v").toDouble(),
                                isClosed = k.optBoolean("x", false)
                            )
                            callbacks.onCandleUpdate(candle)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                callbacks.onDisconnected(t.message ?: "Error de conexión")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                callbacks.onDisconnected(reason.ifBlank { "Conexión cerrada ($code)" })
            }
        })
    }

    private fun openCoinbaseStream(callbacks: StreamCallbacks): WebSocket {
        val request = Request.Builder()
            .url("wss://ws-feed.exchange.coinbase.com")
            .build()
        return httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val sub = JSONObject().apply {
                    put("type", "subscribe")
                    put("product_ids", JSONArray(listOf("BTC-USD")))
                    put("channels", JSONArray(listOf("ticker")))
                }
                webSocket.send(sub.toString())
                callbacks.onConnected("Coinbase")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val json = JSONObject(text)
                    if (json.optString("type") == "ticker" && json.has("price")) {
                        val price = BigDecimal(json.getString("price"))
                        val open = BigDecimal(json.optString("open_24h", price.toPlainString()))
                        val high = BigDecimal(json.optString("high_24h", price.toPlainString()))
                        val low = BigDecimal(json.optString("low_24h", price.toPlainString()))
                        val vol = json.optString("volume_24h", "0").toDoubleOrNull() ?: 0.0
                        val change = price.subtract(open)
                        val pct = if (open > BigDecimal.ZERO) {
                            change.divide(open, 6, RoundingMode.HALF_UP).multiply(BigDecimal(100)).toDouble()
                        } else {
                            0.0
                        }
                        callbacks.onTicker(
                            TickerSnapshot(
                                source = MarketSource.COINBASE,
                                activeEndpointLabel = "Coinbase",
                                price = price,
                                changePercent24h = pct,
                                changeAmount24h = change,
                                high24h = high,
                                low24h = low,
                                open24h = open,
                                volumeBtc24h = vol,
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                callbacks.onDisconnected(t.message ?: "Error de conexión")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                callbacks.onDisconnected(reason.ifBlank { "Conexión cerrada ($code)" })
            }
        })
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "BTCRadar-Android/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, "HTTP ${response.code}")
            }
            return response.body?.string() ?: throw IOException("Respuesta vacía")
        }
    }

    private class HttpStatusException(val code: Int, message: String) : IOException(message)
}
