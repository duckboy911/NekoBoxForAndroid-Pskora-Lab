package io.nekohasekai.sagernet.ui

import android.content.res.ColorStateList
import android.graphics.Outline
import android.text.SpannableString
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.TextUtils
import android.text.format.Formatter
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.databinding.LayoutGroupListBinding
import io.nekohasekai.sagernet.ktx.getColour
import kotlin.math.roundToInt

/** C layout. Collapse via offsets and clipping, not a layout pass on every scroll frame. */
internal class CenteredHeader(val ui: LayoutGroupListBinding) {
    private val context = ui.root.context
    private val density = context.resources.displayMetrics.density
    private val dim = context.getColour(R.color.a_muted)
    private val ink = context.getColour(R.color.a_ink)
    private val action = context.getColour(R.color.a_ip_text)
    private val error = context.getColour(R.color.a_bad)
    private val compact = context.resources.configuration.screenHeightDp < 525
    private var trim = 0
    private fun dp(size: Int) = (size * density).roundToInt()

    init {
        with(ui) {
            ViewCompat.setAccessibilityHeading(dashboardTestProfileName, true)
            // Normal screens pin the session line, compact meter, IP action and bottom gap.
            // Short landscape windows let the whole readout move away, leaving the group rail.
            dashboardConnectionCard.minimumHeight = if (compact) 0 else dp(48 + 56 + 48 + 10)
            dashboardReadout.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, trim, view.width, view.height, 26 * density)
                }
            }
            dashboardTestCard.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (right - left != oldRight - oldLeft) {
                    val room = (right - left - dp(66)).coerceAtLeast(0)
                    dashboardConnectionState.maxWidth = room * 29 / 100
                    dashboardSessionTime.maxWidth = room * 40 / 100
                    dashboardLatency.maxWidth = room * 31 / 100
                }
            }
        }
    }

    fun bindTitle(compactTitle: TextView) = with(ui) {
        dashboardScrollHeader.collapseTitle(dashboardTestProfileName, compactTitle) { extra ->
            if (!compact && trim != extra) {
                trim = extra.coerceAtMost(dp(18))
                dashboardTestCard.translationY = trim.toFloat()
                dashboardMeter.translationY = trim / 2f
                dashboardReadout.invalidateOutline()
            }
        }
        dashboardTestProfileName.doAfterTextChanged { compactTitle.text = it }
        compactTitle.text = dashboardTestProfileName.text
    }

    fun renderConnection(state: BaseService.State, health: DashboardHealth) = with(ui) {
        val busy = state == BaseService.State.Connecting || state == BaseService.State.Stopping
        val online = state.connected
        val tone = health.tone
        // A latency retest does not stop the VPN or change its connection time.
        val status = when {
            online -> R.string.a_online
            state == BaseService.State.Connecting -> R.string.a_island_connecting
            state == BaseService.State.Stopping -> R.string.a_island_stopping
            tone == DashboardHealth.Tone.RED -> tone.label(state)
            else -> R.string.a_island_offline
        }
        val color = when {
            online -> context.getColour(R.color.a_power_on)
            busy -> action
            tone == DashboardHealth.Tone.RED -> error
            else -> dim
        }
        dashboardConnectionButton.changeState(state)
        dashboardBusy.isVisible = busy
        dashboardDot.backgroundTintList = ColorStateList.valueOf(color)
        dashboardConnectionState.setTextColor(if (!online && !busy) color else ink)
        dashboardConnectionState.setText(status)
        dashboardPurity.isEnabled = !busy && !dashboardPurityBusy.isVisible
        dashboardPurity.isActivated = online
        dashboardPurityLabel.setTextColor(if (online) action else dim)
        dashboardPurityIcon.setColorFilter(if (online) action else dim)
        renderLatency(health.result, busy, online)
    }

    fun showIpProgress(checking: Boolean) = with(ui) {
        dashboardPurity.isEnabled = !checking && dashboardConnectionButton.isEnabled
        dashboardPurityBusy.isVisible = checking
        dashboardPurityIcon.isVisible = !checking
        dashboardPurityLabel.setText(if (checking) R.string.a_testing else R.string.a_check_ip)
        dashboardPurity.contentDescription = context.getString(
            if (checking) R.string.a_exit_checking else R.string.a_purity_description
        )
    }

    private fun renderLatency(result: DashboardConnectionTestResult?, busy: Boolean, online: Boolean) = with(ui) {
        val testing = result == DashboardConnectionTestResult.Testing
        val failed = result is DashboardConnectionTestResult.Failure || result == DashboardConnectionTestResult.Timeout
        dashboardTestCard.isEnabled = !busy && !testing
        dashboardSessionTraffic.isEnabled = !busy && !testing
        dashboardDownloadCell.isEnabled = !busy && !testing
        dashboardRefresh.setColorFilter(if (online) action else dim)
        dashboardRefresh.isVisible = !testing
        dashboardTesting.isVisible = testing
        dashboardLatency.setTextColor(when {
            failed -> error
            else -> dim
        })
        val reading = when (result) {
            null -> context.getString(if (online || busy) R.string.a_no_measurement else R.string.a_latency)
            DashboardConnectionTestResult.Testing -> context.getString(R.string.a_testing)
            is DashboardConnectionTestResult.Success -> context.getString(R.string.a_node_latency_ms, result.elapsedMs)
            DashboardConnectionTestResult.Timeout -> context.getString(R.string.connection_test_timeout_error)
            is DashboardConnectionTestResult.Failure -> context.getString(R.string.a_failure)
        }
        dashboardLatency.text = reading
        dashboardLatency.contentDescription = when (result) {
            is DashboardConnectionTestResult.Failure -> context.getString(R.string.a_test_failed, result.reason)
            DashboardConnectionTestResult.Timeout -> context.getString(R.string.a_test_timeout)
            DashboardConnectionTestResult.Testing -> context.getString(R.string.connection_test_testing)
            is DashboardConnectionTestResult.Success -> "$reading · ${context.getString(R.string.a_test_success)}"
            null -> context.getString(R.string.a_test_hint)
        }
    }

    fun renderTraffic(txRate: Long, rxRate: Long, txTotal: Long, rxTotal: Long) = with(ui) {
        dashboardUpload.updateRate(txRate)
        dashboardDownload.updateRate(rxRate)
        dashboardSessionUpload.updateTotal(txTotal, R.string.a_sent)
        dashboardSessionDownload.updateTotal(rxTotal, R.string.a_received)
    }

    private fun TextView.updateRate(bytes: Long) {
        val value = context.getString(R.string.a_rate, Formatter.formatFileSize(context, bytes))
        if (TextUtils.equals(text, value)) return
        // The localized formatter can insert non-breaking spaces and bidi marks.
        val unit = value.indexOfLast { it.isDigit() } + 1
        text = SpannableString(value).apply {
            setSpan(RelativeSizeSpan(.72f), unit, length, SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(dim), unit, length, SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun TextView.updateTotal(bytes: Long, totalLabel: Int) {
        val value = context.getString(totalLabel, Formatter.formatFileSize(context, bytes))
        if (text != value) text = value
    }
}
