package com.example.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.BtcRadarApplication
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PriceMonitorService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as BtcRadarApplication
        val container = app.container
        val initialNotif = container.notificationHelper.buildMonitoringNotification(
            activeCount = 0,
            ticker = container.marketRepository.ticker.value
        )

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.SERVICE_NOTIFICATION_ID,
                    initialNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NotificationHelper.SERVICE_NOTIFICATION_ID, initialNotif)
            }
            true
        }.getOrDefault(false)

        if (!startedForeground) {
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        container.marketRepository.start()

        observerJob?.cancel()
        observerJob = serviceScope.launch {
            var lastPostedAt = 0L
            var lastCount = -1
            combine(
                container.alertRepository.activeCount,
                container.marketRepository.ticker
            ) { count, ticker -> count to ticker }
                .collect { (count, ticker) ->
                    val now = System.currentTimeMillis()
                    if (count != lastCount || now - lastPostedAt >= 2_000L) {
                        lastCount = count
                        lastPostedAt = now
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(
                            NotificationHelper.SERVICE_NOTIFICATION_ID,
                            container.notificationHelper.buildMonitoringNotification(count, ticker)
                        )
                    }
                }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context): Boolean {
            return runCatching {
                val intent = Intent(context, PriceMonitorService::class.java)
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PriceMonitorService::class.java))
            _isRunning.value = false
        }
    }
}
