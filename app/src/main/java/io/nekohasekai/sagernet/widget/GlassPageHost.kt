package io.nekohasekai.sagernet.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import androidx.annotation.RequiresApi
import androidx.coordinatorlayout.widget.CoordinatorLayout
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour

/** The bar replays an existing crop; moving the lens must not invalidate the page. */
internal fun interface DockBackdrop {
    fun drawBase(canvas: Canvas)
    fun drawPressed(canvas: Canvas, lens: RectF, lift: Float, ink: TabInk): Boolean = false
}

/** Only the page is a source. The dock and its moving selection are siblings, never sampled. */
class GlassPageHost(context: Context, attrs: AttributeSet) : CoordinatorLayout(context, attrs) {
    private var glass: DockGlass? = null
    private var navigation: GlassNavigationBar? = null
    private var strip: View? = null
    private val bounds = Rect()
    private val origin = IntArray(2)
    private val location = IntArray(2)
    private val moved = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> invalidate() }

    internal fun bindDock(dock: View, bar: GlassNavigationBar, panel: View) {
        navigation = bar
        strip = panel
        dock.addOnLayoutChangeListener(moved)
        bar.addOnLayoutChangeListener(moved)
        panel.addOnLayoutChangeListener(moved)
        if (isAttachedToWindow) connect()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        connect()
    }

    private fun connect() {
        val panel = strip ?: return
        val bar = navigation ?: return
        if (Build.VERSION.SDK_INT < 31 || glass != null || !canSampleGlass()) return
        glass = runCatching {
            DockGlass(resources.displayMetrics.density, context.getColour(R.color.a_surface), bar.childCount, panel)
        }.getOrNull()
    }

    override fun dispatchDraw(canvas: Canvas) {
        val effect = glass
        val bar = navigation
        if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated || effect == null || bar == null) {
            super.dispatchDraw(canvas)
            return
        }
        getLocationInWindow(origin)
        bar.getLocationInWindow(location)
        val x = location[0] - origin[0]
        val y = location[1] - origin[1]
        // Secondary screens can deliberately stop above the dock. Never sample old content.
        if (childCount == 0 || !bar.isShown || x < 0 || y < 0 || x + bar.width > width ||
            y + bar.height > height || bar.width == 0 || bar.height == 0) {
            bar.backdrop = null
            effect.release()
            super.dispatchDraw(canvas)
            return
        }
        bounds.set(x, y, x + bar.width, y + bar.height)
        val page = effect.begin(width, height)
        try {
            super.dispatchDraw(page)
        } finally {
            effect.end()
        }
        effect.record(canvas, bounds, origin)
        bar.backdrop = effect
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            invalidate()
        } else if (Build.VERSION.SDK_INT >= 31) {
            navigation?.backdrop = null
            glass?.release()
        }
    }

    override fun onDetachedFromWindow() {
        navigation?.backdrop = null
        if (Build.VERSION.SDK_INT >= 31) glass?.release()
        glass = null
        super.onDetachedFromWindow()
    }
}

@RequiresApi(31)
private class DockGlass(dp: Float, private val surface: Int, private val tabs: Int, panel: View) : DockBackdrop {
    private val strip = if (panel.background is GlassSurface) SurfaceCrop(panel, 6f) else null
    private val lastCrop = Rect()
    private val page = RenderNode("Page")
    private val sample = RenderNode("Navigation backdrop")
    private val blur = RenderEffect.createBlurEffect(8f * dp, 8f * dp, Shader.TileMode.CLAMP)
    private var optics = if (Build.VERSION.SDK_INT >= 33) runCatching { DockOptics(dp) }.getOrNull() else null

    fun begin(width: Int, height: Int): Canvas {
        page.setPosition(0, 0, width, height)
        return page.beginRecording()
    }

    fun end() = page.endRecording()

    fun record(canvas: Canvas, rect: Rect, origin: IntArray) {
        canvas.drawRenderNode(page)
        strip?.update(page, origin)
        // The sample holds a reference to the page, not a frozen copy of its pixels.
        if (rect == lastCrop && sample.hasDisplayList()) return
        val w = rect.width()
        val h = rect.height()
        // A strip appearing above the bar changes the crop origin, not the effect geometry.
        if (sample.width != w || sample.height != h || !sample.hasDisplayList()) {
            sample.setPosition(0, 0, w, h)
            val effect = if (Build.VERSION.SDK_INT >= 33) {
                runCatching { optics?.configure(w, h, tabs, blur) }.getOrElse {
                    optics?.release()
                    optics = null
                    null
                }
            } else null
            sample.setRenderEffect(effect ?: blur)
        }
        val crop = sample.beginRecording()
        try {
            crop.drawColor(surface)
            crop.translate(-rect.left.toFloat(), -rect.top.toFloat())
            crop.drawRenderNode(page)
        } finally {
            sample.endRecording()
        }
        lastCrop.set(rect)
    }

    override fun drawBase(canvas: Canvas) = canvas.drawRenderNode(sample)

    override fun drawPressed(canvas: Canvas, lens: RectF, lift: Float, ink: TabInk): Boolean =
        if (Build.VERSION.SDK_INT >= 33) optics?.drawPressed(canvas, sample, lens, lift, ink) ?: false else false

    fun release() {
        strip?.clear()
        lastCrop.setEmpty()
        if (Build.VERSION.SDK_INT >= 33) optics?.release()
        sample.discardDisplayList()
        page.discardDisplayList()
    }
}
