package com.alex.aodclock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

/** Следит за выключением экрана и запускает часы. Работает в фоне. */
class ScreenService : Service() {

    companion object {
        @Volatile
        var instance: ScreenService? = null
    }

    private val handler = Handler(Looper.getMainLooper())

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                val wasShowing = AodActivity.alive
                EventLog.add(this@ScreenService, "Screen off (clock open: $wasShowing)")
                if (!wasShowing) {
                    val pm = getSystemService(PowerManager::class.java)
                    pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "aodclock:screen-off"
                    ).acquire(5000L)
                    handler.postDelayed({ launchAod() }, 500)
                }
                // Кнопка питания просто гасит часы, как обычный экран. Принудительное
                // пробуждение экрана системными трюками ненадёжно на многих телефонах
                // и было убрано.
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("aod", "AOD Clock", NotificationManager.IMPORTANCE_MIN)
        )
        val n = Notification.Builder(this, "aod")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.service_running))
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        instance = this
        EventLog.add(this, "Service started")
    }

    /** Вызывается, когда звонок или будильник закончились: пробуем включить часы сразу. */
    fun tryLaunchNow() {
        handler.postDelayed({ launchAod() }, 300)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(receiver)
        if (instance === this) instance = null
        EventLog.add(this, "Service stopped")
    }

    private fun launchAod() {
        val prefs = getSharedPreferences("aod", MODE_PRIVATE)
        if (!prefs.getBoolean("show_clock", true) && !prefs.getBoolean("show_led", false)) {
            EventLog.add(this, "Skip: both clock and LED are turned off")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            EventLog.add(this, "Skip: no overlay permission")
            return
        }
        if (Indicator.suppressed()) {
            EventLog.add(this, "Skip: standing down for alarm or call")
            return
        }
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isInteractive) {
            EventLog.add(this, "Skip: screen already on")
            return
        }
        EventLog.add(this, "Launching clock")
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aodclock:launch").acquire(5000)
        startActivity(
            Intent(this, AodActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
