package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.widget.ServiceButton
import io.nekohasekai.sagernet.widget.ThumbOptics
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h896dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ServiceButtonGlassTest {
    @Test fun neitherPressureNorARejectedRequestMovesTheSwitchOnSoftwareCanvas() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        val on = context.getColour(R.color.a_power_on)
        val off = context.getColour(R.color.a_power_off)
        for (width in listOf(60, 64)) for (rtl in listOf(false, true)) {
            val button = ServiceButton(context)
            button.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            button.layout(0, 0, width, 48)
            val image = Bitmap.createBitmap(width, 48, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            val start = if (rtl) width - 12 else 12
            val end = width - start
            var requests = 0
            button.setOnClickListener { requests++ }
            button.changeState(State.Stopped)
            button.isPressed = true
            button.draw(canvas)
            assertNotEquals(Color.WHITE, image.getPixel(start, 24))
            assertEquals(off, image.getPixel(end, 24))
            assertTrue(button.performClick())
            assertFalse(button.isActivated)
            button.changeState(State.Connecting)
            assertFalse(button.isPressed)
            assertFalse(button.performClick())
            button.draw(canvas)
            assertEquals(off, image.getPixel(start, 24))
            button.changeState(State.Stopped)
            button.draw(canvas)
            assertEquals(Color.WHITE, image.getPixel(start, 24))
            val idle = checkNotNull(button.createAccessibilityNodeInfo())
            assertTrue(idle.isCheckable)
            assertFalse(idle.isChecked)
            assertEquals(android.widget.Switch::class.java.name, idle.className.toString())

            button.changeState(State.Connected)
            button.isPressed = true
            button.changeState(State.Connected)
            assertTrue(button.isPressed)
            button.dispatchWindowVisibilityChanged(View.GONE)
            button.dispatchWindowVisibilityChanged(View.VISIBLE)
            assertFalse(button.isPressed)
            assertTrue(checkNotNull(button.createAccessibilityNodeInfo()).isChecked)
            button.draw(canvas)
            assertEquals(on, image.getPixel(start, 24))
            assertEquals(Color.WHITE, image.getPixel(end, 24))
            button.changeState(State.Stopping)
            assertFalse(button.performClick())
            assertEquals(1, requests)
        }
    }

    @Test fun theSameBevelRefractsTheTrackLipOnlyWhenNearTheEndOfTheRail() {
        // Draw twice with one program. Compare the same point on the left side of each
        // thumb: same normal and light, but only the first ray reaches the track lip.
        val pixels = renderGlassPixels(64, 96) { canvas ->
            val optics = ThumbOptics(1f)
            val track = RectF(1f, 9.5f, 63f, 38.5f)
            val thumb = RectF(3f, 10.9f, 41f, 37.1f)
            val ink = Color.rgb(210, 210, 210)
            optics.draw(canvas, track, thumb, ink, 1f)
            canvas.translate(0f, 48f)
            thumb.offset(20f, 0f)
            optics.draw(canvas, track, thumb, ink, 1f)
        }
        fun green(x: Int, y: Int) = Color.green(pixels[y * 64 + x])
        fun split(x: Int, y: Int): Int {
            val color = pixels[y * 64 + x]
            return abs(Color.red(color) - Color.blue(color))
        }
        assertTrue(green(4, 24) + 5 < green(24, 72))
        assertTrue((4..5).any { x -> split(x, 24) >= 2 })
        assertTrue(green(22, 11) > green(22, 36) + 10)
        assertTrue(green(22, 24) > green(50, 24) && green(22, 24) < 255)
        assertEquals(green(22, 24), green(42, 72))
        assertEquals(0, split(22, 24))
    }
}
