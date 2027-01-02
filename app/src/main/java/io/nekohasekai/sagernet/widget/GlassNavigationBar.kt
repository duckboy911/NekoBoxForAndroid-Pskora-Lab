package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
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
import kotlin.math.exp

class GlassNavigationBar(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    var onItemSelected: ((Int) -> Unit)? = null
    private val dp = resources.displayMetrics.density
    internal var backdrop: DockBackdrop? = null
        set(value) {
            if (field === value) return
            field = value
            invalidate()
        }
    private var lightX = 0f
    private var lightY = 0f
    private var lastMoveTime = 0L
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var selected = -1 // Page confirmed by MainActivity.
    private var pending = -1  // Latest completed click, waiting for the lens to arrive.
    private var preview = -1  // Under the finger, not yet clicked.
    private val destination get() = if (pending >= 0) pending else selected
    private var downX = 0f
    private var grab = 0f
    private var sliding = false

    private val slide = LensSpring(Float.NaN)
    private val feedback = LensFeedback { invalidate() }
    private var slideTarget = -1
    private var slideTime = 0L
    private var lastDirection = -1
    private val deliverClick = Runnable { dispatchSelection() }
    // Keep the original bounded navigation deadline. Only the pressure/shape springs outlive it.
    private val travel = ValueAnimator.ofFloat(0f, 1f).apply {
        addUpdateListener { frame ->
            if (slideTarget < 0) return@addUpdateListener
            val time = frame.currentPlayTime.coerceAtMost(frame.duration)
            val dt = (time - slideTime).coerceAtLeast(0L) * .001f
            slideTime = time
            slide.advance(dt, center(slideTarget), 8500f / frame.duration)
            val bounded = clampCenter(slide.value)
            if (bounded != slide.value) slide.set(bounded)
            feedback.drive(slide.velocity, getChildAt(slideTarget).width)
            invalidate()
        }
        doOnEnd {
            if (slideTarget < 0) return@doOnEnd // cancel() also invokes the end listener.
            slide.set(center(slideTarget))
            invalidate()
            // Let the final frame draw before the fragment transaction inflates the next page.
            if (preview < 0 && pending >= 0 && pending == slideTarget) {
                feedback.press(false)
                post(deliverClick)
            }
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

    private val lens = NavigationLens(context, activeColor)
    private val symbols = ArrayList<Drawable>(4)
    private val accentInk = Paint().apply {
        colorFilter = PorterDuffColorFilter(lens.accentColor, PorterDuff.Mode.SRC_IN)
    }
    private var composed = false
    private val ink = TabInk { canvas ->
        lens.underInk(canvas, feedback.lift, lightX, lightY)
        for (i in 0 until childCount) drawSymbol(canvas, i)
    }

    fun itemColors(state: Int, @ColorRes normal: Int) = ColorStateList(
        arrayOf(intArrayOf(state), intArrayOf()),
        intArrayOf(activeColor, ContextCompat.getColor(context, normal)),
    )

    init {
        setWillNotDraw(false)
        val colors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
            intArrayOf(lens.accentColor, ContextCompat.getColor(context, R.color.a_nav_label)),
        )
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
                symbols.add(checkNotNull(compoundDrawables[1]))
                setAccessibilityDelegate(object : View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = Button::class.java.name
                        info.isSelected = i == selected // A visual preview is not a page change.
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
        } else {
            discardInteraction()
        }
        super.onWindowVisibilityChanged(visibility)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != View.VISIBLE && isAttachedToWindow) discardInteraction()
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
        sliding = false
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

    private fun clampCenter(x: Float): Float {
        val first = center(0)
        val last = center(childCount - 1)
        return x.coerceIn(minOf(first, last), maxOf(first, last))
    }

    private fun highlight(index: Int) {
        for (i in 0 until childCount) getChildAt(i).isSelected = i == index
    }

    private fun stopTravel() {
        slideTarget = -1 // cancel() also invokes the end listener.
        travel.cancel()
    }

    private fun moveTo(index: Int, pressed: Boolean) {
        highlight(index)
        // A visibility snapshot can lag input dispatch. Never turn a live gesture or
        // pending click into an immediate page commit; visibility callbacks cancel it.
        val hiddenSync = !pressed && pending < 0 && (!isShown || windowVisibility != View.VISIBLE)
        if (index < 0 || width == 0 || !isAttachedToWindow || hiddenSync || !GlassMotion.enabled) {
            stopTravel()
            feedback.reset()
            slide.set(if (index >= 0 && width > 0) center(index) else Float.NaN)
            invalidate()
            return
        }
        if (!travel.isStarted || slideTarget != index) {
            stopTravel()
            val end = center(index)
            val distance = abs(end - slide.value)
            if (slide.value.isNaN() || distance < .5f) {
                slide.set(end)
                invalidate()
            } else {
                slideTarget = index
                slideTime = 0L
                travel.duration = if (distance < getChildAt(index).width / 2f) 100L else 160L
                // Preserve reversal momentum. Bound only a velocity that would pass the target.
                val approach = (end - slide.value) * (8500f / travel.duration)
                val v = if (approach < 0f) maxOf(approach, slide.velocity) else minOf(approach, slide.velocity)
                slide.set(slide.value, v)
                travel.start()
            }
        }
        // A short tap may end before the first animation frame. Do not restart on UP.
        if (pressed) feedback.press(true)
        else if (pending < 0 || !travel.isStarted) feedback.press(false)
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
        if (w != oldw || h != oldh) resetGeometry()
    }

    private fun resetGeometry() {
        if (preview >= 0) {
            discardInteraction()
            return
        }
        removeCallbacks(deliverClick)
        resetMotion()
        if (pending >= 0) post(deliverClick)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (lastDirection >= 0 && lastDirection != layoutDirection) resetGeometry()
        lastDirection = layoutDirection
        if (preview < 0 && !travel.isStarted) {
            slide.set(if (destination >= 0) center(destination) else Float.NaN)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        lens.box.placeLens(width, height, getChildAt(0).width, dp, slide.value, feedback.lift,
            feedback.stretch, feedback.squash)
        composed = lens.draw(canvas, backdrop, width, height, feedback.lift, lightX, lightY, ink)
    }

    /** Same drawable, state, integer centering and top padding as the real TextView. No view replay. */
    private fun drawSymbol(canvas: Canvas, index: Int) {
        val tab = getChildAt(index)
        val icon = symbols[index]
        val w = icon.bounds.width()
        val h = icon.bounds.height()
        val x = tab.left + (tab.width - w) / 2
        val y = tab.top + tab.paddingTop
        val cx = x + w * .5f
        val zoom = lens.iconScale(cx, feedback.lift)
        val reach = w * .5f * zoom
        if (cx + reach <= lens.box.left || cx - reach >= lens.box.right) return
        val saved = canvas.save()
        canvas.translate(x.toFloat(), y.toFloat())
        canvas.scale(zoom, zoom, w * .5f, h * .5f)
        // A crossed, unselected icon still has the neutral state color. Tint its alpha only.
        if (!tab.isSelected) canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), accentInk)
        icon.draw(canvas)
        canvas.restoreToCount(saved)
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        // At rest use normal TextView state colors. Isolate only the tabs crossed during motion.
        val box = lens.box
        if (box.isEmpty || (!travel.isStarted && !sliding && feedback.lift == 0f) ||
            (!child.isSelected && (child.right <= box.left || child.left >= box.right))) {
            return super.drawChild(canvas, child, drawingTime)
        }
        val layer = canvas.saveLayer(child.left.toFloat(), 0f, child.right.toFloat(), height.toFloat(), null)
        val cx = (child.left + child.right) * .5f
        val zoom = if (composed) 1f else lens.iconScale(cx, feedback.lift)
        val tab = child as AppCompatTextView
        val split = tab.top + tab.compoundPaddingTop - tab.compoundDrawablePadding / 2
        if (zoom > 1f) {
            // The software/blur-only fallback can enlarge the icon without scaling any text.
            val iconHeight = tab.compoundPaddingTop - tab.paddingTop - tab.compoundDrawablePadding
            canvas.save()
            canvas.clipRect(child.left, 0, child.right, split)
            canvas.scale(zoom, zoom, cx, child.paddingTop + iconHeight / 2f)
            super.drawChild(canvas, child, drawingTime)
            canvas.restore()
            canvas.save()
            canvas.clipRect(child.left, split, child.right, height)
        }
        val more = super.drawChild(canvas, child, drawingTime)
        if (zoom > 1f) canvas.restore()
        if (composed) lens.excludeIcon(canvas, split)
        lens.tintContent(canvas, child.isSelected)
        canvas.restoreToCount(layer)
        return more
    }

    override fun onInterceptTouchEvent(ev: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        lightX = x
        lightY = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(deliverClick)
                pending = -1 // A new gesture supersedes even a completed, not-yet-delivered tap.
                parent.requestDisallowInterceptTouchEvent(true)
                downX = x
                lastMoveTime = event.eventTime
                preview = nearest(x)
                sliding = false
                moveTo(preview, true)
            }
            MotionEvent.ACTION_MOVE -> if (preview >= 0) {
                if (!sliding) {
                    if (abs(x - downX) < touchSlop) {
                        invalidate()
                        return true
                    }
                    stopTravel()
                    // Start dragging at the actual lens position, even halfway through a tap.
                    downX += if (x > downX) touchSlop else -touchSlop
                    grab = downX - slide.value
                    sliding = true
                }
                val width = getChildAt(0).width.coerceAtLeast(1).toFloat()
                val target = x - grab * (1f - abs(x - downX) / width).coerceAtLeast(0f)
                val next = clampCenter(target)
                val elapsed = (event.eventTime - lastMoveTime).coerceAtLeast(1L)
                lastMoveTime = event.eventTime
                val velocity = ((next - slide.value) * 1000f / elapsed).coerceIn(-18f * width, 18f * width)
                slide.set(next, velocity)
                if (GlassMotion.enabled) feedback.drive(velocity, width.toInt()) else feedback.reset()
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
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    x >= 0f && x < width && event.y >= 0f && event.y < height
                ) {
                    if (sliding) {
                        val pause = (event.eventTime - lastMoveTime).coerceAtLeast(0L)
                        slide.set(slide.value, slide.velocity * exp(-.024f * pause))
                    }
                    preview = -1
                    sliding = false
                    parent.requestDisallowInterceptTouchEvent(false)
                    getChildAt(target).performClick()
                } else cancelPendingSelection()
            }
        }
        return true
    }

    private fun resetMotion() {
        stopTravel()
        feedback.reset()
        preview = -1
        sliding = false
        highlight(destination)
    }

    private fun discardInteraction() {
        pending = -1
        removeCallbacks(deliverClick)
        if (preview >= 0) parent?.requestDisallowInterceptTouchEvent(false)
        resetMotion()
        slide.set(if (selected >= 0 && width > 0) center(selected) else Float.NaN)
        invalidate()
    }

    override fun onCancelPendingInputEvents() {
        super.onCancelPendingInputEvents()
        discardInteraction()
    }

    override fun onDetachedFromWindow() {
        discardInteraction()
        backdrop = null
        super.onDetachedFromWindow()
    }
}
