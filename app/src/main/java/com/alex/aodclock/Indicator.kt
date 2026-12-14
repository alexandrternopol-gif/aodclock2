package com.alex.aodclock

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

object Indicator {
    const val NONE = 0
    const val BLUE = 1
    const val GREEN = 2
    const val RED = 3
    var level: Int = NONE
        private set
    var listener: ((Int) -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    @Volatile var suppressedUntil: Long = 0
    fun suppressed(): Boolean = SystemClock.elapsedRealtime() < suppressedUntil
    fun standDown(seconds: Int) {
        suppressedUntil = SystemClock.elapsedRealtime() + seconds * 1000L
        main.post { AodActivity.current?.finish() }
    }
    fun clearAndResume(context: Context) {
        suppressedUntil = 0
        EventLog.add(context, "Call or alarm ended: resuming")
        main.post { ScreenService.instance?.tryLaunchNow() }
    }
    fun set(newLevel: Int) {
        level = newLevel
        main.post { listener?.invoke(newLevel) }
    }
    private var colorCall = Color.rgb(255, 20, 20)
    private var colorSms = Color.rgb(0, 255, 60)
    private var colorOther = Color.rgb(40, 140, 255)
    fun loadColors(context: Context) {
        val p = context.getSharedPreferences("aod", Context.MODE_PRIVATE)
        colorCall = p.getInt("color_call", Color.rgb(255, 20, 20))
        colorSms = p.getInt("color_sms", Color.rgb(0, 255, 60))
        colorOther = p.getInt("color_other", Color.rgb(40, 140, 255))
    }
    fun colorOf(level: Int): Int = when (level) {
        RED -> colorCall
        GREEN -> colorSms
        BLUE -> colorOther
        else -> Color.TRANSPARENT
    }
}
