package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.LinearLayout
import androidx.annotation.ColorRes
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.TextViewCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColorAttr
import kotlin.math.abs

class GlassNavigationBar(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    var onItemSelected: ((Int) -> Unit)? = null
    private val dp = resources.displayMetrics.density
    private val resting = ContextCompat.getColor(context, R.color.a_nav_lens)
    private val raised = ContextCompat.getColor(context, R.color.a_nav_lift)
    private val rim = ContextCompat.getColor(context, R.color.a_rim)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var selected = -1 // Page confirmed by MainActivity.
    private var pending = -1  // Latest completed click, waiting for the lens to arrive.
    private var preview = -1  // Under the finger, not yet clicked.
    private val destination get() = if (pending >= 0) pending else selected
    private var downX = 0f
    private var grab = 0f
    private var sliding = false

    private var position = Float.NaN
    private var slideTarget = -1
    private var slideFrom = 0f
    private var slideTo = 0f
    private val deliverClick = Runnable { dispatchSelection() }
    private val travel = ValueAnimator.ofFloat(0f, 1f).apply {
        interpolator = PathInterpolator(.25f, .08f, .25f, 1f)
        addUpdateListener {
            position = slideFrom + (slideTo - slideFrom) * it.animatedFraction
            invalidate()
        }
        doOnEnd {
            // Let the final frame draw before the fragment transaction inflates the next page.
            if (preview < 0 && pending >= 0 && pending == slideTarget) post(deliverClick)
        }
    }

    // Releasing the finger changes the lens depth, not the horizontal animation clock.
    private var lift = 0f
    private var liftFrom = 0f
    private var liftTo = 0f
    private var stretch = 0f
    private var stretchFrom = 0f
    private val pressure = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 90L
        interpolator = DecelerateInterpolator(1.5f)
        addUpdateListener {
            val t = it.animatedFraction
            lift = liftFrom + (liftTo - liftFrom) * t
            stretch = stretchFrom * (1f - t)
            invalidate()
        }
    }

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
                textSize = 11.5f
                typeface = ResourcesCompat.getFont(context, R.font.inter_semibold)
                maxLines = 1
                includeFontPadding = false
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                isFocusable = true
                overScrollMode = View.OVER_SCROLL_NEVER
                hideTabScrollbars()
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
                setOnClickListener {
                    pending = if (i == selected) -1 else i
                    settle()
                }
            }
            addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun View.hideTabScrollbars() {
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        // Clear restored indicators before the window visibility event reaches the labels.
        if (visibility == View.VISIBLE) {
            for (i in 0 until childCount) getChildAt(i).hideTabScrollbars()
        }
        super.onWindowVisibilityChanged(visibility)
    }

    fun select(id: Int) {
        val index = (0 until childCount).indexOfFirst { getChildAt(it).id == id }
        if (selected == index) return // A service update must not interrupt an in-flight tap.
        selected = index
        pending = -1
        removeCallbacks(deliverClick)
        if (preview < 0) moveTo(index, false)
    }

    fun cancelPendingSelection(): Boolean {
        if (preview < 0 && pending < 0) return false
        pending = -1
        preview = -1
        removeCallbacks(deliverClick)
        parent?.requestDisallowInterceptTouchEvent(false)
        moveTo(selected, false)
        return true
    }

    private fun settle() {
        moveTo(destination, false)
        if (!travel.isStarted) dispatchSelection()
    }

    private fun dispatchSelection() {
        if (pending < 0 || preview >= 0 || travel.isStarted) return
        val index = pending
        pending = -1
        onItemSelected?.invoke(getChildAt(index).id)
        if (selected != index) moveTo(selected, false)
    }

    private fun center(index: Int) = getChildAt(index).run { (left + right) / 2f }

    private fun nearest(x: Float) = (0 until childCount).minBy { abs(center(it) - x) }

    private fun highlight(index: Int) {
        for (i in 0 until childCount) getChildAt(i).isSelected = i == index
    }

    private fun stopTravel() {
        slideTarget = -1 // cancel() also invokes the end listener.
        travel.cancel()
    }

    private fun moveTo(index: Int, pressed: Boolean) {
        highlight(index)
        if (index < 0 || width == 0 || !isAttachedToWindow ||
            (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())
        ) {
            stopTravel()
            pressure.cancel()
            position = if (index >= 0 && width > 0) center(index) else Float.NaN
            lift = 0f
            stretch = 0f
            invalidate()
            return
        }
        if (!travel.isStarted || slideTarget != index) {
            stopTravel()
            val end = center(index)
            val distance = abs(end - position)
            if (position.isNaN() || distance < .5f) {
                position = end
                invalidate()
            } else {
                slideTarget = index
                slideFrom = position
                slideTo = end
                travel.duration = if (distance < getChildAt(index).width / 2f) 100L else 160L
                travel.start()
            }
        }
        val targetLift = if (pressed) 1f else 0f
        if (pressure.isStarted && liftTo == targetLift) return
        pressure.cancel()
        if (lift == targetLift && stretch == 0f) return
        liftFrom = lift
        liftTo = targetLift
        stretchFrom = stretch
        pressure.start()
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
        if (w != oldw) {
            resetMotion()
            if (pending >= 0) post(deliverClick)
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (preview < 0 && !travel.isStarted) {
            position = if (destination >= 0) center(destination) else Float.NaN
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (position.isNaN()) return
        val room = minOf(position, width - position) - dp
        val half = minOf(room, getChildAt(0).width * (1f + .05f * lift + stretch) / 2f)
        if (half <= 0f) return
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
                removeCallbacks(deliverClick)
                parent.requestDisallowInterceptTouchEvent(true)
                downX = x
                preview = nearest(x)
                sliding = false
                moveTo(preview, true)
            }
            MotionEvent.ACTION_MOVE -> if (preview >= 0) {
                if (!sliding) {
                    if (abs(x - downX) < touchSlop) return true
                    stopTravel()
                    pressure.cancel()
                    // Start dragging at the actual lens position, even halfway through a tap.
                    downX += if (x > downX) touchSlop else -touchSlop
                    grab = downX - position
                    sliding = true
                }
                val width = getChildAt(0).width.coerceAtLeast(1).toFloat()
                val target = x - grab * (1f - abs(x - downX) / width).coerceAtLeast(0f)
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
                val target = if (sliding || abs(x - downX) >= touchSlop) nearest(x) else preview
                preview = -1
                parent.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    x in -32 * dp..(width + 32 * dp) && event.y in -30 * dp..(height + 30 * dp)
                ) getChildAt(target).performClick() else settle()
            }
        }
        return true
    }

    private fun resetMotion() {
        stopTravel()
        pressure.cancel()
        preview = -1
        sliding = false
        lift = 0f
        stretch = 0f
        highlight(destination)
    }

    override fun onDetachedFromWindow() {
        pending = -1
        removeCallbacks(deliverClick)
        resetMotion()
        super.onDetachedFromWindow()
    }
}
