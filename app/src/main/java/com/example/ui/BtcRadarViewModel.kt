package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.AlertHistoryEntity
import com.example.data.local.PriceAlertEntity
import com.example.data.preferences.UserSettings
import com.example.domain.AlertDirection
import com.example.domain.AlertEngine
import com.example.domain.AlertFilter
import com.example.domain.AlertSort
import com.example.domain.AlertStatus
import com.example.domain.ChartMode
import com.example.domain.MarketSource
import com.example.domain.MonitoringInterval
import com.example.domain.PriceFormatter
import com.example.domain.Timeframe
import com.example.domain.TriggeredAlertEvent
import com.example.service.PriceMonitorService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

data class AlertEditorState(
    val editingId: Long? = null,
    val direction: AlertDirection = AlertDirection.UP,
    val targetInput: String = "",
    val labelInput: String = "",
    val isRepeating: Boolean = false,
    val cooldownSeconds: Int = 300,
    val pushEnabled: Boolean = true,
    val inputError: Boolean = false,
    val conditionAlreadyMetWarning: Boolean = false
)

data class TestBannerState(
    val visible: Boolean = false,
    val title: String = "",
    val subtitle: String = ""
)

data class SimulationState(
    val enabled: Boolean = false,
    val inputPrice: String = "",
    val lastResultSummary: String? = null
)

sealed interface UiMessage {
    data class Text(val message: String, val undoAlert: PriceAlertEntity? = null) : UiMessage
}

class BtcRadarViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val marketRepo = container.marketRepository
    private val alertRepo = container.alertRepository
    private val prefsRepo = container.preferencesRepository
    private val notificationHelper = container.notificationHelper

    val ticker = marketRepo.ticker
    val tickDirection = marketRepo.tickDirection
    val candles = marketRepo.candles
    val isLoadingCandles = marketRepo.isLoadingCandles
    val errorMessage = marketRepo.errorMessage
    val timeframe = marketRepo.timeframe
    val connectionStatus = marketRepo.connectionStatus
    val isServiceRunning = PriceMonitorService.isRunning

    val settings: StateFlow<UserSettings> = prefsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserSettings()
    )

    val allAlerts: StateFlow<List<PriceAlertEntity>> = alertRepo.alerts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activeAlertsCount: StateFlow<Int> = alertRepo.activeCount.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )

    val history: StateFlow<List<AlertHistoryEntity>> = alertRepo.history.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val historyCount: StateFlow<Int> = alertRepo.historyCount.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0
    )

    private val _selectedFilter = MutableStateFlow(AlertFilter.ALL)
    val selectedFilter: StateFlow<AlertFilter> = _selectedFilter.asStateFlow()

    private val _selectedSort = MutableStateFlow(AlertSort.PROXIMITY)
    val selectedSort: StateFlow<AlertSort> = _selectedSort.asStateFlow()

    val filteredAlerts: StateFlow<List<PriceAlertEntity>> = combine(
        allAlerts,
        _selectedFilter,
        _selectedSort,
        ticker
    ) { alerts, filter, sort, currentTicker ->
        val filtered = when (filter) {
            AlertFilter.ALL -> alerts
            AlertFilter.ACTIVE -> alerts.filter { it.status == AlertStatus.ACTIVE.id }
            AlertFilter.UP -> alerts.filter { it.direction == AlertDirection.UP.id }
            AlertFilter.DOWN -> alerts.filter { it.direction == AlertDirection.DOWN.id }
            AlertFilter.TRIGGERED -> alerts.filter { it.status == AlertStatus.TRIGGERED.id }
            AlertFilter.PAUSED -> alerts.filter { it.status == AlertStatus.PAUSED.id }
        }
        val currentPrice = currentTicker?.price
        when (sort) {
            AlertSort.NEWEST -> filtered.sortedByDescending { it.createdAtMillis }
            AlertSort.PRICE -> filtered.sortedByDescending {
                it.targetPrice.toBigDecimalOrNull() ?: BigDecimal.ZERO
            }
            AlertSort.PROXIMITY -> if (currentPrice != null) {
                filtered.sortedBy {
                    val target = it.targetPrice.toBigDecimalOrNull() ?: BigDecimal.ZERO
                    target.subtract(currentPrice).abs()
                }
            } else {
                filtered.sortedByDescending { it.createdAtMillis }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _editor = MutableStateFlow(AlertEditorState())
    val editor: StateFlow<AlertEditorState> = _editor.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(notificationHelper.hasNotificationPermission())
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _testBanner = MutableStateFlow(TestBannerState())
    val testBanner: StateFlow<TestBannerState> = _testBanner.asStateFlow()

    private val _simulation = MutableStateFlow(SimulationState())
    val simulation: StateFlow<SimulationState> = _simulation.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private var didPrefillTarget = false

    init {
        viewModelScope.launch {
            ticker.collect { snap ->
                if (snap != null && !didPrefillTarget && _editor.value.targetInput.isBlank()) {
                    didPrefillTarget = true
                    val suggested = snap.price.multiply(BigDecimal("1.02"))
                        .setScale(0, RoundingMode.HALF_UP)
                    _editor.update { it.copy(targetInput = suggested.toPlainString()) }
                }
            }
        }
    }

    fun refreshPermissionState() {
        _hasNotificationPermission.value = notificationHelper.hasNotificationPermission()
    }

    fun selectTimeframe(tf: Timeframe) = marketRepo.selectTimeframe(tf)

    fun refreshMarket() = marketRepo.refreshNow()

    fun toggleChartMode() {
        viewModelScope.launch {
            val next = if (settings.value.chartMode == ChartMode.CANDLES) {
                ChartMode.LINE
            } else {
                ChartMode.CANDLES
            }
            prefsRepo.setChartMode(next)
        }
    }

    fun prefillAlertAtPrice(price: Double) {
        val current = ticker.value?.price?.toDouble()
        val dir = if (current != null && price < current) AlertDirection.DOWN else AlertDirection.UP
        val bd = BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP)
        didPrefillTarget = true
        _editor.value = AlertEditorState(
            direction = dir,
            targetInput = PriceFormatter.formatTargetInput(bd)
        )
    }

    fun setEditorDirection(direction: AlertDirection) {
        _editor.update {
            it.copy(direction = direction, conditionAlreadyMetWarning = false, inputError = false)
        }
    }

    fun setEditorTargetInput(raw: String) {
        val sanitized = raw.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
        _editor.update {
            it.copy(targetInput = sanitized, inputError = false, conditionAlreadyMetWarning = false)
        }
    }

    fun setEditorLabelInput(raw: String) {
        _editor.update { it.copy(labelInput = raw.take(40)) }
    }

    fun applyQuickPercent(percentDelta: Double) {
        val base = ticker.value?.price ?: return
        val factor = BigDecimal.valueOf(1.0 + percentDelta)
        val computed = base.multiply(factor).setScale(0, RoundingMode.HALF_UP)
        didPrefillTarget = true
        _editor.update {
            it.copy(
                direction = if (percentDelta >= 0.0) AlertDirection.UP else AlertDirection.DOWN,
                targetInput = computed.toPlainString(),
                inputError = false,
                conditionAlreadyMetWarning = false
            )
        }
    }

    fun setEditorRepeating(repeating: Boolean) {
        _editor.update { it.copy(isRepeating = repeating) }
    }

    fun setEditorCooldown(seconds: Int) {
        _editor.update { it.copy(cooldownSeconds = seconds) }
    }

    fun setEditorPushEnabled(enabled: Boolean) {
        _editor.update { it.copy(pushEnabled = enabled) }
    }

    fun startEditingAlert(alert: PriceAlertEntity) {
        didPrefillTarget = true
        val target = alert.targetPrice.toBigDecimalOrNull() ?: BigDecimal.ZERO
        _editor.value = AlertEditorState(
            editingId = alert.id,
            direction = AlertDirection.fromId(alert.direction),
            targetInput = PriceFormatter.formatTargetInput(target),
            labelInput = alert.label,
            isRepeating = alert.isRepeating,
            cooldownSeconds = alert.cooldownSeconds,
            pushEnabled = alert.pushEnabled
        )
    }

    fun cancelEditing() {
        val suggested = ticker.value?.price
            ?.multiply(BigDecimal("1.02"))
            ?.setScale(0, RoundingMode.HALF_UP)
            ?.toPlainString()
            .orEmpty()
        _editor.value = AlertEditorState(targetInput = suggested)
    }

    fun submitAlert(forceWaitForCross: Boolean = false, triggerImmediately: Boolean = false) {
        val form = _editor.value
        val target = PriceFormatter.parsePositiveDecimal(form.targetInput)
        if (target == null) {
            _editor.update { it.copy(inputError = true) }
            return
        }

        val currentSnap = ticker.value
        val source = settings.value.marketSource
        val existingEditing = form.editingId?.let { id -> allAlerts.value.firstOrNull { it.id == id } }
        val alertSource = existingEditing?.let { MarketSource.fromId(it.marketSource) } ?: source

        val alreadyMet = currentSnap != null &&
            currentSnap.source == alertSource &&
            AlertEngine.isConditionAlreadyMet(form.direction, target, currentSnap.price)

        if (alreadyMet && !forceWaitForCross && !triggerImmediately) {
            _editor.update { it.copy(conditionAlreadyMetWarning = true) }
            return
        }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val shouldArm = !(alreadyMet && forceWaitForCross) && !(alreadyMet && triggerImmediately)
            val nextStatus = if (alreadyMet && triggerImmediately && !form.isRepeating) {
                AlertStatus.TRIGGERED.id
            } else {
                AlertStatus.ACTIVE.id
            }
            val entity = if (existingEditing != null) {
                existingEditing.copy(
                    label = form.labelInput.trim(),
                    direction = form.direction.id,
                    targetPrice = target.stripTrailingZeros().toPlainString(),
                    isRepeating = form.isRepeating,
                    cooldownSeconds = form.cooldownSeconds,
                    pushEnabled = form.pushEnabled,
                    status = nextStatus,
                    isArmed = shouldArm,
                    lastTriggeredAtMillis = if (alreadyMet && triggerImmediately) now else existingEditing.lastTriggeredAtMillis
                )
            } else {
                PriceAlertEntity(
                    label = form.labelInput.trim(),
                    direction = form.direction.id,
                    targetPrice = target.stripTrailingZeros().toPlainString(),
                    marketSource = alertSource.id,
                    quoteCurrency = alertSource.quoteCurrency,
                    isRepeating = form.isRepeating,
                    cooldownSeconds = form.cooldownSeconds,
                    pushEnabled = form.pushEnabled,
                    status = nextStatus,
                    isArmed = shouldArm,
                    createdAtMillis = now,
                    lastTriggeredAtMillis = if (alreadyMet && triggerImmediately) now else null
                )
            }

            val savedId = if (existingEditing != null) {
                alertRepo.updateAlert(entity)
                entity.id
            } else {
                alertRepo.upsertAlert(entity)
            }

            if (alreadyMet && triggerImmediately && currentSnap != null && entity.pushEnabled) {
                val event = TriggeredAlertEvent(
                    alert = entity.copy(id = savedId),
                    triggeredPrice = currentSnap.price,
                    detectedAfterReconnect = false,
                    isSimulation = false
                )
                alertRepo.recordTriggeredEvent(event)
                notificationHelper.showTriggeredAlert(event, settings.value)
            }

            if (settings.value.backgroundMonitoringEnabled && !isServiceRunning.value) {
                PriceMonitorService.start(appContext)
            }

            val msg = if (existingEditing != null) "Alarma actualizada" else "Alarma guardada"
            _messages.tryEmit(UiMessage.Text(msg))
            _editor.update {
                AlertEditorState(
                    direction = form.direction,
                    targetInput = form.targetInput,
                    isRepeating = form.isRepeating,
                    cooldownSeconds = form.cooldownSeconds,
                    pushEnabled = form.pushEnabled
                )
            }
        }
    }

    fun toggleAlertActive(alert: PriceAlertEntity, enabled: Boolean) {
        viewModelScope.launch {
            val currentSnap = ticker.value
            val target = alert.targetPrice.toBigDecimalOrNull()
            val dir = AlertDirection.fromId(alert.direction)
            val alreadyMet = enabled &&
                currentSnap != null &&
                target != null &&
                currentSnap.source.id == alert.marketSource &&
                AlertEngine.isConditionAlreadyMet(dir, target, currentSnap.price)
            alertRepo.setAlertActive(alert.id, active = enabled, isArmed = enabled && !alreadyMet)
        }
    }

    fun deleteAlert(alert: PriceAlertEntity) {
        viewModelScope.launch {
            alertRepo.deleteAlert(alert.id)
            if (_editor.value.editingId == alert.id) {
                cancelEditing()
            }
            _messages.tryEmit(UiMessage.Text("Alarma eliminada", undoAlert = alert))
        }
    }

    fun restoreAlert(alert: PriceAlertEntity) {
        viewModelScope.launch {
            alertRepo.upsertAlert(alert)
        }
    }

    fun setFilter(filter: AlertFilter) {
        _selectedFilter.value = filter
    }

    fun setSort(sort: AlertSort) {
        _selectedSort.value = sort
    }

    // Settings actions
    fun setSoundEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSoundEnabled(enabled) }
    fun setVibrationEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVibrationEnabled(enabled) }
    fun setLockScreenEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setLockScreenEnabled(enabled) }
    fun setQuietHoursEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setQuietHoursEnabled(enabled) }
    fun setMonitoringInterval(interval: MonitoringInterval) = viewModelScope.launch {
        prefsRepo.setMonitoringInterval(interval)
    }

    fun setMarketSource(source: MarketSource) = viewModelScope.launch {
        didPrefillTarget = false
        prefsRepo.setMarketSource(source)
    }

    fun setAmoledDarkTheme(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setAmoledDarkTheme(enabled)
    }

    fun setBackgroundMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val started = PriceMonitorService.start(appContext)
                prefsRepo.setBackgroundMonitoringEnabled(started)
                if (!started) {
                    _messages.tryEmit(
                        UiMessage.Text("Android restringió el inicio del servicio en segundo plano.")
                    )
                }
            } else {
                prefsRepo.setBackgroundMonitoringEnabled(false)
                PriceMonitorService.stop(appContext)
            }
        }
    }

    fun toggleMuteAllAlerts() {
        viewModelScope.launch {
            val nextMuted = !settings.value.allAlertsMuted
            prefsRepo.setAllAlertsMuted(nextMuted)
            if (nextMuted) {
                alertRepo.pauseAllActive()
                _messages.tryEmit(UiMessage.Text("Todas las alarmas fueron silenciadas"))
            } else {
                alertRepo.resumeAllPaused()
                _messages.tryEmit(UiMessage.Text("Alarmas reactivadas"))
            }
        }
    }

    fun sendTestNotification() {
        refreshPermissionState()
        val current = ticker.value
        val sent = notificationHelper.showTestNotification(current, settings.value)
        val quote = current?.source?.quoteCurrency ?: settings.value.marketSource.quoteCurrency
        val title = if (current != null) {
            "BTC ${PriceFormatter.formatCurrency(current.price)} $quote"
        } else {
            "Prueba de notificación · BTC Radar"
        }
        val subtitle = if (sent && current != null) {
            "Notificación Android enviada (${PriceFormatter.formatSignedPercent(current.changePercent24h)})"
        } else if (sent) {
            "Notificación Android enviada correctamente"
        } else {
            "Activa los permisos de notificación de Android para recibir avisos reales"
        }
        _testBanner.value = TestBannerState(visible = true, title = title, subtitle = subtitle)
    }

    fun dismissTestBanner() {
        _testBanner.update { it.copy(visible = false) }
    }

    // Simulation mode (isolated test mode, never edits real alerts or real history)
    fun setSimulationEnabled(enabled: Boolean) {
        val currentPrice = ticker.value?.price?.setScale(0, RoundingMode.HALF_UP)?.toPlainString().orEmpty()
        _simulation.value = SimulationState(
            enabled = enabled,
            inputPrice = if (enabled) currentPrice else "",
            lastResultSummary = null
        )
    }

    fun setSimulationInput(raw: String) {
        val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }
        _simulation.update { it.copy(inputPrice = cleaned) }
    }

    fun runSimulationStep(deltaPercent: Double? = null) {
        val base = ticker.value?.price
        if (base == null) {
            _simulation.update {
                it.copy(lastResultSummary = "Espera a recibir un precio real de referencia para simular.")
            }
            return
        }
        val target = if (deltaPercent != null) {
            base.multiply(BigDecimal.valueOf(1.0 + deltaPercent)).setScale(2, RoundingMode.HALF_UP)
        } else {
            PriceFormatter.parsePositiveDecimal(_simulation.value.inputPrice)
        }
        if (target == null) {
            _simulation.update { it.copy(lastResultSummary = "Introduce un precio simulado válido.") }
            return
        }
        _simulation.update { it.copy(inputPrice = PriceFormatter.formatTargetInput(target)) }
        viewModelScope.launch {
            val events = marketRepo.evaluateSimulatedPrice(target)
            val quote = settings.value.marketSource.quoteCurrency
            val summary = if (events.isEmpty()) {
                "Simulación en ${PriceFormatter.formatCurrency(target)} $quote: ninguna alarma activa se cruzó."
            } else {
                "Simulación en ${PriceFormatter.formatCurrency(target)} $quote: ${events.size} alarma(s) simulada(s) disparada(s) sin alterar datos reales."
            }
            _simulation.update { it.copy(lastResultSummary = summary) }
        }
    }

    fun deleteHistoryItem(id: Long) = viewModelScope.launch {
        alertRepo.deleteHistoryItem(id)
    }

    fun clearHistory() = viewModelScope.launch {
        alertRepo.clearHistory()
    }

    class Factory(
        private val appContext: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BtcRadarViewModel(appContext, container) as T
        }
    }
}
