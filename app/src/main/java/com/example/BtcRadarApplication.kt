package com.example

import android.app.Application
import android.content.Context
import com.example.data.local.BtcRadarDatabase
import com.example.data.network.MarketDataClient
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AlertRepository
import com.example.data.repository.MarketRepository
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: BtcRadarDatabase = BtcRadarDatabase.getInstance(appContext)
    val preferencesRepository = UserPreferencesRepository(appContext)
    val notificationHelper = NotificationHelper(appContext).apply { ensureChannels() }
    val marketDataClient = MarketDataClient()
    val alertRepository = AlertRepository(
        alertDao = database.priceAlertDao(),
        historyDao = database.alertHistoryDao()
    )
    val marketRepository = MarketRepository(
        context = appContext,
        client = marketDataClient,
        cachedTickerDao = database.cachedTickerDao(),
        alertRepository = alertRepository,
        preferencesRepository = preferencesRepository,
        notificationHelper = notificationHelper,
        appScope = appScope
    )
}

class BtcRadarApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.marketRepository.start()
    }
}
