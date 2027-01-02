package io.nekohasekai.sagernet.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour

/** Drawn by TabLayout *before* its children. The only optical source is the actual track. */
internal class GroupLensDrawable(private val rail: GroupSegments) : Drawable() {
    private val dp = rail.resources.displayMetrics.density
    private val box = RectF()
    private val clip = Path()
    private val matrix = Matrix()
    private val edge = GlassEdge(rail.context)
    private val glint = GlassGlint()
    private val shine = Color.alpha(rail.context.getColour(R.color.a_nav_glint))
    private val light = rail.context.getColour(R.color.a_slider_light)
    private val body = rail.context.getColour(R.color.a_slider)
    // During elastic travel even a muted, not-yet-selected title may sit over the lens.
    private val coatOpacity = if (ColorUtils.calculateLuminance(body) < .5) .36f else .84f
    // The curved shoulders transmit more of the track than the flatter reading area.
    private val glaze = LinearGradient(0f, 0f, 0f, 1f,
        intArrayOf(ColorUtils.setAlphaComponent(light, 124), light, body, ColorUtils.setAlphaComponent(body, 106)),
        floatArrayOf(0f, .14f, .8f, 1f), Shader.TileMode.CLAMP)
    private val shade = LinearGradient(0f, 0f, .28f, 1f, 0x02000000, 0x24000000, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var strength = 255

    override fun onBoundsChange(bounds: Rect) {
        box.set(bounds)
        box.inset(0f, 6f * dp)
        clip.rewind()
        if (box.isEmpty) return
        val r = box.height() * .5f
        clip.addRoundRect(box, r, r, Path.Direction.CW)
        matrix.setScale(box.width(), box.height())
        matrix.postTranslate(box.left, box.top)
        glaze.setLocalMatrix(matrix)
        shade.setLocalMatrix(matrix)
    }

    override fun draw(canvas: Canvas) {
        if (box.isEmpty || strength == 0) return
        val radius = box.height() * .5f
        val track = rail.background
        val strip = rail.getChildAt(0)
        // Replay just the background drawable, never the View or its labels. A fixed optical
        // depth limits displacement even when the elastic indicator spans several tabs.
        if (track != null && !track.bounds.isEmpty && strip != null && strength == 255) {
            val depth = minOf(2.5f * dp, radius * .2f)
            val save = canvas.save()
            canvas.clipPath(clip)
            canvas.scale(1f + 2f * depth / box.width(), 1f + depth / radius, box.centerX(), box.centerY())
            canvas.translate((rail.scrollX - strip.left).toFloat(), -strip.top.toFloat())
            track.draw(canvas)
            canvas.restoreToCount(save)
        }

        paint.style = Paint.Style.FILL
        paint.shader = glaze
        paint.alpha = (coatOpacity * strength).toInt()
        canvas.drawRoundRect(box, radius, radius, paint)

        // A directional shadow just inside the rim, with no offscreen layer or blur.
        val inset = minOf(1.4f * dp, radius * .5f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * inset
        paint.shader = shade
        paint.alpha = strength
        canvas.drawRoundRect(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset,
            radius - inset, radius - inset, paint)
        glint.draw(canvas, box, box.left + radius, box.top, (shine * coatOpacity * strength / 255f).toInt())
        edge.draw(canvas, box, radius, strength / 255f)
    }

    override fun getAlpha() = strength
    override fun setAlpha(alpha: Int) {
        strength = alpha.coerceIn(0, 255)
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
