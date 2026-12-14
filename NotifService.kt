package com.alex.aodclock

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {

    private val callApps = setOf(
        "com.google.android.dialer",
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.android.server.telecom",
        "com.android.phone",
        "com.miui.voip"
    )

    private val smsApps = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging",
        "com.android.messaging",
        "com.miui.mms"
    )

    override fun onListenerConnected() {
        EventLog.add(this, "Notification listener connected")
        refresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != packageName && isCallOrAlarm(sbn)) {
            EventLog.add(this, "Standing down: ${sbn.packageName} (${sbn.notification.category})")
            // Короткая подстраховка: если не придёт сигнал об окончании, часы сами
            // вернутся через полторы минуты. Обычно же они вернутся сразу — см. onNotificationRemoved.
            Indicator.standDown(90)
        }
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName != packageName && isCallOrAlarm(sbn)) {
            Indicator.clearAndResume(this)
        }
        refresh()
    }

    override fun onListenerDisconnected() {
        Indicator.set(Indicator.NONE)
    }

    private fun isCallOrAlarm(sbn: StatusBarNotification): Boolean {
        val cat = sbn.notification.category
        val pkg = sbn.packageName
        return cat == Notification.CATEGORY_ALARM ||
                cat == Notification.CATEGORY_CALL ||
                pkg.contains("deskclock") || pkg.contains("clockpackage") ||
                pkg in callApps
    }

    private fun refresh() {
        val list = try {
            activeNotifications
        } catch (e: Exception) {
            null
        } ?: return

        var level = Indicator.NONE
        for (sbn in list) {
            if (sbn.packageName == packageName) continue
            val n = sbn.notification
            // Постоянные (музыка, навигация, зарядка и т.п.) игнорируем
            if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) continue
            level = maxOf(level, classify(sbn))
        }
        Indicator.set(level)
    }

    private fun classify(sbn: StatusBarNotification): Int {
        val pkg = sbn.packageName
        val cat = sbn.notification.category
        return when {
            cat == Notification.CATEGORY_CALL || cat == "missed_call" || pkg in callApps -> Indicator.RED
            pkg in smsApps -> Indicator.GREEN
            else -> Indicator.BLUE
        }
    }
}
