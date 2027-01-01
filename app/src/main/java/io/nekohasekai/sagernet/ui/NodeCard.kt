package io.nekohasekai.sagernet.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.ImageViewCompat
import com.google.android.material.color.MaterialColors
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.databinding.LayoutProfileBinding
import io.nekohasekai.sagernet.ktx.alert
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColour

/** Shared presentation and gestures. Each list chooses the profile that owns the speed test. */
internal class NodeCard(private val binding: LayoutProfileBinding, private val grid: Boolean) {
    private val card = binding.root
    private val ink = card.context.getColour(R.color.a_ink)
    private val surface = card.context.getColour(R.color.a_card)
    private val primary = MaterialColors.getColor(card, R.attr.colorPrimary)
    private val accent = when {
        primary == card.context.getColour(R.color.a_primary_fill) -> card.context.getColour(R.color.a_accent)
        ColorUtils.calculateContrast(primary, surface) < 4.5 -> ColorUtils.blendARGB(primary, ink, .45f)
        else -> primary
    }
    private val selectedSurface = card.context.getColour(R.color.a_node_selected)
    private val muted = card.context.getColour(R.color.a_muted)
    private val selectedDetail = card.context.getColour(R.color.a_node_selected_detail)
    private val error = card.context.getColour(R.color.a_bad)
    private val selectedError = card.context.getColour(R.color.a_node_selected_error)
    private var readingFailed = false
    private val widthDp = card.resources.configuration.screenWidthDp
    private val normal = ResourcesCompat.getFont(card.context, R.font.inter_regular)
    private val strong = ResourcesCompat.getFont(card.context, R.font.inter_semibold)

    init {
        with(binding) {
            // The chain editor uses the same XML without this presenter and keeps its edit button.
            edit.isVisible = false
            share.isVisible = false
            remove.isVisible = false
            applySelectionColors(false)
            profileName.textSize = when {
                grid || widthDp < 350 -> 14f
                widthDp < 390 -> 16f
                else -> 17f
            }
            profileStatus.maxWidth = dp2px(if (grid || widthDp < 360) 56 else 88)
            if (widthDp < 360 && !grid) {
                aNodeFlag.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    marginStart = dp2px(9)
                    width = dp2px(23)
                    height = dp2px(16)
                }
                profileType.textSize = 12f
            }
            // Reserve one full line even when both labels are hidden. A failure showing
            // the detail link must not recenter the probe under a repeated tap. Use the
            // actual type metrics so larger system fonts can still expand the row.
            aNodeMeta.updateLayoutParams<ConstraintLayout.LayoutParams> {
                height = maxOf(dp2px(19), profileType.lineHeight, profileStatus.lineHeight)
            }
            if (grid) {
                profileDiagnostics.orientation = LinearLayout.VERTICAL
                for (rate in listOf(profileUploadSpeed, profileDownloadSpeed)) {
                    rate.updateLayoutParams<LinearLayout.LayoutParams> {
                        width = LinearLayout.LayoutParams.MATCH_PARENT
                        weight = 0f
                    }
                }
                aNodeActions.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    bottomToBottom = ConstraintLayout.LayoutParams.UNSET
                    marginEnd = dp2px(1)
                }
                profileName.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    endToStart = ConstraintLayout.LayoutParams.UNSET
                    endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                    marginEnd = dp2px(10)
                }
                aNodeFlag.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    topToTop = profileName.id
                    bottomToBottom = profileName.id
                    marginStart = dp2px(10)
                    width = dp2px(22)
                    height = dp2px(15)
                }
            }
            // Reserve the same box for the number, progress indicator and retry glyph.
            // Size against the actual row (also handles split-screen and the two-column layout).
            container.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
                if (r - l != oldR - oldL) fitActions(r - l)
            }
            fitActions(dp2px(if (grid) (widthDp - 36) / 2 - 8 else widthDp - 36))
        }
    }

    private fun fitActions(rowWidth: Int) = with(binding) {
        val available = rowWidth - dp2px(2)
        val icon = if (grid) ((available - dp2px(49)) / 2).coerceIn(dp2px(29), dp2px(44))
            else dp2px(if (rowWidth < dp2px(330)) 38 else 44)
        val reading = if (grid) (available - 2 * icon).coerceIn(dp2px(42), dp2px(74))
            else dp2px(when {
                rowWidth >= dp2px(370) -> 74
                rowWidth >= dp2px(345) -> 68
                rowWidth >= dp2px(320) -> 63
                else -> 58
            })
        for (button in listOf(profileSpeedometer, aNodeDelay, doubleColumnMenu)) {
            val target = if (button === aNodeDelay) reading else icon
            if (button.layoutParams.width != target) button.updateLayoutParams { width = target }
        }
    }

    fun bindTitle(profile: ProxyEntity?, name: String) = with(binding) {
        val title = nodeDisplayTitle(name)
        val flag = leadingFlag(title)
        aNodeFlag.flag = flag
        profileName.text = title.removePrefix(flag).trimStart()
        profileName.contentDescription = title
        val flagParams = aNodeFlag.layoutParams as ConstraintLayout.LayoutParams
        val gap = dp2px(when {
            grid -> 5
            widthDp < 360 -> 7
            else -> 11
        })
        val indent = flagParams.marginStart + if (flag.isEmpty()) 0 else flagParams.width + gap
        profileName.updateLayoutParams<ConstraintLayout.LayoutParams> {
            marginStart = indent
        }
        profileType.isVisible = profile != null
        profileType.text = profile?.displayType()
    }

    fun setOnSpeedTest(start: (streams: Int) -> Unit) = with(binding.profileSpeedometer) {
        setOnClickListener {
            it.playGreenPulse()
            start(nodeSpeedTestStreams(longPress = false))
        }
        setOnLongClickListener {
            it.playGreenPulse()
            start(nodeSpeedTestStreams(longPress = true))
            true
        }
    }

    fun bindReading(value: String, status: Int, error: String?, attempt: DashboardConnectionTestResult?) {
        val context = card.context
        val unavailable = context.getString(R.string.unavailable)
        val detail = when {
            attempt is DashboardConnectionTestResult.Failure -> attempt.reason
            attempt == null && status == 3 -> error ?: unavailable
            else -> null
        }
        with(binding.profileStatus) {
            text = when (attempt) {
                DashboardConnectionTestResult.Timeout -> context.getString(R.string.connection_test_timeout_error)
                is DashboardConnectionTestResult.Failure -> unavailable
                else -> value
            }
            readingFailed = detail != null || status == 2 || attempt == DashboardConnectionTestResult.Timeout
            applyReadingColor(card.isSelected)
            isFocusable = detail != null
            if (detail == null) {
                setOnClickListener(null)
                isClickable = false
            } else {
                setOnClickListener { if (it.isAttachedToWindow) context.alert(detail).show() }
            }
        }
    }

    fun bindActions(
        visible: Boolean,
        pending: Boolean,
        diagnostics: NodeDiagnosticActions,
        rates: Pair<String, String>? = null,
    ) = with(binding) {
        val showSpeed = visible && diagnostics.speedVisible
        profileSpeedometer.isVisible = showSpeed
        bindRates(if (showSpeed) rates else null)
        if (grid) {
            val top = dp2px(if (visible) 49 else 11)
            if ((profileName.layoutParams as ConstraintLayout.LayoutParams).topMargin != top) {
                profileName.updateLayoutParams<ConstraintLayout.LayoutParams> { topMargin = top }
            }
        }
        aNodeActions.isVisible = visible
        aNodeDelay.isVisible = visible
        aNodeDelay.isEnabled = diagnostics.latencyEnabled && !pending
        val hasError = profileStatus.isClickable
        val value = profileStatus.text
        val showReading = visible && !pending && !hasError && value.isNotBlank()
        profileStatus.isVisible = !pending && (!visible || hasError) && value.isNotBlank()
        aNodeReading.isVisible = showReading
        aNodeReading.text = if (showReading) value else ""
        aNodePulse.isVisible = !pending && !showReading
        aNodeProgress.isVisible = visible && pending
        val label = if (pending) R.string.a_node_latency_busy else R.string.a_node_latency_test
        val action = card.context.getString(label, profileName.contentDescription)
        aNodeDelay.contentDescription = if (showReading) "$action · $value" else action
        doubleColumnMenu.isVisible = visible
    }

    private fun bindRates(rates: Pair<String, String>?) = with(binding) {
        fun TextView.renderRate(label: Int, rate: String?) {
            val value = rate.orEmpty()
            if (text != value) {
                text = value
                contentDescription = "${context.getString(label)} $value"
            }
            isVisible = value.isNotEmpty()
        }
        profileUploadSpeed.renderRate(R.string.profile_upload_speed_description, rates?.first)
        profileDownloadSpeed.renderRate(R.string.profile_download_speed_description, rates?.second)
        profileDiagnostics.isVisible = profileUploadSpeed.isVisible || profileDownloadSpeed.isVisible
    }

    private fun applyReadingColor(selected: Boolean) {
        val color = when {
            readingFailed -> if (selected) selectedError else error
            selected -> Color.WHITE
            else -> muted
        }
        binding.profileStatus.setTextColor(color)
        binding.aNodeReading.setTextColor(color)
    }

    private fun applySelectionColors(selected: Boolean) = with(binding) {
        profileName.setTextColor(if (selected) Color.WHITE else ink)
        profileName.typeface = if (selected) strong else normal
        val detail = if (selected) selectedDetail else muted
        profileAddress.setTextColor(detail)
        profileSourceGroup.setTextColor(detail)
        profileType.setTextColor(detail)
        profileUploadSpeed.setTextColor(if (selected) Color.WHITE else muted)
        profileDownloadSpeed.setTextColor(if (selected) Color.WHITE else muted)
        applyReadingColor(selected)
        val actions = ColorStateList.valueOf(if (selected) Color.WHITE else accent)
        ImageViewCompat.setImageTintList(profileSpeedometer, actions)
        ImageViewCompat.setImageTintList(aNodePulse, actions)
        aNodeProgress.indeterminateTintList = actions
        ImageViewCompat.setImageTintList(doubleColumnMenu, ColorStateList.valueOf(if (selected) Color.WHITE else muted))
    }

    fun bindSelection(selected: Boolean, outlined: Boolean) {
        val grouped = !grid && !outlined
        if (card.isSelected != selected) {
            card.isSelected = selected
            applySelectionColors(selected)
            // Payload-only selection changes must redraw the RecyclerView decoration as well.
            if (grouped) (card.parent as? View)?.invalidate()
        }
        val margin = if (grouped) 0 else dp2px(4)
        val params = card.layoutParams as? ViewGroup.MarginLayoutParams
        if (params != null && params.topMargin != margin) {
            params.setMargins(margin, margin, margin, margin)
            card.layoutParams = params
        }
        card.setCardBackgroundColor(when {
            grouped -> Color.TRANSPARENT // CardGroups paints the full row, without internal corners.
            selected -> selectedSurface
            else -> surface
        })
        card.strokeWidth = if (outlined) dp2px(if (selected) 2 else 1) else 0
        if (outlined) card.setStrokeColor(if (selected) primary else card.context.getColour(R.color.a_line))
        card.cardElevation = 0f
    }
}
