package io.nekohasekai.sagernet.ui

import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.databinding.LayoutExitFieldBinding
import io.nekohasekai.sagernet.databinding.LayoutExitIpBinding
import io.nekohasekai.sagernet.ktx.getColour
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ExitIpMeasurement(val profile: String?, val report: ExitIpReport)

/** One connection and one profile, even across a manual retry in the result sheet. */
internal class ExitIpCheck(
    private val profileId: Long,
    private val generation: Long,
    private val query: suspend () -> String,
) {
    fun isStale(main: MainActivity): Boolean = !DataStore.serviceState.connected ||
        profileId != DataStore.currentProfile || generation != main.metricsGeneration

    suspend fun measure(): Result<ExitIpMeasurement> = withContext(Dispatchers.IO) {
        try {
            val name = ProfileManager.getProfile(profileId)?.displayName()
            ensureActive()
            Result.success(ExitIpMeasurement(name, parseExitIpReport(query())))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

internal class ExitIpSheet(
    private val main: MainActivity,
    private val scope: CoroutineScope,
    private val check: ExitIpCheck,
    initial: Result<ExitIpMeasurement>,
) : HomeSheet(main) {
    private val ui = LayoutExitIpBinding.inflate(layoutInflater, sheet.sheetBody, true)
    private val fields = listOf(
        R.string.a_exit_profile, R.string.a_exit_type, R.string.a_exit_origin,
        R.string.a_exit_asn, R.string.a_exit_organization, R.string.a_exit_domain,
        R.string.a_exit_range, R.string.a_exit_traffic, R.string.a_exit_timezone,
    ).associateWith { title ->
        LayoutExitFieldBinding.inflate(layoutInflater, ui.details, true).apply {
            fieldTitle.setText(title)
        }.fieldValue
    }
    private var job: Job? = null

    init {
        sheet.sheetTitle.setText(R.string.a_purity)
        render(initial)
        ui.retry.setOnClickListener { retry() }
        ui.exitDone.setOnClickListener { dismiss() }
    }

    fun dismissIfStale(): Boolean {
        val stale = check.isStale(main)
        if (stale) dismiss()
        return stale
    }

    private fun retry() {
        if (job?.isActive == true || dismissIfStale()) return
        ui.retry.isInvisible = true
        ui.report.isVisible = false
        ui.statusPanel.isVisible = true
        ui.loading.isVisible = true
        ui.status.setText(R.string.a_exit_checking)
        sheet.sheetScroll.scrollTo(0, 0)
        job = scope.launch {
            val result = check.measure()
            if (!dismissIfStale()) render(result)
        }
    }

    private fun render(result: Result<ExitIpMeasurement>) {
        val measurement = result.getOrNull()
        if (measurement != null) {
            fields.getValue(R.string.a_exit_profile).text = measurement.profile ?: context.getString(R.string.a_no_profile)
            showReport(measurement.report)
        } else {
            val reason = (result.exceptionOrNull() as? IllegalStateException)?.message
            ui.report.isVisible = false
            ui.statusPanel.isVisible = true
            ui.status.text = listOfNotNull(context.getString(R.string.a_exit_failed), reason).joinToString("\n")
        }
        ui.retry.isVisible = true
        ui.loading.isVisible = false
    }

    private fun showReport(report: ExitIpReport) {
        val unknown = context.getString(R.string.a_exit_unknown)
        ui.address.text = report.ip
        ui.location.text = report.location.ifEmpty { unknown }
        ui.score.text = report.score?.toString() ?: "—"
        ui.score.setTextColor(context.getColour(when (report.tier) {
            "green" -> R.color.a_good
            "yellow" -> R.color.material_amber_700
            "red" -> R.color.a_bad
            else -> R.color.a_muted
        }))
        ui.scoreHelp.text = when {
            ':' in report.ip -> context.getString(R.string.a_exit_ipv6)
            report.score == null -> unknown
            else -> "${ipQualityTierChinese(report.tier)} · ${context.getString(R.string.a_exit_score_help)}"
        }
        fields.getValue(R.string.a_exit_type).text = ipAttributeChinese(report.attribute)
        fields.getValue(R.string.a_exit_origin).text = ipSourceChinese(report.source)
        fields.getValue(R.string.a_exit_asn).text = report.asn.ifBlank { unknown }
        fields.getValue(R.string.a_exit_organization).text = report.organization.ifBlank { unknown }
        fields.getValue(R.string.a_exit_domain).text = report.asDomain.ifBlank { unknown }
        fields.getValue(R.string.a_exit_range).text = report.ipRange.ifBlank { unknown }
        fields.getValue(R.string.a_exit_traffic).text = report.traffic?.let { (human, bot) ->
            context.getString(R.string.a_exit_percentages, human, bot)
        } ?: unknown
        fields.getValue(R.string.a_exit_timezone).text = report.timezone.ifBlank { unknown }
        ui.statusPanel.isVisible = false
        ui.report.isVisible = true
    }

    override fun onStop() {
        job?.cancel()
        super.onStop()
    }
}
