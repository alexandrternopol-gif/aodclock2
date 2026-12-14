package com.alex.aodclock

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Экран настроек приложения. Сами часы живут в AodActivity. */
class MainActivity : Activity() {

    private val bgColor = Color.rgb(14, 15, 18)
    private val cardBg = Color.rgb(26, 28, 34)
    private val textMain = Color.rgb(236, 238, 242)
    private val textDim = Color.rgb(150, 156, 168)
    private val accent = Color.rgb(61, 123, 255)
    private val okColor = Color.rgb(60, 220, 110)
    private val badColor = Color.rgb(255, 130, 90)

    // Простая палитра для цветов светодиода
    private val palette = intArrayOf(
        Color.rgb(255, 20, 20),   // красный
        Color.rgb(255, 220, 0),   // жёлтый
        Color.rgb(0, 255, 60),    // зелёный
        Color.rgb(40, 140, 255),  // синий
        Color.WHITE               // белый
    )

    private lateinit var clockSwitch: Switch
    private lateinit var ledSwitch: Switch
    private lateinit var stNotif: TextView
    private lateinit var stOverlay: TextView
    private lateinit var stBattery: TextView
    private var updating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("aod", MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(32), dp(16), dp(32))
        }

        root.addView(tv("AOD Clock", 30f, textMain, bold = true))
        root.addView(
            tv(getString(R.string.subtitle), 15f, textDim)
                .apply { setPadding(0, dp(4), 0, dp(20)) }
        )

        // ---------- Работа ----------
        root.addView(sectionTitle(getString(R.string.sec_work)))
        val work = card()
        clockSwitch = Switch(this).apply {
            text = getString(R.string.sw_show_clock)
            setTextColor(textMain)
            textSize = 17f
            setOnCheckedChangeListener { _, on ->
                if (!updating) {
                    prefs.edit().putBoolean("show_clock", on).apply()
                    applyEnabled()
                }
            }
        }
        work.addView(clockSwitch)
        work.addView(divider())
        ledSwitch = Switch(this).apply {
            text = getString(R.string.sw_show_led)
            setTextColor(textMain)
            textSize = 17f
            setOnCheckedChangeListener { _, on ->
                if (!updating) {
                    prefs.edit().putBoolean("show_led", on).apply()
                    applyEnabled()
                }
            }
        }
        work.addView(ledSwitch)
        work.addView(
            tv(getString(R.string.work_desc), 13f, textDim)
                .apply { setPadding(0, dp(6), 0, 0) }
        )
        root.addView(work)

        // ---------- Разрешения ----------
        root.addView(sectionTitle(getString(R.string.sec_perms)))
        val perms = card()
        stNotif = tv("", 13f, textDim)
        stOverlay = tv("", 13f, textDim)
        stBattery = tv("", 13f, textDim)
        perms.addView(
            permRow(
                getString(R.string.perm_notif_title),
                getString(R.string.perm_notif_desc),
                stNotif
            ) { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        )
        perms.addView(divider())
        perms.addView(
            permRow(
                getString(R.string.perm_overlay_title),
                getString(R.string.perm_overlay_desc),
                stOverlay
            ) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        )
        perms.addView(divider())
        perms.addView(
            permRow(
                getString(R.string.perm_bg_title),
                getString(R.string.perm_bg_desc),
                stBattery
            ) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        )
        root.addView(perms)

        // ---------- Светодиод ----------
        root.addView(sectionTitle(getString(R.string.sec_led)))
        val led = card()
        led.addView(colorRow(getString(R.string.color_call), "color_call", palette[0]))
        led.addView(colorRow(getString(R.string.color_sms), "color_sms", palette[2]))
        led.addView(colorRow(getString(R.string.color_other), "color_other", palette[3]))
        led.addView(divider())
        led.addView(slider(getString(R.string.slider_size), "led_size", 6, 40, 14))
        led.addView(slider(getString(R.string.slider_top), "led_top", 0, 100, 16))
        led.addView(slider(getString(R.string.slider_right), "led_right", 0, 100, 16))

        led.addView(primaryButton(getString(R.string.btn_test)) {
            startActivity(
                Intent(this@MainActivity, AodActivity::class.java).putExtra("preview", true)
            )
        })
        root.addView(led)

        // ---------- Низ ----------
        root.addView(
            tv(getString(R.string.sys_settings), 13f, textDim).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        )
        root.addView(
            tv(getString(R.string.log_link), 13f, textDim).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(12))
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, LogActivity::class.java))
                }
            }
        )
        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        root.addView(
            tv(getString(R.string.version, ver), 12f, textDim).apply { gravity = Gravity.CENTER }
        )

        val scroll = ScrollView(this).apply {
            setBackgroundColor(bgColor)
            addView(root)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                v.setPadding(b.left, b.top, b.right, b.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences("aod", MODE_PRIVATE)
        updating = true
        clockSwitch.isChecked = prefs.getBoolean("show_clock", true)
        ledSwitch.isChecked = prefs.getBoolean("show_led", false)
        updating = false

        mark(stNotif, isListenerEnabled())
        mark(stOverlay, Settings.canDrawOverlays(this))
        val pm = getSystemService(PowerManager::class.java)
        mark(stBattery, pm.isIgnoringBatteryOptimizations(packageName))

        // На первом запуске включаем службу часов автоматически, если она ещё не запущена.
        if (ScreenService.instance == null && prefs.getBoolean("show_clock", true)) {
            applyEnabled()
        }
    }

    // ---------- логика ----------

    private fun applyEnabled() {
        val prefs = getSharedPreferences("aod", MODE_PRIVATE)
        val on = prefs.getBoolean("show_clock", true) || prefs.getBoolean("show_led", false)
        if (on) {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            startForegroundService(Intent(this, ScreenService::class.java))
        } else {
            stopService(Intent(this, ScreenService::class.java))
        }
    }

    private fun isListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat?.contains(packageName) == true
    }

    private fun mark(v: TextView, ok: Boolean) {
        v.text = getString(if (ok) R.string.status_on else R.string.status_off)
        v.setTextColor(if (ok) okColor else badColor)
    }

    // ---------- элементы интерфейса ----------

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun sectionTitle(t: String): TextView =
        tv(t, 12f, textDim).apply {
            letterSpacing = 0.1f
            setPadding(dp(4), dp(8), 0, dp(6))
        }

    private fun card(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

    private fun divider(): View =
        View(this).apply {
            setBackgroundColor(Color.rgb(44, 47, 56))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
        }

    private fun permRow(
        title: String,
        desc: String,
        status: TextView,
        action: () -> Unit
    ): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            isClickable = true
            setOnClickListener { action() }
            addView(tv(title, 16f, textMain))
            addView(tv(desc, 13f, textDim).apply { setPadding(0, dp(2), 0, dp(4)) })
            addView(status)
        }

    /** Строка выбора цвета: название и ряд цветных кружков. */
    private fun colorRow(title: String, key: String, def: Int): LinearLayout {
        val prefs = getSharedPreferences("aod", MODE_PRIVATE)
        var selected = prefs.getInt(key, def)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        box.addView(tv(title, 14f, textMain))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(2))
        }
        val shapes = ArrayList<GradientDrawable>()

        fun refresh() {
            for (i in shapes.indices) {
                shapes[i].setStroke(if (palette[i] == selected) dp(3) else 0, Color.WHITE)
            }
        }

        for (c in palette) {
            val shape = GradientDrawable().apply {
                this.shape = GradientDrawable.OVAL
                setColor(c)
            }
            shapes.add(shape)
            val swatch = View(this).apply {
                background = shape
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                    rightMargin = dp(9)
                }
                setOnClickListener {
                    selected = c
                    prefs.edit().putInt(key, c).apply()
                    refresh()
                }
            }
            row.addView(swatch)
        }
        refresh()
        box.addView(row)
        return box
    }

    private fun slider(title: String, key: String, lo: Int, hi: Int, def: Int): LinearLayout {
        val prefs = getSharedPreferences("aod", MODE_PRIVATE)
        val value = prefs.getInt(key, def)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val label = tv("$title: $value", 14f, textMain)
        val bar = SeekBar(this).apply {
            this.max = hi - lo
            progress = value - lo
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    label.text = "$title: ${p + lo}"
                    prefs.edit().putInt(key, p + lo).apply()
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(label)
        box.addView(bar)
        return box
    }

    private fun primaryButton(t: String, action: () -> Unit): Button =
        Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
            ).apply { topMargin = dp(18) }
        }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
