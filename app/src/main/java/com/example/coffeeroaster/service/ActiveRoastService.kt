package com.example.coffeeroaster.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.coffeeroaster.MainActivity
import com.example.coffeeroaster.data.roast.ActiveRoastManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ActiveRoastService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private lateinit var activeRoastManager: ActiveRoastManager

    companion object {
        const val CHANNEL_ID = "active_roast_channel"
        const val NOTIFICATION_ID = 800

        fun startService(context: Context) {
            val intent = Intent(context, ActiveRoastService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, ActiveRoastService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        activeRoastManager = ActiveRoastManager.getInstance(applicationContext)

        startForeground(NOTIFICATION_ID, buildNotification("Roasting Session Active", "00:00 • Starting"))

        serviceScope.launch {
            activeRoastManager.state.collectLatest { state ->
                if (!state.isActive) {
                    stopSelf()
                } else {
                    val statusText = if (state.isCooling) {
                        "COOLING • ${state.formattedCoolingDuration} (Roast: ${state.formattedRoastDuration})"
                    } else {
                        "${state.formattedRoastDuration} • Fan: ${state.currentFan}, Power: ${state.currentPower}"
                    }
                    val notification = buildNotification("Roasting: ${state.beanNameSnapshot}", statusText)
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(NOTIFICATION_ID, notification)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Roasting Session",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress during live coffee roasting"
                setSound(null, null)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, text: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_compass)
        .setContentTitle(title)
        .setContentText(text)
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()
}
