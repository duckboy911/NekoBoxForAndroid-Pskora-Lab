package io.nekohasekai.sagernet.ui

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import io.nekohasekai.sagernet.GroupOrder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.database.ProxyEntity

// A transient results page must not reuse the preferred fragment. Room IDs are positive;
// inverting one keeps it distinct from the real pages and RecyclerView.NO_ID (-1).
internal fun groupPageId(groupId: Long, preferredSearchId: Long?): Long =
    if (groupId == preferredSearchId) groupId.inv() else groupId

internal val nodeDelayOrder = compareBy<ProxyEntity> { if (it.status == 1) it.ping else Int.MAX_VALUE }
    .thenBy { it.userOrder }

/** Normalize a display label without modifying the stored/exported name. */
internal fun nodeDisplayTitle(name: String): String {
    val flagEnd = flagLength(name)
    if (flagEnd == 0) return name
    var end = flagEnd
    var divider = false
    while (end < name.length) {
        val ch = name[end]
        if (ch in "|｜│┃丨") divider = true
        else if (!ch.isWhitespace()) break
        end++
    }
    if (!divider) return name
    return name.replaceRange(flagEnd, end, if (end == name.length) "" else " ")
}

// Two regional indicators; a variation selector is part of the same display glyph.
private fun flagLength(title: String): Int {
    if (title.length <= 4 || title.codePointAt(0) !in 0x1F1E6..0x1F1FF ||
        title.codePointAt(2) !in 0x1F1E6..0x1F1FF) return 0
    return if (title[4] == '\uFE0F') 5 else 4
}

internal fun leadingFlag(title: String): String {
    val end = flagLength(title)
    return if (end == 0 || title.substring(end).isBlank()) "" else title.substring(0, end)
}

internal fun titleWithoutFlag(name: String): String {
    val normalized = nodeDisplayTitle(name)
    return normalized.removePrefix(leadingFlag(normalized)).trimStart()
}

internal fun nodeActionsLocked(state: BaseService.State, selected: Boolean, current: Boolean) =
    (selected || current) && (state.started || state == BaseService.State.Stopping)

internal fun nodeDragAllowed(order: Int, state: BaseService.State, selector: Boolean, searching: Boolean) =
    order == GroupOrder.ORIGIN && !selector && !searching &&
            state != BaseService.State.Connecting && state != BaseService.State.Stopping

class NodeListLayout(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private lateinit var list: RecyclerView
    private val screenPosition = IntArray(2)
    private var pressing = false
    private var pending: (() -> Unit)? = null
    private val runPending = Runnable {
        val action = pending
        pending = null
        action?.invoke()
    }
    var pressedControls = false
        private set
    var cancelled = false
        private set

    override fun onFinishInflate() {
        super.onFinishInflate()
        list = findViewById(R.id.configuration_list)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) = schedule()
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy != 0) schedule()
            }
        })
    }

    // ItemTouchHelper and the fast scroller can consume the end of a gesture inside RecyclerView.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressing = true
                cancelled = false
                val row = list.findChildViewUnder(event.x, event.y)
                fun pressingInside(id: Int): Boolean {
                    val controls = row?.findViewById<View>(id)?.takeIf { it.isShown } ?: return false
                    controls.getLocationOnScreen(screenPosition)
                    return event.rawX.toInt() - screenPosition[0] in 0 until controls.width &&
                            event.rawY.toInt() - screenPosition[1] in 0 until controls.height
                }
                pressedControls = pressingInside(R.id.a_node_actions) || pressingInside(R.id.profile_diagnostics) ||
                        pressingInside(R.id.profile_status)
                schedule()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pressing = false
                cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
                schedule()
            }
        }
        val handled = super.dispatchTouchEvent(event)
        if (!handled && event.actionMasked == MotionEvent.ACTION_DOWN) {
            pressing = false
            schedule()
        }
        return handled
    }

    internal fun afterInput(action: () -> Unit) {
        pending = action
        schedule()
    }

    private fun schedule() {
        if (pending == null) return
        removeCallbacks(runPending)
        if (!pressing && list.scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            postDelayed(runPending, 180)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(runPending)
        pressing = false
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        schedule()
    }
}
