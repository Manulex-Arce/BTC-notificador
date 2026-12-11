package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ChartMode
import com.example.domain.MarketSource
import com.example.domain.MonitoringInterval
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "btc_radar_prefs")

data class UserSettings(
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val lockScreenEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val monitoringInterval: MonitoringInterval = MonitoringInterval.REALTIME,
    val backgroundMonitoringEnabled: Boolean = false,
    val marketSource: MarketSource = MarketSource.BINANCE,
    val amoledDarkTheme: Boolean = true,
    val chartMode: ChartMode = ChartMode.CANDLES,
    val allAlertsMuted: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val LOCK_SCREEN_ENABLED = booleanPreferencesKey("lock_screen_enabled")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val MONITORING_INTERVAL = stringPreferencesKey("monitoring_interval")
        val BACKGROUND_MONITORING = booleanPreferencesKey("background_monitoring")
        val MARKET_SOURCE = stringPreferencesKey("market_source")
        val AMOLED_DARK_THEME = booleanPreferencesKey("amoled_dark_theme")
        val CHART_MODE = stringPreferencesKey("chart_mode")
        val ALL_ALERTS_MUTED = booleanPreferencesKey("all_alerts_muted")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            lockScreenEnabled = prefs[Keys.LOCK_SCREEN_ENABLED] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            monitoringInterval = MonitoringInterval.fromId(prefs[Keys.MONITORING_INTERVAL]),
            backgroundMonitoringEnabled = prefs[Keys.BACKGROUND_MONITORING] ?: false,
            marketSource = MarketSource.fromId(prefs[Keys.MARKET_SOURCE]),
            amoledDarkTheme = prefs[Keys.AMOLED_DARK_THEME] ?: true,
            chartMode = ChartMode.fromId(prefs[Keys.CHART_MODE]),
            allAlertsMuted = prefs[Keys.ALL_ALERTS_MUTED] ?: false
        )
    }

    suspend fun setSoundEnabled(enabled: Boolean) = update { it[Keys.SOUND_ENABLED] = enabled }
    suspend fun setVibrationEnabled(enabled: Boolean) = update { it[Keys.VIBRATION_ENABLED] = enabled }
    suspend fun setLockScreenEnabled(enabled: Boolean) = update { it[Keys.LOCK_SCREEN_ENABLED] = enabled }
    suspend fun setQuietHoursEnabled(enabled: Boolean) = update { it[Keys.QUIET_HOURS_ENABLED] = enabled }
    suspend fun setMonitoringInterval(interval: MonitoringInterval) = update {
        it[Keys.MONITORING_INTERVAL] = interval.id
    }
    suspend fun setBackgroundMonitoringEnabled(enabled: Boolean) = update {
        it[Keys.BACKGROUND_MONITORING] = enabled
    }
    suspend fun setMarketSource(source: MarketSource) = update {
        it[Keys.MARKET_SOURCE] = source.id
    }
    suspend fun setAmoledDarkTheme(enabled: Boolean) = update {
        it[Keys.AMOLED_DARK_THEME] = enabled
    }
    suspend fun setChartMode(mode: ChartMode) = update {
        it[Keys.CHART_MODE] = mode.id
    }
    suspend fun setAllAlertsMuted(muted: Boolean) = update {
        it[Keys.ALL_ALERTS_MUTED] = muted
    }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
