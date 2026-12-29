package io.nekohasekai.sagernet.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.ColorUtils
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import kotlinx.coroutines.delay
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceDataStore
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import io.nekohasekai.sagernet.GroupOrder
import io.nekohasekai.sagernet.GroupType
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.TrafficData
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.proto.UrlTest
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.GroupManager
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.database.preference.OnPreferenceDataStoreChangeListener
import io.nekohasekai.sagernet.databinding.LayoutGroupListBinding
import io.nekohasekai.sagernet.databinding.LayoutProfileListBinding
import io.nekohasekai.sagernet.databinding.LayoutProfileBinding
import io.nekohasekai.sagernet.databinding.LayoutProgressListBinding
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.oppa.parseOppaProvider
import io.nekohasekai.sagernet.fmt.toUniversalLink
import io.nekohasekai.sagernet.group.GroupUpdater
import io.nekohasekai.sagernet.group.RawUpdater
import io.nekohasekai.sagernet.ktx.FixedLinearLayoutManager
import io.nekohasekai.sagernet.ktx.FixedGridLayoutManager
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.SubscriptionFoundException
import io.nekohasekai.sagernet.ktx.alert
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.dp2px
import io.nekohasekai.sagernet.ktx.getColorAttr
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.ktx.isIpAddress
import io.nekohasekai.sagernet.ktx.onMainDispatcher
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import io.nekohasekai.sagernet.ktx.runOnIoDispatcher
import io.nekohasekai.sagernet.ktx.runOnLifecycleDispatcher
import io.nekohasekai.sagernet.ktx.runOnMainDispatcher
import io.nekohasekai.sagernet.ktx.scrollTo
import io.nekohasekai.sagernet.ktx.showAllowingStateLoss
import io.nekohasekai.sagernet.ktx.snackbar
import io.nekohasekai.sagernet.ktx.startFilesForResult
import io.nekohasekai.sagernet.ktx.tryToShow
import io.nekohasekai.sagernet.ktx.USER_AGENT
import io.nekohasekai.sagernet.plugin.PluginManager
import io.nekohasekai.sagernet.ui.profile.ChainSettingsActivity
import io.nekohasekai.sagernet.ui.profile.HttpSettingsActivity
import io.nekohasekai.sagernet.ui.profile.HysteriaSettingsActivity
import io.nekohasekai.sagernet.ui.profile.JuicitySettingsActivity
import io.nekohasekai.sagernet.ui.profile.MieruSettingsActivity
import io.nekohasekai.sagernet.ui.profile.NaiveSettingsActivity
import io.nekohasekai.sagernet.ui.profile.OppaSettingsActivity
import io.nekohasekai.sagernet.ui.profile.SSHSettingsActivity
import io.nekohasekai.sagernet.ui.profile.ShadowsocksSettingsActivity
import io.nekohasekai.sagernet.ui.profile.ShadowsocksRSettingsActivity
import io.nekohasekai.sagernet.ui.profile.SnellSettingsActivity
import io.nekohasekai.sagernet.ui.profile.SocksSettingsActivity
import io.nekohasekai.sagernet.ui.profile.TrojanGoSettingsActivity
import io.nekohasekai.sagernet.ui.profile.TrojanSettingsActivity
import io.nekohasekai.sagernet.ui.profile.TuicSettingsActivity
import io.nekohasekai.sagernet.ui.profile.VMessSettingsActivity
import io.nekohasekai.sagernet.ui.profile.WireGuardSettingsActivity
import io.nekohasekai.sagernet.widget.QRCodeDialog
import io.nekohasekai.sagernet.widget.UndoSnackbarManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.matsuri.nb4a.Protocols
import moe.matsuri.nb4a.Protocols.getProtocolColor
import moe.matsuri.nb4a.proxy.anytls.AnyTLSSettingsActivity
import moe.matsuri.nb4a.proxy.config.ConfigSettingActivity
import moe.matsuri.nb4a.proxy.shadowtls.ShadowTLSSettingsActivity
import moe.matsuri.nb4a.ui.ConnectionTestNotification
import moe.matsuri.nb4a.utils.Util
import libcore.Libcore
import okhttp3.internal.closeQuietly
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder
import java.net.UnknownHostException
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream
import kotlin.collections.set
import androidx.appcompat.app.AlertDialog
import io.nekohasekai.sagernet.database.SubscriptionBean
import kotlin.math.abs

internal fun <T> selectProfilesForQuery(
    query: String,
    currentGroupId: Long,
    allProfiles: List<T>,
    groupId: (T) -> Long,
    matches: (T, String) -> Boolean,
): List<T> {
    val normalized = query.trim()
    return if (normalized.isEmpty()) {
        allProfiles.filter { groupId(it) == currentGroupId }
    } else {
        allProfiles.filter { matches(it, normalized) }
    }
}

class ConfigurationFragment @JvmOverloads constructor(
    val select: Boolean = false, val selectedItem: ProxyEntity? = null, val titleRes: Int = 0
) : ToolbarFragment(R.layout.layout_group_list),
    PopupMenu.OnMenuItemClickListener,
    Toolbar.OnMenuItemClickListener,
    SearchView.OnQueryTextListener,
    OnPreferenceDataStoreChangeListener {

    interface SelectCallback {
        fun returnProfile(profileId: Long)
    }

    lateinit var adapter: GroupPagerAdapter
    lateinit var tabLayout: TabLayout
    lateinit var groupPager: ViewPager2

    val alwaysShowAddress by lazy { DataStore.alwaysShowAddress }

    @Volatile
    private var selectedProxySnapshot = selectedItem?.id ?: 0L

    @Volatile
    private var currentProfileSnapshot = 0L

    @Volatile
    private var serviceSnapshot = DataStore.serviceState
    private var home: LayoutGroupListBinding? = null
    private var profileNameJob: Job? = null
    private var shownProfile = -1L
    private var tabs: TabLayoutMediator? = null
    private var searchActive = false
    private var exitSheet: ExitIpSheet? = null
    private var menuSheet: HomeMenuSheet? = null

    private data class ProfileStateSnapshot(
        val selectedProxy: Long,
        val currentProfile: Long,
        val serviceState: BaseService.State,
    )

    private val profileStateRequests = Channel<Long>(Channel.CONFLATED)
    private val profileStateGeneration = AtomicLong()
    private val profileStateInitialized = CompletableDeferred<Unit>()

    fun refreshProfileState() {
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            updateDashboardState()
            val generation = profileStateGeneration.incrementAndGet()
            profileStateRequests.trySend(generation)
        }
    }

    private fun dashboardProfile(): Long = if (DataStore.serviceState.started && DataStore.currentProfile > 0) {
        DataStore.currentProfile
    } else DataStore.selectedProxy

    private fun updateDashboardState() {
        val ui = home ?: return
        val main = activity as? MainActivity ?: return
        val state = DataStore.serviceState
        val busy = state == BaseService.State.Connecting || state == BaseService.State.Stopping
        val profileId = dashboardProfile()
        val color = main.getColour(when {
            state.connected -> R.color.a_good
            busy -> R.color.a_accent
            else -> R.color.a_muted
        })
        ui.dashboardDot.backgroundTintList = ColorStateList.valueOf(color)
        ui.dashboardConnectionState.setTextColor(color)
        ui.dashboardConnectionState.setText(when (state) {
            BaseService.State.Connecting -> R.string.connecting
            BaseService.State.Connected -> R.string.a_online
            BaseService.State.Stopping -> R.string.a_stopping
            else -> R.string.a_waiting
        })
        ui.dashboardConnectionAction.setText(when (state) {
            BaseService.State.Connecting -> R.string.a_starting_vpn
            BaseService.State.Connected -> R.string.a_disconnect
            BaseService.State.Stopping -> R.string.a_stopping_vpn
            else -> R.string.a_connect
        })
        ui.dashboardConnectionButton.apply {
            isEnabled = !busy
            contentDescription = ui.dashboardConnectionAction.text
            setCardBackgroundColor(main.getColour(if (state.connected) R.color.a_power_on else R.color.a_power_off))
        }
        ui.dashboardBusy.isVisible = busy
        ui.dashboardConnectionIcon.isVisible = !busy
        ui.dashboardConnectionIcon.imageTintList = ColorStateList.valueOf(
            if (state.connected) Color.WHITE else main.getColour(R.color.a_muted)
        )
        ui.dashboardPurity.isEnabled = !busy
        exitSheet?.dismissIfStale()
        if (!state.connected || shownProfile != profileId) {
            shownProfile = profileId
            renderTraffic(ui, 0, 0, 0, 0)
        }
        updateDashboardConnectionTest(profileId, main.connectionTestResult.takeIf { state.connected })
        profileNameJob?.cancel()
        profileNameJob = viewLifecycleOwner.lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) { ProfileManager.getProfile(profileId)?.displayName() }
            if (profileId != dashboardProfile()) return@launch
            ui.dashboardTestProfileName.text = name ?: getString(R.string.a_no_profile)
        }
    }

    fun updateDashboardSpeed(
        targetProfileId: Long,
        txRate: Long,
        rxRate: Long,
        txTotal: Long,
        rxTotal: Long,
    ) {
        val ui = home ?: return
        if (!DataStore.serviceState.connected || targetProfileId != dashboardProfile()) return
        renderTraffic(ui, txRate, rxRate, txTotal, rxTotal)
    }

    private fun renderTraffic(ui: LayoutGroupListBinding, txRate: Long, rxRate: Long, txTotal: Long, rxTotal: Long) {
        fun size(bytes: Long) = android.text.format.Formatter.formatFileSize(ui.root.context, bytes)
        fun TextView.update(value: String) {
            if (text != value) text = value
        }
        ui.dashboardUpload.update(getString(R.string.a_rate, size(txRate)))
        ui.dashboardDownload.update(getString(R.string.a_rate, size(rxRate)))
        ui.dashboardSessionUpload.update(size(txTotal))
        ui.dashboardSessionDownload.update(size(rxTotal))
    }

    fun updateDashboardConnectionTest(targetProfileId: Long, result: DashboardConnectionTestResult?) {
        val ui = home ?: return
        if (targetProfileId != dashboardProfile()) return
        val testing = result is DashboardConnectionTestResult.Testing
        ui.dashboardTestCard.isEnabled = !testing
        ui.dashboardMetrics.isEnabled = !testing
        ui.dashboardTestStatus.text = when (result) {
            null -> getString(R.string.a_test_hint)
            DashboardConnectionTestResult.Testing -> getString(R.string.connection_test_testing)
            is DashboardConnectionTestResult.Success -> getString(R.string.a_test_success)
            DashboardConnectionTestResult.Timeout -> getString(R.string.a_test_timeout)
            is DashboardConnectionTestResult.Failure -> getString(R.string.a_test_failed, result.reason)
        }
        ui.dashboardLatency.text = when (result) {
            null -> getString(R.string.a_empty_latency)
            DashboardConnectionTestResult.Testing -> getString(R.string.connection_test_testing)
            is DashboardConnectionTestResult.Success -> getString(R.string.a_node_latency_ms, result.elapsedMs)
            DashboardConnectionTestResult.Timeout -> getString(R.string.connection_test_timeout_error)
            is DashboardConnectionTestResult.Failure -> getString(R.string.a_failure)
        }
    }

    private fun bindHome(ui: LayoutGroupListBinding) {
        home = ui
        val main = requireActivity() as MainActivity
        val config = resources.configuration
        if (config.screenHeightDp < 560) {
            ui.dashboardConnectionCard.updateLayoutParams<AppBarLayout.LayoutParams> {
                scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
            }
            if (config.screenWidthDp >= 520) {
                ui.dashboardBody.orientation = LinearLayout.HORIZONTAL
                ui.dashboardTop.updateLayoutParams<LinearLayout.LayoutParams> { width = 0; weight = 1f }
                ui.dashboardMetrics.updateLayoutParams<LinearLayout.LayoutParams> { width = 0; weight = 1f }
                ui.dashboardDivider.updateLayoutParams<LinearLayout.LayoutParams> {
                    width = dp2px(1)
                    height = dp2px(68)
                    topMargin = 0
                    marginStart = dp2px(8)
                    marginEnd = dp2px(8)
                }
            }
        }
        ui.dashboardConnectionButton.setOnClickListener {
            when (DataStore.serviceState) {
                BaseService.State.Connected -> SagerNet.stopService()
                BaseService.State.Idle, BaseService.State.Stopped -> main.requestDashboardConnection()
                else -> Unit
            }
        }
        ui.dashboardTestCard.setOnClickListener { main.runDashboardConnectionTest() }
        ui.dashboardMetrics.setOnClickListener { main.runDashboardConnectionTest() }
        ui.dashboardPurity.setOnClickListener {
            val service = main.connection.service
            if (!DataStore.serviceState.connected || service == null || DataStore.currentProfile <= 0) {
                main.snackbar(R.string.a_connect_first).show()
            } else if (exitSheet == null) {
                val sheet = ExitIpSheet(main, viewLifecycleOwner.lifecycleScope, service, DataStore.currentProfile)
                exitSheet = sheet
                sheet.setOnDismissListener { exitSheet = null }
                sheet.show()
            }
        }
        updateDashboardState()
    }

    private fun updateSelectedProxySnapshot(profileId: Long) {
        val generation = profileStateGeneration.incrementAndGet()
        updateProfileStateSnapshots(
            profileId,
            currentProfileSnapshot,
            DataStore.serviceState,
        )
        profileStateRequests.trySend(generation)
    }

    private fun startProfileStateActor() {
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            for (generation in profileStateRequests) {
                val snapshot = try {
                    withContext(Dispatchers.IO) {
                        ProfileStateSnapshot(
                            selectedProxy = selectedItem?.id ?: DataStore.selectedProxy,
                            currentProfile = DataStore.currentProfile,
                            serviceState = DataStore.serviceState,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logs.w(e)
                    if (generation == profileStateGeneration.get()) {
                        profileStateInitialized.complete(Unit)
                    }
                    continue
                }
                if (generation != profileStateGeneration.get()) continue
                updateProfileStateSnapshots(
                    snapshot.selectedProxy,
                    snapshot.currentProfile,
                    snapshot.serviceState,
                )
                profileStateInitialized.complete(Unit)
            }
        }
    }

    private fun updateProfileStateSnapshots(
        selectedProxy: Long,
        currentProfile: Long,
        serviceState: BaseService.State,
    ) {
        val changedIds = mutableSetOf<Long>()
        if (selectedProxySnapshot != selectedProxy) {
            changedIds.add(selectedProxySnapshot)
            changedIds.add(selectedProxy)
        }
        if (currentProfileSnapshot != currentProfile) {
            changedIds.add(currentProfileSnapshot)
            changedIds.add(currentProfile)
        }
        if (serviceSnapshot != serviceState) {
            changedIds.add(selectedProxySnapshot)
            changedIds.add(currentProfileSnapshot)
            changedIds.add(selectedProxy)
            changedIds.add(currentProfile)
        }
        changedIds.removeAll { it <= 0L }

        selectedProxySnapshot = selectedProxy
        currentProfileSnapshot = currentProfile
        serviceSnapshot = serviceState
        // Also refresh the dashboard on node-selection and selector callbacks.
        if (changedIds.isNotEmpty()) updateDashboardState()

        if (changedIds.isEmpty() || !::adapter.isInitialized) return
        adapter.groupFragments.values.forEach { fragment ->
            fragment.adapter?.refreshProfileState(changedIds)
        }
    }

    private fun isSelectedProfile(profileId: Long) = selectedProxySnapshot == profileId

    private fun isCurrentProfile(profileId: Long) = currentProfileSnapshot == profileId

    private fun isCurrentGroupPagerAdapter(candidate: GroupPagerAdapter): Boolean {
        return ::adapter.isInitialized && adapter === candidate
    }

    fun getCurrentGroupFragment(): GroupFragment? {
        return try {
            childFragmentManager.findFragmentByTag("f" + DataStore.selectedGroup) as GroupFragment?
        } catch (e: Exception) {
            Logs.e(e)
            null
        }
    }

    fun switchAllGroupFragmentsLayout() {
        adapter.groupFragments.values.forEach { fragment ->
            if (fragment.isAdded && fragment.view != null) {
                fragment.switchLayoutMode()
            }
        }
    }

    fun refreshAllGroupFragmentsCardStyle() {
        adapter.groupFragments.values.forEach { fragment ->
            if (fragment.isAdded && fragment.view != null) {
                fragment.adapter?.notifyDataSetChanged()
            }
        }
    }

    val updateSelectedCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageScrolled(
            position: Int, positionOffset: Float, positionOffsetPixels: Int
        ) {
            if (adapter.groupList.size > position) {
                DataStore.selectedGroup = adapter.groupList[position].id
            }
        }
    }

    private fun showDashboardGroupMenu(anchor: View, group: ProxyGroup, position: Int) {
        val subscriptionLink = group.subscription?.link.orEmpty()
        val capabilities = dashboardGroupMenuCapabilities(
            ungrouped = group.ungrouped,
            isSubscription = group.type == GroupType.SUBSCRIPTION,
            subscriptionUrlPresent = subscriptionLink.isNotBlank(),
            groupCount = adapter.groupList.size,
            isUpdating = group.id in GroupUpdater.updating,
        )
        val context = requireContext()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp2px(8), dp2px(6), dp2px(8), dp2px(6))
            background = androidx.appcompat.content.res.AppCompatResources.getDrawable(
                context, R.drawable.bg_dashboard_group_menu_glass
            )
            elevation = dp2px(10).toFloat()
        }
        lateinit var window: PopupWindow
        fun addAction(title: CharSequence, enabled: Boolean = true, action: () -> Unit) {
            if (!enabled) return
            content.addView(TextView(context).apply {
                text = title
                textSize = 14f
                setTextColor(context.getColorAttr(android.R.attr.textColorPrimary))
                gravity = Gravity.CENTER_VERTICAL
                minWidth = dp2px(184)
                minHeight = dp2px(46)
                setPadding(dp2px(18), 0, dp2px(18), 0)
                background = android.util.TypedValue().let { value ->
                    context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
                    androidx.appcompat.content.res.AppCompatResources.getDrawable(context, value.resourceId)
                }
                setOnClickListener {
                    window.dismiss()
                    action()
                }
            })
        }
        addAction(getString(R.string.edit), capabilities.canEdit) {
            startActivity(Intent(context, GroupSettingsActivity::class.java).apply {
                putExtra(GroupSettingsActivity.EXTRA_GROUP_ID, group.id)
            })
        }
        addAction("复制订阅链接", capabilities.canCopySubscriptionLink) {
            val success = subscriptionLink.isNotBlank() && SagerNet.trySetPrimaryClip(subscriptionLink)
            snackbar(if (success) "订阅链接已复制" else "复制订阅链接失败").show()
        }
        addAction(getString(R.string.delete), capabilities.canDelete) {
            confirmDashboardGroupDeletion(group, position)
        }
        if (content.childCount == 0) return
        window = PopupWindow(
            content,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true,
        ).apply {
            isOutsideTouchable = true
            elevation = dp2px(10).toFloat()
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
        content.measure(
            View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.heightPixels, View.MeasureSpec.AT_MOST),
        )
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val horizontalMargin = dp2px(8)
        val screenWidth = resources.displayMetrics.widthPixels
        val x = (location[0] + anchor.width / 2 - content.measuredWidth / 2)
            .coerceIn(horizontalMargin, screenWidth - content.measuredWidth - horizontalMargin)
        val gap = dp2px(6)
        val y = (location[1] - content.measuredHeight - gap).coerceAtLeast(dp2px(8))
        window.showAtLocation(requireView(), Gravity.NO_GRAVITY, x, y)
    }

    private fun confirmDashboardGroupDeletion(group: ProxyGroup, position: Int) {
        val ids = adapter.groupList.map { it.id }
        val fallbackId = fallbackGroupIdAfterDelete(ids, position) ?: return
        val capabilities = dashboardGroupMenuCapabilities(
            group.ungrouped,
            group.type == GroupType.SUBSCRIPTION,
            !group.subscription?.link.isNullOrBlank(),
            adapter.groupList.size,
            group.id in GroupUpdater.updating,
        )
        if (!capabilities.canDelete) return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm)
            .setMessage("删除该分组会同时删除其中全部节点，确定继续吗？")
            .setPositiveButton(R.string.yes) { _, _ ->
                DataStore.selectedGroup = fallbackId
                runOnDefaultDispatcher {
                    GroupManager.deleteGroup(listOf(group))
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onQueryTextChange(query: String): Boolean {
        if (home == null) return false
        getCurrentGroupFragment()?.adapter?.filterGlobal(query)
        return true
    }

    private fun bindToolbar() {
        val config = resources.configuration
        if (config.screenWidthDp >= 360 && config.fontScale <= 1.1f) toolbar.setLogo(R.drawable.a_toolbar_logo)
        if (config.screenWidthDp < 350 || config.fontScale > 1.1f) {
            toolbar.setTitleTextAppearance(requireContext(), R.style.LabToolbarTitle_Compact)
        }
        toolbar.inflateMenu(R.menu.add_profile_menu)
        toolbar.menu.findItem(R.id.action_global_mode)?.isChecked = DataStore.globalMode
        toolbar.setOnMenuItemClickListener(this)
        for (id in listOf(R.id.action_add, R.id.action_misc)) {
            val item = toolbar.menu.findItem(id)
            item.actionView = homeMenuButton(toolbar, item) {
                if (menuSheet == null) {
                    getCurrentGroupFragment()?.checkOrderMenu()
                    val sheet = HomeMenuSheet(toolbar, item)
                    menuSheet = sheet
                    sheet.setOnDismissListener { menuSheet = null }
                    sheet.show()
                }
            }
        }
        val item = toolbar.menu.findItem(R.id.action_search)
        val searchView = item.actionView as SearchView
        searchView.setOnQueryTextListener(this)
        searchView.maxWidth = Int.MAX_VALUE
        searchView.queryHint = getString(R.string.a_search_profiles)
        val back = requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, false) {
            item.collapseActionView()
        }
        item.setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
            private fun toggle(active: Boolean): Boolean {
                searchActive = active
                back.isEnabled = active
                home?.dashboardConnectionCard?.isVisible = !active
                tabLayout.isGone = active || adapter.groupList.size < 2
                groupPager.isUserInputEnabled = !active
                return true
            }
            override fun onMenuItemActionExpand(item: MenuItem) = toggle(true)
            override fun onMenuItemActionCollapse(item: MenuItem) = toggle(false)
        })
    }

    override fun onQueryTextSubmit(query: String): Boolean = false

    @SuppressLint("DetachAndAttachSameFragment")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
        startProfileStateActor()
        refreshProfileState()

        if (savedInstanceState != null) {
            parentFragmentManager.beginTransaction()
                .setReorderingAllowed(false)
                .detach(this)
                .attach(this)
                .commit()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ui = LayoutGroupListBinding.bind(view)
        groupPager = ui.groupPager
        tabLayout = ui.groupTab
        val primary = requireContext().getColorAttr(R.attr.colorPrimary)
        tabLayout.setTabTextColors(requireContext().getColour(R.color.a_muted),
            if (ColorUtils.calculateContrast(Color.WHITE, primary) >= 4.5) Color.WHITE else Color.BLACK)
        if (select) {
            ui.dashboardConnectionCard.isGone = true
            toolbar.setTitle(titleRes)
            toolbar.setNavigationIcon(R.drawable.ic_navigation_close)
            toolbar.setNavigationOnClickListener { requireActivity().finish() }
        } else {
            bindHome(ui)
            bindToolbar()
        }

        adapter = GroupPagerAdapter()
        ProfileManager.addListener(adapter)
        GroupManager.addListener(adapter)

        groupPager.adapter = adapter
        groupPager.offscreenPageLimit = 2

        tabs = TabLayoutMediator(tabLayout, groupPager) { tab, position ->
            if (adapter.groupList.size > position) {
                tab.text = adapter.groupList[position].displayName()
            }
            tab.view.setOnLongClickListener {
                if (position !in adapter.groupList.indices) return@setOnLongClickListener true
                showDashboardGroupMenu(tab.view, adapter.groupList[position], position)
                true
            }
        }.also { it.attach() }

        toolbar.setOnClickListener {
            val fragment = getCurrentGroupFragment()

            if (fragment != null) {
                val selectedProxy = selectedItem?.id ?: DataStore.selectedProxy
                val selectedProfileIndex =
                    fragment.adapter!!.configurationIdList.indexOf(selectedProxy)
                if (selectedProfileIndex != -1) {
                    val layoutManager = fragment.layoutManager
                    if (layoutManager is LinearLayoutManager) {
                        val first = layoutManager.findFirstVisibleItemPosition()
                        val last = layoutManager.findLastVisibleItemPosition()

                        if (selectedProfileIndex !in first..last) {
                            fragment.configurationListView.scrollTo(selectedProfileIndex, true)
                            return@setOnClickListener
                        }
                    } else {
                        fragment.configurationListView.scrollTo(selectedProfileIndex, true)
                        return@setOnClickListener
                    }

                }

                fragment.configurationListView.scrollTo(0)
            }

        }

        DataStore.profileCacheStore.registerChangeListener(this)
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        menu.findItem(R.id.action_global_mode)?.isChecked = DataStore.globalMode
        super.onPrepareOptionsMenu(menu)
    }

    override fun onPreferenceDataStoreChanged(store: PreferenceDataStore, key: String) {
        runOnMainDispatcher {
            // editingGroup
            if (key == Key.PROFILE_GROUP) {
                val targetId = DataStore.editingGroup
                if (targetId > 0 && targetId != DataStore.selectedGroup) {
                    DataStore.selectedGroup = targetId
                    val targetIndex = adapter.groupList.indexOfFirst { it.id == targetId }
                    if (targetIndex >= 0) {
                        groupPager.setCurrentItem(targetIndex, false)
                    } else {
                        adapter.reload()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        exitSheet?.dismiss()
        menuSheet?.dismiss()
        home = null
        shownProfile = -1L
        searchActive = false
        profileNameJob = null
        tabs?.detach()
        tabs = null
        groupPager.unregisterOnPageChangeCallback(updateSelectedCallback)
        DataStore.profileCacheStore.unregisterChangeListener(this)
        GroupManager.removeListener(adapter)
        ProfileManager.removeListener(adapter)
        super.onDestroyView()
    }

    override fun onKeyDown(ketCode: Int, event: KeyEvent): Boolean {
        val fragment = getCurrentGroupFragment()
        fragment?.configurationListView?.apply {
            if (!hasFocus()) requestFocus()
        }
        return super.onKeyDown(ketCode, event)
    }

    private val importFile =
        registerForActivityResult(ActivityResultContracts.GetContent()) { file ->
            if (file != null) runOnDefaultDispatcher {
                try {
                    val fileName =
                        requireContext().contentResolver.query(file, null, null, null, null)
                            ?.use { cursor ->
                                cursor.moveToFirst()
                                cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)
                                    .let(cursor::getString)
                            }
                    val proxies = mutableListOf<AbstractBean>()
                    if (fileName != null && fileName.endsWith(".zip")) {
                        // try parse wireguard zip
                        val zip =
                            ZipInputStream(requireContext().contentResolver.openInputStream(file)!!)
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (entry.isDirectory) continue
                            val fileText = zip.bufferedReader().readText()
                            RawUpdater.parseRaw(fileText, entry.name)
                                ?.let { pl -> proxies.addAll(pl) }
                            zip.closeEntry()
                        }
                        zip.closeQuietly()
                    } else {
                        val fileText =
                            requireContext().contentResolver.openInputStream(file)!!.use {
                                it.bufferedReader().readText()
                            }
                        RawUpdater.parseRaw(fileText, fileName ?: "")
                            ?.let { pl -> proxies.addAll(pl) }
                    }
                    if (proxies.isEmpty()) onMainDispatcher {
                        snackbar(getString(R.string.no_proxies_found_in_file)).show()
                    } else import(proxies)
                } catch (e: SubscriptionFoundException) {
                    (requireActivity() as MainActivity).importSubscription(e.link.toUri())
                } catch (e: Exception) {
                    Logs.w(e)
                    onMainDispatcher {
                        snackbar(e.readableMessage).show()
                    }
                }
            }
        }

    suspend fun import(proxies: List<AbstractBean>) {
        val targetId = DataStore.selectedGroupForImport()
        for (proxy in proxies) {
            ProfileManager.createProfile(targetId, proxy)
        }
        onMainDispatcher {
            DataStore.editingGroup = targetId
            snackbar(
                requireContext().resources.getQuantityString(
                    R.plurals.added, proxies.size, proxies.size
                )
            ).show()
        }

    }

    private fun fetchAirportName(link: String): String? {
        if (!link.startsWith("http")) return null
        val client = Libcore.newHttpClient().apply {
            trySocks5(
                DataStore.mixedPort,
                DataStore.mixedInboundUser,
                DataStore.mixedInboundPass
            )
            tryH3Direct()
            when (DataStore.appTLSVersion) {
                "1.3" -> restrictedTLS()
            }
        }
        try {
            val response = client.newRequest().apply {
                if (DataStore.allowInsecureOnRequest) {
                    allowInsecure()
                }
                setURL(link)
                setUserAgent(USER_AGENT)
            }.execute()

            var remoteName = RawUpdater.parseBodyProfileTitle(Util.getStringBox(response.contentString))
            if (remoteName.isBlank()) {
                remoteName = parseContentDisposition(Util.getStringBox(response.getHeader("content-disposition")))
            }
            if (remoteName.isBlank()) {
                remoteName = decodeProfileTitle(Util.getStringBox(response.getHeader("profile-title")))
            }
            return remoteName.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Logs.w(e)
            return null
        } finally {
            client.close()
        }
    }

    private fun parseContentDisposition(header: String): String {
        if (header.isBlank()) return ""
        val decoded = Util.decodeFilename(header).trim()
        if (decoded.isNotBlank()) return decoded
        return Regex("filename=\"?([^\";]+)\"?").find(header)?.groupValues?.get(1)?.trim() ?: ""
    }

    private fun decodeProfileTitle(header: String): String {
        if (header.isBlank()) return ""
        val title = header.trim()
        return try {
            URLDecoder.decode(title, "UTF-8")
        } catch (e: Exception) {
            title
        }
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_scan_qr_code -> {
                startActivity(Intent(context, ScannerActivity::class.java))
            }

            R.id.action_import_clipboard -> {
                val text = SagerNet.getClipboardText()
                if (text.isBlank()) {
                    snackbar(getString(R.string.clipboard_empty)).show()
                } else runOnDefaultDispatcher {
                    try {
                        val proxies = RawUpdater.parseRaw(text)
                        if (proxies.isNullOrEmpty()) {
                            onMainDispatcher {
                                snackbar(getString(R.string.no_proxies_found_in_clipboard)).show()
                            }
                        } else {
                            import(proxies)
                        }
                    } catch (e: SubscriptionFoundException) {
                        if (e.link.startsWith("sn://")) {
                            onMainDispatcher {
                                (requireActivity() as MainActivity).importSubscription(e.link.toUri())
                            }
                        } else {
                            val subscriptionUri = Uri.parse(e.link)
                            val subscriptionLink = subscriptionUri.getQueryParameter("url") ?: e.link
                            val oppaProviderName = if (subscriptionLink.startsWith("oppa://")) {
                                runCatching { parseOppaProvider(subscriptionLink).name }.getOrNull()
                            } else null
                            val airportName = oppaProviderName
                                ?: subscriptionUri.getQueryParameter("name")?.takeIf { it.isNotBlank() }
                                ?: withTimeoutOrNull(5_000L) {
                                    withContext(Dispatchers.IO) { fetchAirportName(subscriptionLink) }
                                }

                            val group = ProxyGroup(type = GroupType.SUBSCRIPTION)
                            val subscription = SubscriptionBean()
                            group.subscription = subscription
                            subscription.link = subscriptionLink
                            subscription.autoUpdate = false
                            group.name = airportName ?: ""
                            onMainDispatcher {
                                startActivity(Intent(requireContext(), GroupSettingsActivity::class.java).apply {
                                    putExtra(GroupSettingsActivity.EXTRA_FROM_CLIPBOARD, true)
                                    putExtra(GroupSettingsActivity.EXTRA_GROUP_SUBSCRIPTION_LINK, subscriptionLink)
                                    if (airportName != null) {
                                        putExtra(GroupSettingsActivity.EXTRA_GROUP_NAME, airportName)
                                    }
                                })
                            }
                        }
                    } catch (e: Exception) {
                        Logs.w(e)
                        onMainDispatcher {
                            snackbar(e.readableMessage).show()
                        }
                    }
                }
            }

            R.id.action_import_file -> {
                startFilesForResult(importFile, "*/*")
            }

            R.id.action_new_socks -> {
                startActivity(Intent(requireActivity(), SocksSettingsActivity::class.java))
            }

            R.id.action_new_http -> {
                startActivity(Intent(requireActivity(), HttpSettingsActivity::class.java))
            }

            R.id.action_new_ss -> {
                startActivity(Intent(requireActivity(), ShadowsocksSettingsActivity::class.java))
            }

            R.id.action_new_ssr -> {
                startActivity(Intent(requireActivity(), ShadowsocksRSettingsActivity::class.java))
            }

            R.id.action_new_vmess -> {
                startActivity(Intent(requireActivity(), VMessSettingsActivity::class.java))
            }

            R.id.action_new_vless -> {
                startActivity(Intent(requireActivity(), VMessSettingsActivity::class.java).apply {
                    putExtra("vless", true)
                })
            }

            R.id.action_new_trojan -> {
                startActivity(Intent(requireActivity(), TrojanSettingsActivity::class.java))
            }

            R.id.action_new_trojan_go -> {
                startActivity(Intent(requireActivity(), TrojanGoSettingsActivity::class.java))
            }

            R.id.action_new_mieru -> {
                startActivity(Intent(requireActivity(), MieruSettingsActivity::class.java))
            }

            R.id.action_new_naive -> {
                startActivity(Intent(requireActivity(), NaiveSettingsActivity::class.java))
            }

            R.id.action_new_hysteria -> {
                startActivity(Intent(requireActivity(), HysteriaSettingsActivity::class.java))
            }

            R.id.action_new_tuic -> {
                startActivity(Intent(requireActivity(), TuicSettingsActivity::class.java))
            }

            R.id.action_new_juicity -> {
                startActivity(Intent(requireActivity(), JuicitySettingsActivity::class.java))
            }

            R.id.action_new_oppa -> {
                startActivity(Intent(requireActivity(), OppaSettingsActivity::class.java))
            }

            R.id.action_new_ssh -> {
                startActivity(Intent(requireActivity(), SSHSettingsActivity::class.java))
            }

            R.id.action_new_snell -> {
                startActivity(Intent(requireActivity(), SnellSettingsActivity::class.java))
            }

            R.id.action_new_wg -> {
                startActivity(Intent(requireActivity(), WireGuardSettingsActivity::class.java))
            }

            R.id.action_new_shadowtls -> {
                startActivity(Intent(requireActivity(), ShadowTLSSettingsActivity::class.java))
            }

            R.id.action_new_anytls -> {
                startActivity(Intent(requireActivity(), AnyTLSSettingsActivity::class.java))
            }

            R.id.action_new_config -> {
                startActivity(Intent(requireActivity(), ConfigSettingActivity::class.java))
            }

            R.id.action_new_chain -> {
                startActivity(Intent(requireActivity(), ChainSettingsActivity::class.java))
            }

            R.id.action_update_subscription -> {
                val group = DataStore.currentGroup()
                if (group.type != GroupType.SUBSCRIPTION) {
                    snackbar(R.string.group_not_subscription).show()
                    Logs.e("onMenuItemClick: Group(${group.displayName()}) is not subscription")
                } else {
                    runOnLifecycleDispatcher {
                        GroupUpdater.startUpdate(group, true)
                    }
                }
            }

            R.id.action_clear_traffic_statistics -> {
                val trafficService = (activity as? MainActivity)?.connection?.service
                runOnDefaultDispatcher {
                    val profiles = SagerDatabase.proxyDao.getByGroup(DataStore.currentGroupId())
                    val toClear = mutableListOf<ProxyEntity>()
                    if (profiles.isNotEmpty()) for (profile in profiles) {
                        if (profile.tx != 0L || profile.rx != 0L) {
                            profile.tx = 0
                            profile.rx = 0
                            toClear.add(profile)
                        }
                    }
                    if (toClear.isNotEmpty()) {
                        ProfileManager.updateProfile(toClear)
                    }
                    try {
                        trafficService?.resetTraffic(profiles.map { it.id }.toLongArray())
                    } catch (e: Exception) {
                        Logs.w(e)
                    }
                    onMainDispatcher {
                        getCurrentGroupFragment()?.adapter?.clearTrafficStatistics()
                    }
                }
            }

            R.id.action_connection_test_clear_results -> {
                NodeLatency.clear(DataStore.currentGroupId())
            }

            R.id.action_connection_test_delete_unavailable -> {
                runOnDefaultDispatcher {
                    val profiles = SagerDatabase.proxyDao.getByGroup(DataStore.currentGroupId())
                    val toClear = mutableListOf<ProxyEntity>()
                    if (profiles.isNotEmpty()) for (profile in profiles) {
                        if (profile.status != 0 && profile.status != 1) {
                            toClear.add(profile)
                        }
                    }
                    if (toClear.isNotEmpty()) {
                        onMainDispatcher {
                            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.confirm)
                                .setMessage(R.string.delete_confirm_prompt)
                                .setPositiveButton(R.string.yes) { _, _ ->
                                    for (profile in toClear) {
                                        adapter.groupFragments[DataStore.selectedGroup]?.adapter?.apply {
                                            val index = configurationIdList.indexOf(profile.id)
                                            if (index >= 0) {
                                                configurationIdList.removeAt(index)
                                                configurationList.remove(profile.id)
                                                notifyItemRemoved(index)
                                            }
                                        }
                                    }
                                    runOnDefaultDispatcher {
                                        for (profile in toClear) {
                                            ProfileManager.deleteProfile2(
                                                profile.groupId, profile.id
                                            )
                                        }
                                    }
                                }
                                .setNegativeButton(R.string.no, null)
                                .show()
                        }
                    }
                }
            }

            R.id.action_remove_duplicate -> {
                runOnDefaultDispatcher {
                    val profiles = SagerDatabase.proxyDao.getByGroup(DataStore.currentGroupId())
                    val toClear = mutableListOf<ProxyEntity>()
                    val uniqueProxies = LinkedHashSet<Protocols.Deduplication>()
                    for (pf in profiles) {
                        val proxy = Protocols.Deduplication(pf.requireBean(), pf.displayType())
                        if (!uniqueProxies.add(proxy)) {
                            toClear += pf
                        }
                    }
                    if (toClear.isNotEmpty()) {
                        onMainDispatcher {
                            MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.confirm)
                                .setMessage(
                                    getString(R.string.delete_confirm_prompt) + "\n" +
                                            toClear.mapIndexedNotNull { index, proxyEntity ->
                                                if (index < 20) {
                                                    proxyEntity.displayName()
                                                } else if (index == 20) {
                                                    "......"
                                                } else {
                                                    null
                                                }
                                            }.joinToString("\n")
                                )
                                .setPositiveButton(R.string.yes) { _, _ ->
                                    for (profile in toClear) {
                                        adapter.groupFragments[DataStore.selectedGroup]?.adapter?.apply {
                                            val index = configurationIdList.indexOf(profile.id)
                                            if (index >= 0) {
                                                configurationIdList.removeAt(index)
                                                configurationList.remove(profile.id)
                                                notifyItemRemoved(index)
                                            }
                                        }
                                    }
                                    runOnDefaultDispatcher {
                                        for (profile in toClear) {
                                            ProfileManager.deleteProfile2(
                                                profile.groupId, profile.id
                                            )
                                        }
                                    }
                                }
                                .setNegativeButton(R.string.no, null)
                                .show()
                        }
                    }
                }
            }

            R.id.action_connection_tcp_ping -> {
                pingTest(false)
            }

            R.id.action_connection_url_test -> {
                urlTest()
            }

            R.id.action_global_mode -> {
                item.isChecked = !item.isChecked
                DataStore.globalMode = item.isChecked
                if (DataStore.serviceState.canStop) {
                    runOnDefaultDispatcher {
                        try {
                            // 等待一段时间确保配置已保存
                            delay(500)
                            snackbar(getString(R.string.need_reload)).setAction(R.string.apply) {
                                runOnDefaultDispatcher {
                                    try {
                                        // 再次等待确保配置已保存
                                        delay(100)
                                        SagerNet.reloadService()
                                    } catch (e: Exception) {
                                        Logs.w(e)
                                        onMainDispatcher {
                                            snackbar(getString(R.string.service_failed)).show()
                                        }
                                    }
                                }
                            }.show()
                        } catch (e: Exception) {
                            Logs.w(e)
                            onMainDispatcher {
                                snackbar(getString(R.string.service_failed)).show()
                            }
                        }
                    }
                }
                return true
            }
        }
        return false
    }

    private inner class TestDialog(
        private val group: ProxyGroup,
        private val batch: NodeLatency.Batch,
    ) {
        val binding = LayoutProgressListBinding.inflate(layoutInflater)
        val builder = MaterialAlertDialogBuilder(requireContext()).setView(binding.root)
            .setPositiveButton(R.string.minimize) { _, _ ->
                minimize()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                cancel()
            }
            .setCancelable(false)

        lateinit var cancel: () -> Unit
        lateinit var minimize: () -> Unit

        val dialogStatus = AtomicInteger(0) // 1: hidden 2: cancelled
        var notification: ConnectionTestNotification? = null

        private var proxyN = 0
        private val finishedN = AtomicInteger(0)

        fun start(work: suspend () -> Unit) {
            val dialog = builder.show()
            cancel = {
                dialogStatus.set(2)
                batch.job.cancel()
            }
            minimize = {
                dialogStatus.set(1)
                notification = ConnectionTestNotification(
                    dialog.context,
                    "[${group.displayName()}] ${getString(R.string.connection_test)}"
                )
                dialog.hide()
            }
            batch.job = runOnIoDispatcher {
                try {
                    work()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logs.w(e)
                    onMainDispatcher {
                        if (isAdded) alert(e.readableMessage).tryToShow()
                    }
                }
            }
            batch.job.invokeOnCompletion {
                runOnMainDispatcher {
                    dialogStatus.set(2)
                    batch.finish()
                    notification?.updateNotification(finishedN.get(), proxyN, true)
                    if (isAdded) dialog.dismiss()
                }
            }
        }

        suspend fun include(profiles: List<ProxyEntity>) {
            proxyN = profiles.size
            batch.include(profiles)
        }

        suspend fun runQueue(
            profiles: List<ProxyEntity>,
            measure: suspend CoroutineScope.(ProxyEntity) -> Unit,
        ) = coroutineScope {
            val queue = ConcurrentLinkedQueue(profiles)
            repeat(minOf(batch.concurrency, profiles.size)) {
                launch(Dispatchers.IO) {
                    while (isActive) {
                        val profile = queue.poll() ?: break
                        batch.slots.withPermit {
                            profile.status = 0
                            profile.ping = 0
                            profile.error = null
                            measure(profile)
                            ensureActive()
                            if (profile.status != 0) update(profile)
                        }
                    }
                }
            }
        }

        private suspend fun update(profile: ProxyEntity) {
            if (dialogStatus.get() == 2) return
            batch.record(profile)
            onMainDispatcher {
                val context = context ?: return@onMainDispatcher
                val progress = finishedN.addAndGet(1)
                val status = dialogStatus.get()
                notification?.updateNotification(
                    progress,
                    proxyN,
                    progress >= proxyN || status == 2
                )
                if (status >= 1) return@onMainDispatcher
                if (!isAdded) return@onMainDispatcher

                // refresh dialog

                var profileStatusText: String? = null
                var profileStatusColor = 0

                when (profile.status) {
                    -1 -> {
                        profileStatusText = profile.error
                        profileStatusColor = context.getColorAttr(android.R.attr.textColorSecondary)
                    }

                    0 -> {
                        profileStatusText = getString(R.string.connection_test_testing)
                        profileStatusColor = context.getColorAttr(android.R.attr.textColorSecondary)
                    }

                    1 -> {
                        profileStatusText = getString(R.string.available, profile.ping)
                        profileStatusColor = context.getColour(R.color.material_green_500)
                    }

                    2 -> {
                        profileStatusText = profile.error
                        profileStatusColor = context.getColour(R.color.material_red_500)
                    }

                    3 -> {
                        val err = profile.error ?: ""
                        val msg = Protocols.genFriendlyMsg(err)
                        profileStatusText = if (msg != err) msg else getString(R.string.unavailable)
                        profileStatusColor = context.getColour(R.color.material_red_500)
                    }
                }

                val text = SpannableStringBuilder().apply {
                    append("\n" + profile.displayName())
                    append("\n")
                    append(
                        profile.displayType(),
                        ForegroundColorSpan(context.getProtocolColor(profile.type)),
                        SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    append(" ")
                    append(
                        profileStatusText,
                        ForegroundColorSpan(profileStatusColor),
                        SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    append("\n")
                }

                binding.nowTesting.text = text
                binding.progress.text = "$progress / $proxyN"
            }
        }

    }

    @OptIn(DelicateCoroutinesApi::class)
    @Suppress("EXPERIMENTAL_API_USAGE")
    fun pingTest(icmpPing: Boolean) {
        val group = DataStore.currentGroup()
        val batch = NodeLatency.beginBatch(group.id) ?: return
        val test = TestDialog(group, batch)
        test.start {
            val profilesList = SagerDatabase.proxyDao.getByGroup(group.id).filter {
                if (icmpPing) {
                    if (it.requireBean().canICMPing()) {
                        return@filter true
                    }
                } else {
                    if (it.requireBean().canTCPing()) {
                        return@filter true
                    }
                }
                return@filter false
            }
            test.include(profilesList)
            val tunNetSelections = profilesList.associate { it.id to it.testTunNetSelection() }
            val tunNetPingBatch = if (tunNetSelections.values.any { it != null }) {
                prepareTestTunNetBatch()
            } else null
            try {
                test.runQueue(profilesList) { profile ->
                    val bean = profile.requireBean()
                    val tunNetSelection = tunNetSelections[profile.id]
                    var address = bean.serverAddress
                    var port = bean.serverPort
                    if (tunNetSelection != null && tunNetPingBatch != null) {
                        try {
                            val ingress = org.json.JSONObject(
                                Libcore.resolveTunNetBatchIngress(tunNetPingBatch, tunNetSelection.entryNode)
                            )
                            address = ingress.getString("address")
                            port = ingress.optInt("port", 443)
                        } catch (e: Exception) {
                            profile.status = 3
                            profile.error = e.readableMessage
                            return@runQueue
                        }
                    }
                    if (!address.isIpAddress()) {
                        val customDns = group.customDirectDns.takeIf { !it.isNullOrBlank() }
                            ?: DataStore.directDns.split("\n").firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                        val resolvedIp = resolveDomainCustom(address, customDns)
                        if (resolvedIp != null) {
                            address = resolvedIp
                        }
                    }

                    ensureActive()
                    if (!address.isIpAddress()) {
                        profile.status = 2
                        profile.error = app.getString(R.string.connection_test_domain_not_found)
                        return@runQueue
                    }
                    try {
                        if (!icmpPing) {
                            val socket =
                                SagerNet.underlyingNetwork?.socketFactory?.createSocket()
                                    ?: Socket()
                            try {
                                socket.soTimeout = 3000
                                socket.bind(InetSocketAddress(0))
                                val start = SystemClock.elapsedRealtime()
                                socket.connect(
                                    InetSocketAddress(
                                        address, port
                                    ), 3000
                                )
                                ensureActive()
                                profile.status = 1
                                profile.ping = (SystemClock.elapsedRealtime() - start).toInt()
                            } finally {
                                socket.closeQuietly()
                            }
                        }
                    } catch (e: Exception) {
                        ensureActive()
                        val message = e.readableMessage

                        if (icmpPing) {
                            profile.status = 2
                            profile.error = app.getString(R.string.connection_test_unreachable)
                        } else {
                            profile.status = 2
                            when {
                                !message.contains("failed:") -> profile.error =
                                    app.getString(R.string.connection_test_timeout_error)

                                else -> when {
                                    message.contains("ECONNREFUSED") -> {
                                        profile.error =
                                            app.getString(R.string.connection_test_refused)
                                    }

                                    message.contains("ENETUNREACH") -> {
                                        profile.error =
                                            app.getString(R.string.connection_test_unreachable)
                                    }

                                    else -> {
                                        profile.status = 3
                                        profile.error = message
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                if (tunNetPingBatch != null) {
                    runCatching { Libcore.releaseTunNetBatch(tunNetPingBatch) }
                }
            }
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    fun urlTest() {
        val group = DataStore.currentGroup()
        val batch = NodeLatency.beginBatch(group.id) ?: return
        val test = TestDialog(group, batch)
        test.start {
            val profilesList = SagerDatabase.proxyDao.getByGroup(group.id)
            test.include(profilesList)
            val tunNetSelections = profilesList.associate { it.id to it.testTunNetSelection() }
            val batchDirectory = File(
                SagerNet.application.noBackupFilesDir,
                "tunnet/tests/${UUID.randomUUID()}",
            )
            val hasFixedTunNet = tunNetSelections.values.any { it != null }
            val tunNetBatch = if (hasFixedTunNet) {
                prepareTestTunNetBatch()
            } else null
            val urlTest = UrlTest()
            try {
                test.runQueue(profilesList) { profile ->
                    try {
                        val selection = tunNetSelections[profile.id]
                        val snapshotPath = if (selection != null && tunNetBatch != null) {
                            File(batchDirectory, "${profile.id}-${UUID.randomUUID()}/snapshot.json").absolutePath
                        } else null
                        val result = urlTest.doTest(profile, tunNetBatch.takeIf { selection != null }, snapshotPath)
                        profile.status = 1
                        profile.ping = result
                    } catch (e: PluginManager.PluginNotFoundException) {
                        profile.status = 2
                        profile.error = e.readableMessage
                    } catch (e: Exception) {
                        profile.status = 3
                        profile.error = e.readableMessage
                    }
                }
            } finally {
                if (tunNetBatch != null) {
                    runCatching { Libcore.releaseTunNetBatch(tunNetBatch) }
                }
                batchDirectory.deleteRecursively()
            }
        }
    }

    inner class GroupPagerAdapter : FragmentStateAdapter(this),
        ProfileManager.Listener,
        GroupManager.Listener {

        var selectedGroupIndex = 0
        var groupList: ArrayList<ProxyGroup> = ArrayList()
        var groupFragments: HashMap<Long, GroupFragment> = HashMap()
        private val reloadGeneration = AtomicLong()

        fun reload(now: Boolean = false) {
            val generation = reloadGeneration.incrementAndGet()

            if (!select) {
                groupPager.unregisterOnPageChangeCallback(updateSelectedCallback)
            }

            runOnDefaultDispatcher {
                var newGroupList = ArrayList(SagerDatabase.groupDao.allGroups())
                if (newGroupList.isEmpty()) {
                    SagerDatabase.groupDao.createGroup(ProxyGroup(ungrouped = true))
                    newGroupList = ArrayList(SagerDatabase.groupDao.allGroups())
                }
                newGroupList.find { it.ungrouped }?.let {
                    if (SagerDatabase.proxyDao.countByGroup(it.id) == 0L) {
                        newGroupList.remove(it)
                    }
                }

                if (generation != reloadGeneration.get()) return@runOnDefaultDispatcher

                var selectedGroup = selectedItem?.groupId ?: DataStore.currentGroupId()
                var newSelectedGroupIndex: Int? = null
                if (selectedGroup > 0L) {
                    newSelectedGroupIndex = newGroupList.indexOfFirst { it.id == selectedGroup }
                        .takeIf { it >= 0 }
                }
                if (newSelectedGroupIndex == null && newGroupList.isNotEmpty()) {
                    selectedGroup = newGroupList.first().id
                    newSelectedGroupIndex = 0
                    if (DataStore.selectedGroup != selectedGroup) {
                        DataStore.selectedGroup = selectedGroup
                    }
                }

                val runFunc = if (now) activity?.let { it::runOnUiThread } else groupPager::post
                if (runFunc != null) {
                    val reloadAdapter = this@GroupPagerAdapter
                    runFunc {
                        val viewOwner = viewLifecycleOwnerLiveData.value
                        if (generation == reloadGeneration.get() && viewOwner != null &&
                            isCurrentGroupPagerAdapter(reloadAdapter)
                        ) {
                            viewOwner.lifecycleScope.launch(Dispatchers.Main.immediate) {
                                profileStateInitialized.await()
                                if (generation != reloadGeneration.get() ||
                                    viewLifecycleOwnerLiveData.value !== viewOwner ||
                                    !isCurrentGroupPagerAdapter(reloadAdapter)
                                ) {
                                    return@launch
                                }
                                refreshProfileState()
                                newSelectedGroupIndex?.let { selectedGroupIndex = it }
                                groupList = newGroupList
                                notifyDataSetChanged()
                                if (newSelectedGroupIndex != null) {
                                    groupPager.setCurrentItem(selectedGroupIndex, false)
                                }
                                tabLayout.isGone = searchActive || groupList.size < 2
                                if (!select) {
                                    groupPager.registerOnPageChangeCallback(updateSelectedCallback)
                                }
                            }
                        }
                    }
                }
            }
        }

        init {
            reload(true)
        }

        override fun getItemCount(): Int {
            return groupList.size
        }

        override fun createFragment(position: Int): Fragment {
            return GroupFragment().apply {
                proxyGroup = groupList[position]
                groupFragments[proxyGroup.id] = this
                if (position == selectedGroupIndex) {
                    selected = true
                }
            }
        }

        override fun getItemId(position: Int): Long {
            return groupList[position].id
        }

        override fun containsItem(itemId: Long): Boolean {
            return groupList.any { it.id == itemId }
        }

        override suspend fun groupAdd(group: ProxyGroup) {
            tabLayout.post {
                groupList.add(group)

                if (groupList.any { !it.ungrouped }) tabLayout.post {
                    tabLayout.isVisible = !searchActive
                }

                notifyItemInserted(groupList.size - 1)
                tabLayout.getTabAt(groupList.size - 1)?.select()
            }
        }

        override suspend fun groupRemoved(groupId: Long) {
            val index = groupList.indexOfFirst { it.id == groupId }
            if (index == -1) return

            tabLayout.post {
                val fallbackId = if (DataStore.selectedGroup == groupId) {
                    fallbackGroupIdAfterDelete(groupList.map { it.id }, index)
                } else null
                groupList.removeAt(index)
                groupFragments.remove(groupId)
                fallbackId?.let { DataStore.selectedGroup = it }
                selectedGroupIndex = groupList.indexOfFirst { it.id == DataStore.selectedGroup }
                    .takeIf { it >= 0 } ?: 0
                notifyItemRemoved(index)
                if (groupList.isNotEmpty()) {
                    groupPager.setCurrentItem(selectedGroupIndex.coerceIn(groupList.indices), false)
                }
                tabLayout.isGone = searchActive || groupList.size < 2
            }
        }

        override suspend fun groupUpdated(group: ProxyGroup) {
            val index = groupList.indexOfFirst { it.id == group.id }
            if (index == -1) return

            tabLayout.post {
                tabLayout.getTabAt(index)?.text = group.displayName()
            }
        }

        override suspend fun groupUpdated(groupId: Long) = Unit

        override suspend fun onAdd(profile: ProxyEntity) {
            if (groupList.find { it.id == profile.groupId } == null) {
                DataStore.selectedGroup = profile.groupId
                reload()
            }
        }

        override suspend fun onUpdated(data: List<TrafficData>) = Unit

        override suspend fun onUpdated(profile: ProxyEntity, noTraffic: Boolean) = Unit

        override suspend fun onRemoved(groupId: Long, profileId: Long) {
            val group = groupList.find { it.id == groupId } ?: return
            if (group.ungrouped && SagerDatabase.proxyDao.countByGroup(groupId) == 0L) {
                reload()
            }
        }
    }

    class GroupFragment : Fragment() {

        lateinit var proxyGroup: ProxyGroup
        var selected = false

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?,
        ): View {
            return LayoutProfileListBinding.inflate(inflater, container, false).root
        }

        lateinit var undoManager: UndoSnackbarManager<ProxyEntity>
        var adapter: ConfigurationAdapter? = null

        private data class Anchor(val id: Long, val position: Int, val offset: Int)

        private var savedAnchor: Anchor? = null
        private var searchAnchor: Anchor? = null
        private lateinit var listLayout: NodeListLayout
        lateinit var configurationListView: RecyclerView
        lateinit var layoutManager: LinearLayoutManager
        private lateinit var itemTouchHelper: ItemTouchHelper
        private val onLatencyChange: (NodeChange) -> Unit = { adapter?.refreshLatency(it) }
        private val alwaysShowAddress: Boolean
            get() = (parentFragment as? ConfigurationFragment)?.alwaysShowAddress == true

        private fun anchor(): Anchor? {
            if (adapter == null) return null
            val position = layoutManager.findFirstVisibleItemPosition()
            val row = layoutManager.findViewByPosition(position) ?: return null
            val top = layoutManager.getDecoratedTop(row) - (row.layoutParams as RecyclerView.LayoutParams).topMargin
            return Anchor(configurationListView.getChildItemId(row), position, top - configurationListView.paddingTop)
        }

        private fun restore(anchor: Anchor, followNode: Boolean = true) {
            val ids = adapter?.configurationIdList ?: return
            if (ids.isEmpty()) return
            val index = if (followNode) ids.indexOf(anchor.id) else -1
            val position = if (index >= 0) index else anchor.position.coerceIn(ids.indices)
            layoutManager.scrollToPositionWithOffset(position, anchor.offset)
        }

        override fun onSaveInstanceState(outState: Bundle) {
            super.onSaveInstanceState(outState)
            if (::proxyGroup.isInitialized) outState.putParcelable("proxyGroup", proxyGroup)
            (searchAnchor ?: anchor() ?: savedAnchor)?.let {
                outState.putLong("a_node_id", it.id)
                outState.putInt("a_node_position", it.position)
                outState.putInt("a_node_offset", it.offset)
            }
        }

        private fun canDrag(): Boolean {
            val pf = parentFragment as? ConfigurationFragment ?: return false
            return !listLayout.pressedControls && nodeDragAllowed(
                proxyGroup.order, DataStore.serviceState, select, pf.searchActive || adapter?.isGlobalSearch != false,
            )
        }

        private fun setupItemTouchHelper() {
            itemTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, 0) {
                override fun getDragDirs(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                ): Int {
                    if (!canDrag()) return 0
                    val vertical = ItemTouchHelper.UP or ItemTouchHelper.DOWN
                    return if (layoutManager is FixedGridLayoutManager) {
                        vertical or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
                    } else vertical
                }

                override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

                override fun onMove(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder,
                ): Boolean {
                    if (!canDrag()) return false
                    return adapter?.move(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition) == true
                }

                override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                    super.onSelectedChanged(viewHolder, actionState)
                    if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                        adapter?.finishMove(listLayout.cancelled || !canDrag())
                    }
                }
            })
            itemTouchHelper.attachToRecyclerView(configurationListView)
        }

        val select by lazy {
            try {
                (parentFragment as ConfigurationFragment).select
            } catch (e: Exception) {
                Logs.e(e)
                false
            }
        }
        val selectedItem by lazy {
            try {
                (parentFragment as ConfigurationFragment).selectedItem
            } catch (e: Exception) {
                Logs.e(e)
                null
            }
        }

        override fun onResume() {
            super.onResume()
            val current = adapter ?: return
            if (current.itemCount == 0) current.reloadProfiles()
            checkOrderMenu()
            configurationListView.requestFocus()
        }

        fun checkOrderMenu() {
            if (select) return

            val pf = requireParentFragment() as? ToolbarFragment ?: return
            val menu = pf.toolbar.menu
            val origin = menu.findItem(R.id.action_order_origin)
            val byName = menu.findItem(R.id.action_order_by_name)
            val byDelay = menu.findItem(R.id.action_order_by_delay)
            when (proxyGroup.order) {
                GroupOrder.ORIGIN -> {
                    origin.isChecked = true
                }

                GroupOrder.BY_NAME -> {
                    byName.isChecked = true
                }

                GroupOrder.BY_DELAY -> {
                    byDelay.isChecked = true
                }
            }

            fun updateTo(order: Int) {
                if (proxyGroup.order == order) return
                proxyGroup.order = order
                runOnDefaultDispatcher { GroupManager.updateGroup(proxyGroup) }
            }

            origin.setOnMenuItemClickListener {
                it.isChecked = true
                updateTo(GroupOrder.ORIGIN)
                true
            }
            byName.setOnMenuItemClickListener {
                it.isChecked = true
                updateTo(GroupOrder.BY_NAME)
                true
            }
            byDelay.setOnMenuItemClickListener {
                it.isChecked = true
                updateTo(GroupOrder.BY_DELAY)
                true
            }
            
            val layoutSingle = menu.findItem(R.id.action_layout_single)
            val layoutDouble = menu.findItem(R.id.action_layout_double)
            when (DataStore.groupLayoutMode) {
                0 -> layoutSingle.isChecked = true
                1 -> layoutDouble.isChecked = true
            }
            layoutSingle.setOnMenuItemClickListener {
                it.isChecked = true
                if (DataStore.groupLayoutMode != 0) {
                    DataStore.groupLayoutMode = 0
                    (parentFragment as? ConfigurationFragment)?.switchAllGroupFragmentsLayout()
                }
                true
            }
            layoutDouble.setOnMenuItemClickListener {
                it.isChecked = true
                if (DataStore.groupLayoutMode != 1) {
                    DataStore.groupLayoutMode = 1
                    (parentFragment as? ConfigurationFragment)?.switchAllGroupFragmentsLayout()
                }
                true
            }

            val cardClassic = menu.findItem(R.id.action_card_style_classic)
            val cardStroke = menu.findItem(R.id.action_card_style_stroke)
            when (DataStore.profileCardStyle) {
                1 -> cardStroke.isChecked = true
                else -> cardClassic.isChecked = true
            }
            cardClassic.setOnMenuItemClickListener {
                it.isChecked = true
                if (DataStore.profileCardStyle != 0) {
                    DataStore.profileCardStyle = 0
                    (parentFragment as? ConfigurationFragment)?.refreshAllGroupFragmentsCardStyle()
                }
                true
            }
            cardStroke.setOnMenuItemClickListener {
                it.isChecked = true
                if (DataStore.profileCardStyle != 1) {
                    DataStore.profileCardStyle = 1
                    (parentFragment as? ConfigurationFragment)?.refreshAllGroupFragmentsCardStyle()
                }
                true
            }
        }

        private fun setupLayoutManager() {
            layoutManager = if (DataStore.groupLayoutMode == 1) {
                FixedGridLayoutManager(configurationListView, 2)
            } else {
                FixedLinearLayoutManager(configurationListView)
            }
        }
        
        fun switchLayoutMode() {
            val previous = anchor()
            setupLayoutManager()
            configurationListView.layoutManager = layoutManager
            adapter?.notifyDataSetChanged()
            previous?.let { restore(it) }
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            if (!::proxyGroup.isInitialized) {
                proxyGroup = savedInstanceState?.getParcelable<ProxyGroup>("proxyGroup") ?: return
            }
            if (savedInstanceState?.containsKey("a_node_id") == true) {
                savedAnchor = Anchor(
                    savedInstanceState.getLong("a_node_id"),
                    savedInstanceState.getInt("a_node_position"),
                    savedInstanceState.getInt("a_node_offset"),
                )
            }
            val parent = requireParentFragment() as ConfigurationFragment
            parent.adapter.groupFragments[proxyGroup.id] = this
            listLayout = view as NodeListLayout
            configurationListView = view.findViewById(R.id.configuration_list)
            configurationListView.isNestedScrollingEnabled = true
            setupLayoutManager()
            configurationListView.layoutManager = layoutManager
            val current = ConfigurationAdapter()
            adapter = current
            ProfileManager.addListener(current)
            GroupManager.addListener(current)
            NodeLatency.listeners += onLatencyChange
            configurationListView.adapter = current
            configurationListView.setItemViewCacheSize(8)
            if (!select) {
                undoManager = UndoSnackbarManager(activity as MainActivity, current)
                setupItemTouchHelper()
                setupBottomBarScrollDriver()
            }
        }

        private fun setupBottomBarScrollDriver() {
            val mainActivity = activity as? MainActivity ?: return
            configurationListView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dy != 0) mainActivity.driveBottomBar(dy)
                }
            })

            val touchSlop = ViewConfiguration.get(requireContext()).scaledTouchSlop
            var lastRawY = 0f
            configurationListView.setOnTouchListener { recyclerView, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> lastRawY = event.rawY
                    MotionEvent.ACTION_MOVE -> {
                        val cannotScroll = !recyclerView.canScrollVertically(-1) &&
                                !recyclerView.canScrollVertically(1)
                        if (cannotScroll) {
                            val fingerDy = event.rawY - lastRawY
                            if (abs(fingerDy) >= touchSlop) {
                                mainActivity.driveBottomBar(-fingerDy.toInt())
                                lastRawY = event.rawY
                            }
                        }
                    }
                }
                false
            }
        }

        override fun onDestroyView() {
            NodeLatency.listeners -= onLatencyChange
            adapter?.let {
                (parentFragment as? ConfigurationFragment)?.adapter?.groupFragments?.let { groups ->
                    if (groups[proxyGroup.id] === this) groups.remove(proxyGroup.id)
                }
                savedAnchor = searchAnchor ?: anchor() ?: savedAnchor
                searchAnchor = null
                if (::itemTouchHelper.isInitialized) itemTouchHelper.attachToRecyclerView(null)
                if (::undoManager.isInitialized) undoManager.flush()
                ProfileManager.removeListener(it)
                GroupManager.removeListener(it)
                configurationListView.adapter = null
                adapter = null
            }
            super.onDestroyView()
        }

        inner class ConfigurationAdapter : RecyclerView.Adapter<ConfigurationHolder>(),
            ProfileManager.Listener,
            GroupManager.Listener,
            UndoSnackbarManager.Interface<ProxyEntity> {

            val configurationIdList = mutableListOf<Long>()
            val configurationList = HashMap<Long, ProxyEntity>()
            private var groupTypes: Map<Long, Int> = emptyMap()
            private var searchQuery = ""
            private var loading: Job? = null
            private var loadingChanges: MutableList<NodeChange>? = null
            private var dragOrigin: List<Long>? = null
            private var orderWrite: Job? = null
            private var delayOrderDirty = false
            private val profileStatePayload = Any()
            private val latencyPayload = Any()
            val isGlobalSearch: Boolean get() = searchQuery.isNotBlank()
            var outlined = DataStore.profileCardStyle == 1
                private set

            init {
                setHasStableIds(true)
                stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
                registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                    override fun onChanged() {
                        outlined = DataStore.profileCardStyle == 1
                    }
                })
            }

            private fun getItemAt(index: Int) = configurationList.getValue(configurationIdList[index])

            fun isSubscription(profile: ProxyEntity) = groupTypes[profile.groupId] == GroupType.SUBSCRIPTION

            fun neighbourHasMiddleRow(position: Int): Boolean {
                if (!alwaysShowAddress || layoutManager !is FixedGridLayoutManager) return false
                val neighbour = position xor 1
                if (neighbour !in configurationIdList.indices) return false
                val bean = getItemAt(neighbour).requireBean()
                return bean.name.isNotBlank() && bean.displayAddress().isNotBlank()
            }

            override fun getItemCount() = configurationIdList.size
            override fun getItemId(position: Int) = configurationIdList[position]
            override fun getItemViewType(position: Int) = if (layoutManager is FixedGridLayoutManager) 1 else 0

            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ConfigurationHolder {
                val binding = LayoutProfileBinding.inflate(LayoutInflater.from(parent.context), parent, false)
                return ConfigurationHolder(binding, viewType == 1)
            }

            override fun onBindViewHolder(holder: ConfigurationHolder, position: Int) {
                holder.bind(getItemAt(position))
            }

            override fun onBindViewHolder(holder: ConfigurationHolder, position: Int, payloads: List<Any>) {
                if (payloads.isEmpty() || payloads.any { it !== profileStatePayload && it !== latencyPayload }) {
                    onBindViewHolder(holder, position)
                    return
                }
                val profile = getItemAt(position)
                if (holder.entity !== profile) {
                    holder.bind(profile)
                    return
                }
                if (profileStatePayload in payloads) holder.bindProfileState()
                if (latencyPayload in payloads) holder.bindLatency()
            }

            fun refreshProfileState(profileIds: Set<Long>) {
                for (id in profileIds) {
                    val index = configurationIdList.indexOf(id)
                    if (index >= 0) notifyItemChanged(index, profileStatePayload)
                }
            }

            internal fun refreshLatency(change: NodeChange) {
                if (!isGlobalSearch && change.groupId != proxyGroup.id) return
                if (change.measurement != null) {
                    loadingChanges?.add(change)
                    change.applyTo(configurationList)
                    if (proxyGroup.order == GroupOrder.BY_DELAY && !isGlobalSearch) delayOrderDirty = true
                }
                if (change.id != null) {
                    val index = configurationIdList.indexOf(change.id)
                    if (index >= 0) notifyItemChanged(index, latencyPayload)
                } else if (itemCount != 0) {
                    notifyItemRangeChanged(0, itemCount, latencyPayload)
                }
                scheduleDelayOrder()
            }

            private fun scheduleDelayOrder() {
                if (!delayOrderDirty || NodeLatency.hasBatch(proxyGroup.id)) return
                listLayout.afterInput {
                    if (!delayOrderDirty || adapter !== this || isGlobalSearch || proxyGroup.order != GroupOrder.BY_DELAY ||
                        NodeLatency.hasBatch(proxyGroup.id)
                    ) return@afterInput
                    delayOrderDirty = false
                    val sorted = configurationIdList.sortedWith { a, b ->
                        nodeDelayOrder.compare(configurationList.getValue(a), configurationList.getValue(b))
                    }
                    if (sorted == configurationIdList) return@afterInput
                    val previous = anchor()
                    configurationIdList.clear()
                    configurationIdList.addAll(sorted)
                    notifyDataSetChanged()
                    previous?.let { restore(it, followNode = false) }
                }
            }

            fun filterGlobal(name: String) {
                val query = name.trim()
                if (!isGlobalSearch && query.isNotEmpty()) searchAnchor = anchor()
                val previous = if (query.isEmpty()) searchAnchor ?: anchor() else null
                if (query.isEmpty()) searchAnchor = null
                searchQuery = query
                loadProfiles(previous)
            }

            fun reloadProfiles() {
                loadProfiles(savedAnchor ?: anchor())
            }

            private fun loadProfiles(previous: Anchor?) {
                loading?.cancel()
                val updates = mutableListOf<NodeChange>()
                loadingChanges = updates
                val query = searchQuery
                val groupId = proxyGroup.id
                val order = proxyGroup.order
                val initiallySelected = query.isEmpty() && selected && previous == null && itemCount == 0
                val requestedId = selectedItem?.id
                val pendingOrder = orderWrite
                loading = viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    pendingOrder?.join()
                    val profiles = if (query.isNotBlank()) {
                        selectProfilesForQuery(
                            query = query,
                            currentGroupId = groupId,
                            allProfiles = SagerDatabase.proxyDao.getAll(),
                            groupId = ProxyEntity::groupId,
                        ) { profile, keyword ->
                            profile.displayName().contains(keyword, ignoreCase = true) ||
                                    profile.displayType().contains(keyword, ignoreCase = true) ||
                                    profile.displayAddress().contains(keyword, ignoreCase = true)
                        }
                    } else {
                        val group = SagerDatabase.proxyDao.getByGroup(groupId)
                        when (order) {
                            GroupOrder.BY_NAME -> group.sortedBy { it.displayName() }
                            GroupOrder.BY_DELAY -> group.sortedWith(nodeDelayOrder)
                            else -> group
                        }
                    }
                    val types = SagerDatabase.groupDao.allGroups().associate { it.id to it.type }
                    val byId = profiles.associateBy { it.id }
                    val ids = profiles.map { it.id }
                    val selectedIndex = if (initiallySelected) ids.indexOf(requestedId ?: DataStore.selectedProxy) else -1
                    onMainDispatcher {
                        if (adapter !== this@ConfigurationAdapter) return@onMainDispatcher
                        dragOrigin = null
                        groupTypes = types
                        configurationList.clear()
                        configurationList.putAll(byId)
                        configurationIdList.clear()
                        configurationIdList.addAll(ids)
                        loadingChanges = null
                        // Keep completions delivered between the Room read and this main-thread swap.
                        for (change in updates) change.applyTo(configurationList)
                        notifyDataSetChanged()
                        if (previous != null) restore(previous)
                        else if (ids.isNotEmpty()) layoutManager.scrollToPositionWithOffset(selectedIndex.coerceAtLeast(0), 0)
                        savedAnchor = null
                        delayOrderDirty = updates.isNotEmpty() && order == GroupOrder.BY_DELAY && query.isEmpty()
                        scheduleDelayOrder()
                    }
                }
            }

            fun move(from: Int, to: Int): Boolean {
                if (loading?.isActive == true || from == to || from !in configurationIdList.indices ||
                    to !in configurationIdList.indices
                ) return false
                if (dragOrigin == null) dragOrigin = configurationIdList.toList()
                configurationIdList.add(to, configurationIdList.removeAt(from))
                notifyItemMoved(from, to)
                return true
            }

            fun finishMove(cancelled: Boolean) {
                val original = dragOrigin ?: return
                dragOrigin = null
                if (original == configurationIdList || original.size != itemCount) return
                if (cancelled) {
                    configurationIdList.clear()
                    configurationIdList.addAll(original)
                    notifyDataSetChanged()
                    return
                }
                val orders = original.indices.filter { original[it] != configurationIdList[it] }.associate {
                    configurationIdList[it] to configurationList.getValue(original[it]).userOrder
                }
                for ((id, order) in orders) configurationList.getValue(id).userOrder = order
                if (alwaysShowAddress && layoutManager is FixedGridLayoutManager) notifyDataSetChanged()
                val groupId = proxyGroup.id
                val previous = orderWrite
                orderWrite = runOnDefaultDispatcher {
                    previous?.join()
                    SagerDatabase.instance.runInTransaction {
                        val db = SagerDatabase.instance.openHelper.writableDatabase
                        for ((id, order) in orders) {
                            db.execSQL(
                                "UPDATE proxy_entities SET userOrder = ? WHERE id = ? AND groupId = ?",
                                arrayOf(order, id, groupId),
                            )
                        }
                    }
                }
            }

            fun clearTrafficStatistics() {
                for (profile in configurationList.values) {
                    profile.tx = 0
                    profile.rx = 0
                }
            }

            private fun refreshNeighbours(index: Int) {
                if (!alwaysShowAddress || layoutManager !is FixedGridLayoutManager) return
                val first = index - index % 2
                if (first < itemCount) notifyItemRangeChanged(first, itemCount - first)
            }

            fun remove(index: Int) {
                NodeLatency.cancel(configurationIdList.removeAt(index))
                notifyItemRemoved(index)
                refreshNeighbours(index)
            }

            override fun undo(actions: List<Pair<Int, ProxyEntity>>) {
                for ((index, item) in actions) {
                    if (item.id in configurationIdList) continue
                    if (isGlobalSearch || item.groupId != proxyGroup.id) {
                        reloadProfiles()
                        continue
                    }
                    val position = index.coerceAtMost(itemCount)
                    configurationList[item.id] = item
                    configurationIdList.add(position, item.id)
                    notifyItemInserted(position)
                    refreshNeighbours(position)
                }
            }

            override fun commit(actions: List<Pair<Int, ProxyEntity>>) {
                val profiles = actions.map { it.second }
                runOnDefaultDispatcher {
                    for (entity in profiles) ProfileManager.deleteProfile(entity.groupId, entity.id)
                }
            }

            override suspend fun onAdd(profile: ProxyEntity) {
                onMainDispatcher {
                    if (adapter !== this@ConfigurationAdapter) return@onMainDispatcher
                    if (!isGlobalSearch && profile.groupId != proxyGroup.id) return@onMainDispatcher
                    if (::undoManager.isInitialized) undoManager.flush()
                    if (isGlobalSearch || loading?.isActive == true || proxyGroup.order != GroupOrder.ORIGIN) {
                        reloadProfiles()
                    } else if (profile.id !in configurationList) {
                        val position = itemCount
                        configurationList[profile.id] = profile
                        configurationIdList.add(profile.id)
                        notifyItemInserted(position)
                        refreshNeighbours(position)
                    }
                }
            }

            override suspend fun onUpdated(profile: ProxyEntity, noTraffic: Boolean) {
                onMainDispatcher {
                    if (adapter !== this@ConfigurationAdapter) return@onMainDispatcher
                    if (!isGlobalSearch && profile.groupId != proxyGroup.id) return@onMainDispatcher
                    if (noTraffic) {
                        (parentFragment as? ConfigurationFragment)?.refreshProfileState()
                        return@onMainDispatcher
                    }
                    if (isGlobalSearch || loading?.isActive == true) {
                        reloadProfiles()
                        return@onMainDispatcher
                    }
                    val index = configurationIdList.indexOf(profile.id)
                    if (index < 0) return@onMainDispatcher
                    if (::undoManager.isInitialized) undoManager.flush()
                    configurationList[profile.id] = profile
                    notifyItemChanged(index)
                    val neighbour = index xor 1
                    if (alwaysShowAddress && layoutManager is FixedGridLayoutManager && neighbour < itemCount) {
                        notifyItemChanged(neighbour)
                    }
                }
            }

            override suspend fun onUpdated(data: List<TrafficData>) {
                onMainDispatcher {
                    for (update in data) {
                        val profile = configurationList[update.id] ?: continue
                        profile.tx = update.tx
                        profile.rx = update.rx
                    }
                }
            }

            override suspend fun onRemoved(groupId: Long, profileId: Long) {
                onMainDispatcher {
                    if (adapter !== this@ConfigurationAdapter) return@onMainDispatcher
                    if (!isGlobalSearch && groupId != proxyGroup.id) return@onMainDispatcher
                    val index = configurationIdList.indexOf(profileId)
                    if (index >= 0) remove(index)
                    configurationList.remove(profileId)
                    if (loading?.isActive == true) reloadProfiles()
                }
            }

            override suspend fun groupAdd(group: ProxyGroup) {
                onMainDispatcher {
                    if (adapter === this@ConfigurationAdapter && isGlobalSearch) reloadProfiles()
                }
            }

            override suspend fun groupRemoved(groupId: Long) {
                onMainDispatcher {
                    if (adapter === this@ConfigurationAdapter && isGlobalSearch) reloadProfiles()
                }
            }

            override suspend fun groupUpdated(group: ProxyGroup) {
                onMainDispatcher {
                    if (adapter !== this@ConfigurationAdapter) return@onMainDispatcher
                    if (group.id == proxyGroup.id) proxyGroup = group else if (!isGlobalSearch) return@onMainDispatcher
                    reloadProfiles()
                }
            }

            override suspend fun groupUpdated(groupId: Long) {
                SagerDatabase.groupDao.getById(groupId)?.let { groupUpdated(it) }
            }
        }

        val profileAccess = Mutex()
        val reloadAccess = Mutex()

        inner class ConfigurationHolder(
            private val binding: LayoutProfileBinding,
            private val grid: Boolean,
        ) : RecyclerView.ViewHolder(binding.root) {
            lateinit var entity: ProxyEntity
                private set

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
                card.setOnClickListener {
                    val profile = entity
                    if (select) {
                        (requireActivity() as SelectCallback).returnProfile(profile.id)
                    } else {
                        selectProfile(profile)
                    }
                }
                binding.aNodeDelay.setOnClickListener {
                    if (!select && bindingAdapterPosition != RecyclerView.NO_POSITION) {
                        NodeLatency.test(entity.groupId, entity.id)
                    }
                }
                binding.profileStatus.setOnClickListener {
                    if (entity.status == 3) alert(entity.error ?: getString(R.string.unavailable)).tryToShow()
                }
                binding.edit.setOnClickListener { editProfile(entity) }
                binding.remove.setOnClickListener { removeProfile(entity.id) }
                binding.doubleColumnMenu.setOnClickListener { showDoubleColumnMenu(it, entity.id) }
                binding.share.setOnClickListener { showShareMenu(it, entity) }
            }

            private fun configureLayout(): Unit = with(binding) {
                val widthDp = card.resources.configuration.screenWidthDp
                profileType.background = badge
                aNodeActions.isVisible = !select
                aNodeDelay.isVisible = !select
                aNodePulse.setColorFilter(accent)
                edit.isVisible = !select && !grid
                remove.isVisible = !select && !grid
                doubleColumnMenu.isVisible = !select && grid
                if (grid) {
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

            fun bind(profile: ProxyEntity) = with(binding) {
                entity = profile
                val bean = profile.requireBean()
                val name = bean.displayName()
                val flagLength = nodeFlagLength(name)
                aNodeFlag.isVisible = flagLength > 0
                aNodeFlag.text = name.take(flagLength)
                profileName.text = if (flagLength == 0) name else name.drop(flagLength).trimStart()
                val address = if (alwaysShowAddress && bean.name.isNotBlank()) bean.displayAddress() else ""
                profileAddress.text = address
                profileAddress.visibility = when {
                    address.isNotBlank() -> View.VISIBLE
                    adapter?.neighbourHasMiddleRow(bindingAdapterPosition) == true -> View.INVISIBLE
                    else -> View.GONE
                }
                share.isVisible = !select && !grid && profile.type != ProxyEntity.TYPE_CHAIN && profile.nekoBean == null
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
                bindProfileState()
                bindLatency()
            }

            fun bindLatency() = with(binding) {
                val pending = NodeLatency.running(entity.id)
                val blocked = NodeLatency.blocked(entity.groupId, entity.id)
                aNodeDelay.isEnabled = !pending && !blocked
                aNodeDelay.alpha = if (blocked) .35f else 1f
                aNodePulse.isVisible = !pending
                aNodeProgress.isVisible = pending && !select
                val description = when {
                    pending -> R.string.a_node_latency_busy
                    blocked -> R.string.a_node_batch_busy
                    else -> R.string.a_node_latency_test
                }
                aNodeDelay.contentDescription = card.context.getString(description, entity.displayName())
                profileStatus.isVisible = !pending && entity.status > 0
                profileStatus.isFocusable = entity.status == 3
                profileStatus.setTextColor(card.context.getColour(if (entity.status == 1) R.color.a_good else R.color.a_bad))
                profileStatus.text = when (entity.status) {
                    1 -> card.context.getString(R.string.a_node_latency_ms, entity.ping)
                    2 -> entity.error
                    3 -> {
                        val error = entity.error.orEmpty()
                        val friendly = Protocols.genFriendlyMsg(error)
                        if (friendly != error) friendly else card.context.getString(R.string.unavailable)
                    }
                    else -> ""
                }
            }

            private fun locked(id: Long): Boolean {
                val pf = parentFragment as? ConfigurationFragment ?: return true
                return select || nodeActionsLocked(DataStore.serviceState, pf.isSelectedProfile(id), pf.isCurrentProfile(id))
            }

            fun bindProfileState() {
                val pf = parentFragment as? ConfigurationFragment ?: return
                val selected = pf.isSelectedProfile(entity.id)
                val outlined = adapter?.outlined == true
                val editable = !locked(entity.id)
                binding.edit.isEnabled = editable
                binding.remove.isEnabled = editable
                binding.edit.alpha = if (editable) 1f else .35f
                binding.remove.alpha = binding.edit.alpha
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

            private fun selectProfile(proxyEntity: ProxyEntity) {
                val pf = parentFragment as? ConfigurationFragment ?: return
                runOnDefaultDispatcher {
                    var update: Boolean
                    var lastSelected: Long
                    profileAccess.withLock {
                        update = DataStore.selectedProxy != proxyEntity.id
                        lastSelected = DataStore.selectedProxy
                        DataStore.selectedProxy = proxyEntity.id
                        onMainDispatcher {
                            pf.updateSelectedProxySnapshot(proxyEntity.id)
                        }
                    }

                    if (update) {
                        ProfileManager.postUpdate(lastSelected, noTraffic = true)
                        if (DataStore.serviceState.canStop && reloadAccess.tryLock()) {
                            SagerNet.reloadService()
                            reloadAccess.unlock()
                        }
                    } else if (SagerNet.isTv) {
                        if (DataStore.serviceState.started) {
                            SagerNet.stopService()
                        } else {
                            SagerNet.startService()
                        }
                    }
                }
            }

            private fun editProfile(profile: ProxyEntity) {
                if (locked(profile.id)) return
                if (profile.type == ProxyEntity.TYPE_XHTTP) {
                    android.widget.Toast.makeText(
                        card.context, R.string.special_protocol_not_editable, android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                try {
                    card.context.startActivity(profile.settingIntent(card.context, adapter?.isSubscription(profile) == true))
                } catch (e: Exception) {
                    Logs.w(e)
                    android.widget.Toast.makeText(
                        card.context, getString(R.string.profile_edit_failed, e.readableMessage), android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }

            private fun removeProfile(id: Long) {
                if (locked(id)) return
                val owner = adapter ?: return
                fun remove() {
                    if (adapter !== owner || locked(id)) return
                    val profile = owner.configurationList[id] ?: return
                    val index = owner.configurationIdList.indexOf(id)
                    if (index < 0) return
                    owner.remove(index)
                    undoManager.remove(index to profile)
                }
                if (DataStore.confirmProfileDelete) {
                    AlertDialog.Builder(requireContext())
                        .setTitle(R.string.delete_confirm_prompt)
                        .setPositiveButton(R.string.yes) { _, _ -> remove() }
                        .setNegativeButton(R.string.no, null)
                        .show()
                } else remove()
            }

            private fun showDoubleColumnMenu(anchor: View, id: Long) {
                val popup = PopupMenu(requireContext(), anchor)
                popup.menuInflater.inflate(R.menu.double_column_item_menu, popup.menu)
                val editable = !locked(id)
                popup.menu.findItem(R.id.action_edit).isEnabled = editable
                popup.menu.findItem(R.id.action_delete).isEnabled = editable
                popup.setOnMenuItemClickListener { item ->
                    val profile = adapter?.configurationList?.get(id) ?: return@setOnMenuItemClickListener false
                    when (item.itemId) {
                        R.id.action_edit -> editProfile(profile)
                        R.id.action_share -> showShareMenu(anchor, profile)
                        R.id.action_delete -> removeProfile(id)
                        else -> return@setOnMenuItemClickListener false
                    }
                    true
                }
                popup.show()
            }

            private fun showShareMenu(anchor: View, proxyEntity: ProxyEntity) {
                val popup = PopupMenu(requireContext(), anchor)
                popup.menuInflater.inflate(R.menu.profile_share_menu, popup.menu)

                when {
                    !proxyEntity.haveStandardLink() -> {
                        popup.menu.findItem(R.id.action_group_qr).subMenu?.removeItem(R.id.action_standard_qr)
                        popup.menu.findItem(R.id.action_group_clipboard).subMenu?.removeItem(
                            R.id.action_standard_clipboard
                        )
                    }

                    !proxyEntity.haveLink() -> {
                        popup.menu.removeItem(R.id.action_group_qr)
                        popup.menu.removeItem(R.id.action_group_clipboard)
                    }
                }

                if (proxyEntity.nekoBean != null) {
                    popup.menu.removeItem(R.id.action_group_configuration)
                }

                popup.setOnMenuItemClickListener { shareItem(it, proxyEntity) }
                popup.show()
            }

            private fun export(link: String) {
                val success = SagerNet.trySetPrimaryClip(link)
                (activity as MainActivity).snackbar(if (success) R.string.action_export_msg else R.string.action_export_err)
                    .show()
            }

            private fun shareItem(item: MenuItem, profile: ProxyEntity): Boolean {
                fun showCode(link: String) {
                    QRCodeDialog(link, profile.displayName()).showAllowingStateLoss(parentFragmentManager)
                }
                try {
                    when (item.itemId) {
                        R.id.action_standard_qr -> showCode(profile.toStdLink())
                        R.id.action_standard_clipboard -> export(profile.toStdLink())
                        R.id.action_universal_qr -> showCode(profile.requireBean().toUniversalLink())
                        R.id.action_universal_clipboard -> export(
                            profile.requireBean().toUniversalLink()
                        )

                        R.id.action_config_export_clipboard -> export(profile.exportConfig().first)
                        R.id.action_config_export_file -> {
                            val cfg = profile.exportConfig()
                            DataStore.serverConfig = cfg.first
                            startFilesForResult(
                                (parentFragment as ConfigurationFragment).exportConfig, cfg.second
                            )
                        }
                    }
                } catch (e: Exception) {
                    Logs.w(e)
                    (activity as MainActivity).snackbar(e.readableMessage).show()
                    return true
                }
                return true
            }
        }

    }

    private val exportConfig =
        registerForActivityResult(ActivityResultContracts.CreateDocument()) { data ->
            if (data != null) {
                runOnDefaultDispatcher {
                    try {
                        (requireActivity() as MainActivity).contentResolver.openOutputStream(data)!!
                            .bufferedWriter()
                            .use {
                                it.write(DataStore.serverConfig)
                            }
                        onMainDispatcher {
                            snackbar(getString(R.string.action_export_msg)).show()
                        }
                    } catch (e: Exception) {
                        Logs.w(e)
                        onMainDispatcher {
                            snackbar(e.readableMessage).show()
                        }
                    }

                }
            }
        }

    // ==========================================
    // 🚀 DNS 黑科技区域：接管原生解析拦截
    // ==========================================

    private fun resolveDomainCustom(domain: String, dnsConfig: String?): String? {
        if (domain.isIpAddress()) return domain
        var dns = dnsConfig?.trim()
        if (dns.isNullOrEmpty() || dns == "local" || dns == "fakeip") {
            dns = "223.5.5.5" // Ultimate safe fallback
        }

        var resolved: String? = null
        if (dns!!.startsWith("https://")) {
            resolved = resolveDoH(domain, dns)
        } else {
            val cleanDns = dns.removePrefix("tcp://").removePrefix("udp://").removePrefix("tls://")
            val parts = cleanDns.split(":")
            val host = parts[0]
            val port = if (parts.size > 1) parts[1].toIntOrNull() ?: 53 else 53
            resolved = resolveUdpDns(domain, host, port)
        }

        // 终极兜底 1：阿里 DoH
        if (resolved == null) {
            resolved = resolveDoH(domain, "https://223.5.5.5/dns-query")
        }

        // 终极兜底 2：系统原生
        if (resolved == null) {
            try {
                SagerNet.underlyingNetwork!!.getAllByName(domain).apply {
                    if (isNotEmpty()) {
                        resolved = this[0].hostAddress
                    }
                }
            } catch (ignored: java.net.UnknownHostException) {
            }
        }
        return resolved
    }

    private fun resolveDoH(domain: String, url: String): String? {
        val apiUrl = when {
            url.contains("223.5.5.5") || url.contains("alidns") -> "https://223.5.5.5/resolve?name=$domain&type=1"
            url.contains("dns.google") -> "https://dns.google/resolve?name=$domain&type=1"
            url.contains("cloudflare") || url.contains("1.1.1.1") -> "https://cloudflare-dns.com/dns-query?name=$domain&type=1"
            else -> "https://223.5.5.5/resolve?name=$domain&type=1"
        }
        try {
            val conn = java.net.URL(apiUrl).openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.setRequestProperty("Accept", "application/dns-json")
            if (conn.responseCode == 200) {
                val json = org.json.JSONObject(conn.inputStream.bufferedReader().readText())
                val answers = json.optJSONArray("Answer")
                if (answers != null && answers.length() > 0) {
                    for (i in 0 until answers.length()) {
                        val ans = answers.getJSONObject(i)
                        if (ans.getInt("type") == 1) {
                            return ans.getString("data")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Logs.w("DoH resolve failed: ${e.message}")
        }
        return null
    }

    private fun resolveUdpDns(domain: String, serverIp: String, port: Int): String? {
        try {
            val socket = java.net.DatagramSocket()
            socket.soTimeout = 3000
            val baos = java.io.ByteArrayOutputStream()
            val dos = java.io.DataOutputStream(baos)

            dos.writeShort(0x1234)
            dos.writeShort(0x0100)
            dos.writeShort(1)
            dos.writeShort(0)
            dos.writeShort(0)
            dos.writeShort(0)

            for (part in domain.split(".")) {
                dos.writeByte(part.length)
                dos.writeBytes(part)
            }
            dos.writeByte(0)
            dos.writeShort(1)
            dos.writeShort(1)

            val reqData = baos.toByteArray()
            val serverAddr = if (serverIp.isIpAddress()) {
                java.net.InetAddress.getByName(serverIp)
            } else {
                java.net.InetAddress.getByName(serverIp)
            }
            val reqPacket = java.net.DatagramPacket(reqData, reqData.size, serverAddr, port)

            socket.send(reqPacket)

            val resData = ByteArray(512)
            val resPacket = java.net.DatagramPacket(resData, resData.size)
            socket.receive(resPacket)
            socket.closeQuietly()

            val dis = java.io.DataInputStream(java.io.ByteArrayInputStream(resData))
            dis.readShort()
            val flags = dis.readShort().toInt()
            if ((flags and 0x000F) != 0) return null

            val qdcount = dis.readShort().toInt()
            val ancount = dis.readShort().toInt()
            dis.readShort()
            dis.readShort()

            for (i in 0 until qdcount) {
                while (true) {
                    val len = dis.readByte().toInt() and 0xFF
                    if (len == 0) break
                    if ((len and 0xC0) == 0xC0) {
                        dis.readByte()
                        break
                    } else {
                        dis.skipBytes(len)
                    }
                }
                dis.readShort()
                dis.readShort()
            }

            for (i in 0 until ancount) {
                val nameByte = dis.readByte().toInt() and 0xFF
                if ((nameByte and 0xC0) == 0xC0) {
                    dis.readByte()
                } else {
                    var len = nameByte
                    while (len > 0) {
                        dis.skipBytes(len)
                        len = dis.readByte().toInt() and 0xFF
                    }
                }

                val type = dis.readShort().toInt()
                dis.readShort()
                dis.readInt()
                val rdlength = dis.readShort().toInt()

                if (type == 1 && rdlength == 4) {
                    val ipBytes = ByteArray(4)
                    dis.readFully(ipBytes)
                    return java.net.InetAddress.getByAddress(ipBytes).hostAddress
                } else {
                    dis.skipBytes(rdlength)
                }
            }
        } catch (e: Exception) {
            Logs.w("UDP DNS resolve failed: ${e.message}")
        }
        return null
    }

}
