package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.util.Calendar

/**
 * Solid time-of-day background, enabled only while Olauncher owns the daily wallpaper setting.
 * When that setting is off, the user's system wallpaper remains completely unobscured.
 */
class HomeAmbientBackgroundView(context: Context) : View(context), DefaultLifecycleObserver {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private var attached = false
    private var resumed = false
    private var lastHour = -1
    private var enabled = false

    private val refresh = object : Runnable {
        override fun run() {
            if (!attached || !resumed || !enabled) return
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (hour != lastHour) {
                lastHour = hour
                updateGradient(hour)
            }
            handler.postDelayed(this, delayUntilNextMinute())
        }
    }

    init {
        setWillNotDraw(false)
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
    }

    /** Called by HomeFragment on resume because this preference can change in Settings. */
    fun setEnabledForManagedWallpaper(value: Boolean) {
        enabled = value
        visibility = if (value) VISIBLE else GONE
        if (!value) {
            handler.removeCallbacks(refresh)
            lastHour = -1
        } else {
            scheduleIfReady()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        scheduleIfReady()
    }

    override fun onDetachedFromWindow() {
        attached = false
        handler.removeCallbacks(refresh)
        super.onDetachedFromWindow()
    }

    override fun onResume(owner: LifecycleOwner) {
        resumed = true
        scheduleIfReady()
    }

    override fun onPause(owner: LifecycleOwner) {
        resumed = false
        handler.removeCallbacks(refresh)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        resumed = false
        handler.removeCallbacks(refresh)
    }

    private fun scheduleIfReady() {
        if (attached && resumed && enabled) {
            handler.removeCallbacks(refresh)
            refresh.run()
        }
    }

    private fun delayUntilNextMinute(): Long {
        val now = Calendar.getInstance()
        return ((60 - now.get(Calendar.SECOND)) * 1_000L - now.get(Calendar.MILLISECOND)).coerceAtLeast(1L)
    }

    private fun updateGradient(hour: Int) {
        val (top, bottom) = if (hour in DAY_START until DAY_END) {
            DAY_TOP to DAY_BOTTOM
        } else {
            NIGHT_TOP to NIGHT_BOTTOM
        }
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.coerceAtLeast(1).toFloat(), top, bottom, Shader.TileMode.CLAMP
        )
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (enabled) updateGradient(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (enabled) canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    companion object {
        private const val DAY_START = 6
        private const val DAY_END = 18
        // Opaque, fixed day/night gradients; no translucent tint is applied to user wallpapers.
        private val DAY_TOP = 0xFF63B9D5.toInt()
        private val DAY_BOTTOM = 0xFFFFD18A.toInt()
        private val NIGHT_TOP = 0xFF172B52.toInt()
        private val NIGHT_BOTTOM = 0xFF080D1D.toInt()
    }
}
