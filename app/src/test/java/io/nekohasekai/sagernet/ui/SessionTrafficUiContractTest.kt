package io.nekohasekai.sagernet.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTrafficUiContractTest {
    private fun projectFile(path: String): String {
        val candidates = listOf(File(path), File("app/$path"))
        return candidates.firstOrNull { it.isFile }?.readText()
            ?: error("Cannot find project file: $path from ${File(".").absolutePath}")
    }

    @Test
    fun profileRowsDoNotContainCumulativeTrafficViewOrBinding() {
        val layout = projectFile("src/main/res/layout/layout_profile.xml")
        val fragment = projectFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        val holder = fragment.substringAfter("inner class ConfigurationHolder")

        assertFalse(layout.contains("traffic_text"))
        assertFalse(holder.contains("trafficText"))
        assertFalse(holder.contains("bindTraffic"))
        assertFalse(holder.contains("R.string.traffic"))
    }

    @Test
    fun liveRatesUpdateTheDashboardWithoutFeedingNodeCards() {
        val fragment = projectFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        val update = fragment.substringAfter("fun updateDashboardSpeed(").substringBefore("private fun renderTraffic(")
        assertTrue(update.contains("renderTraffic(ui, txRate, rxRate, txTotal, rxTotal)"))
        assertFalse(update.contains("adapter."))
        assertFalse(fragment.contains("nodeRates"))
        assertTrue(fragment.contains("speedTestRows[profileId] ?: return null"))
    }

    @Test
    fun connectionPanelOwnsSingleLineSessionTotals() {
        val layout = projectFile("src/main/res/layout/layout_group_list.xml")
        val fragment = projectFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        val activity = projectFile("src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt")

        assertTrue(layout.contains("@+id/dashboard_session_traffic"))
        assertTrue(layout.contains("android:maxLines=\"1\""))
        assertFalse(layout.contains("@+id/dashboard_profile_name"))
        assertTrue(fragment.contains("targetProfileId: Long"))
        assertTrue(fragment.contains("txTotal: Long"))
        assertTrue(fragment.contains("rxTotal: Long"))
        assertTrue(projectFile("src/main/res/values-zh-rCN/a_home.xml").contains("本次累计"))
        assertTrue(layout.contains("@string/a_session"))
        assertTrue(layout.contains("@+id/dashboard_session_upload"))
        assertTrue(layout.contains("@+id/dashboard_session_download"))
        assertTrue(fragment.contains("dashboardSessionUpload.update(size(txTotal))"))
        assertTrue(fragment.contains("dashboardSessionDownload.update(size(rxTotal))"))
        assertTrue(activity.contains("stats.txTotal"))
        assertTrue(activity.contains("stats.rxTotal"))
    }
}
