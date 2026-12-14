package com.alex.aodclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.os.Handler
import android.os.Looper
import java.util.Locale

/**
 * Единая сцена 360x640: цифровые часы рисуются позади оригинальной анимации,
 * а две точки двоеточия — поверх персонажа, как в исходной GIF.
 */
class AodSceneView(context: Context) : View(context) {
    companion object {
        private const val FRAME_COUNT = 30
        private const val FRAME_DELAY_MS = 100L
        private const val DESIGN_W = 360f
        private const val DESIGN_H = 640f
    }

    private val handler = Handler(Looper.getMainLooper())
    private var frameIndex = 0
    private var frameBitmap: Bitmap? = null
    private var clockText = "12:34"
    private var animationRunning = false

    private val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val colonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(9f, 0f, 0f, Color.WHITE)
    }
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val designRect = RectF(0f, 0f, DESIGN_W, DESIGN_H)

    private val frameTick = object : Runnable {
        override fun run() {
            if (!animationRunning || !isAttachedToWindow) return
            frameIndex = (frameIndex + 1) % FRAME_COUNT
            loadFrame(frameIndex)
            invalidate()
            handler.postDelayed(this, FRAME_DELAY_MS)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        // setShadowLayer для семисегментного свечения надёжнее работает на software canvas.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        loadFrame(0)
    }

    fun setClockText(value: String) {
        if (clockText != value) {
            clockText = value
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animationRunning = true
        handler.removeCallbacks(frameTick)
        handler.postDelayed(frameTick, FRAME_DELAY_MS)
    }

    override fun onDetachedFromWindow() {
        animationRunning = false
        handler.removeCallbacks(frameTick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        val scale = minOf(width / DESIGN_W, height / DESIGN_H)
        val dx = (width - DESIGN_W * scale) / 2f
        val dy = (height - DESIGN_H * scale) / 2f
        val save = canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)

        // 1) Цифры часов находятся позади персонажа.
        drawClock(canvas)

        // 2) Оригинальный вырезанный персонаж — поверх сегментов часов.
        frameBitmap?.let { canvas.drawBitmap(it, null, designRect, imagePaint) }

        // 3) В исходной GIF точки двоеточия лежат поверх одежды персонажа.
        canvas.drawCircle(156f, 279f, 8f, colonPaint)
        canvas.drawCircle(156f, 337f, 8f, colonPaint)

        canvas.restoreToCount(save)
    }

    private fun drawClock(canvas: Canvas) {
        val digits = clockText.filter { it.isDigit() }
        if (digits.length != 4) return
        val xs = floatArrayOf(16f, 60f, 198f, 286f)
        for (i in 0 until 4) {
            val w = if (i == 0) 44f else 56f
            drawDigit(canvas, xs[i], 247f, w, 116f, digits[i])
        }
    }

    private fun drawDigit(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, c: Char) {
        val active = when (c) {
            '0' -> "ab cdef".replace(" ", "")
            '1' -> "bc"
            '2' -> "abged"
            '3' -> "abgcd"
            '4' -> "fgbc"
            '5' -> "afgcd"
            '6' -> "afgecd"
            '7' -> "abc"
            '8' -> "abcdefg"
            '9' -> "abfgcd"
            else -> ""
        }
        val t = 9f
        val mid = y + h / 2f
        val bevel = 5f
        val horizontal = listOf(
            "a" to floatArrayOf(x + t, y, x + w - t, y + t),
            "g" to floatArrayOf(x + t, mid - t / 2f, x + w - t, mid + t / 2f),
            "d" to floatArrayOf(x + t, y + h - t, x + w - t, y + h)
        )
        val vertical = listOf(
            "f" to floatArrayOf(x, y + t, x + t, mid - bevel),
            "b" to floatArrayOf(x + w - t, y + t, x + w, mid - bevel),
            "e" to floatArrayOf(x, mid + bevel, x + t, y + h - t),
            "c" to floatArrayOf(x + w - t, mid + bevel, x + w, y + h - t)
        )
        for ((name, r) in horizontal) if (name in active) {
            val p = Path().apply {
                moveTo(r[0] + bevel, r[1]); lineTo(r[2] - bevel, r[1])
                lineTo(r[2], (r[1] + r[3]) / 2f); lineTo(r[2] - bevel, r[3])
                lineTo(r[0] + bevel, r[3]); lineTo(r[0], (r[1] + r[3]) / 2f); close()
            }
            drawGlowing(canvas, p)
        }
        for ((name, r) in vertical) if (name in active) {
            val p = Path().apply {
                moveTo(r[0], r[1] + bevel); lineTo((r[0] + r[2]) / 2f, r[1])
                lineTo(r[2], r[1] + bevel); lineTo(r[2], r[3] - bevel)
                lineTo((r[0] + r[2]) / 2f, r[3]); lineTo(r[0], r[3] - bevel); close()
            }
            drawGlowing(canvas, p)
        }
    }

    private fun drawGlowing(canvas: Canvas, path: Path) {
        digitPaint.setShadowLayer(10f, 0f, 0f, Color.WHITE)
        canvas.drawPath(path, digitPaint)
        digitPaint.clearShadowLayer()
        canvas.drawPath(path, digitPaint)
    }

    private fun loadFrame(index: Int) {
        val name = String.format(Locale.US, "girl/girl_%02d.webp", index)
        try {
            context.assets.open(name).use { stream ->
                val decoded = BitmapFactory.decodeStream(stream)
                val old = frameBitmap
                frameBitmap = decoded
                if (old != null && old !== decoded && !old.isRecycled) old.recycle()
            }
        } catch (_: Exception) {
            // Если один кадр повреждён, сохраняем предыдущий вместо падения AOD.
        }
    }
}
