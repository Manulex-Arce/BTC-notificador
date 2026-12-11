package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.UserSettings
import com.example.domain.AlertDirection
import com.example.domain.MarketSource
import com.example.domain.PriceFormatter
import com.example.domain.TickerSnapshot
import com.example.domain.TriggeredAlertEvent
import java.math.BigDecimal

class NotificationHelper(private val context: Context) {
    companion object {
        const val CHANNEL_UP = "btc_alerts_up"
        const val CHANNEL_DOWN = "btc_alerts_down"
        const val CHANNEL_SERVICE = "btc_monitor_status"

        const val SERVICE_NOTIFICATION_ID = 1001
        const val TEST_NOTIFICATION_ID = 1002
        const val EXTRA_NAV_DESTINATION = "extra_nav_destination"
        const val EXTRA_ALERT_ID = "extra_alert_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        const val ACTION_DISABLE_ALERT = "com.aistudio.btcradar.ACTION_DISABLE_ALERT"
        const val ACTION_STOP_SERVICE = "com.aistudio.btcradar.ACTION_STOP_SERVICE"
    }

    private val vibrationPattern = longArrayOf(0L, 260L, 140L, 320L)

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val upChannel = NotificationChannel(
            CHANNEL_UP,
            context.getString(R.string.channel_up_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_up_desc)
            enableVibration(true)
            vibrationPattern = this@NotificationHelper.vibrationPattern
            setSound(alarmSound, audioAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableLights(true)
        }

        val downChannel = NotificationChannel(
            CHANNEL_DOWN,
            context.getString(R.string.channel_down_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_down_desc)
            enableVibration(true)
            vibrationPattern = this@NotificationHelper.vibrationPattern
            setSound(alarmSound, audioAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableLights(true)
        }

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.channel_service_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_service_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(listOf(upChannel, downChannel, serviceChannel))
    }

    fun hasNotificationPermission(): Boolean {
        val enabledInSystem = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!enabledInSystem) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildMonitoringNotification(activeCount: Int, ticker: TickerSnapshot?): Notification {
        ensureChannels()
        val openIntent = createOpenAppIntent("chart", 101)
        val stopIntent = Intent(context, AlertActionReceiver::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertsSummary = if (activeCount == 1) {
            context.getString(R.string.notif_service_body_one)
        } else {
            context.getString(R.string.notif_service_body_many, activeCount)
        }
        val contentText = if (ticker != null) {
            val formatted = PriceFormatter.formatCurrency(ticker.price)
            "$formatted ${ticker.source.quoteCurrency} · $alertsSummary"
        } else {
            alertsSummary
        }

        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_btc)
            .setContentTitle(context.getString(R.string.notif_service_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(0, context.getString(R.string.notif_action_stop_service), stopPendingIntent)
            .build()
    }

    fun showTriggeredAlert(event: TriggeredAlertEvent, settings: UserSettings): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()
        val alert = event.alert
        val isUp = AlertDirection.fromId(alert.direction) == AlertDirection.UP
        val channelId = if (isUp) CHANNEL_UP else CHANNEL_DOWN
        val notificationId = (2000 + (alert.id % 50000L)).toInt()

        val targetFormatted = PriceFormatter.formatTargetDisplay(
            alert.targetPrice.toBigDecimalOrNull() ?: BigDecimal.ZERO
        )
        val currentFormatted = PriceFormatter.formatCurrency(event.triggeredPrice)
        val quote = alert.quoteCurrency
        val prefix = if (event.isSimulation) "[SIMULACIÓN] " else ""
        val baseTitle = if (alert.label.isNotBlank()) {
            "$prefix${alert.label}"
        } else if (isUp) {
            "$prefix${context.getString(R.string.notif_up_title)}"
        } else {
            "$prefix${context.getString(R.string.notif_down_title)}"
        }

        val verb = if (isUp) "superó" else "bajó de"
        val reconnectNote = if (event.detectedAfterReconnect) "\nDetectada tras reconexión." else ""
        val shortLine = "BTC $verb $targetFormatted $quote · Actual: $currentFormatted"
        val expandedText = "Precio objetivo: $targetFormatted $quote\n" +
            "Precio actual: $currentFormatted $quote\n" +
            "Mercado: ${MarketSource.fromId(alert.marketSource).pairLabel}" +
            reconnectNote +
            "\nNotificador by Manulex"

        val openChartIntent = createOpenAppIntent("chart", notificationId)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_btc)
            .setContentTitle(baseTitle)
            .setContentText(shortLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(
                if (settings.lockScreenEnabled) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setVisibility(
                if (settings.lockScreenEnabled) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_PRIVATE
            )
            .setContentIntent(openChartIntent)
            .addAction(0, context.getString(R.string.notif_action_chart), openChartIntent)

        if (!event.isSimulation && alert.isRepeating) {
            val disableIntent = Intent(context, AlertActionReceiver::class.java).apply {
                action = ACTION_DISABLE_ALERT
                putExtra(EXTRA_ALERT_ID, alert.id)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val disablePending = PendingIntent.getBroadcast(
                context,
                notificationId + 50001,
                disableIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.notif_action_disable), disablePending)
        }

        if (!settings.soundEnabled && !settings.vibrationEnabled) {
            builder.setSilent(true)
        } else {
            if (!settings.soundEnabled) builder.setSound(null)
            if (settings.vibrationEnabled) builder.setVibrate(vibrationPattern)
            else builder.setVibrate(longArrayOf(0L))
        }

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showTestNotification(ticker: TickerSnapshot?, settings: UserSettings): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()
        val openIntent = createOpenAppIntent("chart", TEST_NOTIFICATION_ID)
        val body = if (ticker != null) {
            "Precio actual: ${PriceFormatter.formatCurrency(ticker.price)} ${ticker.source.quoteCurrency} " +
                "(${PriceFormatter.formatSignedPercent(ticker.changePercent24h)}). " +
                "Notificador by Manulex."
        } else {
            context.getString(R.string.notif_test_body)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_UP)
            .setSmallIcon(R.drawable.ic_notification_btc)
            .setContentTitle(context.getString(R.string.notif_test_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(
                if (settings.lockScreenEnabled) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_PRIVATE
            )
            .setContentIntent(openIntent)

        if (!settings.soundEnabled && !settings.vibrationEnabled) {
            builder.setSilent(true)
        } else if (settings.vibrationEnabled) {
            builder.setVibrate(vibrationPattern)
        }

        return try {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun createOpenAppIntent(destination: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_DESTINATION, destination)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
