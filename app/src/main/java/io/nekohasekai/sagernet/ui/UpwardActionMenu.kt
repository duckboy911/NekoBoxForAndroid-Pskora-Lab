package io.nekohasekai.sagernet.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColour

data class UpwardAction(
    val id: Int,
    val title: CharSequence,
    @DrawableRes val icon: Int,
    val enabled: Boolean = true,
    val visible: Boolean = true,
    val nested: Boolean = false,
    val checked: Boolean = false,
)

internal fun showUpwardActionMenu(
    anchor: View,
    actions: List<UpwardAction>,
    title: CharSequence,
    onAction: (Int) -> Unit,
): PopupWindow {
    val context = anchor.context
    val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    lateinit var window: PopupWindow
    for (action in actions.filter { it.visible }) {
        val row = LayoutInflater.from(context).inflate(R.layout.layout_group_action_outline, content, false)
        val icon = row.findViewById<ImageView>(R.id.group_action_icon)
        val label = row.findViewById<TextView>(R.id.group_action_title)
        val destructive = action.id == R.id.action_delete || action.id == R.id.action_connection_test_delete_unavailable
        val color = context.getColour(when {
            destructive -> R.color.a_bad
            action.checked -> R.color.a_accent
            else -> R.color.a_ink
        })
        icon.isVisible = action.icon != 0
        icon.setImageResource(action.icon)
        icon.imageTintList = ColorStateList.valueOf(color)
        label.text = action.title
        label.setTextColor(color)
        val mark = when {
            action.checked -> R.drawable.ic_action_done
            action.nested -> R.drawable.ic_navigation_chevron
            else -> 0
        }
        if (mark != 0) label.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, mark, 0)
        row.isEnabled = action.enabled
        row.isSelected = action.checked
        row.alpha = if (action.enabled) 1f else .4f
        row.setOnClickListener {
            window.dismiss()
            onAction(action.id)
        }
        content.addView(row)
    }
    window = anchoredMenu(anchor, title, content)
    return window
}

/** One window policy for group, node and toolbar actions. Never place the last row off screen. */
internal fun anchoredMenu(anchor: View, title: CharSequence, content: LinearLayout): PopupWindow {
    val context = anchor.context
    val window = PopupWindow(context)
    val heading = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(context).apply {
            text = title
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPaddingRelative(dp2px(14), 0, 0, 0)
            setTextColor(context.getColour(R.color.a_muted))
            ViewCompat.setAccessibilityHeading(this, true)
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(AppCompatImageButton(context).apply {
            contentDescription = context.getString(R.string.a_close)
            setBackgroundResource(R.drawable.a_tool_press)
            setImageResource(R.drawable.a_close)
            setOnClickListener { window.dismiss() }
        }, dp2px(44), dp2px(44))
    }
    val scroll = ScrollView(context).apply {
        setBackgroundResource(R.drawable.a_glass_panel)
        clipToOutline = true
        setPadding(dp2px(6), 0, dp2px(6), dp2px(6))
        addView(content, MATCH_PARENT, WRAP_CONTENT)
    }
    content.addView(heading, 0, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    val safe = Rect()
    anchor.getWindowVisibleDisplayFrame(safe)
    val root = anchor.rootView
    val rootLocation = IntArray(2)
    root.getLocationOnScreen(rootLocation)
    ViewCompat.getRootWindowInsets(root)?.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    )?.let { insets ->
        safe.left = maxOf(safe.left, rootLocation[0] + insets.left)
        safe.top = maxOf(safe.top, rootLocation[1] + insets.top)
        safe.right = minOf(safe.right, rootLocation[0] + root.width - insets.right)
        safe.bottom = minOf(safe.bottom, rootLocation[1] + root.height - insets.bottom)
    }
    val location = IntArray(2)
    anchor.getLocationOnScreen(location)
    val margin = dp2px(8)
    val gap = dp2px(5)
    val width = minOf(dp2px(284), (safe.width() - 2 * margin).coerceAtLeast(1))
    val above = location[1] - gap - safe.top - margin
    val below = safe.bottom - margin - (location[1] + anchor.height + gap)
    scroll.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
    val down = scroll.measuredHeight <= below || below >= above
    val height = minOf(scroll.measuredHeight, maxOf(above, below).coerceAtLeast(1))
    val minX = safe.left + margin
    val x = (location[0] + anchor.width / 2 - width / 2)
        .coerceIn(minX, (safe.right - margin - width).coerceAtLeast(minX))
    val y = if (down) location[1] + anchor.height + gap else location[1] - height - gap
    val origin = IntArray(2)
    root.getLocationInWindow(origin)
    window.contentView = scroll
    window.width = width
    window.height = height
    window.isFocusable = true
    window.isOutsideTouchable = true
    window.elevation = dp2px(10).toFloat()
    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
    window.showAtLocation(root, Gravity.NO_GRAVITY,
        x - rootLocation[0] + origin[0], y - rootLocation[1] + origin[1])
    return window
}
