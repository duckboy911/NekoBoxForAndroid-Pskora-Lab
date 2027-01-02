package io.nekohasekai.sagernet.widget

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import androidx.annotation.ColorRes
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Finite springs: never put a page transaction behind an open-ended physics simulation. */
internal object GlassMotion {
    val enabled: Boolean get() = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()

    // Critically damped travel. Normalize the endpoint to land exactly on the tab center.
    val settle = TimeInterpolator { t ->
        val x = 7.0 * t
        ((1 - (1 + x) * exp(-x)) / (1 - 8 * exp(-7.0))).toFloat()
    }

    // Only the material rebounds, never the navigation position or service state.
    val rebound = TimeInterpolator { t ->
        if (t >= 1f) 1f else (1 - exp(-6.0 * t) * (cos(7.0 * t) + 6.0 / 7 * sin(7.0 * t))).toFloat()
    }
}

/** One light direction for the controls. Reposition the gradient, not the hit target. */
internal class GlassEdge(context: Context) {
    private val dp = context.resources.displayMetrics.density
    private val shine = context.getColour(R.color.a_rim)
    private val light = LinearGradient(0f, 0f, .28f, 1f,
        intArrayOf(shine, 0x30FFFFFF, 0x05FFFFFF, 0x24000000, shine),
        floatArrayOf(0f, .28f, .50f, .84f, 1f), Shader.TileMode.CLAMP)
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(1f, .85f * dp)
        shader = light
    }

    fun draw(canvas: Canvas, box: RectF, radius: Float, strength: Float = 1f) {
        if (box.isEmpty) return
        matrix.setScale(box.width(), box.height())
        matrix.postTranslate(box.left, box.top)
        light.setLocalMatrix(matrix)
        paint.alpha = (255 * strength).toInt().coerceIn(0, 255)
        val inset = paint.strokeWidth / 2f
        val r = (radius - inset).coerceAtLeast(0f)
        canvas.drawRoundRect(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset, r, r, paint)
    }
}

/** The same round outline and hit area are retained on both render paths. */
internal class GlassSurface(
    context: Context,
    radiusDp: Float,
    private val strength: Float = 1f,
    @ColorRes veil: Int = R.color.a_tool_veil,
) : GradientDrawable() {
    private val edge = GlassEdge(context)
    private val box = RectF()
    private val film = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColour(veil) }
    val surfaceRadius = radiusDp * context.resources.displayMetrics.density
    var backdrop: SurfaceBackdrop? = null
        set(value) {
            if (field === value) return
            field = value
            invalidateSelf()
        }

    init {
        setColor(context.getColour(R.color.a_glass))
        setCornerRadius(surfaceRadius)
    }

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        val radius = minOf(surfaceRadius, box.width() * .5f, box.height() * .5f)
        val sample = backdrop
        if (sample == null || !canvas.isHardwareAccelerated) {
            super.draw(canvas)
        } else {
            // Both hosts clip to this drawable's round outline. Text and actions draw later.
            sample.draw(canvas)
            canvas.drawRoundRect(box, radius, radius, film)
        }
        edge.draw(canvas, box, radius, strength)
    }
}

/** Soft, bounded touch light. The caller clips this to the glass, never to the whole page. */
internal class GlassGlint {
    private val glow = RadialGradient(0f, 0f, 1f, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP)
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = glow }

    fun draw(canvas: Canvas, box: RectF, x: Float, y: Float, alpha: Int) {
        if (alpha <= 0 || box.isEmpty) return
        val radius = box.height() * .9f
        matrix.setScale(radius, radius)
        matrix.postTranslate(x.coerceIn(box.left, box.right), y.coerceIn(box.top, box.bottom))
        glow.setLocalMatrix(matrix)
        paint.alpha = alpha
        val r = box.height() * .5f
        canvas.drawRoundRect(box, r, r, paint)
    }
}
