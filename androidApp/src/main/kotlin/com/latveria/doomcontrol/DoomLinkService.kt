package com.latveria.doomcontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/**
 * Servizio in primo piano che tiene vivo il collegamento con le luci
 * quando lo schermo è spento o l'app è in secondo piano.
 * Mostra una notifica fissa finché le luci sono collegate.
 */
class DoomLinkService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()

        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Occhi di Doom attivi")
            .setContentText("LATVERIA CONTROL mantiene il collegamento con le luci")
            .setContentIntent(open)
            .setOngoing(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            DoomLink.status.value = "Servizio in primo piano non avviato: ${e.message}"
            stopSelf()
            return START_NOT_STICKY
        }

        // Le animazioni devono continuare anche a schermo spento.
        if (wakeLock == null) {
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = power.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Latveria:DoomLink"
            ).apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // al massimo 6 ore
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        try {
            wakeLock?.release()
        } catch (_: Exception) {}
        wakeLock = null
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "Collegamento luci",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    companion object {
        private const val CHANNEL = "latveria_link"
        private const val NOTIFICATION_ID = 1666

        fun start(context: Context) {
            try {
                context.startForegroundService(
                    Intent(context, DoomLinkService::class.java)
                )
            } catch (e: Exception) {
                DoomLink.status.value = "Servizio non avviato: ${e.message}"
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DoomLinkService::class.java))
        }
    }
}
