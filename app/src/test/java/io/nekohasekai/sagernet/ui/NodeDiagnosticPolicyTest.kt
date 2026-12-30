package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.bg.BaseService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeDiagnosticPolicyTest {
    @Test fun latencyWorksInEveryServiceState() {
        assertTrue(nodeDiagnosticActions(BaseService.State.Stopped, 7, 7, 0).latencyEnabled)
        assertTrue(nodeDiagnosticActions(BaseService.State.Idle, 7, 7, 0).latencyEnabled)
        assertTrue(nodeDiagnosticActions(BaseService.State.Connecting, 7, 7, 0).latencyEnabled)
        assertTrue(nodeDiagnosticActions(BaseService.State.Connected, 7, 7, 7).latencyEnabled)
        assertTrue(nodeDiagnosticActions(BaseService.State.Stopping, 7, 7, 0).latencyEnabled)
    }

    @Test fun speedRequiresTheConnectedRuntimeNode() {
        val active = nodeDiagnosticActions(BaseService.State.Connected, 7, 7, 7)
        assertTrue(active.speedVisible)
        val inactive = nodeDiagnosticActions(BaseService.State.Connected, 8, 7, 7)
        assertFalse(inactive.speedVisible)
        assertFalse(nodeDiagnosticActions(BaseService.State.Connected, 0, 7, 0).speedVisible)
        for (state in listOf(BaseService.State.Stopped, BaseService.State.Idle,
            BaseService.State.Connecting, BaseService.State.Stopping)) {
            assertFalse(nodeDiagnosticActions(state, 7, 7, 7).speedVisible)
        }
    }

    @Test fun currentRuntimeNodeRemainsActiveWhenSelectionSnapshotLags() {
        val active = nodeDiagnosticActions(BaseService.State.Connected, 7, 8, 7)
        assertTrue(active.speedVisible)
    }

    @Test fun preferredRuntimeLeafCanOwnConnectedActions() {
        val active = nodeDiagnosticActions(
            BaseService.State.Connected,
            rowProfileId = 9,
            selectedProfileId = 9,
            currentProfileId = 100,
            activePreferredLeafId = 9,
        )
        assertTrue(active.speedVisible)
    }
}
