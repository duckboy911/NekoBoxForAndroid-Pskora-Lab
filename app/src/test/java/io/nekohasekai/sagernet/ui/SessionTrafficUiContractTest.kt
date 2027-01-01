package io.nekohasekai.sagernet.ui

import java.io.File
import org.junit.Assert.assertEquals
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
    fun timerFormatsElapsedTimeWithoutWrappingAtADayOrAtOneHundredHours() {
        assertEquals("00:00:00", formatSessionDuration(-1L))
        assertEquals("00:00:00", formatSessionDuration(999L))
        assertEquals("00:00:01", formatSessionDuration(1_000L))
        assertEquals("01:26:38", formatSessionDuration(5_198_000L))
        assertEquals("24:00:00", formatSessionDuration(24L * 3_600_000L))
        assertEquals("99:59:59", formatSessionDuration(360_000_000L - 1))
        assertEquals("100:00:00", formatSessionDuration(360_000_000L))
        assertEquals("10000:00:00", formatSessionDuration(36_000_000_000L))
    }

    @Test
    fun sessionStartComesFromTheVpnProcessNotFromUiOrSpeedUpdates() {
        val root = "src/main/java/io/nekohasekai/sagernet"
        val service = projectFile("$root/bg/BaseService.kt")
        val clock = projectFile("$root/ui/DashboardSessionClock.kt")
        val aidl = projectFile("src/main/aidl/io/nekohasekai/sagernet/aidl/ISagerNetService.aidl")
        assertTrue(aidl.contains("long getConnectedAtElapsedRealtime();"))
        assertTrue(service.contains("state.connected != s.connected"))
        assertTrue(service.contains("if (s.connected) SystemClock.elapsedRealtime() else 0L"))
        assertTrue(clock.substringBefore("while (isActive)").contains("current.connectedAtElapsedRealtime"))
        val loop = clock.substringAfter("while (isActive)")
        assertTrue(loop.contains("SystemClock.elapsedRealtime() - started"))
        assertFalse(loop.contains("current.connectedAtElapsedRealtime"))
        assertFalse(clock.contains("System.currentTimeMillis"))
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
        val update = fragment.substringAfter("fun updateDashboardSpeed(").substringBefore("private fun bindHome(")
        assertTrue(update.contains("targetProfileId != dashboardProfile()"))
        assertTrue(update.contains("card.renderTraffic(txRate, rxRate, txTotal, rxTotal)"))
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
        val card = projectFile("src/main/java/io/nekohasekai/sagernet/ui/CenteredHeader.kt")
        assertTrue(card.contains("R.string.a_sent"))
        assertTrue(card.contains("R.string.a_received"))
        assertTrue(layout.contains("@+id/dashboard_session_upload"))
        assertTrue(layout.contains("@+id/dashboard_session_download"))
        assertTrue(card.contains("dashboardUpload.updateRate(txRate)"))
        assertTrue(card.contains("dashboardDownload.updateRate(rxRate)"))
        assertTrue(card.contains("dashboardSessionUpload.updateTotal(txTotal, R.string.a_sent)"))
        assertTrue(card.contains("dashboardSessionDownload.updateTotal(rxTotal, R.string.a_received)"))
        assertTrue(activity.contains("stats.txTotal"))
        assertTrue(activity.contains("stats.rxTotal"))
    }
}
