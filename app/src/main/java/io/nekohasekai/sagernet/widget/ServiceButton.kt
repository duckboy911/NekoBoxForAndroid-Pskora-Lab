package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.appcompat.widget.TooltipCompat
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.ktx.getColour

/** A request, not a local toggle: only a service callback may move the thumb. */
class ServiceButton @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val on = context.getColour(R.color.a_power_on)
    private val off = context.getColour(R.color.a_power_off)
    private val focusColor = context.getColour(R.color.a_accent)
    private val edge = GlassEdge(context)
    private val glint = GlassGlint()
    private val track = RectF()
    private val thumb = RectF()
    private var optics: ThumbOptics? = null
    private var canRefract = Build.VERSION.SDK_INT >= 33 &&
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == false
    private var press = 0f
    private val touch = ValueAnimator().apply {
        interpolator = GlassMotion.rebound
        addUpdateListener {
            press = it.animatedValue as Float
            invalidate()
        }
    }
    private var position = 0f
    private val slide = ValueAnimator().apply {
        duration = 175
        interpolator = GlassMotion.settle
        addUpdateListener { position = it.animatedValue as Float; invalidate() }
    }
    private val canAnimate get() = isShown && isLaidOut && windowVisibility == VISIBLE && GlassMotion.enabled

    init {
        isClickable = true
        isFocusable = true
    }

    fun changeState(state: BaseService.State) {
        val busy = state == BaseService.State.Connecting || state == BaseService.State.Stopping
        val description = context.getText(when (state) {
            BaseService.State.Connected -> R.string.a_disconnect
            BaseService.State.Connecting -> R.string.a_starting_vpn
            BaseService.State.Stopping -> R.string.a_stopping_vpn
            else -> R.string.a_connect
        })
        // Rate/clock updates can rebind the same state while the finger is down.
        if (isActivated == state.connected && isEnabled == !busy && contentDescription == description) return
        if (contentDescription != description) {
            contentDescription = description
            TooltipCompat.setTooltipText(this, description)
        }
        isEnabled = !busy
        if (isActivated != state.connected) {
            isActivated = state.connected
            val target = if (isActivated) 1f else 0f
            slide.cancel()
            if (!busy && canAnimate) {
                slide.setFloatValues(position, target)
                slide.start()
            } else position = target
        }
        if (busy) finishInteraction() else invalidate()
    }

    // View still owns click, long-press, cancellation, keyboard and accessibility dispatch.
    override fun performClick(): Boolean = isEnabled && super.performClick()

    override fun setPressed(pressed: Boolean) {
        val changed = isPressed != pressed
        super.setPressed(pressed)
        if (!changed) return
        touch.cancel()
        val target = if (pressed && isEnabled) 1f else 0f
        if (isEnabled && canAnimate && press != target) {
            touch.duration = if (pressed) 120L else 180L
            touch.setFloatValues(press, target)
            touch.start()
        } else {
            press = target
            invalidate()
        }
    }

    private fun finishInteraction() {
        cancelPendingInputEvents()
        super.setPressed(false)
        touch.cancel()
        slide.cancel()
        press = 0f
        position = if (isActivated) 1f else 0f
        invalidate()
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = android.widget.Switch::class.java.name
        info.isCheckable = true
        info.isChecked = isActivated
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val half = minOf(cx, 31 * dp)
        val radius = minOf(half, cy, 14.5f * dp)
        if (radius <= 2 * dp) return
        track.set(cx - half, cy - radius, cx + half, cy + radius)
        paint.style = Paint.Style.FILL
        if (!isEnabled) {
            // The existing sibling progress indicator owns the busy state.
            paint.color = off
            canvas.drawRoundRect(track, radius, radius, paint)
            return
        }
        val ink = ColorUtils.blendARGB(off, on, position)
        val light = press.coerceIn(0f, 1f)
        val reach = minOf(half - 2 * dp, (16f + 3f * press) * dp)
        val x = cx + (2 * position - 1) * (half - reach - 2 * dp) *
            (if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1)
        val y = minOf(reach, radius - (2f - .6f * press) * dp)
        thumb.set(x - reach, cy - y, x + reach, cy + y)
        if (light <= 0f || !drawGlass(canvas, ink, light)) {
            paint.color = ink
            canvas.drawRoundRect(track, radius, radius, paint)
            paint.color = 0x19000000
            canvas.drawRoundRect(x - reach, cy - y + dp, x + reach, cy + y + dp, y, y, paint)
            paint.color = ColorUtils.setAlphaComponent(Color.WHITE, 255 - (124 * light).toInt())
            canvas.drawRoundRect(thumb, y, y, paint)
            if (light > 0f) {
                glint.draw(canvas, thumb, x - .35f * reach, cy - .65f * y, (145 * light).toInt())
                edge.draw(canvas, thumb, y, light)
            }
        }
        if (isFocused) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            paint.color = focusColor
            canvas.drawRoundRect(track, radius, radius, paint)
        }
    }

    private fun drawGlass(canvas: Canvas, ink: Int, light: Float): Boolean {
        if (Build.VERSION.SDK_INT < 33 || !canRefract || !canvas.isHardwareAccelerated) return false
        return try {
            val renderer = optics ?: ThumbOptics(dp).also { optics = it }
            renderer.draw(canvas, track, thumb, ink, light)
            true
        } catch (_: RuntimeException) {
            // A failed program must not be recompiled every frame or disable other controls.
            canRefract = false
            optics = null
            false
        }
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE && isAttachedToWindow) finishInteraction()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) finishInteraction()
    }

    override fun onDetachedFromWindow() {
        finishInteraction()
        optics = null
        super.onDetachedFromWindow()
    }
}
