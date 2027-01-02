package io.nekohasekai.sagernet.widget

import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.tabs.TabLayout
import io.nekohasekai.sagernet.R
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Equal if possible, then natural widths plus equal slack, then horizontal scrolling. */
internal fun segmentWidths(room: Int, labels: IntArray): IntArray {
    if (labels.isEmpty()) return labels
    val equal = labels.all { it <= room / labels.size }
    val slack = if (equal) room else (room - labels.sum()).coerceAtLeast(0)
    return IntArray(labels.size) { i ->
        (if (equal) 0 else labels[i]) + slack / labels.size + if (i < slack % labels.size) 1 else 0
    }
}

/** Retain TabLayoutMediator, pager gestures, accessibility and the original tab listeners. */
class GroupSegments(context: Context, attrs: AttributeSet) : TabLayout(context, attrs) {
    private val dp = resources.displayMetrics.density

    init {
        val edge = (3 * dp).roundToInt()
        setPadding(edge, 0, edge, 0)
        isHorizontalFadingEdgeEnabled = true
        // Keep the XML indicator as the editor/no-track fallback. Material owns its elastic
        // bounds, RTL, pager progress and invalidation, and draws all tab labels above it.
        if (!isInEditMode && background != null) setSelectedTabIndicator(GroupLensDrawable(this))
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        // The rail is fixed to the viewport but the indicator belongs to the scrolling strip.
        if (l != oldl) getChildAt(0)?.invalidate()
    }

    fun label(tab: Tab, name: String) {
        tab.text = name
        tab.customView = AppCompatTextView(context).apply {
            id = android.R.id.text1
            gravity = Gravity.CENTER
            text = name
            typeface = ResourcesCompat.getFont(context, R.font.inter_semibold)
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            this@GroupSegments.tabTextColors?.let { setTextColor(it) }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (room > 0 && tabCount > 0) {
            val natural = IntArray(tabCount) { i ->
                val label = getTabAt(i)?.customView as? AppCompatTextView
                val width = label?.let { it.paint.measureText(it.text.toString()) } ?: 0f
                ceil(width + 26 * dp).toInt().coerceIn((48 * dp).toInt(), maxOf((48 * dp).toInt(), room / 2))
            }
            segmentWidths(room, natural).forEachIndexed { i, width ->
                val cell = getTabAt(i)?.view ?: return@forEachIndexed
                val params = cell.layoutParams as LinearLayout.LayoutParams
                if (params.width != width) {
                    params.width = width
                    cell.forceLayout()
                    getChildAt(0).forceLayout()
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
