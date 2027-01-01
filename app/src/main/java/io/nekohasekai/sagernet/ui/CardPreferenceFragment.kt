package io.nekohasekai.sagernet.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.preference.DropDownPreference
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.SwitchPreference
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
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
        listView.groupAsCards(if (this is SettingsPreferenceFragment) ListKind.SETTINGS else ListKind.GENERAL)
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

internal enum class ListKind { GENERAL, SETTINGS, NODES, RULES }

internal fun RecyclerView.groupAsCards(kind: ListKind = ListKind.GENERAL) {
    val inset = resources.getDimensionPixelSize(R.dimen.lab_content_inset)
    setPadding(inset, paddingTop, inset, paddingBottom)
    clipToPadding = false
    adapter?.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
    addItemDecoration(CardGroups(context, kind))
}

/** Derive corners from current adapter positions, including after sorting, dragging and undo. */
@SuppressLint("RestrictedApi")
internal class CardGroups(context: Context, private val kind: ListKind) : RecyclerView.ItemDecoration() {
    private val card = ContextCompat.getDrawable(context, R.drawable.a_card_bg)!!.mutate()
    // A grouped highlight uses exactly the same clipped first/middle/last corners as the list.
    private val selectedCard = if (kind == ListKind.NODES) {
        ContextCompat.getDrawable(context, R.drawable.a_card_bg)!!.mutate().apply {
            setTint(ContextCompat.getColor(context, R.color.a_node_selected))
        }
    } else null
    private val divider = Paint().apply { color = ContextCompat.getColor(context, R.color.a_line) }
    private val radius = dp2px(26)
    private val indent = dp2px(14)
    private val spacing = dp2px(8)
    private val textRect = Rect()
    private val fadeHeight = dp2px(14).toFloat()
    private val fade = Paint().apply {
        val surface = ContextCompat.getColor(context, R.color.a_surface)
        shader = LinearGradient(0f, 0f, 0f, fadeHeight, surface, ColorUtils.setAlphaComponent(surface, 0), Shader.TileMode.CLAMP)
    }
    private val boundaries = setOf(Key.SERVICE_MODE, Key.SPEED_INTERVAL, Key.CONFIRM_PROFILE_DELETE, Key.LOG_LEVEL)

    private fun boundary(adapter: PreferenceGroupAdapter?, position: Int): Boolean =
        kind == ListKind.SETTINGS && adapter?.getItem(position)?.key?.let { it in boundaries } == true

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (kind == ListKind.NODES || kind == ListKind.RULES || position == RecyclerView.NO_POSITION) return
        outRect.top = when {
            position == 0 -> spacing
            boundary(parent.adapter as? PreferenceGroupAdapter, position) -> 2 * spacing
            else -> 0
        }
        outRect.bottom = if (position == state.itemCount - 1) spacing * 2 else 0
    }

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (kind != ListKind.GENERAL && parent.canScrollVertically(-1)) {
            canvas.drawRect(0f, 0f, parent.width.toFloat(), fadeHeight, fade)
        }
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter ?: return
        val prefs = adapter as? PreferenceGroupAdapter
        if (kind == ListKind.NODES && parent.layoutManager is GridLayoutManager) return
        val rtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        for (index in 0 until parent.childCount) {
            val row = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(row)
            if (position == RecyclerView.NO_POSITION || prefs?.getItem(position) is PreferenceCategory) continue
            if (kind == ListKind.NODES && (row as? MaterialCardView)?.strokeWidth != 0) continue
            if (kind == ListKind.RULES && position == 0) continue // Existing strategy shortcuts.
            val first = position == 0 || (kind == ListKind.RULES && position == 1) ||
                prefs?.getItem(position - 1) is PreferenceCategory || boundary(prefs, position)
            val last = position == adapter.itemCount - 1 || prefs?.getItem(position + 1) is PreferenceCategory ||
                boundary(prefs, position + 1)
            val top = row.top + row.translationY.toInt()
            val bottom = top + row.height
            canvas.save()
            canvas.translate(row.translationX, 0f)
            canvas.clipRect(row.left, top, row.right, bottom)
            val background = if (row.isSelected && selectedCard != null) selectedCard else card
            background.setBounds(row.left, if (first) top else top - radius, row.right, if (last) bottom else bottom + radius)
            background.draw(canvas)
            if (!last) {
                val title = when (kind) {
                    ListKind.NODES, ListKind.RULES -> row.findViewById<View>(R.id.profile_name)
                    ListKind.SETTINGS -> row.findViewById<View>(android.R.id.title)
                    else -> null
                }
                val offset = if (title == null || row !is android.view.ViewGroup) indent else {
                    title.getDrawingRect(textRect)
                    row.offsetDescendantRectToMyCoords(title, textRect)
                    if (rtl) row.width - textRect.right else textRect.left
                }
                val start = if (rtl) row.left else row.left + offset
                val end = if (rtl) row.right - offset else row.right
                canvas.drawRect(start.toFloat(), bottom - 1f, end.toFloat(), bottom.toFloat(), divider)
            }
            canvas.restore()
        }
    }
}
