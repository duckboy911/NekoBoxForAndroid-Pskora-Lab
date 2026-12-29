package io.nekohasekai.sagernet.ui

import android.os.RemoteException
import android.os.SystemClock
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.aidl.ISagerNetService
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.databinding.LayoutExitFieldBinding
import io.nekohasekai.sagernet.databinding.LayoutExitIpBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ExitIpSheet(
    private val main: MainActivity,
    private val scope: CoroutineScope,
    private val service: ISagerNetService,
    private val profileId: Long,
) : HomeSheet(main) {
    private val generation = main.metricsGeneration
    private val ui = LayoutExitIpBinding.inflate(layoutInflater, sheet.sheetBody, true)
    private val fields = listOf(
        R.string.a_exit_profile, R.string.a_exit_type, R.string.a_exit_origin,
        R.string.a_exit_asn, R.string.a_exit_organization, R.string.a_exit_timezone,
    ).associateWith { title ->
        LayoutExitFieldBinding.inflate(layoutInflater, ui.details, true).apply {
            fieldTitle.setText(title)
        }.fieldValue
    }
    private var job: Job? = null
    private var requestId = 0L

    init {
        sheet.sheetTitle.setText(R.string.a_purity)
        ui.retry.setOnClickListener { checkExit() }
    }

    override fun onStart() {
        super.onStart()
        checkExit()
    }

    fun dismissIfStale(): Boolean {
        val stale = !DataStore.serviceState.connected || profileId != DataStore.currentProfile ||
                generation != main.metricsGeneration || main.connection.service !== service
        if (stale) dismiss()
        return stale
    }

    private fun checkExit() {
        if (job?.isActive == true || dismissIfStale()) return
        ui.retry.isInvisible = true
        ui.report.isInvisible = true
        ui.statusPanel.isVisible = true
        ui.loading.isVisible = true
        ui.status.setText(R.string.a_exit_checking)
        sheet.sheetScroll.scrollTo(0, 0)
        requestId = SystemClock.elapsedRealtimeNanos()
        job = scope.launch {
            val report = try {
                val profile = withContext(Dispatchers.IO) { ProfileManager.getProfile(profileId)?.displayName() }
                if (dismissIfStale()) return@launch
                fields.getValue(R.string.a_exit_profile).text = profile ?: context.getString(R.string.a_no_profile)
                withContext(Dispatchers.IO) {
                    service.checkExitIp(profileId, requestId)?.let { parseExitIpReport(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (dismissIfStale()) return@launch
            ui.retry.isVisible = true
            ui.loading.isVisible = false
            if (report == null) {
                ui.status.setText(R.string.a_exit_failed)
                return@launch
            }
            showReport(report)
        }
    }

    private fun showReport(report: ExitIpReport) {
        val unknown = context.getString(R.string.a_exit_unknown)
        fun label(value: Boolean?, yes: Int, no: Int) = when (value) {
            true -> context.getString(yes)
            false -> context.getString(no)
            null -> unknown
        }
        ui.address.text = report.ip
        ui.location.text = report.location.ifEmpty { unknown }
        ui.score.text = report.score?.toString() ?: "—"
        ui.scoreHelp.setText(when {
            report.ipv6 -> R.string.a_exit_ipv6
            report.score == null -> R.string.a_exit_unknown
            else -> R.string.a_exit_score_help
        })
        fields.getValue(R.string.a_exit_type).text = label(
            report.residential, R.string.a_exit_residential, R.string.a_exit_datacenter
        )
        fields.getValue(R.string.a_exit_origin).text = label(
            report.broadcast, R.string.a_exit_broadcast, R.string.a_exit_native
        )
        fields.getValue(R.string.a_exit_asn).text = report.asn ?: unknown
        fields.getValue(R.string.a_exit_organization).text = report.organization ?: unknown
        fields.getValue(R.string.a_exit_timezone).text = report.timezone ?: unknown
        ui.statusPanel.isVisible = false
        ui.report.isVisible = true
    }

    override fun onStop() {
        if (job?.isCompleted == false) {
            job?.cancel()
            try {
                service.cancelExitIp(requestId)
            } catch (_: RemoteException) {
                // The service process already closed its outbound.
            }
        }
        super.onStop()
    }
}
