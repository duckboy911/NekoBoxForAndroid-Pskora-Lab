package io.nekohasekai.sagernet.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.databinding.LayoutProfileBinding
import io.nekohasekai.sagernet.ktx.getColour
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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

    @Config(qualifiers = "w412dp-h896dp-mdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun groupedHighlightMovesAcrossRowsAndOnlyRoundsTheOuterCorners() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        val selected = context.getColour(R.color.a_node_selected)
        val normal = context.getColour(R.color.a_card)
        class Row(ui: LayoutProfileBinding) : RecyclerView.ViewHolder(ui.root) {
            val card = NodeCard(ui, false)
        }
        val list = RecyclerView(context)
        list.layoutManager = LinearLayoutManager(context)
        list.addItemDecoration(CardGroups(context, ListKind.NODES))
        list.adapter = object : RecyclerView.Adapter<Row>() {
            override fun getItemCount() = 3
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                Row(LayoutProfileBinding.inflate(LayoutInflater.from(parent.context), parent, false))
            override fun onBindViewHolder(holder: Row, position: Int) {
                holder.card.bindTitle(null, "Node $position")
                holder.card.bindSelection(false, false)
            }
        }
        list.measure(MeasureSpec.makeMeasureSpec(376, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(500, MeasureSpec.EXACTLY))
        list.layout(0, 0, 376, 500)
        val image = Bitmap.createBitmap(376, 500, Bitmap.Config.ARGB_8888)
        val rows = (0..2).map { list.findViewHolderForAdapterPosition(it) as Row }
        for (active in rows.indices) {
            rows.forEachIndexed { index, row -> row.card.bindSelection(index == active, false) }
            image.eraseColor(Color.TRANSPARENT)
            list.onDraw(Canvas(image)) // Just the group decoration, before text/icons.
            rows.forEachIndexed { index, row ->
                val color = if (index == active) selected else normal
                val view = row.itemView
                assertEquals(color, image.getPixel(1, view.top + view.height / 2))
                assertEquals(color, image.getPixel(view.right - 2, view.top + view.height / 2))
                assertEquals(if (index == 0) Color.TRANSPARENT else color, image.getPixel(1, view.top + 1))
                assertEquals(if (index == 2) Color.TRANSPARENT else color, image.getPixel(1, view.bottom - 2))
            }
        }
    }

    @Test fun selectionAndRecyclingRestoreTextIconsAndErrorColors() = verifySelection()

    @Config(qualifiers = "night")
    @Test fun selectedRowsRemainReadableAtNight() = verifySelection()

    private fun verifySelection() {
        for (grid in listOf(false, true)) {
            val ui = inflate()
            val card = NodeCard(ui, grid)
            val context = ui.root.context
            val selected = context.getColour(R.color.a_node_selected)
            val normal = context.getColour(R.color.a_card)
            val muted = context.getColour(R.color.a_muted)
            val contrast = ColorUtils.calculateContrast(selected, normal)
            assertTrue(contrast >= 3.0)
            card.bindTitle(null, "🇭🇰 Example")
            card.bindReading("43 ms", 1, null, null)
            card.bindActions(true, false, active, "↑1 MB/s" to "↓2 MB/s")
            for (outlined in listOf(false, true)) {
                val grouped = !grid && !outlined
                card.bindSelection(true, outlined)
                assertTrue(ui.root.isSelected)
                assertEquals(if (grouped) Color.TRANSPARENT else selected, ui.root.cardBackgroundColor.defaultColor)
                assertEquals(Color.WHITE, ui.profileName.currentTextColor)
                assertEquals(Color.WHITE, ui.aNodeReading.currentTextColor)
                for (label in listOf(ui.profileType, ui.profileSourceGroup, ui.profileAddress,
                    ui.profileUploadSpeed, ui.profileDownloadSpeed)) {
                    assertTrue(ColorUtils.calculateContrast(label.currentTextColor, selected) >= 4.5)
                }
                for (button in listOf(ui.doubleColumnMenu, ui.aNodePulse, ui.profileSpeedometer)) {
                    assertEquals(Color.WHITE, ImageViewCompat.getImageTintList(button)!!.defaultColor)
                }
                assertEquals(Color.WHITE, ui.aNodeProgress.indeterminateTintList!!.defaultColor)
                card.bindReading("43 ms", 1, null, DashboardConnectionTestResult.Failure("Offline"))
                assertTrue(ColorUtils.calculateContrast(ui.profileStatus.currentTextColor, selected) >= 4.5)
                assertTrue(ui.profileStatus.isClickable)
                card.bindSelection(false, outlined)
                assertFalse(ui.root.isSelected)
                assertEquals(if (grouped) Color.TRANSPARENT else normal, ui.root.cardBackgroundColor.defaultColor)
                assertEquals(context.getColour(R.color.a_ink), ui.profileName.currentTextColor)
                assertEquals(context.getColour(R.color.a_bad), ui.profileStatus.currentTextColor)
                assertEquals(muted, ui.profileSourceGroup.currentTextColor)
                assertEquals(muted, ImageViewCompat.getImageTintList(ui.doubleColumnMenu)!!.defaultColor)
                card.bindReading("43 ms", 1, null, null)
                assertEquals(muted, ui.aNodeReading.currentTextColor)
            }
        }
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
