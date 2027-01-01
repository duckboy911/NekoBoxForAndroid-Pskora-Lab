package io.nekohasekai.sagernet.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeActionVisualContractTest {
    private fun source(path: String): String = listOf(File(path), File("app/$path"))
        .first { it.isFile }.readText()

    @Test fun bothListsUseTheSharedAnchoredPopup() {
        val configuration = source("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        val preferred = source("src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt")
        assertTrue(configuration.contains("showUpwardActionMenu("))
        assertTrue(preferred.contains("showUpwardActionMenu("))
        assertFalse(configuration.substringAfter("private fun showDoubleColumnMenu").substringBefore("private fun showShareMenu").contains("PopupMenu("))
        assertFalse(preferred.substringAfter("private fun showDoubleColumnMenu").substringBefore("private fun sourceAction").contains("PopupMenu("))
    }

    @Test fun fixedProbeShowsProgressAndBothMenusRespectLocks() {
        val card = source("src/main/java/io/nekohasekai/sagernet/ui/NodeCard.kt")
        val preferred = source("src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt")
        val configuration = source("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        assertTrue(card.contains("aNodePulse.isVisible = !pending && !showReading"))
        assertTrue(card.contains("aNodeProgress.isVisible = visible && pending"))
        assertTrue(card.contains("doubleColumnMenu.isVisible = visible"))
        assertTrue(card.contains("aNodeDelay.isEnabled = diagnostics.latencyEnabled && !pending"))
        assertTrue(configuration.contains("val editable = !locked(id)"))
        assertTrue(preferred.contains("val editable = !memberLocked(node.id)"))
        for (list in listOf(preferred, configuration)) {
            assertTrue(list.contains("NodeCard(binding, grid)"))
            assertTrue(list.contains("R.drawable.ic_profile_edit_outline, editable)"))
            assertTrue(list.contains("R.drawable.ic_profile_delete_outline, editable)"))
        }
    }

    @Test fun latencyActionDoesNotRequireHistoricalPing() {
        val configuration = source("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt")
        val action = configuration.substringAfter("private fun testNodeLatency(profile: ProxyEntity,")
            .substringBefore("fun startSpeedTestForProfile")
        assertTrue(action.contains("runNodeLatency(profile, mode)"))
        assertFalse(action.contains("profile.ping >"))
        assertFalse(action.contains("profile.status == 1"))
        assertFalse(action.contains("profile.status = 0"))
        assertTrue(action.contains("val previousStatus = profile.status"))
        assertTrue(action.contains("profile.status = previousStatus"))
        assertTrue(action.contains("nodeLatencyTickets[profile.id] != ticket"))
        assertTrue(configuration.contains("configuration?.testNodeLatency(entity, nodeLatencyMode(longPress = false))"))
        assertTrue(configuration.contains("configuration?.testNodeLatency(entity, nodeLatencyMode(longPress = true))"))
        assertFalse(configuration.contains("lightningButton.playGreenPulse()"))
        assertTrue(action.contains("nodeLatencyTickets.putIfAbsent(profile.id, ticket)"))
        val preferred = source("src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt")
        assertTrue(preferred.contains("testSingleMember(it, nodeLatencyMode(longPress = false))"))
        assertTrue(preferred.contains("testSingleMember(it, nodeLatencyMode(longPress = true))"))
        assertFalse(preferred.contains("holder.lightning.playGreenPulse()"))
        assertTrue(preferred.contains("parent.hasLatencyTicket(profile.id)"))
    }
}