package io.nekohasekai.sagernet.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.databinding.LayoutProfileBinding
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class NodeCardPresentationTest {
    private val active = NodeDiagnosticActions(latencyEnabled = true, speedVisible = true)
    private val inactive = active.copy(speedVisible = false)

    private fun inflate(base: Context = RuntimeEnvironment.getApplication()): LayoutProfileBinding {
        val context = ContextThemeWrapper(base, R.style.Theme_SagerNet_Blue)
        return LayoutProfileBinding.inflate(LayoutInflater.from(context))
    }

    @Config(qualifiers = "w411dp")
    @Test fun singleColumnRecyclingResetsActionsAndOnlyTheCurrentExitShowsDiagnostics() {
        val ui = inflate()
        val card = NodeCard(ui, grid = false)
        card.bindTitle(null, "🇯🇵 ｜ Tokyo")
        card.bindActions(visible = true, pending = true,
            diagnostics = active, rates = "↑1 MB/s" to "↓2 MB/s")
        assertEquals("Tokyo", ui.profileName.text.toString())
        assertEquals("🇯🇵", ui.aNodeFlag.flag)
        assertTrue(ui.doubleColumnMenu.isVisible)
        assertFalse(ui.edit.isVisible || ui.remove.isVisible || ui.share.isVisible)
        assertFalse(ui.aNodeDelay.isEnabled)
        assertTrue(ui.aNodeProgress.isVisible)
        assertTrue(ui.profileSpeedometer.isVisible && ui.profileSpeedometer.isEnabled)
        assertEquals("↓2 MB/s", ui.profileDownloadSpeed.text.toString())

        card.bindTitle(null, "Other")
        card.bindActions(visible = true, pending = false,
            diagnostics = inactive)
        assertEquals("Other", ui.profileName.text.toString())
        assertFalse(ui.aNodeFlag.isVisible)
        assertTrue(ui.doubleColumnMenu.isVisible)
        assertFalse(ui.aNodeProgress.isVisible)
        assertTrue(ui.aNodeDelay.isEnabled && ui.aNodePulse.isVisible)
        assertFalse(ui.profileSpeedometer.isVisible || ui.profileDiagnostics.isVisible)
        assertEquals("", ui.profileUploadSpeed.text.toString())
    }

    @Test fun gridOffersBothTestsDirectlyAndHidesAllActionsInSelectionMode() {
        val ui = inflate()
        val card = NodeCard(ui, grid = true)
        val rates = "↑1 MB/s" to "↓2 MB/s"
        card.bindActions(visible = true, pending = false,
            diagnostics = active, rates = rates)
        assertTrue(ui.doubleColumnMenu.isVisible && ui.aNodeDelay.isVisible)
        assertTrue(ui.profileSpeedometer.isVisible)
        assertFalse(ui.edit.isVisible || ui.share.isVisible || ui.remove.isVisible)
        assertEquals(LinearLayout.VERTICAL, ui.profileDiagnostics.orientation)
        assertTrue(ui.profileDiagnostics.isVisible)
        card.bindActions(visible = false, pending = false,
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
            val width = if (grid) (320 - 36) / 2 - 8 else 320 - 36
            fun bindAndMeasure(actions: NodeDiagnosticActions): Int {
                card.bindActions(visible = true, pending = false,
                    diagnostics = actions)
                ui.root.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                ui.root.layout(0, 0, width, ui.root.measuredHeight)
                return ui.aNodeActions.left + ui.aNodeDelay.left
            }
            val latencyLeft = bindAndMeasure(inactive)
            assertEquals("Tokyo", ui.profileName.text.toString())
            assertEquals(latencyLeft, bindAndMeasure(active))
            assertTrue(ui.aNodeActions.left >= 0)
            assertTrue(ui.profileSpeedometer.width >= 38)
            assertEquals(48, ui.aNodeDelay.height)
            assertEquals(ui.profileSpeedometer.right, ui.aNodeDelay.left)
            assertTrue(ui.profileSpeedometer.isVisible)
            assertFalse(ui.profileUploadSpeed.isVisible || ui.profileDownloadSpeed.isVisible)
            assertFalse(ui.profileDiagnostics.isVisible)
            assertEquals("Tokyo", ui.profileName.text.toString())
            bindAndMeasure(inactive)
            assertEquals("Tokyo", ui.profileName.text.toString())
        }
    }

    @Test fun speedControlHandlesBothGesturesIndependentlyOfLatency() {
        val ui = inflate()
        val card = NodeCard(ui, grid = true)
        val streams = mutableListOf<Int>()
        card.setOnSpeedTest { streams.add(it) }
        card.bindActions(visible = true, pending = false,
            diagnostics = active)
        assertTrue(ui.profileSpeedometer.performClick())
        assertTrue(ui.profileSpeedometer.performLongClick())
        assertEquals(listOf(8, 1), streams)
    }

    @Config(qualifiers = "w412dp-h896dp-mdpi")
    @LooperMode(LooperMode.Mode.PAUSED)
    @Test fun busyProbeConsumesRepeatedEdgeTapsWithoutSelectingTheRow() {
        // ACTION_UP posts performClick to the window handler. A detached view queues it
        // until attachment, so idling the main looper alone cannot exercise the listener.
        val host = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val ui = inflate(host.get())
            host.get().setContentView(ui.root, ViewGroup.LayoutParams(376, ViewGroup.LayoutParams.WRAP_CONTENT))
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(ui.aNodeDelay.isAttachedToWindow)
            verifyProbeTaps(ui)
        } finally {
            host.pause().stop().destroy()
        }
    }

    private fun verifyProbeTaps(ui: LayoutProfileBinding) {
        val card = NodeCard(ui, false)
        card.bindTitle(null, "Tokyo")
        card.bindReading("1288 ms", 1, null, null)
        var rowClicks = 0
        var tests = 0
        ui.root.setOnClickListener { rowClicks++ }
        ui.aNodeDelay.setOnClickListener { tests++ }
        fun layout(busy: Boolean): IntArray {
            card.bindActions(visible = true, pending = busy, diagnostics = inactive)
            ui.root.measure(MeasureSpec.makeMeasureSpec(376, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            ui.root.layout(0, 0, 376, ui.root.measuredHeight)
            val box = android.graphics.Rect()
            ui.aNodeDelay.getDrawingRect(box)
            ui.root.offsetDescendantRectToMyCoords(ui.aNodeDelay, box)
            return intArrayOf(box.left, box.top, box.right, box.bottom)
        }
        fun tap(x: Int, y: Int) {
            val time = SystemClock.uptimeMillis()
            for (phase in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(time, time, phase, x.toFloat(), y.toFloat(), 0)
                try { assertTrue(ui.root.dispatchTouchEvent(event)) } finally { event.recycle() }
            }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val box = layout(false)
        assertEquals("1288 ms", ui.aNodeReading.text.toString())
        assertFalse(ui.profileStatus.isVisible || ui.aNodePulse.isVisible)
        assertEquals(74, box[2] - box[0])
        assertEquals(48, box[3] - box[1])
        tap((box[0] + box[2]) / 2, (box[1] + box[3]) / 2)
        assertEquals("First tap must start one test", 1, tests)
        assertEquals("First tap must not select the row", 0, rowClicks)
        assertArrayEquals(box, layout(true))
        repeat(20) { i ->
            tap(if (i % 2 == 0) box[0] + 3 else box[2] - 3,
                if (i % 4 < 2) box[1] + 4 else box[3] - 4)
        }
        assertEquals(1, tests)
        assertEquals(0, rowClicks)
        assertTrue(ui.aNodeProgress.isVisible)
        assertFalse(ui.aNodeDelay.isEnabled || ui.aNodeReading.isVisible)
        card.bindReading("1288 ms", 1, null, DashboardConnectionTestResult.Failure("Network error"))
        assertArrayEquals(box, layout(false))
        assertTrue(ui.profileStatus.isVisible && ui.aNodePulse.isVisible)
        assertTrue(ui.aNodeDelay.isEnabled)
        assertTrue(ui.profileStatus.isClickable)
        card.bindReading("1288 ms", 1, null, DashboardConnectionTestResult.Timeout)
        assertArrayEquals(box, layout(false))
        assertTrue(ui.aNodeReading.isVisible)
        assertFalse(ui.profileStatus.isClickable)
        tap((box[0] + box[2]) / 2, (box[1] + box[3]) / 2)
        assertEquals("Retry must reach the same button", 2, tests)
        assertEquals(0, rowClicks)
        card.bindReading("36 ms", 1, null, null)
        card.bindActions(visible = false, pending = false, diagnostics = inactive)
        assertTrue(ui.profileStatus.isVisible)
        assertFalse(ui.aNodeActions.isVisible)
    }
}
