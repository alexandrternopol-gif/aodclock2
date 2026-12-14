package com.alex.aodclock

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Простой журнал событий приложения, чтобы разбирать сбои по времени. */
object EventLog {
    private const val FILE = "events.log"
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    @Synchronized
    fun add(context: Context, msg: String) {
        try {
            val f = File(context.filesDir, FILE)
            if (f.exists() && f.length() > 60_000) {
                val keep = f.readLines().takeLast(200)
                f.writeText(keep.joinToString("\n") + "\n")
            }
            f.appendText("${fmt.format(Date())}  $msg\n")
        } catch (e: Exception) {
            // журнал не должен ломать приложение
        }
    }

    @Synchronized
    fun read(context: Context): String = try {
        val f = File(context.filesDir, FILE)
        if (f.exists()) f.readLines().takeLast(300).joinToString("\n") else "Log is empty"
    } catch (e: Exception) {
        "Could not read the log"
    }

    @Synchronized
    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE).delete()
        } catch (e: Exception) {
        }
    }
}
