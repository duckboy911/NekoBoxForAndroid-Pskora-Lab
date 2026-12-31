package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Rect
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.isVisible
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.databinding.LayoutGroupListBinding
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w412dp-h900dp-mdpi")
class CatIslandCardTest {
    private fun inflate(): CatIslandCard {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        return CatIslandCard(LayoutGroupListBinding.inflate(LayoutInflater.from(context)))
    }

    @Test fun connectionAndIpButtonAreIndependentOfLatency() {
        val card = inflate()
        val ui = card.ui
        val context = ui.root.context
        val health = DashboardHealth()
        card.renderConnection(State.Stopped, health)
        assertFalse(ui.dashboardCat.isActivated || ui.dashboardCat.isClickable)
        assertTrue(ui.dashboardConnectionButton.isEnabled && ui.dashboardPurity.isEnabled)
        assertEquals(context.getString(R.string.a_connect), ui.dashboardConnectionButton.contentDescription)

        for (state in listOf(State.Connecting, State.Stopping)) {
            card.renderConnection(state, health)
            assertTrue(ui.dashboardBusy.isVisible)
            assertFalse(ui.dashboardConnectionIcon.isVisible || ui.dashboardConnectionButton.isEnabled)
            assertFalse(ui.dashboardPurity.isEnabled || ui.dashboardTestCard.isEnabled)
        }
        health.serviceChanged(7, true)
        val ticket = health.beginTest(7)!!
        card.renderConnection(State.Connected, health)
        assertTrue(ui.dashboardCat.isActivated && ui.dashboardPurityFace.isActivated)
        assertEquals(context.getString(R.string.a_disconnect), ui.dashboardConnectionButton.contentDescription)
        assertTrue(ui.dashboardTesting.isVisible && ui.dashboardPurity.isEnabled)
        assertFalse(ui.dashboardTestCard.isEnabled || ui.dashboardSessionTraffic.isEnabled)
        card.showIpProgress(true)
        assertTrue(ui.dashboardPurityBusy.isVisible)
        assertEquals(context.getString(R.string.a_testing), ui.dashboardPurityLabel.text.toString())

        health.complete(ticket, DashboardConnectionTestResult.Success(36))
        card.renderConnection(State.Connected, health)
        assertTrue(ui.dashboardTestCard.isEnabled && ui.dashboardSessionTraffic.isEnabled)
        assertFalse(ui.dashboardPurity.isEnabled || ui.dashboardPurityIcon.isVisible)
        assertEquals(context.getString(R.string.a_node_latency_ms, 36), ui.dashboardLatency.text.toString())
        card.showIpProgress(false)
        assertTrue(ui.dashboardPurity.isEnabled && ui.dashboardPurityIcon.isVisible)
        assertEquals(context.getString(R.string.a_check_ip), ui.dashboardPurityLabel.text.toString())

        health.complete(health.beginTest(7)!!, DashboardConnectionTestResult.Timeout)
        card.renderConnection(State.Connected, health)
        assertEquals(context.getString(R.string.connection_test_timeout_error), ui.dashboardLatency.text.toString())
        assertEquals(context.getString(R.string.a_online), ui.dashboardConnectionState.text.toString())
        assertTrue(ui.dashboardConnectionButton.isEnabled && ui.dashboardTestCard.isEnabled)
    }

    private fun measureCard(width: Int): LayoutGroupListBinding {
        val card = inflate()
        val ui = card.ui
        val health = DashboardHealth().apply { serviceChanged(1, true) }
        health.complete(health.beginTest(1)!!, DashboardConnectionTestResult.Success(12345))
        card.renderConnection(State.Connected, health)
        ui.dashboardSessionTime.text = "10000:59:59"
        ui.dashboardTestProfileName.text = "A very long preferred profile name → member"
        card.renderTraffic(61_000, 3_140_000, 34_100_000, 646_700_000)
        val panel = ui.dashboardConnectionCard
        panel.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        panel.layout(0, 0, width, panel.measuredHeight)
        fun bounds(view: View) = Rect(0, 0, view.width, view.height).also {
            panel.offsetDescendantRectToMyCoords(view, it)
        }
        val actions = listOf(ui.dashboardConnectionButton, ui.dashboardTestCard,
            ui.dashboardSessionTraffic, ui.dashboardPurity).map(::bounds)
        for ((index, rect) in actions.withIndex()) {
            assertTrue("Small control: $rect", rect.width() >= 44 && rect.height() >= 44)
            assertTrue(Rect(0, 0, panel.width, panel.height).contains(rect))
            for (other in actions.drop(index + 1)) assertFalse(Rect.intersects(rect, other))
        }
        assertFalse(Rect.intersects(bounds(ui.dashboardCat), bounds(ui.dashboardStatus)))
        return ui
    }

    @Test fun phonePairsEachLiveRateWithItsOwnTotal() {
        val ui = measureCard(380)
        val context = ui.root.context
        fun size(bytes: Long) = Formatter.formatFileSize(context, bytes)
        assertEquals(context.getString(R.string.a_rate, size(61_000)), ui.dashboardUpload.text.toString())
        assertEquals(context.getString(R.string.a_rate, size(3_140_000)), ui.dashboardDownload.text.toString())
        assertEquals(context.getString(R.string.a_total, size(34_100_000)), ui.dashboardSessionUpload.text.toString())
        assertEquals(context.getString(R.string.a_total, size(646_700_000)), ui.dashboardSessionDownload.text.toString())
        assertTrue(ui.dashboardSessionTraffic.bottom <= ui.dashboardPurity.top)
    }

    @Config(qualifiers = "w280dp-h610dp-mdpi")
    @Test fun narrowPhoneKeepsTheIpButtonBelowBothRates() {
        val ui = measureCard(258)
        assertTrue(ui.dashboardSessionTraffic.bottom <= ui.dashboardPurity.top)
    }

    @Config(qualifiers = "w740dp-h380dp-land-mdpi")
    @Test fun compactLandscapePutsIpUnderTheProfileBesideBothRates() {
        val ui = measureCard(708)
        assertTrue(ui.dashboardTestCard.bottom <= ui.dashboardPurity.top)
        assertTrue(ui.dashboardPurity.right <= ui.dashboardSessionTraffic.left)
    }

    @Config(qualifiers = "w920dp-h420dp-land-night-mdpi")
    @Test fun wideNightModeSeparatesTimeAndOrbitAndMovesIpToTheEnd() {
        val ui = measureCard(888)
        assertTrue(ui.dashboardSwitchArea.right <= ui.dashboardStatus.left)
        assertTrue(ui.dashboardSessionTraffic.right <= ui.dashboardPurity.left)
    }
}
