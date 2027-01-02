package io.nekohasekai.sagernet.ui

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.Manifest.permission.POST_NOTIFICATIONS
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.RemoteException
import android.view.KeyEvent
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.annotation.IdRes
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.drawerlayout.widget.DrawerLayout
import androidx.preference.PreferenceDataStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.navigation.NavigationView
import com.google.android.material.snackbar.Snackbar
import io.nekohasekai.sagernet.BuildConfig
import io.nekohasekai.sagernet.GroupType
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.ISagerNetService
import io.nekohasekai.sagernet.aidl.SpeedDisplayData
import io.nekohasekai.sagernet.aidl.TrafficDataBatch
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.SagerConnection
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.GroupManager
import io.nekohasekai.sagernet.database.PreferredGroupStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.database.SubscriptionBean
import io.nekohasekai.sagernet.database.preference.OnPreferenceDataStoreChangeListener
import io.nekohasekai.sagernet.databinding.LayoutMainBinding
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.KryoConverters
import io.nekohasekai.sagernet.fmt.PluginEntry
import io.nekohasekai.sagernet.fmt.oppa.parseOppaProvider
import io.nekohasekai.sagernet.group.GroupInterfaceAdapter
import io.nekohasekai.sagernet.group.GroupUpdater
import io.nekohasekai.sagernet.group.RawUpdater
import io.nekohasekai.sagernet.ktx.alert
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.isPreview
import io.nekohasekai.sagernet.ktx.launchCustomTab
import io.nekohasekai.sagernet.ktx.onMainDispatcher
import io.nekohasekai.sagernet.ktx.parseProxies
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import io.nekohasekai.sagernet.ui.MessageStore
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.widget.GlassSurface
import moe.matsuri.nb4a.utils.Util

class MainActivity : ThemedActivity(),
    SagerConnection.Callback,
    OnPreferenceDataStoreChangeListener,
    NavigationView.OnNavigationItemSelectedListener {

    lateinit var binding: LayoutMainBinding
    lateinit var navigation: NavigationView
    private var currentMainFragment: ToolbarFragment? = null
    private var stripInset = 0
    internal var homeInset = 0
        private set

    internal fun clearDock(scroll: View) {
        scroll.updatePadding(bottom = stripInset)
    }
    private var lastUiState = BaseService.State.Idle
    private var metricsTarget = 0L
    internal var metricsGeneration = 0L
        private set
    internal val dashboardHealth = DashboardHealth()
    private val connectionTestResult get() = dashboardHealth.result
    private var upload: Long? = null
    private var download: Long? = null

    private fun targetProfile(): Long {
        val current = if (DataStore.serviceState.started) DataStore.currentProfile else 0L
        return if (current > 0L) current else DataStore.selectedProxy
    }

    private fun refreshVpnStrip(target: Long = targetProfile()) {
        if (metricsTarget != target) {
            metricsTarget = target
            metricsGeneration++
            upload = null
            download = null
            binding.vpnNodeName.text = ""
            binding.vpnFlag.flag = ""
            binding.vpnDot.isVisible = true
        }
        dashboardHealth.serviceChanged(target, DataStore.serviceState.connected)
        if (!binding.vpnPanel.isVisible) return
        val generation = metricsGeneration
        if (binding.vpnNodeName.text.isEmpty()) binding.vpnNodeName.setText(R.string.a_loading_profile)
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) {
                ProfileManager.getProfile(target)?.displayName()?.let(::nodeDisplayTitle) ?: getString(R.string.a_no_profile)
            }
            if (generation == metricsGeneration && target == targetProfile()) {
                val flag = leadingFlag(name)
                if (binding.vpnFlag.flag != flag) binding.vpnFlag.flag = flag
                binding.vpnDot.isVisible = flag.isEmpty()
                val title = name.removePrefix(flag).trimStart()
                if (binding.vpnNodeName.text != title) binding.vpnNodeName.text = title
            }
        }
        renderVpnMetrics()
    }

    private fun renderVpnMetrics() {
        if (!binding.vpnPanel.isVisible) return
        val tone = dashboardHealth.tone
        val service = DataStore.serviceState
        val busy = service == BaseService.State.Connecting || service == BaseService.State.Stopping
        binding.vpnControlStrip.isEnabled = connectionTestResult != DashboardConnectionTestResult.Testing
        binding.fab.changeState(service)
        binding.fabProgress.isVisible = busy
        binding.vpnDot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, tone.indicator(busy)))
        val state = getString(tone.label(service))
        fun rate(value: Long?) = value?.let { android.text.format.Formatter.formatFileSize(this, it) + "/s" } ?: "—"
        val testStatus = when (val result = connectionTestResult) {
            DashboardConnectionTestResult.Testing -> getString(R.string.connection_test_testing)
            is DashboardConnectionTestResult.Success -> getString(R.string.a_node_latency_ms, result.elapsedMs)
            DashboardConnectionTestResult.Timeout -> getString(R.string.a_test_timeout)
            is DashboardConnectionTestResult.Failure -> getString(R.string.a_test_failed, result.reason)
            null -> getString(R.string.a_empty_latency)
        }
        val text = "$state · $testStatus ↑ ${rate(upload)} ↓ ${rate(download)}"
        if (binding.vpnMetrics.text != text) binding.vpnMetrics.text = text
    }

    private fun setupNavigation() {
        navigation = binding.navView
        navigation.setNavigationItemSelectedListener(this)
        val drawerColors = binding.bottomNavigation.itemColors(android.R.attr.state_checked, R.color.a_muted)
        navigation.itemIconTintList = drawerColors
        navigation.itemTextColor = drawerColors
        val header = navigation.getHeaderView(0)
        header.findViewById<TextView>(R.id.drawer_version).text = "v${SagerNet.appVersionNameForDisplay}"
        header.findViewById<View>(R.id.drawer_close).setOnClickListener { binding.drawerLayout.closeDrawers() }
        binding.drawerLayout.setScrimColor(ContextCompat.getColor(this, R.color.a_nav_scrim))
        binding.bottomNavigation.onItemSelected = { id ->
            when (id) {
                R.id.bottom_home -> displayFragmentWithId(R.id.nav_configuration)
                R.id.bottom_route -> displayFragmentWithId(R.id.nav_route)
                R.id.bottom_share -> displayFragmentWithId(R.id.nav_share)
                R.id.bottom_settings -> displayFragmentWithId(R.id.nav_settings)
            }
        }

        val config = resources.configuration
        val compact = config.screenHeightDp <= 520
        val sideBySide = compact && config.screenWidthDp >= 480
        val maxWidth = if (sideBySide) 780 else 580
        val side = dp2px(maxOf(20, (config.screenWidthDp - maxWidth) / 2))
        val gap = dp2px(if (compact) 6 else 8)
        val barHeight = dp2px(if (compact) 54 else 65)
        val panelHeight = maxOf(
            dp2px(if (compact) 54 else 58),
            binding.vpnNodeName.lineHeight + 2 * binding.vpnMetrics.lineHeight + dp2px(8),
        )
        binding.navigationCapsule.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            marginStart = side
            marginEnd = side
        }
        if (sideBySide) binding.navigationCapsule.orientation = LinearLayout.HORIZONTAL
        binding.vpnPanel.background = GlassSurface(this, 23f, strength = .65f, veil = R.color.a_strip_veil)
        binding.vpnPanel.updateLayoutParams<LinearLayout.LayoutParams> {
            height = panelHeight
            bottomMargin = if (sideBySide) 0 else gap
            if (sideBySide) {
                width = 0
                weight = 1.2f
                marginEnd = gap
            }
        }
        binding.bottomNavigation.updateLayoutParams<LinearLayout.LayoutParams> {
            height = barHeight
            if (sideBySide) {
                width = 0
                weight = 1f
            }
        }
        // All four main scroll surfaces pass behind the dock. Leave room for its actual
        // dimensions, the outer margin, and a final breathing gap after the last row.
        val tail = dp2px(if (compact) 18 else 25)
        homeInset = tail + barHeight
        stripInset = tail + panelHeight + if (sideBySide) 0 else barHeight + gap
        binding.fragmentHolder.bindDock(binding.navigationCapsule, binding.bottomNavigation, binding.vpnPanel)

        ViewCompat.setOnApplyWindowInsetsListener(binding.drawerLayout) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val params = binding.coordinator.layoutParams as DrawerLayout.LayoutParams
            if (params.leftMargin != bars.left || params.rightMargin != bars.right ||
                params.bottomMargin != bars.bottom
            ) {
                params.setMargins(bars.left, 0, bars.right, bars.bottom)
                binding.coordinator.layoutParams = params
            }
            navigation.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            insets.inset(bars.left, 0, bars.right, bars.bottom)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MessageStore.setCurrentActivity(this)
        val animateInitialControls = savedInstanceState == null

        binding = LayoutMainBinding.inflate(layoutInflater)
        setupNavigation()
        lifecycleScope.launch {
            io.nekohasekai.sagernet.utils.DefaultNetworkListener.start(this@MainActivity) { network ->
                lifecycleScope.launch {
                    val caps = network?.let { io.nekohasekai.sagernet.SagerNet.connectivity.getNetworkCapabilities(it) }
                    if (caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true) return@launch
                    val lp = network?.let { io.nekohasekai.sagernet.SagerNet.connectivity.getLinkProperties(it) }
                    // Include every native reset-relevant property, with stable
                    // collection ordering; DNS/IP/gateway/capability changes need
                    // a fresh real probe even when the interface name is unchanged.
                    val signature = listOf(network, lp?.interfaceName, lp?.mtu,
                        lp?.linkAddresses?.map { it.toString() }?.sorted(),
                        lp?.dnsServers?.map { it.hostAddress ?: "" }?.sorted(),
                        lp?.routes?.map { it.toString() }?.sorted(),
                        caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI),
                        caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR),
                        caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET),
                        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                        if (android.os.Build.VERSION.SDK_INT >= 28) caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_CONGESTED) else null
                    ).joinToString(":")
                    if (dashboardHealth.networkChanged(signature)) {
                        refreshConfigurationProfileState()
                        renderVpnMetrics()
                        if (!dashboardProbeInFlight && DataStore.serviceState.connected) runDashboardConnectionTest()
                    }
                }
            }
        }
        if (savedInstanceState == null) {
            displayFragmentWithId(R.id.nav_configuration)
        } else {
            currentMainFragment =
                supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
        }
        onBackPressedDispatcher.addCallback {
            when {
                binding.drawerLayout.isDrawerVisible(navigation) -> binding.drawerLayout.closeDrawers()
                binding.bottomNavigation.cancelPendingSelection() -> Unit
                currentMainFragment is ConfigurationFragment -> moveTaskToBack(true)
                else -> displayFragmentWithId(R.id.nav_configuration)
            }
        }

        binding.fab.setOnClickListener {
            if (DataStore.serviceState.canStop) stopDashboardConnection() else requestDashboardConnection()
        }
        binding.stats.setOnClickListener { if (DataStore.serviceState.connected) binding.stats.testConnection() }
        binding.vpnControlStrip.setOnClickListener { runDashboardConnectionTest() }

        setContentView(binding.root)
        currentMainFragment =
            supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
                ?: currentMainFragment
        if (!animateInitialControls) {
            syncMainControls(showWhenConnected = false, animate = false)
        }
        changeState(
            BaseService.State.Idle,
            animate = false,
            animateControls = animateInitialControls,
        )
        connection.connect(this, this)
        DataStore.configurationStore.registerChangeListener(this)
        GroupManager.userInterface = GroupInterfaceAdapter(this)

        if (intent?.action == Intent.ACTION_VIEW) {
            onNewIntent(intent)
        }

        refreshNavMenu(DataStore.enableClashAPI)

        // sdk 33 notification
        if (Build.VERSION.SDK_INT >= 33) {
            val checkPermission =
                ContextCompat.checkSelfPermission(this@MainActivity, POST_NOTIFICATIONS)
            if (checkPermission != PackageManager.PERMISSION_GRANTED) {
                //动态申请
                ActivityCompat.requestPermissions(
                    this@MainActivity, arrayOf(POST_NOTIFICATIONS), 0
                )
            }
        }

        if (isPreview) {
            MaterialAlertDialogBuilder(this)
                .setTitle(BuildConfig.PRE_VERSION_NAME)
                .setMessage(R.string.preview_version_hint)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        MessageStore.setCurrentActivity(this)

        if (DataStore.hideFromRecentApps) {
            applyHideFromRecentApps(DataStore.hideFromRecentApps)
        }
    }

    override fun onPause() {
        binding.bottomNavigation.cancelPendingSelection()
        super.onPause()
    }

    override fun onPostResume() {
        super.onPostResume()
        val restoredFragment =
            supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
        if (restoredFragment != null && restoredFragment !== currentMainFragment) {
            currentMainFragment = restoredFragment
            syncMainControls(
                fragment = restoredFragment,
                showWhenConnected = DataStore.serviceState == BaseService.State.Connected,
                animate = false,
            )
        }
    }

    fun applyHideFromRecentApps(hide: Boolean) {
        try {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val tasks = activityManager.appTasks
            if (tasks.isNotEmpty()) {
                val task = tasks[0]
                task.setExcludeFromRecents(hide)
            }
        } catch (e: Exception) {
            Logs.w("Failed to set excludeFromRecents: ${e.message}")
        }
    }

    fun refreshNavMenu(clashApi: Boolean) {
        if (::navigation.isInitialized) {
            navigation.menu.findItem(R.id.nav_traffic)?.isVisible = clashApi
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        val uri = intent.data ?: return

        runOnDefaultDispatcher {
            if (uri.scheme == "sn" && uri.host == "subscription" || uri.scheme == "clash") {
                importSubscription(uri)
            } else {
                importProfile(uri)
            }
        }
    }

    fun urlTest(): Int {
        if (!DataStore.serviceState.connected || connection.service == null) {
            error("not started")
        }
        return connection.service!!.urlTest()
    }

    suspend fun importSubscription(uri: Uri) {
        val group: ProxyGroup

        val url = uri.getQueryParameter("url")
        if (!url.isNullOrBlank()) {
            group = ProxyGroup(type = GroupType.SUBSCRIPTION)
            val subscription = SubscriptionBean()
            group.subscription = subscription

            // cleartext format
            subscription.link = url
            group.name = uri.getQueryParameter("name")
        } else {
            val data = uri.encodedQuery.takeIf { !it.isNullOrBlank() } ?: return
            try {
                group = KryoConverters.deserialize(
                    ProxyGroup().apply { export = true }, Util.zlibDecompress(Util.b64Decode(data))
                ).apply {
                    export = false
                }
            } catch (e: Exception) {
                onMainDispatcher {
                    alert(e.readableMessage).show()
                }
                return
            }
        }

        val name = group.name.takeIf { !it.isNullOrBlank() }
            ?: group.subscription?.link?.takeIf { link -> link.startsWith("oppa://") }
                ?.let { link -> runCatching { parseOppaProvider(link).name }.getOrNull() }
            ?: group.subscription?.link?.let { RawUpdater.fetchSubscriptionName(it) }
            ?: group.subscription?.link
            ?: group.subscription?.token
        if (name.isNullOrBlank()) return

        group.name = group.name.takeIf { !it.isNullOrBlank() }
            ?: ("Subscription #" + System.currentTimeMillis())

        onMainDispatcher {

            displayFragmentWithId(R.id.nav_group)

            MaterialAlertDialogBuilder(this@MainActivity).setTitle(R.string.subscription_import)
                .setMessage(getString(R.string.subscription_import_message, name))
                .setPositiveButton(R.string.yes) { _, _ ->
                    runOnDefaultDispatcher {
                        finishImportSubscription(group)
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()

        }

    }

    private suspend fun finishImportSubscription(subscription: ProxyGroup) {
        GroupManager.createGroup(subscription)
        GroupUpdater.startUpdate(subscription, true)
    }

    suspend fun importProfile(uri: Uri) {
        val profile = try {
            parseProxies(uri.toString()).getOrNull(0) ?: error(getString(R.string.no_proxies_found))
        } catch (e: Exception) {
            onMainDispatcher {
                alert(e.readableMessage).show()
            }
            return
        }

        onMainDispatcher {
            MaterialAlertDialogBuilder(this@MainActivity).setTitle(R.string.profile_import)
                .setMessage(getString(R.string.profile_import_message, profile.displayName()))
                .setPositiveButton(R.string.yes) { _, _ ->
                    runOnDefaultDispatcher {
                        finishImportProfile(profile)
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

    }

    private suspend fun finishImportProfile(profile: AbstractBean) {
        val targetId = DataStore.selectedGroupForImport()

        ProfileManager.createProfile(targetId, profile)

        onMainDispatcher {
            displayFragmentWithId(R.id.nav_configuration)

            snackbar(resources.getQuantityString(R.plurals.added, 1, 1)).show()
        }
    }

    override fun missingPlugin(profileName: String, pluginName: String) {
        val pluginEntity = PluginEntry.find(pluginName)

        // unknown exe or neko plugin
        if (pluginEntity == null) {
            snackbar(getString(R.string.plugin_unknown, pluginName)).show()
            return
        }

        // official exe

        MaterialAlertDialogBuilder(this).setTitle(R.string.missing_plugin)
            .setMessage(
                getString(
                    R.string.profile_requiring_plugin, profileName, pluginEntity.displayName
                )
            )
            .setPositiveButton(R.string.action_download) { _, _ ->
                showDownloadDialog(pluginEntity)
            }
            .setNeutralButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.action_learn_more) { _, _ ->
                launchCustomTab("https://matsuridayo.github.io/nb4a-plugin/")
            }
            .show()
    }

    private fun showDownloadDialog(pluginEntry: PluginEntry) {
        var index = 0
        var playIndex = -1
        var fdroidIndex = -1

        val items = mutableListOf<String>()
        if (pluginEntry.downloadSource.playStore) {
            items.add(getString(R.string.install_from_play_store))
            playIndex = index++
        }
        if (pluginEntry.downloadSource.fdroid) {
            items.add(getString(R.string.install_from_fdroid))
            fdroidIndex = index++
        }

        items.add(getString(R.string.download))
        val downloadIndex = index

        MaterialAlertDialogBuilder(this).setTitle(pluginEntry.name)
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    playIndex -> launchCustomTab("https://play.google.com/store/apps/details?id=${pluginEntry.packageName}")
                    fdroidIndex -> launchCustomTab("https://f-droid.org/packages/${pluginEntry.packageName}/")
                    downloadIndex -> launchCustomTab(pluginEntry.downloadSource.downloadLink)
                }
            }
            .show()
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        if (!item.isChecked) return displayFragmentWithId(item.itemId)
        binding.bottomNavigation.cancelPendingSelection()
        binding.drawerLayout.closeDrawers()
        return true
    }


    @SuppressLint("CommitTransaction")
    fun displayFragment(fragment: ToolbarFragment) {
        binding.bottomNavigation.cancelPendingSelection()
        currentMainFragment = fragment
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.fragment_holder, fragment)
            .runOnCommit {
                if (currentMainFragment === fragment) ViewCompat.requestApplyInsets(binding.root)
            }
            .commitAllowingStateLoss()
        if (binding.drawerLayout.isDrawerVisible(navigation)) binding.drawerLayout.closeDrawers()
        // Moving between non-home tabs leaves the same VPN panel on screen.
        if (selectPage(fragment)) refreshVpnStrip()
    }

    private var connectionWatchdog: kotlinx.coroutines.Job? = null
    // Binder calls are blocking: keep one in flight even after the UI timeout.
    private var dashboardProbeInFlight = false

    private fun armConnectionWatchdog() {
        connectionWatchdog?.cancel()
        connectionWatchdog = lifecycleScope.launch {
            kotlinx.coroutines.delay(30_000)
            if (DataStore.serviceState == BaseService.State.Connecting) {
                dashboardHealth.serviceChanged(targetProfile(), false, DashboardConnectionTestResult.Timeout)
                renderVpnMetrics()
                refreshConfigurationProfileState()
                SagerNet.stopService()
            }
        }
    }

    fun requestDashboardConnection() {
        val selected = DataStore.selectedProxy
        lifecycleScope.launch {
            val preferredGroupId = withContext(Dispatchers.IO) {
                ProfileManager.getProfile(selected)?.takeIf { it.configBean?.type == 2 }?.groupId
            }
            if (preferredGroupId != null && !PreferredGroupStore.syncSources(preferredGroupId)) {
                snackbar("优选分组已无可用节点，请重新编辑引用").show()
                return@launch
            }
            if (selected != DataStore.selectedProxy) return@launch
            dashboardHealth.reset()
            renderVpnMetrics()
            refreshConfigurationProfileState()
            connect.launch(null)
        }
    }

    fun stopDashboardConnection() {
        connectionWatchdog?.cancel()
        dashboardHealth.reset()
        renderVpnMetrics()
        refreshConfigurationProfileState()
        SagerNet.stopService()
    }

    fun runDashboardConnectionTest() {
        if (!DataStore.serviceState.connected) {
            snackbar("请先连接 VPN").show()
            return
        }
        if (dashboardProbeInFlight) {
            snackbar("上一次检测尚未结束，请稍候重试").show()
            return
        }
        val target = targetProfile()
        dashboardHealth.serviceChanged(target, true)
        val ticket = dashboardHealth.beginTest(target) ?: return
        dashboardProbeInFlight = true
        renderVpnMetrics()
        refreshConfigurationProfileState()
        val testTimeout = lifecycleScope.launch {
            kotlinx.coroutines.delay(15_000)
            if (DataStore.serviceState.connected && target == targetProfile() &&
                dashboardHealth.complete(ticket, DashboardConnectionTestResult.Timeout)) {
                renderVpnMetrics()
                refreshConfigurationProfileState()
            }
        }
        lifecycleScope.launch {
            val result = try {
                val elapsed = withContext(Dispatchers.IO) { urlTest() }
                if (elapsed >= 0) DashboardConnectionTestResult.Success(elapsed)
                else DashboardConnectionTestResult.Failure("测试未返回有效延迟")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                dashboardConnectionTestFailure(e)
            } finally {
                dashboardProbeInFlight = false
            }
            testTimeout.cancel()
            if (DataStore.serviceState.connected && dashboardHealth.result == null) {
                runDashboardConnectionTest()
                return@launch
            }
            if (!DataStore.serviceState.connected || target != targetProfile() || !dashboardHealth.complete(ticket, result)) return@launch
            renderVpnMetrics()
            refreshConfigurationProfileState()
        }
    }

    /** Returns whether navigation changed the VPN panel's visibility. */
    private fun selectPage(fragment: ToolbarFragment?): Boolean {
        val selected = when (fragment) {
            is ConfigurationFragment -> R.id.bottom_home
            is RouteFragment -> R.id.bottom_route
            is ShareFragment -> R.id.bottom_share
            is SettingsFragment -> R.id.bottom_settings
            else -> View.NO_ID
        }
        binding.bottomNavigation.select(selected)
        val showStrip = selected != R.id.bottom_home
        val changed = binding.vpnPanel.isVisible != showStrip
        binding.vpnPanel.isVisible = showStrip
        val params = binding.fragmentHolder.layoutParams as CoordinatorLayout.LayoutParams
        // Secondary tools may not scroll. Keep their entire viewport above both controls.
        val inset = if (selected == View.NO_ID) stripInset else 0
        if (params.bottomMargin != inset) {
            params.bottomMargin = inset
            binding.fragmentHolder.layoutParams = params
        }
        return changed
    }

    private fun syncMainControls(
        fragment: ToolbarFragment? = currentMainFragment
            ?: supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment,
        showWhenConnected: Boolean,
        animate: Boolean,
    ) {
        selectPage(fragment)
        refreshVpnStrip()
        binding.stats.useExternalScrollDriver = false
        binding.stats.syncMainControls(
            false,
            DataStore.serviceState,
            showWhenConnected,
            animate,
        )
    }

    private fun refreshConfigurationProfileState() {
        val fragment = currentMainFragment
            ?: supportFragmentManager.findFragmentById(R.id.fragment_holder)
        (fragment as? ConfigurationFragment)?.refreshProfileState()
    }

    fun driveBottomBar(scrollDy: Int) {
        binding.stats.onListScrolled(scrollDy)
    }

    fun displayFragmentWithId(@IdRes id: Int): Boolean {
        when (id) {
            R.id.nav_configuration -> {
                displayFragment(ConfigurationFragment())
            }

            R.id.nav_group -> displayFragment(GroupFragment())
            R.id.nav_route -> displayFragment(RouteFragment())
            R.id.nav_share -> displayFragment(ShareFragment())
            R.id.nav_settings -> displayFragment(SettingsFragment())
            R.id.nav_traffic -> displayFragment(WebviewFragment())
            R.id.nav_tools -> displayFragment(ToolsFragment())
            R.id.nav_logcat -> displayFragment(LogcatFragment())
            R.id.nav_faq -> {
                launchCustomTab("https://matsuridayo.github.io/")
                return false
            }

            R.id.nav_about -> displayFragment(AboutFragment())

            else -> return false
        }
        navigation.setCheckedItem(id)
        return true
    }

    private fun changeState(
        state: BaseService.State,
        msg: String? = null,
        animate: Boolean = false,
        animateControls: Boolean = animate,
    ) {
        val previousState = lastUiState
        if (previousState != state) {
            if (state == BaseService.State.Connecting) armConnectionWatchdog()
            else connectionWatchdog?.cancel()
        }
        lastUiState = state
        DataStore.serviceState = state
        if (previousState != state) {
            if (!state.connected) (currentMainFragment as? ConfigurationFragment)?.clearDiagnosticSessions()
            metricsGeneration++
            upload = null
            download = null
        }
        dashboardHealth.serviceChanged(targetProfile(), state.connected,
            msg?.let { dashboardConnectionTestFailure(IllegalStateException(it)) })
        refreshConfigurationProfileState()
        (currentMainFragment as? ShareFragment)?.refreshServiceState()
        if (state == BaseService.State.Connected && previousState != state) {
            binding.root.post { runDashboardConnectionTest() }
        }

        binding.stats.changeState(state)
        syncMainControls(
            showWhenConnected = state == BaseService.State.Connected,
            animate = animateControls,
        )
        if (msg != null) snackbar(getString(R.string.vpn_error, msg)).show()
    }

    override fun snackbarInternal(text: CharSequence): Snackbar {
        return Snackbar.make(binding.coordinator, text, Snackbar.LENGTH_LONG).apply {
            anchorView = binding.navigationCapsule
            setAnchorViewLayoutListenerEnabled(true)
        }
    }

    override fun stateChanged(state: BaseService.State, profileName: String?, msg: String?) {
        changeState(state, msg, true)
    }

    val connection = SagerConnection(SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND, true)
    fun reconnectServiceBinding() {
        connection.disconnect(this)
        connection.connect(this, this)
    }

    override fun onServiceConnected(service: ISagerNetService) = changeState(
        try {
            BaseService.State.values()[service.state]
        } catch (_: RemoteException) {
            BaseService.State.Idle
        }
    )

    override fun onServiceDisconnected() {
        val serviceWasStarted = DataStore.serviceState.started
        changeState(BaseService.State.Idle, if (serviceWasStarted) "VPN 服务连接丢失" else null)
        if (serviceWasStarted) reconnectServiceBinding()
    }
    override fun onBinderDied() {
        reconnectServiceBinding()
    }

    private val connect = registerForActivityResult(VpnRequestActivity.StartService()) {
        if (it) snackbar(R.string.vpn_permission_denied).show()
    }

    // may NOT called when app is in background
    // ONLY do UI update here, write DB in bg process
    override fun cbSpeedUpdate(stats: SpeedDisplayData) {
        val target = targetProfile()
        if (metricsTarget != target) refreshVpnStrip(target)
        if (DataStore.serviceState.connected) {
            upload = stats.txRateProxy; download = stats.rxRateProxy
            renderVpnMetrics()
        }
        binding.stats.updateSpeed(stats.txRateProxy, stats.rxRateProxy)
        (currentMainFragment as? ConfigurationFragment)?.updateDashboardSpeed(
            target,
            stats.txRateProxy,
            stats.rxRateProxy,
            stats.txTotal,
            stats.rxTotal,
        )
    }

    override suspend fun cbTrafficUpdate(data: TrafficDataBatch) {
        ProfileManager.postUpdate(data.items)
    }

    override fun cbSpeedTestProgress(
        profileId: Long, phase: String, currentMBps: Double,
        peakMBps: Double, transferredBytes: Long,
    ) {
        (currentMainFragment as? ConfigurationFragment)
            ?.updateSpeedTestProgress(profileId, phase, currentMBps, peakMBps)
    }

    override fun cbSpeedTestComplete(profileId: Long, downloadMBps: Double, uploadMBps: Double) {
        (currentMainFragment as? ConfigurationFragment)
            ?.updateSpeedTestComplete(profileId, downloadMBps, uploadMBps)
    }

    override fun cbSpeedTestError(profileId: Long, message: String) {
        (currentMainFragment as? ConfigurationFragment)?.updateSpeedTestError(profileId, message)
        snackbar(message).show()
    }

    override fun cbSelectorUpdate(id: Long) {
        val old = DataStore.selectedProxy
        DataStore.selectedProxy = id
        DataStore.currentProfile = id
        refreshVpnStrip()
        if (DataStore.serviceState.connected) runDashboardConnectionTest()
        refreshConfigurationProfileState()
        runOnDefaultDispatcher {
            ProfileManager.postUpdate(old, true)
            ProfileManager.postUpdate(id, true)
        }
    }

    override fun onPreferenceDataStoreChanged(store: PreferenceDataStore, key: String) {
        when (key) {
            Key.PROFILE_ID, Key.PROFILE_CURRENT -> lifecycleScope.launch {
                refreshVpnStrip()
                refreshConfigurationProfileState()
                if (DataStore.serviceState.connected && dashboardHealth.result == null) runDashboardConnectionTest()
            }
            Key.ENABLE_CLASH_API -> lifecycleScope.launch { refreshNavMenu(DataStore.enableClashAPI) }
            Key.SERVICE_MODE -> onBinderDied()
            Key.SHOW_BOTTOM_BAR -> syncMainControls(
                showWhenConnected = DataStore.showBottomBar,
                animate = true,
            )
            Key.PROXY_APPS, Key.BYPASS_MODE, Key.INDIVIDUAL -> {
                if (DataStore.serviceState.canStop) {
                    snackbar(getString(R.string.need_reload)).setAction(R.string.apply) {
                        SagerNet.reloadService()
                    }.show()
                }
            }
        }
    }

    override fun onStart() {
        connection.updateConnectionId(SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND)
        super.onStart()
    }

    override fun onStop() {
        connection.updateConnectionId(SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_BACKGROUND)
        super.onStop()
    }

    override fun onDestroy() {
        kotlinx.coroutines.runBlocking { io.nekohasekai.sagernet.utils.DefaultNetworkListener.stop(this@MainActivity) }
        super.onDestroy()
        GroupManager.userInterface = null
        DataStore.configurationStore.unregisterChangeListener(this)
        connection.disconnect(this)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (super.onKeyDown(keyCode, event)) return true
                binding.drawerLayout.open()
                navigation.requestFocus()
            }

            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (binding.drawerLayout.isOpen) {
                    binding.drawerLayout.close()
                    return true
                }
            }
        }

        if (super.onKeyDown(keyCode, event)) return true
        if (binding.drawerLayout.isOpen) return false

        val fragment =
            supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
        return fragment != null && fragment.onKeyDown(keyCode, event)
    }

}
