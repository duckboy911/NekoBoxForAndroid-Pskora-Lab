package io.nekohasekai.sagernet.ui

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.view.ContextThemeWrapper
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.widget.GlassNavigationBar
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowUiAutomation
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w400dp-h720dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class GlassNavigationBarTest {
    private lateinit var host: ActivityController<Activity>
    private lateinit var bar: GlassNavigationBar
    private val pages = mutableListOf<Int>()
    private val frame = Duration.ofMillis(16)
    private var downTime = 0L

    @Before fun attach() {
        host = Robolectric.buildActivity(Activity::class.java).setup()
        bar = GlassNavigationBar(ContextThemeWrapper(host.get(), R.style.Theme_SagerNet_Blue))
        bar.select(R.id.bottom_home)
        bar.onItemSelected = { id ->
            pages.add(id)
            bar.select(id)
        }
        host.get().setContentView(bar, ViewGroup.LayoutParams(320, 66))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(bar.isAttachedToWindow && bar.width > 0)
        ShadowChoreographer.setFrameDelay(frame)
        ShadowChoreographer.setPaused(true)
    }

    @After fun detach() {
        ShadowChoreographer.setPaused(false)
        host.pause().stop().destroy()
    }

    private fun frames(count: Int) = repeat(count) {
        ShadowSystemClock.advanceBy(frame)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun touch(action: Int, id: Int) {
        val item = bar.findViewById<View>(id)
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val event = MotionEvent.obtain(downTime, now, action, (item.left + item.right) / 2f, bar.height / 2f, 0)
        try {
            assertTrue(bar.dispatchTouchEvent(event))
        } finally {
            event.recycle()
        }
    }

    private fun tap(id: Int) {
        touch(MotionEvent.ACTION_DOWN, id)
        touch(MotionEvent.ACTION_UP, id)
    }

    @Test fun restoredScrollbarsAreOffBeforeTheFirstVisibleFrame() {
        assertEquals(4, bar.childCount)
        repeat(3) {
            bar.dispatchWindowVisibilityChanged(View.GONE)
            for (i in 0 until bar.childCount) {
                val tab = bar.getChildAt(i)
                assertEquals(View.OVER_SCROLL_NEVER, tab.overScrollMode)
                tab.isVerticalScrollBarEnabled = true
                tab.isHorizontalScrollBarEnabled = true
            }
            bar.dispatchWindowVisibilityChanged(View.VISIBLE)
            for (i in 0 until bar.childCount) {
                val tab = bar.getChildAt(i)
                assertFalse(tab.isVerticalScrollBarEnabled || tab.isHorizontalScrollBarEnabled)
            }
            assertTrue(bar.findViewById<View>(R.id.bottom_home).isSelected)
            assertTrue(pages.isEmpty())
        }
    }

    @Test fun releasingDoesNotRestartTheSlideOrLoadAPageDuringTravel() {
        touch(MotionEvent.ACTION_DOWN, R.id.bottom_route)
        frames(8)
        assertTrue(bar.findViewById<View>(R.id.bottom_route).isSelected)
        touch(MotionEvent.ACTION_UP, R.id.bottom_route)
        assertTrue(pages.isEmpty())
        // 208 ms from DOWN, but only 80 ms from UP: not enough for a restarted slide.
        frames(5)
        assertEquals(listOf(R.id.bottom_route), pages)
    }

    @Test fun rapidTapsCoalesceAndServiceRefreshDoesNotOverrideTheLastChoice() {
        tap(R.id.bottom_route)
        frames(2)
        tap(R.id.bottom_share)
        frames(2)
        tap(R.id.bottom_settings)
        bar.select(R.id.bottom_home)
        frames(20)
        tap(R.id.bottom_settings)
        frames(12)
        assertEquals(listOf(R.id.bottom_settings), pages)
        assertTrue(bar.findViewById<View>(R.id.bottom_settings).isSelected)
    }

    @Test fun dragPreviewsWithoutNavigatingUntilRelease() {
        touch(MotionEvent.ACTION_DOWN, R.id.bottom_home)
        touch(MotionEvent.ACTION_MOVE, R.id.bottom_settings)
        touch(MotionEvent.ACTION_CANCEL, R.id.bottom_settings)
        frames(20)
        assertTrue(pages.isEmpty())
        assertTrue(bar.findViewById<View>(R.id.bottom_home).isSelected)
        touch(MotionEvent.ACTION_DOWN, R.id.bottom_home)
        touch(MotionEvent.ACTION_MOVE, R.id.bottom_share)
        touch(MotionEvent.ACTION_UP, R.id.bottom_share)
        frames(20)
        assertEquals(listOf(R.id.bottom_share), pages)
    }

    @Test fun backAndDetachDiscardPendingClicks() {
        tap(R.id.bottom_route)
        assertTrue(bar.cancelPendingSelection())
        frames(20)
        assertTrue(pages.isEmpty())
        tap(R.id.bottom_settings)
        host.get().setContentView(View(host.get()))
        frames(20)
        assertTrue(pages.isEmpty())
    }

    @Test fun losingTheWindowDiscardsBothAnInFlightTapAndADrag() {
        for (drag in listOf(false, true)) {
            if (drag) {
                touch(MotionEvent.ACTION_DOWN, R.id.bottom_home)
                touch(MotionEvent.ACTION_MOVE, R.id.bottom_settings)
            } else tap(R.id.bottom_share)
            frames(2)
            bar.dispatchWindowVisibilityChanged(View.GONE)
            bar.dispatchWindowVisibilityChanged(View.VISIBLE)
            frames(18)
            assertTrue(pages.isEmpty())
            assertEquals(4, bar.childCount)
            assertTrue(bar.findViewById<View>(R.id.bottom_home).isSelected)
            assertFalse(bar.cancelPendingSelection())
        }
        tap(R.id.bottom_route)
        frames(18)
        assertEquals(listOf(R.id.bottom_route), pages)
    }

    @Test fun cancellingAnInterruptedTapDoesNotDispatchTheOldDestination() {
        tap(R.id.bottom_settings)
        frames(2)
        touch(MotionEvent.ACTION_DOWN, R.id.bottom_share)
        touch(MotionEvent.ACTION_MOVE, R.id.bottom_route)
        touch(MotionEvent.ACTION_CANCEL, R.id.bottom_route)
        frames(20)
        assertTrue(pages.isEmpty())
        assertTrue(bar.findViewById<View>(R.id.bottom_home).isSelected)
    }

    @Test fun disabledAnimationsDoNotDelayNavigation() {
        ShadowUiAutomation.setAnimationScaleCompat(0f)
        tap(R.id.bottom_route)
        assertEquals(listOf(R.id.bottom_route), pages)
    }
}
