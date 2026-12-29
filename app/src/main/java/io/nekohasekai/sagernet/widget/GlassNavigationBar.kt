package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import androidx.annotation.ColorRes
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.TextViewCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColorAttr
import kotlin.math.abs

class GlassNavigationBar(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    var onItemSelected: ((Int) -> Unit)? = null
    private val dp = resources.displayMetrics.density
    private val resting = ContextCompat.getColor(context, R.color.a_nav_lens)
    private val raised = ContextCompat.getColor(context, R.color.a_nav_lift)
    private val rim = ContextCompat.getColor(context, R.color.a_rim)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var selected = -1
    private var preview = -1
    private var position = Float.NaN
    private var lift = 0f
    private var stretch = 0f
    private var motion: ValueAnimator? = null
    private var downX = 0f
    private var grab = 0f
    private var sliding = false

    private val activeColor = run {
        val theme = context.getColorAttr(R.attr.colorPrimary)
        if (theme == ContextCompat.getColor(context, R.color.a_primary_fill)) {
            return@run ContextCompat.getColor(context, R.color.a_accent)
        }
        val background = ContextCompat.getColor(context, R.color.a_ice)
        val ink = ContextCompat.getColor(context, R.color.a_ink)
        var tone = theme
        for (step in 1..10) {
            if (ColorUtils.calculateContrast(tone, background) >= 4.5) break
            tone = ColorUtils.blendARGB(theme, ink, step / 10f)
        }
        tone
    }

    fun itemColors(state: Int, @ColorRes normal: Int) = ColorStateList(
        arrayOf(intArrayOf(state), intArrayOf()),
        intArrayOf(activeColor, ContextCompat.getColor(context, normal)),
    )

    init {
        setWillNotDraw(false)
        val colors = itemColors(android.R.attr.state_selected, R.color.a_nav_label)
        val menu = PopupMenu(context, this).apply { inflate(R.menu.main_bottom_menu) }.menu
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i)
            val tab = AppCompatTextView(context).apply {
                id = item.itemId
                text = item.title
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                includeFontPadding = false
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                isFocusable = true
                setTextColor(colors)
                compoundDrawablePadding = (2 * dp).toInt()
                setCompoundDrawablesRelativeWithIntrinsicBounds(null, item.icon, null, null)
                TextViewCompat.setCompoundDrawableTintList(this, colors)
                setAccessibilityDelegate(object : View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = Button::class.java.name
                    }
                })
                setOnClickListener { if (selected != i) onItemSelected?.invoke(it.id) }
            }
            addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
    }

    fun select(id: Int) {
        val index = (0 until childCount).indexOfFirst { getChildAt(it).id == id }
        if (selected == index) return
        selected = index
        moveTo(index, false)
    }

    private fun center(index: Int) = getChildAt(index).run { (left + right) / 2f }

    private fun nearest(x: Float) = (0 until childCount).minBy { abs(center(it) - x) }

    private fun highlight(index: Int) {
        for (i in 0 until childCount) getChildAt(i).isSelected = i == index
    }

    private fun moveTo(index: Int, pressed: Boolean) {
        motion?.cancel()
        highlight(index)
        if (index < 0 || width == 0) {
            position = Float.NaN
            lift = 0f
            stretch = 0f
            invalidate()
            return
        }
        val end = center(index)
        if (position.isNaN()) position = end
        val origin = position
        val initialLift = lift
        val initialStretch = stretch
        val targetLift = if (pressed) 1f else 0f
        motion = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (pressed) 130L else 220L
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener {
                val t = it.animatedFraction
                position = origin + (end - origin) * t
                lift = initialLift + (targetLift - initialLift) * t
                stretch = initialStretch * (1 - t)
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h != oldh) {
            for (i in 0 until childCount) {
                val tab = getChildAt(i) as AppCompatTextView
                val icon = tab.compoundDrawables[1]
                val padding = (h - tab.lineHeight - icon.intrinsicHeight - tab.compoundDrawablePadding).coerceAtLeast(0) / 2
                tab.setPadding(0, padding, 0, padding)
            }
        }
        if (w != oldw) resetMotion()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (preview < 0 && motion?.isRunning != true) {
            position = if (selected >= 0) center(selected) else Float.NaN
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (position.isNaN()) return
        val half = getChildAt(0).width * (1f + .05f * lift + stretch) / 2f
        val inset = if (height <= 55 * dp) 3f else 5f
        val top = dp * (inset - lift + stretch * 12f)
        val radius = height / 2f
        paint.style = Paint.Style.FILL
        paint.color = ColorUtils.blendARGB(resting, raised, lift)
        canvas.drawRoundRect(position - half, top, position + half, height - top, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .8f * dp
        paint.color = rim
        paint.alpha = (paint.alpha * (.35f + .65f * lift)).toInt()
        canvas.drawRoundRect(position - half, top, position + half, height - top, radius, radius, paint)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                downX = x
                preview = nearest(x)
                grab = x - center(preview)
                sliding = false
                moveTo(preview, true)
            }
            MotionEvent.ACTION_MOVE -> if (preview >= 0) {
                val distance = abs(x - downX)
                if (!sliding) {
                    if (distance < 6 * dp) return true
                    motion?.cancel()
                    sliding = true
                }
                val width = getChildAt(0).width.toFloat()
                // Keep an off-centre grab continuous, converging on the finger within one tab.
                val target = x - grab * (1f - distance / width).coerceAtLeast(0f)
                val first = center(0)
                val last = center(childCount - 1)
                val next = target.coerceIn(minOf(first, last), maxOf(first, last))
                stretch = (abs(position - next) / width * .28f).coerceAtMost(.08f)
                lift = 1f
                position = next
                val hovered = nearest(x)
                if (hovered != preview) {
                    preview = hovered
                    highlight(preview)
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                if (preview < 0) return true
                val target = if (sliding || abs(x - downX) >= 6 * dp) nearest(x) else preview
                val previous = selected
                preview = -1
                parent.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    x in -32 * dp..(width + 32 * dp) && event.y in -30 * dp..(height + 30 * dp)
                ) getChildAt(target).performClick()
                if (previous == selected) moveTo(selected, false)
            }
        }
        return true
    }

    private fun resetMotion() {
        motion?.cancel()
        preview = -1
        lift = 0f
        stretch = 0f
        highlight(selected)
    }

    override fun onDetachedFromWindow() {
        resetMotion()
        super.onDetachedFromWindow()
    }
}
