package io.nekohasekai.sagernet.widget

import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.AttributeSet
import android.view.View
import androidx.annotation.RequiresApi
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.doOnAttach
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour

/** Only the page is a source. The dock and its moving selection are siblings, never sampled. */
class GlassPageHost(context: Context, attrs: AttributeSet) : CoordinatorLayout(context, attrs) {
    private var glass: DockGlass? = null
    private val bounds = Rect()

    fun bindDock(dock: View, bar: View) {
        if (Build.VERSION.SDK_INT < 31 ||
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice) return
        doOnAttach {
            if (!isHardwareAccelerated) return@doOnAttach
            glass = DockGlass(resources.displayMetrics.density, context.getColour(R.color.a_surface))
            (bar.background.mutate() as? GradientDrawable)?.setColor(context.getColour(R.color.a_nav_overlay))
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
            super.dispatchDraw(canvas)
            return
        }
        // Record the ordinary child display lists once. No bitmap reads, recursive view.draw()
        // or animation loop; RenderThread reuses these nodes while the page is stationary.
        val page = effect.begin(width, height)
        try {
            super.dispatchDraw(page)
        } finally {
            effect.end()
        }
        effect.draw(canvas, bounds)
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= 31) glass?.release()
        super.onDetachedFromWindow()
    }
}

@RequiresApi(31)
private class DockGlass(private val dp: Float, private val surface: Int) {
    private val page = RenderNode("Page")
    private val sample = RenderNode("Navigation backdrop")
    private val clip = Path()
    private val blur = RenderEffect.createBlurEffect(7f * dp, 7f * dp, Shader.TileMode.CLAMP)
    private val previous = Rect()

    fun begin(width: Int, height: Int): Canvas {
        page.setPosition(0, 0, width, height)
        return page.beginRecording()
    }

    fun end() = page.endRecording()

    fun draw(canvas: Canvas, rect: Rect) {
        canvas.drawRenderNode(page)
        if (previous != rect || !sample.hasDisplayList()) {
            previous.set(rect)
            val width = rect.width()
            val height = rect.height()
            val radius = height / 2f
            clip.rewind()
            clip.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, Path.Direction.CW)
            sample.setPosition(0, 0, width, height)
            // Only the cropped dock-sized node needs an offscreen effect layer.
            val effect = if (Build.VERSION.SDK_INT >= 33) {
                runCatching { lens(width, height) }.getOrDefault(blur)
            } else blur
            sample.setRenderEffect(effect)
        }
        val crop = sample.beginRecording()
        try {
            crop.drawColor(surface)
            crop.translate(-rect.left.toFloat(), -rect.top.toFloat())
            crop.drawRenderNode(page)
        } finally {
            sample.endRecording()
        }
        canvas.save()
        canvas.translate(rect.left.toFloat(), rect.top.toFloat())
        canvas.clipPath(clip)
        canvas.drawRenderNode(sample)
        canvas.restore()
    }

    @RequiresApi(33)
    private fun lens(width: Int, height: Int): RenderEffect {
        val shader = RuntimeShader("""
            uniform shader source;
            uniform float2 size;
            half4 main(float2 p) {
                float radius = size.y * 0.5;
                float2 axis = float2(clamp(p.x, radius, size.x-radius), radius);
                float2 n = (p - axis) / radius;
                float edge = smoothstep(0.52, 1.0, length(n));
                float2 shift = n * (radius * 0.24 * edge);
                half4 color = source.eval(p - shift);
                color.r = source.eval(p - shift * 1.18).r;
                color.b = source.eval(p - shift * 0.82).b;
                return color;
            }
        """.trimIndent())
        shader.setFloatUniform("size", width.toFloat(), height.toFloat())
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "source"), blur)
    }

    fun release() {
        sample.discardDisplayList()
        page.discardDisplayList()
    }
}
