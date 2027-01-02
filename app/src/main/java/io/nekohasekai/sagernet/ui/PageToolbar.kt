package io.nekohasekai.sagernet.ui

import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.ActionMenuView
import androidx.appcompat.widget.AppCompatImageButton
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.setPadding
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import com.google.android.material.appbar.AppBarLayout
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.widget.GlassHeader
import io.nekohasekai.sagernet.widget.GlassSurface

/** The search icon moves, but the Toolbar still owns the expanded SearchView and back action. */
internal fun Toolbar.pageTools(activity: MainActivity, page: View, search: (() -> Unit)? = null): TextView {
    val heading = title
    title = null
    navigationIcon = null
    navigationContentDescription = null
    setContentInsetsRelative(0, 0)
    contentInsetEndWithActions = 0
    val inset = resources.getDimensionPixelSize(R.dimen.lab_content_inset)
    updatePaddingRelative(start = inset, end = inset)
    installToolCapsules({ activity.binding.drawerLayout.openDrawer(GravityCompat.START) }, search)
    val headerId = if (search == null) R.id.page_title_scroll else R.id.dashboard_scroll_header
    page.findViewById<GlassHeader>(headerId)?.bindTools(this)
    val text = AppCompatTextView(context).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(context.getColour(R.color.a_ink))
        ViewCompat.setAccessibilityHeading(this, true)
    }
    text.gravity = Gravity.CENTER
    text.textSize = 17f
    addView(text, Toolbar.LayoutParams(WRAP_CONTENT, dp2px(48), Gravity.CENTER))
    if (search != null) {
        text.visibility = View.INVISIBLE
        text.setOnClickListener { this@pageTools.performClick() }
    } else {
        text.text = heading
        val scroll = page.findViewById<AppBarLayout>(R.id.page_title_scroll)
        val large = page.findViewById<TextView>(R.id.page_heading)
        if (resources.configuration.screenHeightDp < 525) {
            scroll.visibility = View.GONE
        } else {
            large.text = heading
            ViewCompat.setAccessibilityHeading(large, true)
            scroll.collapseTitle(large, text)
        }
    }
    return text
}

internal fun Toolbar.installToolCapsules(openDrawer: () -> Unit, search: (() -> Unit)?) {
    val size = resources.getDimensionPixelSize(R.dimen.a_page_tool_size)
    fun View.styleCapsule() {
        background = GlassSurface(context, 40f)
        elevation = dp2px(2).toFloat()
        clipToOutline = true
        setPadding(0)
    }
    val cluster = LinearLayout(context).apply { styleCapsule() }
    fun tool(icon: Int, label: Int, action: () -> Unit) {
        cluster.addView(AppCompatImageButton(context).apply {
            setBackgroundResource(R.drawable.a_tool_press)
            setImageResource(icon)
            setPadding(0)
            contentDescription = context.getText(label)
            setOnClickListener { action() }
        }, size, size)
    }
    tool(R.drawable.a_sidebar, R.string.a_drawer, openDrawer)
    if (search != null) tool(R.drawable.a_search, R.string.a_search_profiles, search)
    addView(cluster, Toolbar.LayoutParams(WRAP_CONTENT, size, Gravity.START or Gravity.CENTER_VERTICAL))
    children.filterIsInstance<ActionMenuView>().firstOrNull()?.apply {
        styleCapsule()
        // A wrap-content menu is measured at Toolbar's maxButtonHeight, not its items' height.
        // Keep the system LayoutParams so expanding/collapsing search still works.
        updateLayoutParams<Toolbar.LayoutParams> {
            height = size
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
    }
}

/** Both titles have a real layout slot, so neither one can cover a toolbar button. */
internal fun AppBarLayout.collapseTitle(large: TextView, small: TextView, onTravel: (Int) -> Unit = {}) {
    small.visibility = View.INVISIBLE
    addOnOffsetChangedListener(AppBarLayout.OnOffsetChangedListener { _, offset ->
        val travel = large.height.coerceAtLeast(1)
        val fraction = (-offset.toFloat() / travel).coerceIn(0f, 1f)
        large.scaleX = 1f - .3f * fraction
        large.scaleY = large.scaleX
        large.alpha = (1f - fraction * 1.4f).coerceAtLeast(0f)
        small.alpha = ((fraction - .45f) / .55f).coerceIn(0f, 1f)
        small.translationY = dp2px(12) * (1f - small.alpha)
        small.visibility = if (small.alpha > 0f) View.VISIBLE else View.INVISIBLE
        large.importantForAccessibility = if (fraction > .5f)
            View.IMPORTANT_FOR_ACCESSIBILITY_NO else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        small.importantForAccessibility = if (fraction > .5f)
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO
        onTravel((-offset - travel).coerceAtLeast(0))
    })
}
