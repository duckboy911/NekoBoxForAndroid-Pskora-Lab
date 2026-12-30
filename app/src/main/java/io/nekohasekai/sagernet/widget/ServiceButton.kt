package io.nekohasekai.sagernet.widget

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.util.AttributeSet
import android.view.PointerIcon
import androidx.annotation.ColorRes
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import com.google.android.material.floatingactionbutton.FloatingActionButton
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService

class ServiceButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FloatingActionButton(context, attrs) {
    fun changeState(state: BaseService.State, @ColorRes fill: Int, @ColorRes icon: Int) {
        val busy = state == BaseService.State.Connecting || state == BaseService.State.Stopping
        backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, fill))
        imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, icon))
        setImageResource(if (busy) 0 else R.drawable.a_power)
        val description = context.getText(when (state) {
            BaseService.State.Connected -> R.string.stop
            BaseService.State.Connecting -> R.string.connecting
            BaseService.State.Stopping -> R.string.stopping
            else -> R.string.connect
        })
        contentDescription = description
        TooltipCompat.setTooltipText(this, description)
        isEnabled = !busy
        if (Build.VERSION.SDK_INT >= 24) {
            pointerIcon = PointerIcon.getSystemIcon(context,
                if (isEnabled) PointerIcon.TYPE_HAND else PointerIcon.TYPE_WAIT)
        }
    }
}
