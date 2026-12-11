package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.local.CachedTickerDao
import com.example.data.local.CachedTickerEntity
import com.example.data.network.MarketDataClient
import com.example.data.network.StreamCallbacks
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.domain.AlertEngine
import com.example.domain.Candle
import com.example.domain.ConnectionStatus
import com.example.domain.MarketSource
import com.example.domain.MonitoringInterval
import com.example.domain.TickDirection
import com.example.domain.TickerSnapshot
import com.example.domain.Timeframe
import com.example.domain.TradeTick
import com.example.domain.TriggeredAlertEvent
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.WebSocket
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Shared real-time market data manager used by the UI screens and background monitoring service.
 * Combines Binance @trade, @ticker, and @kline WebSocket streams with automatic REST live fallback
 * so the chart and alert engine continuously receive real-time market ticks without freezing.
 */
class MarketRepository(
    private val context: Context,
    private val client: MarketDataClient,
    private val cachedTickerDao: CachedTickerDao,
    private val alertRepository: AlertRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val notificationHelper: NotificationHelper,
    private val appScope: CoroutineScope
) {
    private val _ticker = MutableStateFlow<TickerSnapshot?>(null)
    val ticker: StateFlow<TickerSnapshot?> = _ticker.asStateFlow()

    private val _tickDirection = MutableStateFlow(TickDirection.FLAT)
    val tickDirection: StateFlow<TickDirection> = _tickDirection.asStateFlow()

    private val _candles = MutableStateFlow<List<Candle>>(emptyList())
    val candles: StateFlow<List<Candle>> = _candles.asStateFlow()

    private val _isLoadingCandles = MutableStateFlow(false)
    val isLoadingCandles: StateFlow<Boolean> = _isLoadingCandles.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _timeframe = MutableStateFlow(Timeframe.H1)
    val timeframe: StateFlow<Timeframe> = _timeframe.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _latestTriggeredEvent = MutableSharedFlow<TriggeredAlertEvent>(extraBufferCapacity = 8)
    val latestTriggeredEvent: SharedFlow<TriggeredAlertEvent> = _latestTriggeredEvent.asSharedFlow()

    private val _currentSettings = MutableStateFlow(UserSettings())
    val currentSettings: StateFlow<UserSettings> = _currentSettings.asStateFlow()

    private val previousPriceBySource = ConcurrentHashMap<MarketSource, BigDecimal>()
    private val evalMutex = Mutex()
    private val candleMutex = Any()
    private val streamGeneration = AtomicInteger(0)

    private var activeWebSocket: WebSocket? = null
    private var streamJob: Job? = null
    private var fallbackPollJob: Job? = null
    private var stalenessJob: Job? = null
    private var lastCacheSaveMillis: Long = 0L
    private var lastTradeUiEmitMillis: Long = 0L
    private var hadDisconnectSinceLastTick: Boolean = false
    private var isStarted: Boolean = false
    private var isNetworkAvailable: Boolean = true

    fun start() {
        if (isStarted) return
        isStarted = true
        registerNetworkCallback()
        startStalenessWatcher()

        appScope.launch {
            var lastSource: MarketSource? = null
            var lastInterval: MonitoringInterval? = null
            preferencesRepository.settings.collectLatest { settings ->
                _currentSettings.value = settings
                val sourceChanged = lastSource != settings.marketSource
                val intervalChanged = lastInterval != settings.monitoringInterval
                lastSource = settings.marketSource
                lastInterval = settings.monitoringInterval
                if (sourceChanged) {
                    synchronized(candleMutex) { _candles.value = emptyList() }
                    loadCachedTicker(settings.marketSource)
                    restartFeed(settings.marketSource, _timeframe.value, settings.monitoringInterval)
                } else if (intervalChanged) {
                    restartFeed(settings.marketSource, _timeframe.value, settings.monitoringInterval)
                }
            }
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (_timeframe.value == timeframe && _candles.value.isNotEmpty()) return
        _timeframe.value = timeframe
        val settings = _currentSettings.value
        restartFeed(settings.marketSource, timeframe, settings.monitoringInterval)
    }

    fun refreshNow() {
        val settings = _currentSettings.value
        restartFeed(settings.marketSource, _timeframe.value, settings.monitoringInterval)
    }

    suspend fun evaluateSimulatedPrice(simulatedPrice: BigDecimal): List<TriggeredAlertEvent> {
        val settings = _currentSettings.value
        val source = settings.marketSource
        val basePrice = _ticker.value?.price ?: return emptyList()
        val alerts = alertRepository.getAllSnapshot()
        val result = AlertEngine.evaluate(
            alerts = alerts,
            source = source,
            previousPrice = basePrice,
            currentPrice = simulatedPrice,
            nowMillis = System.currentTimeMillis(),
            allMuted = false,
            quietHoursEnabled = false,
            detectedAfterReconnect = false,
            isSimulation = true
        )
        for (event in result.triggeredEvents) {
            _latestTriggeredEvent.tryEmit(event)
            notificationHelper.showTriggeredAlert(event, settings)
        }
        return result.triggeredEvents
    }

    private suspend fun loadCachedTicker(source: MarketSource) {
        val cached = cachedTickerDao.getBySource(source.id) ?: return
        val price = cached.price.toBigDecimalOrNull() ?: return
        previousPriceBySource.putIfAbsent(source, price)
        _ticker.value = TickerSnapshot(
            source = source,
            activeEndpointLabel = cached.activeEndpointLabel,
            price = price,
            changePercent24h = cached.changePercent24h,
            changeAmount24h = cached.changeAmount24h.toBigDecimalOrNull() ?: BigDecimal.ZERO,
            high24h = cached.high24h.toBigDecimalOrNull() ?: price,
            low24h = cached.low24h.toBigDecimalOrNull() ?: price,
            open24h = cached.open24h.toBigDecimalOrNull() ?: price,
            volumeBtc24h = cached.volumeBtc24h,
            updatedAtMillis = cached.updatedAtMillis,
            isFromCache = true
        )
    }

    private fun restartFeed(
        source: MarketSource,
        timeframe: Timeframe,
        interval: MonitoringInterval
    ) {
        val generation = streamGeneration.incrementAndGet()
        closeWebSocket()
        streamJob?.cancel()
        fallbackPollJob?.cancel()

        streamJob = appScope.launch {
            if (!checkNetworkNow()) {
                _connectionStatus.value = ConnectionStatus.OFFLINE
                hadDisconnectSinceLastTick = true
                return@launch
            }

            _connectionStatus.value = ConnectionStatus.CONNECTING
            _errorMessage.value = null
            _isLoadingCandles.value = true

            val tickerResult = client.fetchTicker(source)
            if (generation != streamGeneration.get()) return@launch
            tickerResult.onSuccess { snapshot ->
                handleIncomingTicker(snapshot)
            }.onFailure { err ->
                if (_ticker.value == null) {
                    _errorMessage.value = err.message ?: "Error de conexión"
                }
            }

            val candlesResult = client.fetchCandles(source, timeframe)
            if (generation != streamGeneration.get()) return@launch
            _isLoadingCandles.value = false
            candlesResult.onSuccess { list ->
                if (list.isNotEmpty()) {
                    synchronized(candleMutex) { _candles.value = list }
                }
            }.onFailure { err ->
                if (_candles.value.isEmpty()) {
                    _errorMessage.value = err.message ?: "Error al cargar gráfico"
                }
            }

            if (interval == MonitoringInterval.REALTIME) {
                connectWebSocket(source, timeframe, generation, attempt = 0)
                startRealtimeFallbackPoller(source, timeframe, generation)
            } else {
                _connectionStatus.value = if (tickerResult.isSuccess) {
                    ConnectionStatus.POLLING
                } else {
                    ConnectionStatus.RECONNECTING
                }
                while (generation == streamGeneration.get()) {
                    delay(interval.pollIntervalMs)
                    if (!checkNetworkNow()) {
                        _connectionStatus.value = ConnectionStatus.OFFLINE
                        hadDisconnectSinceLastTick = true
                        continue
                    }
                    client.fetchTicker(source).onSuccess { snap ->
                        _connectionStatus.value = ConnectionStatus.POLLING
                        handleIncomingTicker(snap)
                    }
                    client.fetchCandles(source, timeframe).onSuccess { list ->
                        if (list.isNotEmpty()) synchronized(candleMutex) { _candles.value = list }
                    }
                }
            }
        }
    }

    /**
     * Safety net when WebSocket is temporarily reconnecting or blocked by a proxy:
     * keeps the price and active chart candle feeding every 3 seconds via REST until WSS connects.
     */
    private fun startRealtimeFallbackPoller(
        source: MarketSource,
        timeframe: Timeframe,
        generation: Int
    ) {
        fallbackPollJob?.cancel()
        fallbackPollJob = appScope.launch {
            var candleRefreshTicks = 0
            while (generation == streamGeneration.get()) {
                delay(3_000L)
                if (generation != streamGeneration.get()) return@launch
                if (!checkNetworkNow()) continue

                val status = _connectionStatus.value
                val snap = _ticker.value
                val ageMs = if (snap != null) System.currentTimeMillis() - snap.updatedAtMillis else Long.MAX_VALUE
                if (status != ConnectionStatus.CONNECTED || ageMs > 5_000L) {
                    client.fetchTicker(source).onSuccess { fresh ->
                        handleIncomingTicker(fresh)
                        if (_connectionStatus.value != ConnectionStatus.CONNECTED) {
                            _connectionStatus.value = ConnectionStatus.POLLING
                        }
                    }
                    candleRefreshTicks++
                    if (candleRefreshTicks % 5 == 0 || _candles.value.isEmpty()) {
                        client.fetchCandles(source, timeframe).onSuccess { list ->
                            if (list.isNotEmpty()) synchronized(candleMutex) { _candles.value = list }
                        }
                    }
                }
            }
        }
    }

    private fun connectWebSocket(
        source: MarketSource,
        timeframe: Timeframe,
        generation: Int,
        attempt: Int
    ) {
        if (generation != streamGeneration.get()) return
        closeWebSocket()

        activeWebSocket = client.openStream(
            source = source,
            timeframe = timeframe,
            attemptIndex = attempt,
            callbacks = StreamCallbacks(
                onConnected = {
                    if (generation == streamGeneration.get()) {
                        _connectionStatus.value = ConnectionStatus.CONNECTED
                        _errorMessage.value = null
                    }
                },
                onTicker = { snapshot ->
                    if (generation == streamGeneration.get()) {
                        _connectionStatus.value = ConnectionStatus.CONNECTED
                        appScope.launch { handleIncomingTicker(snapshot) }
                    }
                },
                onTrade = { trade ->
                    if (generation == streamGeneration.get()) {
                        _connectionStatus.value = ConnectionStatus.CONNECTED
                        appScope.launch { handleIncomingTrade(trade) }
                    }
                },
                onCandleUpdate = { candle ->
                    if (generation == streamGeneration.get()) {
                        mergeLiveCandle(candle)
                    }
                },
                onDisconnected = {
                    if (generation == streamGeneration.get()) {
                        hadDisconnectSinceLastTick = true
                        scheduleReconnect(source, timeframe, generation, attempt + 1)
                    }
                }
            )
        )
    }

    private fun scheduleReconnect(
        source: MarketSource,
        timeframe: Timeframe,
        generation: Int,
        nextAttempt: Int
    ) {
        streamJob?.cancel()
        streamJob = appScope.launch {
            if (!checkNetworkNow()) {
                _connectionStatus.value = ConnectionStatus.OFFLINE
                return@launch
            }
            if (_connectionStatus.value != ConnectionStatus.POLLING) {
                _connectionStatus.value = ConnectionStatus.RECONNECTING
            }
            val backoffMs = (1_500L * (1L shl minOf(nextAttempt - 1, 4))).coerceAtMost(20_000L)
            delay(backoffMs)
            if (generation != streamGeneration.get()) return@launch
            connectWebSocket(source, timeframe, generation, nextAttempt)
        }
    }

    private suspend fun handleIncomingTrade(trade: TradeTick) {
        val previous = previousPriceBySource.put(trade.source, trade.price)
        val now = System.currentTimeMillis()

        // Always evaluate alerts on EVERY single trade tick without throttling
        evaluatePriceForAlerts(trade.source, previous, trade.price, now)

        // Throttle UI state emission slightly (~160ms) for smooth 60fps animation
        if (now - lastTradeUiEmitMillis < 160L) return
        lastTradeUiEmitMillis = now

        if (previous != null) {
            _tickDirection.value = when {
                trade.price > previous -> TickDirection.UP
                trade.price < previous -> TickDirection.DOWN
                else -> TickDirection.FLAT
            }
        }

        val existing = _ticker.value
        if (existing != null && existing.source == trade.source) {
            val open = existing.open24h
            val changeAmt = trade.price.subtract(open)
            val pct = if (open > BigDecimal.ZERO) {
                changeAmt.divide(open, 6, RoundingMode.HALF_UP).multiply(BigDecimal(100)).toDouble()
            } else {
                existing.changePercent24h
            }
            _ticker.value = existing.copy(
                activeEndpointLabel = trade.activeEndpointLabel,
                price = trade.price,
                changeAmount24h = changeAmt,
                changePercent24h = pct,
                high24h = maxOf(existing.high24h, trade.price),
                low24h = minOf(existing.low24h, trade.price),
                updatedAtMillis = now,
                isFromCache = false
            )
        }

        updateActiveCandleFromLivePrice(
            livePrice = trade.price.toDouble(),
            tradeQtyBtc = trade.quantityBtc,
            eventMillis = trade.tradeTimeMillis
        )
    }

    private suspend fun handleIncomingTicker(snapshot: TickerSnapshot) {
        val previous = previousPriceBySource.put(snapshot.source, snapshot.price)
        if (previous != null) {
            _tickDirection.value = when {
                snapshot.price > previous -> TickDirection.UP
                snapshot.price < previous -> TickDirection.DOWN
                else -> TickDirection.FLAT
            }
        }
        _ticker.value = snapshot
        _errorMessage.value = null

        // Keep rightmost candle continuously aligned with the live tick across ALL sources
        updateActiveCandleFromLivePrice(
            livePrice = snapshot.price.toDouble(),
            tradeQtyBtc = 0.0,
            eventMillis = snapshot.updatedAtMillis
        )

        val now = System.currentTimeMillis()
        if (now - lastCacheSaveMillis >= 5_000L) {
            lastCacheSaveMillis = now
            runCatching {
                cachedTickerDao.upsert(
                    CachedTickerEntity(
                        marketSource = snapshot.source.id,
                        activeEndpointLabel = snapshot.activeEndpointLabel,
                        price = snapshot.price.toPlainString(),
                        changePercent24h = snapshot.changePercent24h,
                        changeAmount24h = snapshot.changeAmount24h.toPlainString(),
                        high24h = snapshot.high24h.toPlainString(),
                        low24h = snapshot.low24h.toPlainString(),
                        open24h = snapshot.open24h.toPlainString(),
                        volumeBtc24h = snapshot.volumeBtc24h,
                        updatedAtMillis = snapshot.updatedAtMillis
                    )
                )
            }
        }

        evaluatePriceForAlerts(snapshot.source, previous, snapshot.price, now)
    }

    private suspend fun evaluatePriceForAlerts(
        source: MarketSource,
        previous: BigDecimal?,
        current: BigDecimal,
        nowMillis: Long
    ) {
        val reconnected = hadDisconnectSinceLastTick
        hadDisconnectSinceLastTick = false

        evalMutex.withLock {
            val settings = _currentSettings.value
            val alerts = alertRepository.getAllSnapshot()
            val evalResult = AlertEngine.evaluate(
                alerts = alerts,
                source = source,
                previousPrice = previous,
                currentPrice = current,
                nowMillis = nowMillis,
                allMuted = settings.allAlertsMuted,
                quietHoursEnabled = settings.quietHoursEnabled,
                detectedAfterReconnect = reconnected,
                isSimulation = false
            )
            if (evalResult.updatedAlerts.isNotEmpty()) {
                alertRepository.updateAlerts(evalResult.updatedAlerts)
            }
            for (event in evalResult.triggeredEvents) {
                alertRepository.recordTriggeredEvent(event)
                notificationHelper.showTriggeredAlert(event, settings)
                _latestTriggeredEvent.tryEmit(event)
            }
        }
    }

    private fun updateActiveCandleFromLivePrice(
        livePrice: Double,
        tradeQtyBtc: Double,
        eventMillis: Long
    ) {
        if (!livePrice.isFinite() || livePrice <= 0.0) return
        val intervalMs = _timeframe.value.candleIntervalMs
        synchronized(candleMutex) {
            val current = _candles.value
            if (current.isEmpty()) return
            val last = current.last()
            val nextBucketStart = last.openTimeMillis + intervalMs
            val updatedList = if (eventMillis >= nextBucketStart) {
                val alignedOpen = (eventMillis / intervalMs) * intervalMs
                val closedPrev = last.copy(isClosed = true)
                val newCandle = Candle(
                    openTimeMillis = alignedOpen,
                    open = last.close,
                    high = maxOf(last.close, livePrice),
                    low = minOf(last.close, livePrice),
                    close = livePrice,
                    volume = tradeQtyBtc,
                    isClosed = false
                )
                (current.dropLast(1) + closedPrev + newCandle).takeLast(160)
            } else {
                val updated = last.copy(
                    close = livePrice,
                    high = maxOf(last.high, livePrice),
                    low = minOf(last.low, livePrice),
                    volume = last.volume + tradeQtyBtc
                )
                current.dropLast(1) + updated
            }
            _candles.value = updatedList
        }
    }

    private fun mergeLiveCandle(candle: Candle) {
        synchronized(candleMutex) {
            val current = _candles.value
            if (current.isEmpty()) return
            val last = current.last()
            val updated = when {
                candle.openTimeMillis == last.openTimeMillis -> current.dropLast(1) + candle
                candle.openTimeMillis > last.openTimeMillis -> (current + candle).takeLast(160)
                else -> current
            }
            _candles.value = updated
        }
    }

    private fun startStalenessWatcher() {
        stalenessJob?.cancel()
        stalenessJob = appScope.launch {
            while (true) {
                delay(10_000L)
                val settings = _currentSettings.value
                val snap = _ticker.value
                if (settings.monitoringInterval == MonitoringInterval.REALTIME &&
                    _connectionStatus.value == ConnectionStatus.CONNECTED &&
                    snap != null &&
                    !snap.isFromCache
                ) {
                    val age = System.currentTimeMillis() - snap.updatedAtMillis
                    if (age > 25_000L) {
                        _connectionStatus.value = ConnectionStatus.STALE
                    }
                }
            }
        }
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        isNetworkAvailable = checkNetworkNow()
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = !isNetworkAvailable
                    isNetworkAvailable = true
                    if (wasOffline || _connectionStatus.value == ConnectionStatus.OFFLINE) {
                        val settings = _currentSettings.value
                        restartFeed(settings.marketSource, _timeframe.value, settings.monitoringInterval)
                    }
                }

                override fun onLost(network: Network) {
                    isNetworkAvailable = checkNetworkNow()
                    if (!isNetworkAvailable) {
                        hadDisconnectSinceLastTick = true
                        closeWebSocket()
                        _connectionStatus.value = ConnectionStatus.OFFLINE
                    }
                }
            })
        }
    }

    private fun checkNetworkNow(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun closeWebSocket() {
        runCatching { activeWebSocket?.close(1000, "Reconfiguring") }
        activeWebSocket = null
    }
}
