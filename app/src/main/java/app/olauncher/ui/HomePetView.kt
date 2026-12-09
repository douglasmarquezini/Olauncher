package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.abs
import kotlin.random.Random

/** Small, self-contained homescreen companion. Sprite drawables are optional until supplied. */
class HomePetView(context: Context) : View(context), DefaultLifecycleObserver {
    private enum class Pose { IDLE, WALK, SIT }

    private val density = resources.displayMetrics.density
    private val petWidth = (72 * density).toInt()
    private val petHeight = (96 * density).toInt()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val handler = Handler(Looper.getMainLooper())
    private val sprites = mapOf(
        "pet_idle" to drawable("pet_idle"),
        "pet_walk_1" to drawable("pet_walk_1"),
        "pet_walk_2" to drawable("pet_walk_2"),
        "pet_sit" to drawable("pet_sit")
    )
    private var pose = Pose.IDLE
    private var direction = 1f
    private var positionX = 0f
    private var nextPoseAt = 0L
    private var lastTickAt = 0L
    private var attached = false
    private var resumed = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var dragStartPositionX = 0f
    private var hasPosition = false

    private val tick = object : Runnable {
        override fun run() {
            if (!attached || !resumed) return
            updateAnimation()
            invalidate()
            handler.postDelayed(this, FRAME_MS)
        }
    }

    init {
        layoutParams = FrameLayout.LayoutParams(
            petWidth,
            petHeight,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            // Keep the sprite above the navigation area, including gesture-navigation insets.
            bottomMargin = (24 * density).toInt()
        }
        ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
            val params = view.layoutParams as? FrameLayout.LayoutParams
            if (params != null) {
                val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                val bottom = maxOf((24 * density).toInt(), navBottom + (8 * density).toInt())
                if (params.bottomMargin != bottom) {
                    params.bottomMargin = bottom
                    view.layoutParams = params
                }
            }
            insets
        }
        contentDescription = "Animated homescreen pet"
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = if (sprites.values.any { it != null }) VISIBLE else GONE
    }

    private fun drawable(name: String): Drawable? {
        val id = resources.getIdentifier(name, "drawable", context.packageName)
        return if (id == 0) null else runCatching { context.getDrawable(id) }.getOrNull()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        ViewCompat.requestApplyInsets(this)
        initializePosition()
        startIfReady()
    }

    override fun onDetachedFromWindow() {
        attached = false
        handler.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onResume(owner: LifecycleOwner) {
        resumed = true
        startIfReady()
    }

    override fun onPause(owner: LifecycleOwner) {
        resumed = false
        handler.removeCallbacks(tick)
        lastTickAt = 0L
    }

    override fun onDestroy(owner: LifecycleOwner) {
        resumed = false
        handler.removeCallbacks(tick)
    }

    private fun startIfReady() {
        if (attached && resumed && visibility == VISIBLE) {
            val now = SystemClock.uptimeMillis()
            if (nextPoseAt == 0L) nextPoseAt = now + randomPause()
            if (lastTickAt == 0L) lastTickAt = now
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
    }

    private fun initializePosition() {
        val parentWidth = (parent as? View)?.width ?: 0
        if (!hasPosition && parentWidth > 0) {
            positionX = (parentWidth - width) / 2f
            hasPosition = true
        }
        applyPosition()
    }

    private fun randomPause() = Random.nextLong(MIN_PAUSE_MS, MAX_PAUSE_MS + 1)

    private fun updateAnimation() {
        val now = SystemClock.uptimeMillis()
        if (lastTickAt == 0L) lastTickAt = now
        val elapsed = (now - lastTickAt).coerceAtMost(FRAME_MS * 2).toFloat() / 1000f
        lastTickAt = now

        if (pose == Pose.WALK && !dragging) {
            positionX += direction * WALK_SPEED_DP_PER_SECOND * density * elapsed
            val maxX = ((parent as? View)?.width ?: width).toFloat() - width
            if (positionX < 0f) {
                positionX = 0f
                direction = 1f
            } else if (positionX > maxX.coerceAtLeast(0f)) {
                positionX = maxX.coerceAtLeast(0f)
                direction = -1f
            }
            applyPosition()
        }

        if (!dragging && now >= nextPoseAt) {
            if (pose == Pose.WALK) {
                pose = if (Random.nextInt(4) == 0) Pose.SIT else Pose.IDLE
                nextPoseAt = now + randomPause()
            } else {
                pose = Pose.WALK
                direction = if (Random.nextBoolean()) 1f else -1f
                nextPoseAt = now + Random.nextLong(MIN_WALK_MS, MAX_WALK_MS + 1)
            }
        }
    }

    private fun applyPosition() {
        val parentWidth = (parent as? View)?.width ?: 0
        if (parentWidth > 0) {
            positionX = positionX.coerceIn(0f, (parentWidth - width).coerceAtLeast(0).toFloat())
            translationX = positionX - (parentWidth - width) / 2f
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) initializePosition()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val name = when (pose) {
            Pose.IDLE -> "pet_idle"
            Pose.SIT -> "pet_sit"
            Pose.WALK -> if ((SystemClock.uptimeMillis() / FRAME_MS) % 2L == 0L) "pet_walk_1" else "pet_walk_2"
        }
        val sprite = sprites[name] ?: sprites["pet_idle"] ?: sprites["pet_sit"] ?: return
        val intrinsicW = sprite.intrinsicWidth.takeIf { it > 0 } ?: width
        val intrinsicH = sprite.intrinsicHeight.takeIf { it > 0 } ?: height
        val scale = minOf(width.toFloat() / intrinsicW, height.toFloat() / intrinsicH)
        val drawW = intrinsicW * scale
        val drawH = intrinsicH * scale
        val left = (width - drawW) / 2f
        val top = height - drawH
        val save = canvas.save()
        if (direction < 0f) {
            canvas.scale(-1f, 1f, width / 2f, height / 2f)
        }
        sprite.setBounds(left.toInt(), top.toInt(), (left + drawW).toInt(), (top + drawH).toInt())
        sprite.draw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragStartPositionX = positionX
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                if (dragging) {
                    pose = Pose.IDLE
                    positionX = dragStartPositionX + (event.rawX - downX)
                    applyPosition()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    pose = Pose.IDLE
                    nextPoseAt = SystemClock.uptimeMillis() + randomPause()
                } else {
                    pose = Pose.SIT
                    nextPoseAt = SystemClock.uptimeMillis() + randomPause()
                }
                dragging = false
                invalidate()
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    companion object {
        private const val FRAME_MS = 250L
        private const val MIN_PAUSE_MS = 3_000L
        private const val MAX_PAUSE_MS = 6_000L
        private const val MIN_WALK_MS = 1_500L
        private const val MAX_WALK_MS = 4_000L
        private const val WALK_SPEED_DP_PER_SECOND = 18f
    }
}
