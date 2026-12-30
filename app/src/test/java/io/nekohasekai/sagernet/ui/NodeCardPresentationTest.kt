package io.nekohasekai.sagernet.ui

import android.app.Application
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.databinding.LayoutProfileBinding
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class NodeCardPresentationTest {
    private fun inflate(): LayoutProfileBinding {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        return LayoutProfileBinding.inflate(LayoutInflater.from(context))
    }

    @Test fun singleColumnRecyclingResetsActionsAndOnlyTheCurrentExitShowsDiagnostics() {
        val ui = inflate()
        val card = NodeCard(ui, grid = false)
        card.bindTitle(null, "🇯🇵 Tokyo")
        card.bindActions(visible = true, editable = false, shareable = true, pending = true)
        card.bindDiagnostics(true, true, "green", "↑1 MB/s" to "↓2 MB/s")
        assertEquals("🇯🇵", ui.aNodeFlag.text.toString())
        assertEquals("Tokyo", ui.profileName.text.toString())
        assertFalse(ui.edit.isEnabled)
        assertFalse(ui.remove.isEnabled)
        assertTrue(ui.share.isVisible)
        assertFalse(ui.aNodeDelay.isEnabled)
        assertTrue(ui.aNodeProgress.isVisible)
        assertTrue(ui.profileLeaf.isVisible && ui.profileSpeedometer.isVisible)
        assertEquals("↓2 MB/s", ui.profileDownloadSpeed.text.toString())

        card.bindTitle(null, "Other")
        card.bindActions(visible = true, editable = true, shareable = false, pending = false)
        card.bindDiagnostics(false, false, null, null)
        assertFalse(ui.aNodeFlag.isVisible)
        assertTrue(ui.edit.isEnabled && ui.remove.isEnabled)
        assertFalse(ui.share.isVisible)
        assertFalse(ui.aNodeProgress.isVisible)
        assertTrue(ui.aNodeDelay.isEnabled && ui.aNodePulse.isVisible)
        assertFalse(ui.profileDiagnostics.isVisible)
        assertEquals("", ui.profileUploadSpeed.text.toString())
    }

    @Test fun gridKeepsLatencySeparateFromTheOverflowAndHidesAllActionsInSelectionMode() {
        val ui = inflate()
        val card = NodeCard(ui, grid = true)
        card.bindActions(visible = true, editable = false, shareable = true, pending = false)
        card.bindDiagnostics(true, true, "yellow", "↑1 MB/s" to "↓2 MB/s")
        assertTrue(ui.doubleColumnMenu.isVisible && ui.aNodeDelay.isVisible)
        assertFalse(ui.profileSpeedometer.isVisible || ui.profileLeaf.isVisible)
        assertFalse(ui.edit.isVisible || ui.share.isVisible || ui.remove.isVisible)
        assertEquals(LinearLayout.VERTICAL, ui.profileRates.orientation)
        assertTrue(ui.profileDiagnostics.isVisible)
        card.bindActions(visible = false, editable = false, shareable = false, pending = false)
        card.bindDiagnostics(false, false, null, null)
        assertFalse(ui.aNodeActions.isVisible || ui.profileDiagnostics.isVisible)
    }
}
