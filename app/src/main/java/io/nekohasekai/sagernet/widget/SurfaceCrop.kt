/*
 * Refraction adapted from Kyant's Backdrop 2.0.2, internal/Shaders.kt.
 * Copyright 2025 Kyant. Apache-2.0 (see assets/Backdrop-LICENSE.txt).
 * Modified for same-window View crops: bounded symmetric SDF, single sample and rim light.
 */
package io.nekohasekai.sagernet.widget

import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour

internal fun View.canSampleGlass() = Build.VERSION.SDK_INT >= 31 && isHardwareAccelerated &&
    !(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice

/** Relative to the raw source, NOT its clipped visible rectangle. Partial overlap must
 * keep its original origin: the uncovered part is filled with the page surface. */
internal fun Rect.placeCrop(
    x: Int, y: Int, w: Int, h: Int, sourceWidth: Int, sourceHeight: Int, contentTop: Int = 0,
): Boolean {
    set(x, y, x + w, y + h)
    if (!isEmpty && sourceWidth > 0 && sourceHeight > 0 && contentTop < sourceHeight &&
        intersects(0, maxOf(0, contentTop), sourceWidth, sourceHeight)) return true
    setEmpty()
    return false
}

internal fun interface SurfaceBackdrop {
    fun draw(canvas: Canvas)
}

/** One small, filtered display list. Changes in the referenced source node propagate
 * through HWUI; stationary controls need no new recording when the content scrolls. */
@RequiresApi(31)
internal class SurfaceCrop(private val target: View, private val blurDp: Float) : SurfaceBackdrop {
    private val surface = target.background as GlassSurface
    private val base = target.context.getColour(R.color.a_surface)
    private val dp = target.resources.displayMetrics.density
    private val crop = RenderNode("Glass control")
    private val offset = IntArray(2)
    private val bounds = Rect()
    private val previous = Rect()
    private var failed = false
    private var refraction: SurfaceRefraction? = null
    private var useRefraction = Build.VERSION.SDK_INT >= 33

    fun update(source: RenderNode, origin: IntArray, contentTop: Int = 0): Boolean {
        if (failed || !target.isShown || target.background !== surface) return clear()
        target.getLocationInWindow(offset)
        if (!bounds.placeCrop(offset[0] - origin[0], offset[1] - origin[1], target.width, target.height,
                source.width, source.height, contentTop)) return clear()
        if (bounds == previous && crop.hasDisplayList()) return true
        val w = bounds.width()
        val h = bounds.height()
        if (crop.width != w || crop.height != h) {
            val blur = runCatching {
                RenderEffect.createBlurEffect(dp * blurDp, dp * blurDp, Shader.TileMode.CLAMP)
            }.getOrNull() ?: run {
                failed = true
                return clear()
            }
            val glass = if (Build.VERSION.SDK_INT >= 33 && useRefraction) runCatching {
                val lens = refraction ?: SurfaceRefraction(dp).also { refraction = it }
                val program = lens.forSize(w, h, surface.surfaceRadius)
                RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(program, "source"), blur)
            }.getOrElse {
                // A failed shader only affects this control. Keep Android 12's blur path.
                useRefraction = false
                refraction = null
                null
            } else null
            crop.setPosition(0, 0, w, h)
            crop.setRenderEffect(glass ?: blur)
        }
        val canvas = crop.beginRecording()
        try {
            canvas.drawColor(base)
            canvas.translate(-bounds.left.toFloat(), -bounds.top.toFloat())
            canvas.drawRenderNode(source)
        } finally {
            crop.endRecording()
        }
        previous.set(bounds)
        surface.backdrop = this
        return true
    }

    override fun draw(canvas: Canvas) = canvas.drawRenderNode(crop)

    fun clear(): Boolean {
        if (previous.isEmpty) return false
        if (surface.backdrop === this) surface.backdrop = null
        if (crop.hasDisplayList()) crop.discardDisplayList()
        previous.setEmpty()
        return false
    }
}

/** Kept in a separate class so Android 12 never loads RuntimeShader. */
@RequiresApi(33)
internal class SurfaceRefraction(private val dp: Float) {
    private val shader = RuntimeShader(SOURCE)

    fun forSize(w: Int, h: Int, corner: Float): RuntimeShader {
        val radius = minOf(corner, w * .5f, h * .5f)
        shader.setFloatUniform("extent", w * .5f, h * .5f)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("band", minOf(radius, 12f * dp).coerceAtLeast(1f))
        shader.setFloatUniform("depth", minOf(radius * .7f, 14f * dp))
        return shader
    }

    private companion object {
        const val SOURCE = """
            uniform shader source;
            uniform float2 extent;
            uniform float radius;
            uniform float band;
            uniform float depth;
            half4 main(float2 p) {
                float2 d = p - extent;
                float2 q = abs(d) - extent + float2(radius);
                float2 v = max(q, float2(0.0));
                float len = length(v);
                float sd = len + min(max(q.x, q.y), 0.0) - radius;
                if (sd <= -band) return source.eval(p);
                float2 axis = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
                float2 n = sign(d) * (len > 0.001 ? v / max(0.001, len) : axis);
                float t = clamp(1.0 + sd / band, 0.0, 1.0);
                float bend = depth * (1.0 - sqrt(max(0.0, 1.0 - t * t)));
                half4 c = source.eval(p - n * bend);
                float light = dot(n, float2(-0.4472, -0.8944));
                float rim = light * abs(light) * t * t;
                return half4(half3(clamp(float3(c.rgb) + 0.16 * rim, 0.0, 1.0)), c.a);
            }
        """
    }
}
