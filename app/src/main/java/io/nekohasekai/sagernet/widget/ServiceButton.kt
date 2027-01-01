package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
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
    private var position = 0f
    private val slide = ValueAnimator().apply {
        duration = 175
        interpolator = DecelerateInterpolator()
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
            if (isShown && isLaidOut) {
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
        val reach = minOf(half - 2 * dp, (if (isPressed) 19f else 16f) * dp)
        val x = cx + (2 * position - 1) * (half - reach - 2 * dp) *
            (if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1)
        val y = radius - 2 * dp
        paint.color = 0x19000000
        canvas.drawRoundRect(x - reach, cy - y + dp, x + reach, cy + y + dp, y, y, paint)
        paint.color = Color.WHITE
        canvas.drawRoundRect(x - reach, cy - y, x + reach, cy + y, y, y, paint)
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

    override fun onDetachedFromWindow() {
        slide.cancel()
        position = if (isActivated) 1f else 0f
        super.onDetachedFromWindow()
    }
}
