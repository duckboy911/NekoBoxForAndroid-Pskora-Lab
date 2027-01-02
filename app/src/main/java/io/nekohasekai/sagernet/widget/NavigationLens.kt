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
internal fun RectF.placeLens(width: Int, height: Int, cell: Int, dp: Float, center: Float, lift: Float, speed: Float) {
    if (!center.isFinite() || cell <= 0 || height <= 0) {
        setEmpty()
        return
    }
    val inset = (if (height <= 55 * dp) 3f else 5f) * dp
    val stretch = speed.coerceIn(-.15f, 1f)
    val halfHeight = (height / 2f - inset) * (1f + .022f * lift - .023f * stretch)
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

    fun draw(canvas: Canvas, source: DockBackdrop?, width: Int, height: Int, lift: Float, x: Float, y: Float) {
        dock.set(0f, 0f, width.toFloat(), height.toFloat())
        val r = height / 2f
        if (source != null && canvas.isHardwareAccelerated) {
            // The bar's own outline clips both nodes. Apply the legibility veil *after* both.
            source.draw(canvas, box, lift)
            paint.color = overlay
            canvas.drawRoundRect(dock, r, r, paint)
        }
        edge.draw(canvas, dock, r)
        if (box.isEmpty) return
        val radius = box.height() * .5f
        paint.color = ColorUtils.blendARGB(resting, raised, lift)
        canvas.drawRoundRect(box, radius, radius, paint)
        if (lift > 0f) {
            // A shallow inside bevel, not a blur/filter on the label layer.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            paint.color = Color.argb((18 * lift).toInt(), 0, 0, 0)
            canvas.drawRoundRect(box.left + dp, box.top + dp, box.right - dp, box.bottom - dp,
                radius - dp, radius - dp, paint)
            paint.style = Paint.Style.FILL
            glint.draw(canvas, box, x, y, (glintAlpha * lift).toInt())
        }
        edge.draw(canvas, box, radius, .35f + .65f * lift)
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
        return 1f + .06f * lift * (1f - abs(box.centerX() - center) / reach).coerceIn(0f, 1f)
    }
}
