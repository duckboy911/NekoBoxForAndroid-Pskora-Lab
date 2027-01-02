package io.nekohasekai.sagernet.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.core.view.children
import com.google.android.material.appbar.AppBarLayout
import io.nekohasekai.sagernet.R

/** Only the moving page header, never the Toolbar containing the glass buttons.
 * AppBarLayout moves above the scrolling viewport as it collapses. Its children
 * can be replayed in the capsules at their real window coordinates, without
 * changing layout, nested scrolling, the opaque title background or hit tests. */
class GlassHeader(context: Context, attrs: AttributeSet) : AppBarLayout(context, attrs),
    ViewTreeObserver.OnPreDrawListener {
    private var targets = emptyList<View>()
    private var source: HeaderSource? = null

    internal fun bindTools(tools: ViewGroup) {
        // An expanded SearchView temporarily removes the left cluster from Toolbar.
        // Retain the original targets across detach/attach; hidden views do not sample.
        targets = tools.children.filter { it.background is GlassSurface }.toList()
        if (isAttachedToWindow) connect()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        connect()
    }

    private fun connect() {
        if (Build.VERSION.SDK_INT < 31 || source != null || targets.isEmpty() || !canSampleGlass()) return
        // Reading order in the moving header. The title can be fully faded before
        // the session row starts: that empty band is not a backdrop.
        val lines = listOfNotNull(
            findViewById<View>(R.id.page_heading),
            findViewById<View>(R.id.dashboard_test_profile_name),
            findViewById<View>(R.id.dashboard_test_card),
            findViewById<View>(R.id.dashboard_readout),
            findViewById<View>(R.id.group_tab),
        )
        source = HeaderSource(targets, lines)
        viewTreeObserver.addOnPreDrawListener(this)
    }

    // The fixed toolbar draws before the scrolling content. Prepare the relationship
    // after layout but before either sibling is recorded, including on a search restore.
    override fun onPreDraw(): Boolean {
        if (Build.VERSION.SDK_INT >= 31) source?.update(this)
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        val header = source
        if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated || header == null || !header.active) {
            super.dispatchDraw(canvas)
            return
        }
        val recording = header.content.beginRecording()
        try {
            super.dispatchDraw(recording)
        } finally {
            header.content.endRecording()
        }
        canvas.drawRenderNode(header.content)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != View.VISIBLE && Build.VERSION.SDK_INT >= 31) source?.clear()
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= 31 && source != null) {
            viewTreeObserver.removeOnPreDrawListener(this)
            source?.clear()
            source = null
        }
        super.onDetachedFromWindow()
    }
}

@RequiresApi(31)
private class HeaderSource(views: List<View>, lines: List<View>) {
    val content = RenderNode("Collapsing header content")
    private val crops = views.filter { it.background is GlassSurface }.map { SurfaceCrop(it, 4f) }.toTypedArray()
    private val lines = lines.toTypedArray()
    private val origin = IntArray(2)
    private val firstLine = IntArray(2)
    var active = false
        private set

    fun update(header: View) {
        // At the resting position the toolbar and content have no overlap. Avoid
        // maintaining a filtered copy of a flat color or a fully hidden header.
        var visible = false
        if (header.top < 0 && header.bottom > 0 && header.isShown && header.windowVisibility == View.VISIBLE) {
            val first = lines.firstOrNull { it.alpha > 0f && it.height > 0 && it.isShown }
            if (first != null) {
                content.setPosition(0, 0, header.width, header.height)
                header.getLocationInWindow(origin)
                first.getLocationInWindow(firstLine)
                val start = firstLine[1] - origin[1]
                for (crop in crops) if (crop.update(content, origin, start)) visible = true
            }
        }
        if (visible == active && (!visible || content.hasDisplayList())) return
        if (visible) active = true else clear()
        header.invalidate()
    }

    fun clear() {
        active = false
        for (crop in crops) crop.clear()
        content.discardDisplayList()
    }
}
