package io.nekohasekai.sagernet.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.preference.DropDownPreference
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.SwitchPreference
import androidx.recyclerview.widget.RecyclerView
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.widget.OutboundPreference

abstract class CardPreferenceFragment : PreferenceFragmentCompat() {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // The adapter caches layout IDs when it first walks the preference tree.
        preferenceScreen?.useCardRows()
        super.onViewCreated(view, savedInstanceState)
        setDivider(null)
        listView.groupAsCards()
    }

    private fun PreferenceGroup.useCardRows() {
        for (index in 0 until preferenceCount) {
            val pref = getPreference(index)
            if (pref is PreferenceCategory) {
                pref.layoutResource = R.layout.a_pref_category
                pref.useCardRows()
                continue
            }
            if (pref.icon == null) pref.setIcon(R.drawable.ic_baseline_tune_24)
            when (pref) {
                is SwitchPreference -> {
                    pref.layoutResource = R.layout.a_pref_toggle
                    pref.widgetLayoutResource = R.layout.a_pref_switch
                }
                is OutboundPreference -> pref.layoutResource = R.layout.preference_dropdown_reselectable
                is DropDownPreference -> pref.layoutResource = R.layout.a_pref_menu
                else -> {
                    val hasNote = pref.key == Key.CLEAR_CACHE ||
                        (pref is EditTextPreference && pref.summaryProvider == null && !pref.summary.isNullOrEmpty())
                    if (hasNote) {
                        pref.layoutResource = R.layout.a_pref_toggle
                        pref.widgetLayoutResource = R.layout.a_pref_chevron
                    } else {
                        pref.layoutResource = R.layout.a_pref_row
                    }
                }
            }
        }
    }
}

internal fun RecyclerView.groupAsCards() {
    val inset = resources.getDimensionPixelSize(R.dimen.lab_content_inset)
    setPadding(inset, paddingTop, inset, paddingBottom)
    clipToPadding = false
    adapter?.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    addItemDecoration(CardGroups(context))
}

private class CardGroups(context: Context) : RecyclerView.ItemDecoration() {
    private val card = ContextCompat.getDrawable(context, R.drawable.a_card_bg)!!.mutate()
    private val divider = Paint().apply { color = ContextCompat.getColor(context, R.color.a_line) }
    private val radius = dp2px(18)
    private val indent = dp2px(14)
    private val spacing = dp2px(8)

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        outRect.top = if (position == 0) spacing else 0
        outRect.bottom = if (position == state.itemCount - 1) spacing * 2 else 0
    }

    @SuppressLint("RestrictedApi")
    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter ?: return
        val prefs = adapter as? PreferenceGroupAdapter
        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        for (index in 0 until parent.childCount) {
            val row = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(row)
            if (position == RecyclerView.NO_POSITION || prefs?.getItem(position) is PreferenceCategory) continue
            val first = position == 0 || prefs?.getItem(position - 1) is PreferenceCategory
            val last = position == adapter.itemCount - 1 || prefs?.getItem(position + 1) is PreferenceCategory
            val top = row.top + row.translationY.toInt()
            val bottom = top + row.height
            canvas.save()
            canvas.clipRect(row.left, top, row.right, bottom)
            card.setBounds(row.left, if (first) top else top - radius, row.right, if (last) bottom else bottom + radius)
            card.draw(canvas)
            if (!last) {
                val start = if (rtl) row.left else row.left + indent
                val end = if (rtl) row.right - indent else row.right
                canvas.drawRect(start.toFloat(), bottom - 1f, end.toFloat(), bottom.toFloat(), divider)
            }
            canvas.restore()
        }
    }
}
