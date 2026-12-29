package io.nekohasekai.sagernet.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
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
import androidx.core.view.isInvisible
import androidx.core.widget.TextViewCompat
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.databinding.LayoutHomeSheetBinding
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColour

internal fun homeMenuButton(toolbar: Toolbar, item: MenuItem, click: () -> Unit) =
    AppCompatImageButton(toolbar.context, null, androidx.appcompat.R.attr.toolbarNavigationButtonStyle).apply {
        layoutParams = Toolbar.LayoutParams(dp2px(44), dp2px(48))
        setImageDrawable(item.icon)
        contentDescription = item.title
        setOnClickListener { click() }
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

internal class HomeMenuSheet(private val toolbar: Toolbar, private val parent: MenuItem) :
    HomeSheet(toolbar.context) {
    private val back = onBackPressedDispatcher.addCallback(enabled = false) { render(parent) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sheet.sheetBack.setOnClickListener { render(parent) }
        render(parent)
    }

    private fun render(item: MenuItem) {
        val nested = item !== parent
        val manual = nested && parent.itemId == R.id.action_add
        val options = item.subMenu ?: return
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
                if (!nested) setBackgroundResource(R.drawable.a_card_bg)
                for (option in options.children.filter { it.isVisible }) {
                    addView(row(option, false), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                        if (nested && option.isEnabled) bottomMargin = dp2px(4)
                    })
                }
            }
        }
        if (sheet.root.isLaidOut) {
            TransitionManager.beginDelayedTransition(sheet.root, AutoTransition().setDuration(170))
        }
        back.isEnabled = nested
        sheet.sheetBack.isInvisible = !nested
        sheet.sheetTitle.text = item.title
        sheet.sheetBody.removeAllViews()
        sheet.sheetBody.addView(content)
        sheet.sheetScroll.scrollTo(0, 0)
        ViewCompat.setAccessibilityPaneTitle(sheet.root, item.title)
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
            if (option.hasSubMenu()) {
                render(option)
            } else {
                dismiss()
                toolbar.menu.performIdentifierAction(option.itemId, Menu.FLAG_PERFORM_NO_CLOSE)
            }
        }
    }
}
