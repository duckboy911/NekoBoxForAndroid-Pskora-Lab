package io.nekohasekai.sagernet.ui

import android.content.res.ColorStateList
import android.text.SpannableString
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.TextUtils
import android.text.format.Formatter
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout.LayoutParams as Constraints
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import com.google.android.material.appbar.AppBarLayout
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.databinding.LayoutGroupListBinding
import io.nekohasekai.sagernet.ktx.getColour
import kotlin.math.roundToInt

/** Presentation only. The VPN, latency test, traffic and IP lookup have independent lifetimes. */
internal class CatIslandCard(val ui: LayoutGroupListBinding) {
    private val context = ui.root.context
    private val config = context.resources.configuration
    private val density = context.resources.displayMetrics.density
    private val inset = if (config.screenWidthDp < 350) dp(11) else
        context.resources.getDimensionPixelSize(R.dimen.lab_content_inset)
    private val widthDp = config.screenWidthDp - (2 * inset / density).roundToInt()
    private val compact = config.screenHeightDp < 560
    private val tablet = widthDp >= 625
    private val wide = widthDp >= 820
    private val totalLabel = if (widthDp in 486..624 || widthDp >= 766) R.string.a_session else R.string.a_total
    private val dim = context.getColour(R.color.a_island_dim)
    private val ink = context.getColour(R.color.a_ink)
    private val action = context.getColour(R.color.a_island_action)
    private val error = context.getColour(R.color.a_island_error)

    private fun dp(size: Int) = (size * density).roundToInt()

    init {
        configureLayout()
    }

    private fun configureLayout(): Unit = with(ui) {
        dashboardConnectionCard.updateLayoutParams<AppBarLayout.LayoutParams> {
            marginStart = inset
            marginEnd = inset
            if (compact) {
                scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
                    AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
            }
        }
        dashboardConnectionCard.radius = dp(when {
            compact -> 18
            widthDp < 319 -> 20
            widthDp < 366 -> 22
            else -> 25
        }).toFloat()
        val islandWidth = when {
            wide -> (widthDp * .24f).roundToInt().coerceIn(203, 280)
            tablet -> (widthDp * .21f).roundToInt().coerceIn(135, 172)
            widthDp >= 486 -> (widthDp * .28f).roundToInt()
            widthDp in 366..423 -> (widthDp * .31f).roundToInt()
            else -> (widthDp * .30f).roundToInt()
        }
        dashboardIsland.updateLayoutParams<LinearLayout.LayoutParams> { weight = islandWidth.toFloat() }
        dashboardBody.updateLayoutParams<LinearLayout.LayoutParams> { weight = (widthDp - islandWidth).toFloat() }
        val artHeight = when {
            compact -> 66
            wide -> (widthDp * .078f).roundToInt().coerceIn(80, 102)
            tablet -> 76
            else -> (islandWidth * 110f / 140).roundToInt().coerceIn(58, 107)
        }
        dashboardSwitchArea.updateLayoutParams<LinearLayout.LayoutParams> {
            height = dp(artHeight)
            if (wide) {
                width = dp(artHeight * 140 / 110)
                bottomMargin = 0
            }
        }
        dashboardConnectionButton.updateLayoutParams<FrameLayout.LayoutParams> {
            width = dp((artHeight * .91f).roundToInt())
            height = dp((artHeight * .85f).roundToInt())
        }
        dashboardConnectionIcon.updateLayoutParams<FrameLayout.LayoutParams> {
            width = dp((artHeight * .34f).roundToInt())
            height = width
            topMargin = dp((artHeight * .08f).roundToInt() - 2)
        }
        if (wide) {
            dashboardIsland.orientation = LinearLayout.HORIZONTAL
            dashboardIsland.setPaddingRelative(dp(10), 0, dp(8), 0)
            dashboardStatus.updateLayoutParams<LinearLayout.LayoutParams> { width = 0; weight = 1f }
        }
        val pad = dp(when {
            wide -> (widthDp * .024f).roundToInt().coerceIn(21, 33)
            widthDp >= 766 -> 23
            tablet -> 17
            widthDp >= 424 -> 19
            widthDp >= 366 -> 15
            widthDp >= 337 -> 12
            else -> 10
        })
        val numberSize = when {
            compact -> 20
            wide -> (widthDp * .024f).roundToInt().coerceIn(23, 29)
            tablet -> 24
            widthDp >= 424 -> 23
            widthDp >= 366 -> 22
            widthDp >= 337 -> 21
            widthDp >= 293 -> 20
            else -> 18
        }
        for (rate in listOf(dashboardUpload, dashboardDownload)) {
            rate.fitText(12, numberSize)
            rate.updateLayoutParams<LinearLayout.LayoutParams> { height = dp(numberSize + 7) }
        }
        if (tablet && !compact) {
            dashboardTestProfileName.fitText(11, if (wide) 20 else 18)
            dashboardPurityLabel.fitText(10, 15)
        }
        dashboardPulse.isVisible = widthDp >= 293
        dashboardLatencyLabel.isVisible = widthDp >= 486 && config.fontScale <= 1.15f
        if (tablet) {
            configureWideLayout(pad)
        } else {
            dashboardBody.setPadding(pad, dp(if (compact) 1 else 2), pad, dp(if (compact) 3 else 11))
            if (compact) {
                dashboardTestCard.minimumHeight = dp(44)
                dashboardSessionTraffic.updateLayoutParams<Constraints> { topMargin = 0 }
                dashboardPurity.updateLayoutParams<Constraints> { topMargin = 0; height = dp(44) }
                dashboardPurityFace.updateLayoutParams<FrameLayout.LayoutParams> { height = dp(35) }
            }
        }
    }

    private fun TextView.fitText(min: Int, max: Int) {
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, min, max, 1, TypedValue.COMPLEX_UNIT_SP)
    }

    // Tablets put IP below the profile. On wider displays it becomes the trailing action.
    private fun configureWideLayout(pad: Int): Unit = with(ui) {
        val vertical = dp(when {
            compact -> 7
            wide -> 23
            else -> 16
        })
        dashboardBody.setPadding(pad, vertical, pad, vertical)
        dashboardTestCard.orientation = LinearLayout.VERTICAL
        dashboardTestProfileName.updateLayoutParams<LinearLayout.LayoutParams> {
            width = MATCH_PARENT
            height = dp(28)
            weight = 0f
        }
        dashboardTestCard.updateLayoutParams<Constraints> {
            endToEnd = Constraints.UNSET
            matchConstraintDefaultWidth = Constraints.MATCH_CONSTRAINT_PERCENT
            matchConstraintPercentWidth = if (wide) .28f else .4f
            if (wide) bottomToBottom = Constraints.PARENT_ID
        }
        dashboardSessionTraffic.updateLayoutParams<Constraints> {
            startToStart = Constraints.UNSET
            startToEnd = dashboardTestCard.id
            marginStart = dp(7)
            topMargin = 0
            topToBottom = Constraints.UNSET
            topToTop = Constraints.PARENT_ID
            bottomToBottom = Constraints.PARENT_ID
            if (wide) {
                endToEnd = Constraints.UNSET
                endToStart = dashboardPurity.id
                marginEnd = dp(7)
            }
        }
        dashboardPurity.updateLayoutParams<Constraints> {
            topMargin = 0
            if (wide) {
                startToStart = Constraints.UNSET
                topToBottom = Constraints.UNSET
                topToTop = Constraints.PARENT_ID
                width = dp((widthDp * .146f).roundToInt().coerceIn(134, 170))
            } else {
                endToEnd = dashboardTestCard.id
                topToBottom = dashboardTestCard.id
                matchConstraintMaxWidth = dp(171)
                horizontalBias = 0f
            }
        }
        if (wide) dashboardPurityFace.updateLayoutParams<FrameLayout.LayoutParams> { height = dp(46) }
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
            online -> context.getColour(R.color.a_island_online)
            busy -> action
            tone == DashboardHealth.Tone.RED -> error
            else -> dim
        }
        dashboardIsland.setBackgroundColor(context.getColour(if (online) R.color.a_island_mint else R.color.a_island_ice))
        dashboardCat.isActivated = online
        dashboardConnectionIcon.imageTintList = ColorStateList.valueOf(
            context.getColour(if (online) R.color.a_cat_power_on else R.color.a_cat_power_off)
        )
        dashboardConnectionIcon.isVisible = !busy
        dashboardBusy.isVisible = busy
        dashboardConnectionButton.isEnabled = !busy
        dashboardConnectionButton.contentDescription = context.getString(when (state) {
            BaseService.State.Connecting -> R.string.a_starting_vpn
            BaseService.State.Connected -> R.string.a_disconnect
            BaseService.State.Stopping -> R.string.a_stopping_vpn
            else -> R.string.a_connect
        })
        dashboardDot.backgroundTintList = ColorStateList.valueOf(if (online) context.getColour(R.color.a_island_dot) else color)
        dashboardConnectionState.setTextColor(color)
        dashboardConnectionState.setText(status)
        dashboardPurity.isEnabled = !busy && !dashboardPurityBusy.isVisible
        dashboardPurityFace.isActivated = online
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
        dashboardPulse.setColorFilter(if (online) action else dim)
        dashboardRefresh.setColorFilter(if (online) action else dim)
        dashboardRefresh.isVisible = !testing
        dashboardTesting.isVisible = testing
        dashboardLatency.setTextColor(when {
            failed -> error
            online -> ink
            else -> dim
        })
        val reading = when (result) {
            null -> context.getString(R.string.a_no_measurement)
            DashboardConnectionTestResult.Testing -> context.getString(R.string.a_testing)
            is DashboardConnectionTestResult.Success -> context.getString(R.string.a_node_latency_ms, result.elapsedMs)
            DashboardConnectionTestResult.Timeout -> context.getString(R.string.connection_test_timeout_error)
            is DashboardConnectionTestResult.Failure -> context.getString(R.string.a_failure)
        }
        dashboardLatency.text = reading
        val retry = when {
            failed -> R.string.a_retry
            result is DashboardConnectionTestResult.Success -> R.string.a_measure_again
            else -> R.string.a_test
        }
        dashboardRetry.setText(retry)
        if (tablet) dashboardTestCard.doOnLayout { header ->
            // Keep the value and refresh glyph even when a translation or a long ping fills the row.
            fun TextView.textWidth() = paint.measureText(text.toString())
            val spare = header.width - dp(45) - dashboardLatency.textWidth()
            val label = dashboardLatencyLabel.textWidth() + dp(5)
            dashboardLatencyLabel.isVisible = spare >= label
            dashboardRetry.isVisible = header.isEnabled && spare >= label + dashboardRetry.textWidth() + dp(4)
        }
        dashboardReading.contentDescription = when (result) {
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
        dashboardSessionUpload.updateTotal(txTotal)
        dashboardSessionDownload.updateTotal(rxTotal)
    }

    private fun TextView.updateRate(bytes: Long) {
        val value = context.getString(R.string.a_rate, Formatter.formatFileSize(context, bytes))
        if (TextUtils.equals(text, value)) return
        // The localized formatter can insert non-breaking spaces and bidi marks.
        val unit = value.indexOfLast { it.isDigit() } + 1
        text = SpannableString(value).apply {
            setSpan(RelativeSizeSpan(if (wide && !compact) .5f else .56f), unit, length, SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(dim), unit, length, SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun TextView.updateTotal(bytes: Long) {
        val value = context.getString(totalLabel, Formatter.formatFileSize(context, bytes))
        if (text != value) text = value
    }
}
