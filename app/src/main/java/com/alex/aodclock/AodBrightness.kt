package com.alex.aodclock

import android.animation.ValueAnimator
import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** Ambient-light response only for the AOD window. No WRITE_SETTINGS access.
 * Register only for a started AOD activity so the sensor is not kept active by
 * the background service. A few lux of sensor noise cannot trigger flicker. */
internal class AodBrightness(private val activity: Activity) : SensorEventListener {
    companion object {
        private val lux = floatArrayOf(0f,1f,5f,20f,70f,200f,700f,2500f,10000f)
        private val level = floatArrayOf(.015f,.020f,.035f,.065f,.11f,.19f,.30f,.43f,.58f)
        internal fun brightnessFor(l: Float): Float {
            val x=l.coerceAtLeast(0f)
            for (i in 1 until lux.size) if (x<=lux[i]) {
                val t=(ln(1f+x)-ln(1f+lux[i-1]))/(ln(1f+lux[i])-ln(1f+lux[i-1]))
                return level[i-1]+(level[i]-level[i-1])*t
            }
            return level.last()
        }
    }
    private val manager = activity.getSystemService(SensorManager::class.java)
    private var listening=false
    private var current=.065f
    private var target=-1f
    private var animator: ValueAnimator?=null
    fun start() {
        if(listening)return
        val sensor=manager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if(sensor==null) {
            setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
            EventLog.add(activity,"AOD brightness: no light sensor; using system brightness")
            return
        }
        // Safe initial level: prevents a bright flash when waking in the dark.
        current=.065f;target=-1f
        setWindowBrightness(current)
        listening=manager?.registerListener(this,sensor,SensorManager.SENSOR_DELAY_NORMAL)==true
        if(!listening) {
            setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
            EventLog.add(activity,"AOD brightness: light sensor unavailable; using system brightness")
        } else {
            EventLog.add(activity,"AOD brightness: light sensor active")
        }
    }
    fun stop() {
        listening=false
        manager?.unregisterListener(this)
        animator?.cancel();animator=null
        setWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
    }
    override fun onAccuracyChanged(sensor: Sensor?,accuracy: Int) {}
    override fun onSensorChanged(event: SensorEvent?) {
        if(!listening || event?.sensor?.type!=Sensor.TYPE_LIGHT)return
        val measured=event.values.firstOrNull() ?: return
        if(!measured.isFinite() || measured<0f)return
        val next=brightnessFor(measured)
        val first=target<0f
        if(!first && abs(next-target)<maxOf(.006f,target*.08f))return
        target=next
        if(first)EventLog.add(activity,"AOD brightness: ${measured.roundToInt()} lux, ${(next*100).roundToInt()}% window level")
        animator?.cancel()
        animator=ValueAnimator.ofFloat(current,next).apply {
            duration=if(next<current)650L else 450L
            interpolator=DecelerateInterpolator()
            addUpdateListener { a ->
                if(listening) {
                    current=a.animatedValue as Float
                    setWindowBrightness(current)
                }
            }
            start()
        }
    }
    private fun setWindowBrightness(value: Float) {
        val w=activity.window
        val attrs=w.attributes
        if(abs(attrs.screenBrightness-value)<.0005f)return
        attrs.screenBrightness=value
        w.attributes=attrs
    }
}
