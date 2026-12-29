package moe.matsuri.nb4a.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.res.TypedArrayUtils
import androidx.core.graphics.ColorUtils
import androidx.core.view.setPadding
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColorAttr
import io.nekohasekai.sagernet.utils.Theme

class ColorPickerPreference
@JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = TypedArrayUtils.getAttr(
        context,
        androidx.preference.R.attr.editTextPreferenceStyle,
        android.R.attr.editTextPreferenceStyle
    )
) : Preference(context, attrs, defStyle) {

    private fun swatch(fill: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        if (ColorUtils.calculateContrast(fill, ContextCompat.getColor(context, R.color.a_card)) < 2.0) {
            setStroke(dp2px(1), ContextCompat.getColor(context, R.color.a_muted))
        } else {
            setStroke(1, ContextCompat.getColor(context, R.color.a_line))
        }
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val color = if (getPersistedInt(0) == Theme.BLACK) {
            ContextCompat.getColor(context, R.color.material_light_black)
        } else {
            context.getColorAttr(R.attr.colorPrimary)
        }
        (holder.findViewById(android.R.id.icon) as ImageView).apply {
            imageTintList = null
            setImageDrawable(null)
            background = InsetDrawable(swatch(color), dp2px(3))
        }
    }

    override fun onClick() {
        super.onClick()
        lateinit var dialog: AlertDialog
        val grid = GridLayout(context).apply { columnCount = 4 }
        val size = dp2px(54)
        val theme = Theme.getTheme()
        context.resources.getIntArray(R.array.material_colors).forEachIndexed { index, color ->
            val themeId = index + 1
            val button = ImageView(context).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = size
                    height = size
                }
                background = InsetDrawable(swatch(color), dp2px(7))
                contentDescription = "$title $themeId"
                isFocusable = true
                isSelected = Theme.getTheme(themeId) == theme
                if (isSelected) {
                    setPadding(dp2px(15))
                    setImageResource(R.drawable.ic_action_done)
                    setColorFilter(if (ColorUtils.calculateLuminance(color) > 0.45) Color.BLACK else Color.WHITE)
                }
                setOnClickListener {
                    dialog.dismiss()
                    if (!isSelected) {
                        persistInt(themeId)
                        callChangeListener(themeId)
                    }
                }
            }
            grid.addView(button)
        }
        dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(ScrollView(context).apply {
                addView(grid, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL
                ))
            })
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
