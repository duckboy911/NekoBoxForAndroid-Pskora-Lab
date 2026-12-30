package io.nekohasekai.sagernet.ui

import android.app.Application
import android.view.LayoutInflater
import android.view.View.MeasureSpec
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
    private val active = NodeDiagnosticActions(latencyEnabled = true, speedVisible = true)
    private val inactive = active.copy(speedVisible = false)

    private fun inflate(): LayoutProfileBinding {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        return LayoutProfileBinding.inflate(LayoutInflater.from(context))
    }

    @Config(qualifiers = "w411dp")
    @Test fun singleColumnRecyclingResetsActionsAndOnlyTheCurrentExitShowsDiagnostics() {
        val ui = inflate()
        val card = NodeCard(ui, grid = false)
        card.bindTitle(null, "🇯🇵 ｜ Tokyo")
        card.bindActions(visible = true, editable = false, shareable = true, pending = true,
            diagnostics = active, rates = "↑1 MB/s" to "↓2 MB/s")
        assertEquals("🇯🇵 Tokyo", ui.profileName.text.toString())
        assertFalse(ui.edit.isEnabled)
        assertFalse(ui.remove.isEnabled)
        assertTrue(ui.share.isVisible)
        assertFalse(ui.aNodeDelay.isEnabled)
        assertTrue(ui.aNodeProgress.isVisible)
        assertTrue(ui.profileSpeedometer.isVisible && ui.profileSpeedometer.isEnabled)
        assertEquals("↓2 MB/s", ui.profileDownloadSpeed.text.toString())

        card.bindTitle(null, "Other")
        card.bindActions(visible = true, editable = true, shareable = false, pending = false,
            diagnostics = inactive)
        assertEquals("Other", ui.profileName.text.toString())
        assertTrue(ui.edit.isEnabled && ui.remove.isEnabled)
        assertFalse(ui.share.isVisible)
        assertFalse(ui.aNodeProgress.isVisible)
        assertTrue(ui.aNodeDelay.isEnabled && ui.aNodePulse.isVisible)
        assertFalse(ui.profileSpeedometer.isVisible || ui.profileDiagnostics.isVisible)
        assertEquals("", ui.profileUploadSpeed.text.toString())
    }

    @Test fun gridOffersBothTestsDirectlyAndHidesAllActionsInSelectionMode() {
        val ui = inflate()
        val card = NodeCard(ui, grid = true)
        val rates = "↑1 MB/s" to "↓2 MB/s"
        card.bindActions(visible = true, editable = false, shareable = true, pending = false,
            diagnostics = active, rates = rates)
        assertTrue(ui.doubleColumnMenu.isVisible && ui.aNodeDelay.isVisible)
        assertTrue(ui.profileSpeedometer.isVisible)
        assertFalse(ui.edit.isVisible || ui.share.isVisible || ui.remove.isVisible)
        assertEquals(LinearLayout.VERTICAL, ui.profileDiagnostics.orientation)
        assertTrue(ui.profileDiagnostics.isVisible)
        card.bindActions(visible = false, editable = false, shareable = false, pending = false,
            diagnostics = active, rates = rates)
        assertFalse(ui.aNodeActions.isVisible || ui.profileDiagnostics.isVisible)
        assertFalse(ui.aNodeDelay.isVisible || ui.profileSpeedometer.isVisible)
    }

    @Config(qualifiers = "w320dp-mdpi")
    @Test fun connectingKeepsLatencyInPlaceOnCompactCardsAndLeavesNoEmptyFooter() {
        for (grid in listOf(false, true)) {
            val ui = inflate()
            val card = NodeCard(ui, grid)
            card.bindTitle(null, "🇯🇵 Tokyo")
            // 12dp list insets on both sides, 4dp margins on each card.
            val width = (320 - 24) / (if (grid) 2 else 1) - 8
            fun bindAndMeasure(actions: NodeDiagnosticActions): Int {
                card.bindActions(visible = true, editable = false, shareable = true, pending = false,
                    diagnostics = actions)
                ui.root.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                ui.root.layout(0, 0, width, ui.root.measuredHeight)
                return ui.aNodeActions.left + ui.aNodeDelay.left
            }
            val latencyLeft = bindAndMeasure(inactive)
            assertEquals("🇯🇵 Tokyo", ui.profileName.text.toString())
            assertEquals(latencyLeft, bindAndMeasure(active))
            assertTrue(ui.aNodeActions.left >= 0)
            assertEquals(44, ui.profileSpeedometer.width)
            assertEquals(ui.profileSpeedometer.right, ui.aNodeDelay.left)
            assertTrue(ui.profileSpeedometer.isVisible)
            assertFalse(ui.profileUploadSpeed.isVisible || ui.profileDownloadSpeed.isVisible)
            assertFalse(ui.profileDiagnostics.isVisible)
            assertEquals("🇯🇵 Tokyo", ui.profileName.text.toString())
            bindAndMeasure(inactive)
            assertEquals("🇯🇵 Tokyo", ui.profileName.text.toString())
        }
    }

    @Test fun speedControlHandlesBothGesturesIndependentlyOfLatency() {
        val ui = inflate()
        val card = NodeCard(ui, grid = true)
        val streams = mutableListOf<Int>()
        card.setOnSpeedTest { streams.add(it) }
        card.bindActions(visible = true, editable = false, shareable = true, pending = false,
            diagnostics = active)
        assertTrue(ui.profileSpeedometer.performClick())
        assertTrue(ui.profileSpeedometer.performLongClick())
        assertEquals(listOf(8, 1), streams)
    }
}
