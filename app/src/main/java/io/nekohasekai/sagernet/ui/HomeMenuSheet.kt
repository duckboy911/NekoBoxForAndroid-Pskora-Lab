package io.nekohasekai.sagernet.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.LinearLayout
import androidx.activity.addCallback
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.widget.TextViewCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.databinding.LayoutHomeSheetBinding
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColour

internal fun homeMenuButton(toolbar: Toolbar, item: MenuItem, click: (View) -> Unit) =
    AppCompatImageButton(toolbar.context, null, androidx.appcompat.R.attr.toolbarNavigationButtonStyle).apply {
        val size = resources.getDimensionPixelSize(R.dimen.a_page_tool_size)
        layoutParams = Toolbar.LayoutParams(size, size)
        setPadding(0, 0, 0, 0)
        setBackgroundResource(R.drawable.a_tool_press)
        setImageDrawable(item.icon)
        setColorFilter(context.getColour(R.color.a_ink))
        contentDescription = item.title
        setOnClickListener { click(it) }
    }

internal open class HomeSheet(context: Context) : BottomSheetDialog(context) {
    protected val sheet = LayoutHomeSheetBinding.inflate(layoutInflater)

    init {
        setContentView(sheet.root)
        sheet.sheetClose.setOnClickListener { dismiss() }
        ViewCompat.setAccessibilityHeading(sheet.sheetTitle, true)
        behavior.skipCollapsed = true
    }

    override fun onStart() {
        super.onStart()
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
    }
}

internal fun Toolbar.showHomeActions(anchor: View, item: MenuItem, nested: (MenuItem) -> Unit): android.widget.PopupWindow {
    val entries = requireNotNull(item.subMenu).children.filter { it.isVisible }.toList()
    val actions = entries.map { entry ->
        val icon = when (entry.itemId) {
            R.id.action_new_preferred -> R.drawable.a_nav_layers
            R.id.action_import_clipboard -> R.drawable.ic_group_action_copy_outline
            R.id.action_import_file -> R.drawable.a_nav_file
            R.id.action_update_subscription -> R.drawable.a_section_refresh
            R.id.action_connection_url_test, R.id.action_connection_tcp_ping -> R.drawable.a_node_pulse
            R.id.action_connection_test_delete_unavailable -> R.drawable.a_node_delete
            else -> if (entry.hasSubMenu()) R.drawable.a_node_edit else 0
        }
        UpwardAction(entry.itemId, entry.title ?: "", icon, entry.isEnabled,
            nested = entry.hasSubMenu(), checked = entry.isChecked)
    }
    return showUpwardActionMenu(anchor, actions, item.title ?: "") { id ->
        val entry = entries.first { it.itemId == id }
        if (entry.hasSubMenu()) nested(entry) else menu.performIdentifierAction(id, Menu.FLAG_PERFORM_NO_CLOSE)
    }
}

/** Longer tasks (protocol picker and layout preferences) keep a separate scrollable sheet. */
internal class HomeMenuSheet(
    private val toolbar: Toolbar,
    private val parent: MenuItem,
    private val child: MenuItem,
    private val reopen: () -> Unit,
) : HomeSheet(toolbar.context) {
    private fun backToMenu() {
        dismiss()
        toolbar.post { if (toolbar.isAttachedToWindow) reopen() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback { backToMenu() }
        sheet.sheetBack.visibility = View.VISIBLE
        sheet.sheetBack.setOnClickListener { backToMenu() }
        val manual = parent.itemId == R.id.action_add
        val options = child.subMenu ?: return
        val content = if (manual) {
            GridLayout(context).apply {
                columnCount = 2
                for (option in options.children.filter { it.isVisible }) {
                    addView(row(option, true), GridLayout.LayoutParams().apply {
                        columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                        width = 0
                        height = WRAP_CONTENT
                        setMargins(dp2px(3), dp2px(3), dp2px(3), dp2px(3))
                    })
                }
            }
        } else {
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                for (option in options.children.filter { it.isVisible }) {
                    addView(row(option, false), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                        if (option.isEnabled) bottomMargin = dp2px(4)
                    })
                }
            }
        }
        sheet.sheetTitle.text = child.title
        sheet.sheetBody.addView(content)
        ViewCompat.setAccessibilityPaneTitle(sheet.root, child.title)
    }

    private fun row(option: MenuItem, manual: Boolean) = AppCompatTextView(context).apply {
        text = option.title
        gravity = if (manual) Gravity.CENTER else Gravity.CENTER_VERTICAL
        minHeight = dp2px(if (option.isEnabled) 49 else 35)
        textSize = if (option.isEnabled) 15f else 13f
        val inset = dp2px(if (manual) 5 else 16)
        setPadding(inset, dp2px(6), inset, dp2px(6))
        if (!option.isEnabled) {
            setTextColor(context.getColour(R.color.a_muted))
            ViewCompat.setAccessibilityHeading(this, true)
            return@apply
        }
        val destructive = option.itemId == R.id.action_connection_test_delete_unavailable
        setTextColor(context.getColour(when {
            destructive -> R.color.a_bad
            option.isChecked -> R.color.a_accent
            else -> R.color.a_ink
        }))
        val mark = when {
            option.isChecked -> R.drawable.ic_action_done
            option.hasSubMenu() -> R.drawable.ic_navigation_chevron
            else -> 0
        }
        if (manual || option.isCheckable) setBackgroundResource(R.drawable.a_card_bg)
        if (option.isChecked) {
            isSelected = true
            setTypeface(typeface, Typeface.BOLD)
        }
        if (mark != 0) {
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, mark, 0)
            TextViewCompat.setCompoundDrawableTintList(this, textColors)
        }
        isFocusable = true
        setOnClickListener {
            dismiss()
            toolbar.menu.performIdentifierAction(option.itemId, Menu.FLAG_PERFORM_NO_CLOSE)
        }
    }
}
