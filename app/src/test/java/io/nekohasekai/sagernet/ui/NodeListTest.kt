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
    fun updatingOneNodeDoesNotChangeItsNeighboursOrNonTestFields() {
        val target = ProxyEntity(id = 4, groupId = 2, userOrder = 13, tx = 100, rx = 9, status = 3, error = "old")
        val neighbour = ProxyEntity(id = 5, groupId = 2, status = 1, ping = 27)
        val profiles = listOf(neighbour, target).associateBy { it.id }

        NodeChange(2, 4, NodeMeasurement(1, 48)).applyTo(profiles)

        assertEquals(ProxyEntity(id = 4, groupId = 2, userOrder = 13, tx = 100, rx = 9, status = 1, ping = 48), target)
        assertEquals(27, neighbour.ping)
    }

    @Test
    fun clearOnlyTouchesProfilesInTheRequestedGroupEvenInGlobalSearch() {
        val otherGroup = ProxyEntity(id = 3, groupId = 3, status = 1, ping = 31)
        val group = ProxyEntity(id = 4, groupId = 2, status = 1, ping = 19)
        val profiles = listOf(otherGroup, group).associateBy { it.id }

        NodeChange(2, 3, NodeMeasurement(3, error = "late")).applyTo(profiles)
        NodeChange(2, 5, NodeMeasurement(1, 1)).applyTo(profiles)
        NodeChange(2, measurement = NodeMeasurement(0)).applyTo(profiles)

        assertEquals(ProxyEntity(id = 3, groupId = 3, status = 1, ping = 31), otherGroup)
        assertEquals(ProxyEntity(id = 4, groupId = 2), group)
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
