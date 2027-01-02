package io.nekohasekai.sagernet.widget

import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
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
import androidx.core.view.doOnAttach
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour

/** The bar replays an existing crop; moving the lens must not invalidate the page. */
internal fun interface DockBackdrop {
    fun draw(canvas: Canvas, lens: RectF, lift: Float)
}

/** Only the page is a source. The dock and its moving selection are siblings, never sampled. */
class GlassPageHost(context: Context, attrs: AttributeSet) : CoordinatorLayout(context, attrs) {
    private var glass: DockGlass? = null
    private var navigation: GlassNavigationBar? = null
    private val bounds = Rect()

    fun bindDock(dock: View, bar: GlassNavigationBar) {
        if (Build.VERSION.SDK_INT < 31 ||
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) return
        doOnAttach {
            if (!isHardwareAccelerated) return@doOnAttach
            navigation = bar
            glass = DockGlass(resources.displayMetrics.density, context.getColour(R.color.a_surface), bar.childCount)
            val listener = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                val x = dock.left + bar.left - left
                val y = dock.top + bar.top - top
                bounds.set(x, y, x + bar.width, y + bar.height)
                invalidate()
            }
            dock.addOnLayoutChangeListener(listener)
            bar.addOnLayoutChangeListener(listener)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val effect = glass
        if (Build.VERSION.SDK_INT < 31 || effect == null || !canvas.isHardwareAccelerated ||
            bounds.isEmpty || bounds.bottom > height || childCount == 0) {
            if (canvas.isHardwareAccelerated) navigation?.backdrop = null
            super.dispatchDraw(canvas)
            return
        }
        val page = effect.begin(width, height)
        try {
            super.dispatchDraw(page)
        } finally {
            effect.end()
        }
        effect.record(canvas, bounds)
        navigation?.backdrop = effect
    }

    override fun onDetachedFromWindow() {
        navigation?.backdrop = null
        if (Build.VERSION.SDK_INT >= 31) glass?.release()
        super.onDetachedFromWindow()
    }
}

@RequiresApi(31)
private class DockGlass(dp: Float, private val surface: Int, private val tabs: Int) : DockBackdrop {
    private val page = RenderNode("Page")
    private val sample = RenderNode("Navigation backdrop")
    private val clip = Path()
    private val blur = RenderEffect.createBlurEffect(7f * dp, 7f * dp, Shader.TileMode.CLAMP)
    private var optics = if (Build.VERSION.SDK_INT >= 33) runCatching { DockOptics(dp) }.getOrNull() else null

    fun begin(width: Int, height: Int): Canvas {
        page.setPosition(0, 0, width, height)
        return page.beginRecording()
    }

    fun end() = page.endRecording()

    fun record(canvas: Canvas, rect: Rect) {
        canvas.drawRenderNode(page)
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
    }

    override fun draw(canvas: Canvas, lens: RectF, lift: Float) {
        canvas.drawRenderNode(sample)
        if (Build.VERSION.SDK_INT < 33 || lift <= 0f || lens.isEmpty) return
        val refraction = optics ?: return
        val r = lens.height() * .5f
        clip.rewind()
        clip.addRoundRect(lens, r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        refraction.drawLens(canvas, sample, lens, lift)
        canvas.restore()
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= 33) optics?.release()
        sample.discardDisplayList()
        page.discardDisplayList()
    }
}
