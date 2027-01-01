package io.nekohasekai.sagernet.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour

/** Use the device's emoji font, without shipping a flag collection or inferring a country. */
class NodeFlag(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val radius = 4.5f * dp
    private val emoji = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColour(R.color.a_flag_edge)
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * dp
    }
    var flag = ""
        set(value) {
            field = value
            contentDescription = value
            visibility = if (value.isEmpty()) GONE else VISIBLE
            invalidate()
        }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        emoji.textSize = width.toFloat()
        val advance = emoji.measureText(flag)
        if (advance > 0f) emoji.textSize *= width * 1.08f / advance
        canvas.drawText(flag, width / 2f, (height - emoji.ascent() - emoji.descent()) / 2f, emoji)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, edge)
    }
}
