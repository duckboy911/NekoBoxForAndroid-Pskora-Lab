package io.nekohasekai.sagernet.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour
import kotlin.math.abs

/** Compute in physical child coordinates so RTL, uneven pixel widths and compact docks agree. */
internal fun RectF.placeLens(
    width: Int, height: Int, cell: Int, dp: Float, center: Float, lift: Float, speed: Float,
    squash: Float = speed,
) {
    if (!center.isFinite() || cell <= 0 || height <= 0) {
        setEmpty()
        return
    }
    val inset = (if (height <= 55 * dp) 3f else 5f) * dp
    val stretch = speed.coerceIn(-.15f, 1f)
    val halfHeight = minOf(height / 2f - 2f * dp,
        (height / 2f - inset) * (1f + .035f * lift - .052f * squash.coerceIn(-.25f, 1f)))
    val halfWidth = minOf(center - 2 * dp, width - center - 2 * dp,
        cell * .5f * (1f + .025f * lift + .035f * stretch))
    if (halfWidth <= 0f || halfHeight <= 0f) setEmpty()
    else set(center - halfWidth, height / 2f - halfHeight, center + halfWidth, height / 2f + halfHeight)
}

internal class NavigationLens(context: Context, accent: Int) {
    private val overlay = context.getColour(R.color.a_nav_overlay)
    private val resting = context.getColour(R.color.a_nav_lens)
    private val raised = context.getColour(R.color.a_nav_lift)
    private val normal = context.getColour(R.color.a_nav_label)
    private val glintAlpha = Color.alpha(context.getColour(R.color.a_nav_glint))
    private val dp = context.resources.displayMetrics.density
    private val edge = GlassEdge(context)
    private val glint = GlassGlint()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dock = RectF()
    val box = RectF()

    // Keep custom themes readable even over a fully black/white page, including the press light.
    val accentColor: Int = run {
        val page = if (ColorUtils.calculateLuminance(normal) < .5) Color.BLACK else Color.WHITE
        val base = ColorUtils.compositeColors(overlay, page)
        val idle = ColorUtils.compositeColors(resting, base)
        val pressed = ColorUtils.compositeColors(raised, base)
        val lit = ColorUtils.compositeColors(context.getColour(R.color.a_nav_glint), pressed)
        var tone = accent
        for (i in 1..20) {
            if (ColorUtils.calculateContrast(tone, idle) >= 4.6 &&
                ColorUtils.calculateContrast(tone, pressed) >= 4.6 &&
                ColorUtils.calculateContrast(tone, lit) >= 4.6) break
            tone = ColorUtils.blendARGB(accent, normal, i / 20f)
        }
        tone
    }
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    private val erase = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    /** True only when the second source actually made it to the hardware display list. */
    fun draw(
        canvas: Canvas, source: DockBackdrop?, width: Int, height: Int, lift: Float, x: Float, y: Float,
        ink: TabInk? = null,
    ): Boolean {
        dock.set(0f, 0f, width.toFloat(), height.toFloat())
        val r = height / 2f
        var composed = false
        if (source != null && canvas.isHardwareAccelerated) {
            // One base pass. The moving crop replays that same RenderNode, never this View.
            source.drawBase(canvas)
            paint.color = overlay
            canvas.drawRoundRect(dock, r, r, paint)
            if (ink != null) composed = source.drawPressed(canvas, box, lift, ink)
        }
        edge.draw(canvas, dock, r)
        if (box.isEmpty) return false
        val radius = box.height() * .5f
        if (!composed) {
            paint.color = ColorUtils.blendARGB(resting, raised, lift)
            canvas.drawRoundRect(box, radius, radius, paint)
            if (lift > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2 * dp
                paint.color = Color.argb((18 * lift).toInt(), 0, 0, 0)
                canvas.drawRoundRect(box.left + dp, box.top + dp, box.right - dp, box.bottom - dp,
                    radius - dp, radius - dp, paint)
                paint.style = Paint.Style.FILL
                glint.draw(canvas, box, x, y, (glintAlpha * lift).toInt())
            }
        }
        edge.draw(canvas, box, radius, .35f + .65f * lift)
        return composed
    }

    /** On the local crop only. Keep every contrast veil and the touch light below the icon. */
    fun underInk(canvas: Canvas, lift: Float, x: Float, y: Float) {
        canvas.drawColor(overlay)
        canvas.drawColor(ColorUtils.blendARGB(resting, raised, lift))
        glint.draw(canvas, box, x, y, (glintAlpha * lift).toInt())
    }

    /** Remove just the covered icon from the isolated original tab. Never erase label glyphs. */
    fun excludeIcon(canvas: Canvas, split: Int) {
        val saved = canvas.save()
        canvas.clipRect(dock.left, dock.top, dock.right, split.toFloat())
        val radius = box.height() * .5f
        canvas.drawRoundRect(box, radius, radius, erase)
        canvas.restoreToCount(saved)
    }

    /** Apply only to an isolated tab layer. SRC_ATOP keeps glyph alpha and the page untouched. */
    fun tintContent(canvas: Canvas, selected: Boolean) {
        if (selected) canvas.drawColor(normal, PorterDuff.Mode.SRC_ATOP)
        // Leave the narrow bevel in the neutral ink, not the less contrasting theme color.
        val inset = 2 * dp
        val radius = box.height() * .5f - inset
        canvas.drawRoundRect(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset,
            radius, radius, tint)
    }

    fun iconScale(center: Float, lift: Float): Float {
        val reach = box.width() * .5f
        if (lift <= 0f || reach <= 0f) return 1f
        return 1f + .12f * lift * (1f - abs(box.centerX() - center) / reach).coerceIn(0f, 1f)
    }
}
