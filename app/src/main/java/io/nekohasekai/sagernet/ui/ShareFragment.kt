package io.nekohasekai.sagernet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.databinding.LayoutShareAuthDialogBinding
import io.nekohasekai.sagernet.databinding.LayoutShareBinding
import io.nekohasekai.sagernet.databinding.LayoutShareClientBinding
import io.nekohasekai.sagernet.utils.ClashConnections
import io.nekohasekai.sagernet.utils.LanAddressProvider
import io.nekohasekai.sagernet.utils.LanAddresses
import io.nekohasekai.sagernet.utils.ShareToggle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** LAN sharing screen backed by the existing sing-box mixed inbound. */
class ShareFragment : ToolbarFragment(R.layout.layout_share) {
    private data class ClientReport(val status: String, val sources: Map<String, Int> = emptyMap())

    private var binding: LayoutShareBinding? = null
    private var addresses: LanAddresses? = null
    private var wifiAddress: String? = null
    private var hotspotAddress: String? = null
    private var applying = false
    private var polling: Job? = null
    private val stopped = ClientReport("共享未运行")
    private var displayedClients: ClientReport? = null
    private val running get() = DataStore.allowAccess && DataStore.serviceState.connected && !applying

    fun refreshServiceState() {
        applying = false
        refresh()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        toolbar.title = "局域网共享"
        toolbar.pageTools(requireActivity() as MainActivity, view)
        val controls = LayoutShareBinding.bind(view)
        binding = controls
        (requireActivity() as MainActivity).clearDock(controls.shareScroll)
        controls.copyWifi.setOnClickListener { copyValue(wifiAddress) }
        controls.copyHotspot.setOnClickListener { copyValue(hotspotAddress) }
        controls.shareAuthRow.setOnClickListener { showAuthenticationDialog() }
        controls.shareSwitchRow.setOnClickListener { controls.shareSwitch.performClick() }
        controls.shareSwitch.setOnCheckedChangeListener { _, checked ->
            if (applying || DataStore.allowAccess == checked) return@setOnCheckedChangeListener
            applying = DataStore.serviceState.started
            ShareToggle.apply(
                DataStore.allowAccess, checked, DataStore.serviceState.started,
                DataStore::writeSharingPreferences, SagerNet::reloadService,
            )
            (activity as? MainActivity)?.refreshNavMenu(DataStore.enableClashAPI)
            refresh()
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        polling?.cancel()
        val appContext = requireContext().applicationContext
        polling = viewLifecycleOwner.lifecycleScope.launch {
            while (true) {
                // Network enumeration uses Binder and system calls. Never run it while inflating a tab.
                addresses = withContext(Dispatchers.IO) { LanAddressProvider.current(appContext) }
                refresh()
                if (running) {
                    val clients = connectedClients()
                    currentCoroutineContext().ensureActive()
                    showClients(if (running) clients else stopped)
                }
                delay(2500)
            }
        }
    }

    override fun onPause() {
        polling?.cancel()
        polling = null
        super.onPause()
    }

    override fun onDestroyView() {
        binding = null
        addresses = null
        displayedClients = null
        super.onDestroyView()
    }

    private suspend fun connectedClients(): ClientReport = withContext(Dispatchers.IO) {
        if (!DataStore.allowAccess || !DataStore.serviceState.connected) return@withContext stopped
        var connection: HttpURLConnection? = null
        try {
            val endpoint = ClashConnections.endpoint(
                DataStore.configurationStore.getString("activeClashApiOptions").orEmpty()
            )
            connection = URL(endpoint.url).openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
            connection.connectTimeout = 1500
            connection.readTimeout = 1500
            connection.instanceFollowRedirects = false
            endpoint.authorization?.let { connection.setRequestProperty("Authorization", it) }
            val code = connection.responseCode
            if (code != 200) {
                return@withContext ClientReport(when (code) {
                    401, 403 -> "连接监测鉴权失败（HTTP $code）；请重新连接 VPN 同步控制器 secret，不代表没有设备"
                    else -> "连接监测失败（HTTP $code），不代表没有设备"
                })
            }
            val localAddresses = java.net.NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }.mapNotNull { it.hostAddress }.toSet()
            val snapshot = ClashConnections.parse(
                connection.inputStream.bufferedReader().use { it.readText() }, localAddresses
            )
            val status = if (snapshot.clients.isEmpty()) snapshot.describe() else with(snapshot) {
                "核心 $total · 本机 $local · 非代理 $nonProxy · 未分类 $unclassified" +
                    if (unclassified > 0) "\n入站类型：${types.joinToString().take(160)}" else ""
            }
            ClientReport(status, snapshot.clients)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ClientReport("连接监测不可用（${e.javaClass.simpleName}），不代表没有设备；请确认 Clash API 已启用并重新连接 VPN")
        } finally {
            connection?.disconnect()
        }
    }

    private fun showClients(report: ClientReport) {
        val controls = binding ?: return
        if (displayedClients == report) return
        displayedClients = report
        val rows = controls.shareClientRows
        rows.isVisible = report.sources.isNotEmpty()
        controls.shareClientsIcon.isVisible = report.sources.isEmpty()
        controls.shareClients.text = report.status
        while (rows.childCount > report.sources.size) rows.removeViewAt(rows.childCount - 1)
        report.sources.entries.forEachIndexed { index, (address, count) ->
            val row = if (index < rows.childCount) {
                LayoutShareClientBinding.bind(rows.getChildAt(index))
            } else {
                LayoutShareClientBinding.inflate(layoutInflater, rows, true)
            }
            row.shareClientAddress.text = address
            row.shareClientCount.text = "$count 条活跃连接"
        }
    }

    private fun showAuthenticationDialog() {
        val form = LayoutShareAuthDialogBinding.inflate(layoutInflater)
        val authSwitch = form.shareAuthSwitch
        val username = form.shareAuthUsername
        val password = form.shareAuthPassword
        val enabled = DataStore.shareAuthEnabled
        authSwitch.isChecked = enabled
        username.setText(DataStore.mixedUsername)
        password.setText(if (enabled) DataStore.mixedSecret else "")
        fun updateFields() {
            form.shareAuthUserField.isEnabled = authSwitch.isChecked
            form.shareAuthSecretField.isEnabled = authSwitch.isChecked
        }
        authSwitch.setOnCheckedChangeListener { _, _ -> updateFields() }
        updateFields()
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("访问认证")
            .setView(form.root)
            .setPositiveButton(R.string.apply, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            if (authSwitch.isChecked) {
                val user = username.text?.toString()?.trim().orEmpty()
                val secret = password.text?.toString().orEmpty()
                if (user.isBlank() || secret.isBlank()) {
                    val target = if (user.isBlank()) username else password
                    target.error = "账号和密码不能为空"
                    target.requestFocus()
                    return@setOnClickListener
                }
                DataStore.mixedUsername = user
                DataStore.configurationStore.putString(Key.MIXED_SECRET, secret)
                DataStore.shareAuthEnabled = true
            } else {
                DataStore.shareAuthEnabled = false
            }
            dialog.dismiss()
            refresh()
            if (DataStore.serviceState.started) SagerNet.reloadService()
        }
    }

    private fun copyValue(value: String?) {
        if (value == null) return
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("proxy", value))
        Toast.makeText(requireContext(), "已复制", Toast.LENGTH_SHORT).show()
    }

    private fun refresh() {
        val controls = binding ?: return
        val context = controls.root.context
        val port = DataStore.mixedPort
        wifiAddress = addresses?.wifiIpv4?.let { "$it:$port" }
        hotspotAddress = addresses?.hotspotRouterIpv4?.let { "$it:$port" }
        if (!DataStore.serviceState.started) applying = false
        val configured = DataStore.allowAccess
        val live = configured && DataStore.serviceState.connected && !applying
        val color = ContextCompat.getColor(context, if (live) R.color.a_good else R.color.a_muted)
        if (controls.shareStateIcon.imageTintList?.defaultColor != color) {
            controls.shareStateIcon.imageTintList = ColorStateList.valueOf(color)
            controls.shareRunningState.setTextColor(if (live) color else ContextCompat.getColor(context, R.color.a_ink))
        }
        controls.shareSwitch.isChecked = configured
        controls.shareSwitch.isEnabled = !applying
        controls.shareSwitchRow.isEnabled = !applying
        controls.shareStatus.text = when {
            applying -> "正在重载代理服务并应用监听地址…"
            live -> "共享运行中，HTTP / SOCKS 混合代理端口 $port"
            configured -> "共享已开启；连接代理后服务将监听局域网地址"
            else -> "共享已关闭，服务不监听局域网地址"
        }
        controls.shareRunningState.text = when {
            applying -> "正在应用"
            live -> "运行中"
            configured -> "等待连接"
            else -> "已停止"
        }
        val authEnabled = DataStore.shareAuthEnabled
        controls.shareAuthSummary.text = if (authEnabled) {
            "账号 ${DataStore.mixedUsername}"
        } else {
            "无账号与密码"
        }
        controls.shareAuthState.text = if (authEnabled) "开启" else "关闭"
        val placeholder = if (addresses == null) "…" else "未检测到"
        controls.wifiAddress.text = wifiAddress ?: placeholder
        controls.hotspotAddress.text = hotspotAddress ?: placeholder
        controls.copyWifi.isEnabled = wifiAddress != null
        controls.copyHotspot.isEnabled = hotspotAddress != null
        if (!live) {
            showClients(stopped)
        } else if (displayedClients == stopped) {
            showClients(ClientReport("等待连接数据"))
        }
    }
}
