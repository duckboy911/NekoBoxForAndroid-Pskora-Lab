package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.GroupOrder
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.database.ProxyEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeListTest {
    @Test
    fun preferredSearchOnlyReplacesItsOwnPageAndRestoresTheOriginalId() {
        assertEquals(12L, groupPageId(12L, null))
        assertEquals(12L, groupPageId(12L, 1L))
        assertTrue(groupPageId(1L, 1L) < -1L)
        assertEquals(1L, groupPageId(1L, null))
    }

    @Test
    fun delayOrderKeepsTiesStableAndFailuresBehindSuccessfulTests() {
        val profiles = listOf(
            ProxyEntity(id = 1, userOrder = 1, status = 3),
            ProxyEntity(id = 2, userOrder = 2, status = 1, ping = 42),
            ProxyEntity(id = 3, userOrder = 3, status = 1, ping = 7),
            ProxyEntity(id = 4, userOrder = 4, status = 1, ping = 42),
            ProxyEntity(id = 5, userOrder = 5),
        )
        assertEquals(listOf(3L, 2L, 4L, 1L, 5L), profiles.reversed().sortedWith(nodeDelayOrder).map { it.id })
    }

    @Test
    fun profileActionsLockDuringStartUseAndStopButNotOnOtherNodes() {
        for (state in listOf(State.Connecting, State.Connected, State.Stopping)) {
            assertTrue(nodeActionsLocked(state, selected = true, current = false))
            assertTrue(nodeActionsLocked(state, selected = false, current = true))
            assertFalse(nodeActionsLocked(state, selected = false, current = false))
        }
        assertFalse(nodeActionsLocked(State.Stopped, selected = true, current = true))
    }

    @Test
    fun dragIsOnlyAvailableInUnfilteredOriginalOrder() {
        assertTrue(nodeDragAllowed(GroupOrder.ORIGIN, State.Connected, selector = false, searching = false))
        assertFalse(nodeDragAllowed(GroupOrder.ORIGIN, State.Stopped, selector = true, searching = false))
        assertFalse(nodeDragAllowed(GroupOrder.ORIGIN, State.Stopped, selector = false, searching = true))
        assertFalse(nodeDragAllowed(GroupOrder.ORIGIN, State.Stopping, selector = false, searching = false))
        assertFalse(nodeDragAllowed(GroupOrder.BY_NAME, State.Stopped, selector = false, searching = false))
        assertFalse(nodeDragAllowed(GroupOrder.BY_DELAY, State.Stopped, selector = false, searching = false))
    }

    @Test
    fun onlyAnExistingRegionalIndicatorPairCanBeSeparatedFromTheTitle() {
        val pair = "\uD83C\uDDEF\uD83C\uDDF5"
        assertEquals(4, nodeFlagLength("$pair Tokyo"))
        assertEquals(0, nodeFlagLength(pair))
        assertEquals(0, nodeFlagLength("\uD83C\uDDEF Tokyo"))
        assertEquals(0, nodeFlagLength("Tokyo"))
    }
}
