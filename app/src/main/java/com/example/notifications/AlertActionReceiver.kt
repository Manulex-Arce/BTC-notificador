package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.BtcRadarApplication
import com.example.service.PriceMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? BtcRadarApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    NotificationHelper.ACTION_DISABLE_ALERT -> {
                        val alertId = intent.getLongExtra(NotificationHelper.EXTRA_ALERT_ID, -1L)
                        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
                        if (alertId > 0L) {
                            app.container.alertRepository.pauseAlert(alertId)
                        }
                        if (notifId > 0) {
                            NotificationManagerCompat.from(context).cancel(notifId)
                        }
                    }
                    NotificationHelper.ACTION_STOP_SERVICE -> {
                        app.container.preferencesRepository.setBackgroundMonitoringEnabled(false)
                        PriceMonitorService.stop(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
