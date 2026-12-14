package com.alex.aodclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** После перезагрузки телефона запускает слежение за экраном, если оно было включено. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("aod", Context.MODE_PRIVATE)
            val on = prefs.getBoolean("show_clock", true) || prefs.getBoolean("show_led", false)
            if (on) {
                context.startForegroundService(Intent(context, ScreenService::class.java))
            }
        }
    }
}
