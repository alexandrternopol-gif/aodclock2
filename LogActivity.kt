package com.alex.aodclock

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Показывает журнал событий. Нужен для разбора сбоев. */
class LogActivity : Activity() {

    private lateinit var body: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(14, 15, 18))
            setPadding(dp(12), dp(24), dp(12), dp(12))
        }

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = getString(R.string.log_copy)
            isAllCaps = false
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("log", EventLog.read(this@LogActivity)))
                Toast.makeText(this@LogActivity, getString(R.string.log_copied), Toast.LENGTH_SHORT).show()
            }
        })
        buttons.addView(Button(this).apply {
            text = getString(R.string.log_clear)
            isAllCaps = false
            setOnClickListener {
                EventLog.clear(this@LogActivity)
                body.text = EventLog.read(this@LogActivity)
            }
        })
        root.addView(buttons)

        body = TextView(this).apply {
            text = EventLog.read(this@LogActivity)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.rgb(210, 214, 222))
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setTextIsSelectable(true)
        }
        root.addView(ScrollView(this).apply { addView(body) })

        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                val b = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                v.setPadding(b.left + dp(12), b.top + dp(24), b.right + dp(12), b.bottom + dp(12))
                insets
            }
        }
        setContentView(root)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
