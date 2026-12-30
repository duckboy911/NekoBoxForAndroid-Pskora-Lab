package io.nekohasekai.sagernet.ui

import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.color.MaterialColors
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.databinding.LayoutProfileBinding
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColour

/** Shared visuals only. The ordinary profile and a preferred source retain distinct actions. */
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
    private val tint = ColorUtils.blendARGB(surface, primary, if (ColorUtils.calculateLuminance(surface) < .5) .13f else .08f)
    private val badge = GradientDrawable().apply { cornerRadius = dp2px(5).toFloat() }

    init {
        configureLayout()
    }

    private fun configureLayout(): Unit = with(binding) {
        val widthDp = card.resources.configuration.screenWidthDp
        profileType.background = badge
        aNodePulse.setColorFilter(accent)
        if (grid) {
            profileRates.orientation = LinearLayout.VERTICAL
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
            profileName.textSize = 15f
            profileName.updateLayoutParams<ConstraintLayout.LayoutParams> {
                startToEnd = ConstraintLayout.LayoutParams.UNSET
                endToStart = ConstraintLayout.LayoutParams.UNSET
                startToStart = ConstraintLayout.LayoutParams.PARENT_ID
                endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                topMargin = dp2px(46)
                marginStart = dp2px(if (widthDp < 390) 11 else 14)
                marginEnd = marginStart
            }
            aNodeMeta.updateLayoutParams<ConstraintLayout.LayoutParams> {
                width = 0
                constrainedWidth = false
            }
        } else {
            val buttonWidth = when {
                widthDp >= 550 -> 44
                widthDp >= 393 -> 36
                widthDp >= 362 -> 33
                else -> 31
            }
            for (button in listOf(edit, share, remove)) {
                button.updateLayoutParams<LinearLayout.LayoutParams> { width = dp2px(buttonWidth) }
            }
            if (widthDp < 357) {
                aNodeMeta.updateLayoutParams<ConstraintLayout.LayoutParams> {
                    startToStart = ConstraintLayout.LayoutParams.PARENT_ID
                    marginStart = dp2px(14)
                }
            }
        }
        if (widthDp < 393) {
            profileName.textSize = if (widthDp < 357) 14f else 15f
            profileType.textSize = if (widthDp < 370) 10f else 10.5f
            profileStatus.textSize = if (widthDp < 380) 11f else 11.5f
            profileStatus.maxWidth = dp2px(if (widthDp < 370) 58 else 72)
        }
    }

    fun bindTitle(profile: ProxyEntity?, name: String) = with(binding) {
        val flagLength = nodeFlagLength(name)
        aNodeFlag.isVisible = flagLength > 0
        aNodeFlag.text = name.take(flagLength)
        profileName.text = if (flagLength == 0) name else name.drop(flagLength).trimStart()
        profileType.isVisible = profile != null
        if (profile == null) return@with
        profileType.text = profile.displayType()
        val (text, fill) = when (profile.type) {
            ProxyEntity.TYPE_TROJAN, ProxyEntity.TYPE_ANYTLS, ProxyEntity.TYPE_TUIC, ProxyEntity.TYPE_SNELL ->
                R.color.a_node_teal to R.color.a_node_teal_fill
            ProxyEntity.TYPE_SS, ProxyEntity.TYPE_WG, ProxyEntity.TYPE_SSH ->
                R.color.a_node_indigo to R.color.a_node_indigo_fill
            ProxyEntity.TYPE_VMESS -> if (profile.vmessBean?.isVLESS == true) {
                R.color.a_node_azure to R.color.a_node_azure_fill
            } else R.color.a_node_indigo to R.color.a_node_indigo_fill
            else -> R.color.a_node_azure to R.color.a_node_azure_fill
        }
        profileType.setTextColor(card.context.getColour(text))
        badge.setColor(card.context.getColour(fill))
    }

    fun bindActions(
        visible: Boolean,
        editable: Boolean,
        shareable: Boolean,
        pending: Boolean,
        latencyEnabled: Boolean = true,
    ) = with(binding) {
        if (grid) {
            val top = dp2px(if (visible || aNodeFlag.isVisible) 46 else 11)
            if ((profileName.layoutParams as ConstraintLayout.LayoutParams).topMargin != top) {
                profileName.updateLayoutParams<ConstraintLayout.LayoutParams> { topMargin = top }
            }
        }
        aNodeActions.isVisible = visible
        aNodeDelay.isVisible = visible
        aNodeDelay.isEnabled = latencyEnabled && !pending
        aNodePulse.isVisible = !pending
        aNodeProgress.isVisible = visible && pending
        val label = if (pending) R.string.a_node_latency_busy else R.string.a_node_latency_test
        aNodeDelay.contentDescription = card.context.getString(label, profileName.text)
        edit.isVisible = visible && !grid
        remove.isVisible = visible && !grid
        share.isVisible = visible && !grid && shareable
        doubleColumnMenu.isVisible = visible && grid
        edit.isEnabled = editable
        remove.isEnabled = editable
        edit.alpha = if (editable) 1f else .35f
        remove.alpha = edit.alpha
    }

    fun bindDiagnostics(quality: Boolean, speed: Boolean, tier: String?, rates: Pair<String, String>?) = with(binding) {
        profileLeaf.isVisible = !grid && quality
        profileSpeedometer.isVisible = !grid && speed
        profileLeaf.setColorFilter(card.context.getColour(when (tier) {
            "green" -> R.color.a_good
            "yellow" -> R.color.material_amber_700
            "red" -> R.color.a_bad
            else -> R.color.a_muted
        }))
        fun TextView.renderRate(label: Int, rate: String?) {
            val value = rate.orEmpty()
            if (text != value) {
                text = value
                contentDescription = "${context.getString(label)} $value"
            }
            isVisible = speed && value.isNotEmpty()
        }
        profileUploadSpeed.renderRate(R.string.profile_upload_speed_description, rates?.first)
        profileDownloadSpeed.renderRate(R.string.profile_download_speed_description, rates?.second)
        profileDiagnostics.isVisible = profileLeaf.isVisible || profileSpeedometer.isVisible ||
                profileUploadSpeed.isVisible || profileDownloadSpeed.isVisible
    }

    fun bindSelection(selected: Boolean, outlined: Boolean) {
        binding.profileName.setTextColor(if (selected) accent else ink)
        card.isSelected = selected
        card.setCardBackgroundColor(when {
            selected -> tint
            outlined -> ColorUtils.blendARGB(card.context.getColour(R.color.a_surface), surface, .54f)
            else -> surface
        })
        card.setStrokeColor(when {
            selected && outlined -> primary
            selected -> ColorUtils.setAlphaComponent(primary, 135)
            outlined -> ColorUtils.setAlphaComponent(card.context.getColour(R.color.a_muted), 82)
            else -> ColorUtils.setAlphaComponent(card.context.getColour(R.color.a_line), 14)
        })
        card.strokeWidth = dp2px(if (selected && outlined) 2 else 1)
        card.cardElevation = if (!selected && !outlined) card.resources.displayMetrics.density * .5f else 0f
    }
}
