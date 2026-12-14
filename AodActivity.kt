package com.alex.aodclock

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/** Экран часов: чёрный фон, тусклые цифры, яркий светодиод. Без меню. */
class AodActivity : Activity() {

    companion object {
        @Volatile
        var alive = false

        @Volatile
        var current: AodActivity? = null
    }

    private val born = SystemClock.elapsedRealtime()

    private lateinit var scene: AodSceneView
    private lateinit var dot: View
    private lateinit var dotShape: GradientDrawable
    private var pulse: ObjectAnimator? = null
    private var preview = false
    private var ledEnabled = true
    private val previewHandler = Handler(Looper.getMainLooper())
    private var previewLevel = Indicator.RED
    private val previewStep = object : Runnable {
        override fun run() {
            previewLevel = when (previewLevel) {
                Indicator.RED -> Indicator.GREEN
                Indicator.GREEN -> Indicator.BLUE
                else -> Indicator.RED
            }
            applyIndicator(Indicator.level)
            previewHandler.postDelayed(this, 4000)
        }
    }
    private val tick = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = updateClock()
    }

    // Пользователь включил экран кнопкой: закрываемся, под нами экран блокировки.
    // Первые доли секунды игнорируем: это включение экрана нами самими.
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (SystemClock.elapsedRealtime() - born > 700) {
                EventLog.add(this@AodActivity, "Screen turned on: closing clock")
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        alive = true
        current = this
        EventLog.add(this, "Clock opened")
        preview = intent.getBooleanExtra("preview", false)
        Indicator.loadColors(this)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Занимаем весь экран до самого верха, без полосы под статус-бар и вырез камеры
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        }
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val prefs = getSharedPreferences("aod", MODE_PRIVATE)
        val ledSize = dp(prefs.getInt("led_size", 14))     // диаметр светодиода с ореолом
        val ledTop = dp(prefs.getInt("led_top", 16))       // центр от верхнего края
        val ledRight = dp(prefs.getInt("led_right", 16))   // центр от правого края
        val showClock = prefs.getBoolean("show_clock", true)
        val showLed = prefs.getBoolean("show_led", false)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            // Касания экрана игнорируются: часы не должны реагировать на тап в кармане
        }

        scene = AodSceneView(this).apply {
            visibility = if (showClock || preview) View.VISIBLE else View.GONE
        }
        root.addView(
            scene,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        ledEnabled = showLed || preview

        // Светодиод: простая сплошная точка
        dotShape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
        }
        dot = View(this).apply { background = dotShape }
        root.addView(
            dot,
            FrameLayout.LayoutParams(ledSize, ledSize, Gravity.TOP or Gravity.END).apply {
                topMargin = ledTop - ledSize / 2
                rightMargin = ledRight - ledSize / 2
            }
        )

        setContentView(root)
        hideSystemBars()
        registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(tick, IntentFilter(Intent.ACTION_TIME_TICK))
        Indicator.listener = { applyIndicator(it) }
        applyIndicator(Indicator.level)
        updateClock()
        if (preview) previewHandler.postDelayed(previewStep, 4000)
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(tick)
        Indicator.listener = null
        pulse?.cancel()
        pulse = null
        previewHandler.removeCallbacksAndMessages(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        alive = false
        if (current === this) current = null
        EventLog.add(this, "Clock closed")
        unregisterReceiver(screenOn)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun updateClock() {
        val pattern = if (DateFormat.is24HourFormat(this)) "HH:mm" else "hh:mm"
        scene.setClockText(java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date()))

        // Сдвиг всей сцены раз в минуту против выгорания OLED.
        val s = dp(4).toFloat()
        scene.translationX = Random.nextFloat() * 2 * s - s
        scene.translationY = Random.nextFloat() * 2 * s - s
        val d = dp(2).toFloat()
        dot.translationX = Random.nextFloat() * 2 * d - d
        dot.translationY = Random.nextFloat() * 2 * d - d
    }

    private fun applyIndicator(realLevel: Int) {
        pulse?.cancel()
        pulse = null
        // В режиме проверки по очереди показываем все три цвета
        val level = if (preview) previewLevel else realLevel
        if (!ledEnabled || level == Indicator.NONE) {
            dot.visibility = View.INVISIBLE
            return
        }

        dotShape.setColor(Indicator.colorOf(level))
        dot.visibility = View.VISIBLE

        // Плавное «дыхание», как у светодиода: нарастает, горит, гаснет, пауза
        val smooth = AccelerateDecelerateInterpolator()
        val fadeIn = Keyframe.ofFloat(0.25f, 1f).apply { interpolator = smooth }
        val fadeOut = Keyframe.ofFloat(0.6f, 0f).apply { interpolator = smooth }
        val holder = PropertyValuesHolder.ofKeyframe(
            "alpha",
            Keyframe.ofFloat(0f, 0f),
            fadeIn,
            Keyframe.ofFloat(0.35f, 1f),
            fadeOut,
            Keyframe.ofFloat(1f, 0f)
        )
        pulse = ObjectAnimator.ofPropertyValuesHolder(dot, holder).apply {
            duration = 3200
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
