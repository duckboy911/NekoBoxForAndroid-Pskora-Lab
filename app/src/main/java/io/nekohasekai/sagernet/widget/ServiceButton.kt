package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
    private val edge = GlassEdge(context)
    private val glint = GlassGlint()
    private val thumb = RectF()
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

    init {
        isClickable = true
        isFocusable = true
    }

    fun changeState(state: BaseService.State) {
        val busy = state == BaseService.State.Connecting || state == BaseService.State.Stopping
        if (isActivated != state.connected) {
            isActivated = state.connected
            val target = if (isActivated) 1f else 0f
            slide.cancel()
            if (isShown && isLaidOut && GlassMotion.enabled) {
                slide.setFloatValues(position, target)
                slide.start()
            } else position = target
        }
        val description = context.getText(when (state) {
            BaseService.State.Connected -> R.string.a_disconnect
            BaseService.State.Connecting -> R.string.a_starting_vpn
            BaseService.State.Stopping -> R.string.a_stopping_vpn
            else -> R.string.a_connect
        })
        if (contentDescription != description) {
            contentDescription = description
            TooltipCompat.setTooltipText(this, description)
        }
        isEnabled = !busy
        if (busy) clearTouch() else invalidate()
    }

    // Only light and shape respond to touch. The service owns the track and travel position.
    override fun setPressed(pressed: Boolean) {
        val changed = isPressed != pressed
        super.setPressed(pressed)
        if (!changed) return
        if (!isEnabled || !isShown || !GlassMotion.enabled) {
            clearTouch()
        } else {
            touch.cancel()
            touch.duration = if (pressed) 120L else 180L
            touch.setFloatValues(press, if (pressed) 1f else 0f)
            touch.start()
        }
    }

    private fun clearTouch() {
        touch.cancel()
        press = 0f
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
        val radius = minOf(cy, 14.5f * dp)
        paint.style = Paint.Style.FILL
        paint.color = if (isEnabled) ColorUtils.blendARGB(off, on, position) else off
        canvas.drawRoundRect(cx - half, cy - radius, cx + half, cy + radius, radius, radius, paint)
        if (!isEnabled) return
        val light = press.coerceIn(0f, 1f)
        val reach = minOf(half - 2 * dp, (16f + 3f * press) * dp)
        val x = cx + (2 * position - 1) * (half - reach - 2 * dp) *
            (if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1)
        val y = radius - (2f - .6f * press) * dp
        thumb.set(x - reach, cy - y, x + reach, cy + y)
        paint.color = 0x19000000
        canvas.drawRoundRect(x - reach, cy - y + dp, x + reach, cy + y + dp, y, y, paint)
        paint.color = ColorUtils.setAlphaComponent(Color.WHITE, 255 - (124 * light).toInt())
        canvas.drawRoundRect(thumb, y, y, paint)
        if (light > 0f) {
            glint.draw(canvas, thumb, x - .35f * reach, cy - .65f * y, (145 * light).toInt())
            edge.draw(canvas, thumb, y, light)
        }
        if (isFocused) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            paint.color = context.getColour(R.color.a_accent)
            canvas.drawRoundRect(cx - half, cy - radius, cx + half, cy + radius, radius, radius, paint)
        }
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) clearTouch()
    }

    override fun onDetachedFromWindow() {
        clearTouch()
        slide.cancel()
        position = if (isActivated) 1f else 0f
        super.onDetachedFromWindow()
    }
}
