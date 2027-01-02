package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService.State
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.widget.DockBackdrop
import io.nekohasekai.sagernet.widget.GlassMotion
import io.nekohasekai.sagernet.widget.NavigationLens
import io.nekohasekai.sagernet.widget.ServiceButton
import io.nekohasekai.sagernet.widget.placeLens
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w412dp-h896dp-mdpi")
class GlassMaterialTest {
    private val context get() = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)

    @Test fun springCanFlexButNeverOvershootsTheDestination() {
        val steps = (0..100).map { it / 100f }
        val travel = steps.map { GlassMotion.settle.getInterpolation(it) }
        assertEquals(0f, travel.first(), .0001f)
        assertEquals(1f, travel.last(), .0001f)
        assertTrue(travel.zipWithNext().all { (a, b) -> a <= b })
        val feedback = steps.map { GlassMotion.rebound.getInterpolation(it) }
        assertTrue(feedback.max() in 1.01f..1.08f)
        assertEquals(1f, feedback.last(), .0001f)
    }

    @Test fun lensFitsCompactAndWideDocksEvenDuringFastReversals() {
        val box = RectF()
        for (width in listOf(196, 280, 353, 390, 580)) for (height in listOf(54, 65)) {
            val cell = (width - 12) / 4
            for (position in listOf(6f + cell / 2f, width / 2f, width - 6f - cell / 2f)) {
                for (speed in listOf(-.1f, 0f, .5f, 1f)) {
                    box.placeLens(width, height, cell, 1f, position, 1f, speed)
                    assertFalse(box.isEmpty)
                    assertTrue(box.left >= 1.99f && box.right <= width - 1.99f)
                    assertTrue(box.top >= 2f && box.bottom <= height - 2f)
                    assertTrue(box.width() <= cell * 1.06f + .01f)
                    assertEquals(position, box.centerX(), .001f)
                }
            }
        }
        box.placeLens(320, 65, 77, 1f, Float.NaN, 0f, 0f)
        assertTrue(box.isEmpty)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun lensOnlyRecolorsCoveredInkAndNeverSamplesOnSoftwareCanvas() {
        val base = context
        val lens = NavigationLens(base, base.getColour(R.color.a_accent))
        lens.box.set(20f, 4f, 80f, 44f)
        val image = Bitmap.createBitmap(100, 48, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val unavailable = DockBackdrop { fail("Hardware read on software canvas") }
        lens.draw(canvas, unavailable, 100, 48, 1f, 42f, 15f)
        val background = image.getPixel(50, 16)
        val layer = canvas.saveLayer(0f, 0f, 100f, 48f, null)
        canvas.drawRect(0f, 22f, 100f, 26f, Paint().apply { color = Color.RED })
        lens.tintContent(canvas, true)
        canvas.restoreToCount(layer)
        assertEquals(base.getColour(R.color.a_nav_label), image.getPixel(10, 24))
        assertEquals(lens.accentColor, image.getPixel(50, 24))
        assertEquals(background, image.getPixel(50, 16))
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun movingPastALabelPreservesItsAlphaMaskAndClearsTheOldAccent() {
        val base = context
        val normal = base.getColour(R.color.a_nav_label)
        val lens = NavigationLens(base, base.getColour(R.color.a_accent))
        assertNotEquals(normal, lens.accentColor)
        val label = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(label)

        fun drawLabel(selected: Boolean) {
            label.eraseColor(Color.TRANSPARENT)
            // An opaque stroke and a partially covered edge, independent of the host font.
            val ink = Paint().apply { color = if (selected) lens.accentColor else normal }
            canvas.drawRect(0f, 15f, 64f, 16f, ink)
            ink.alpha = 96
            canvas.drawRect(0f, 16f, 64f, 17f, ink)
            lens.tintContent(canvas, selected)
            for (x in 0 until label.width) {
                assertEquals(Color.TRANSPARENT, label.getPixel(x, 14))
                assertEquals(255, Color.alpha(label.getPixel(x, 15)))
                assertEquals(96, Color.alpha(label.getPixel(x, 16)))
                assertEquals(Color.TRANSPARENT, label.getPixel(x, 17))
            }
        }

        lens.box.set(32f, 0f, 96f, 32f)
        drawLabel(selected = false)
        assertEquals(normal, label.getPixel(12, 15))
        assertEquals(lens.accentColor, label.getPixel(52, 15))
        lens.box.offset(40f, 0f)
        drawLabel(selected = true)
        for (x in 0 until label.width) assertEquals(normal, label.getPixel(x, 15))
    }

    @Test fun lightOverlayRetainsReadableInk() = verifyContrast()

    @Config(qualifiers = "night")
    @Test fun darkOverlayRetainsReadableInk() = verifyContrast()

    private fun verifyContrast() {
        val base = context
        val normal = base.getColour(R.color.a_nav_label)
        for (theme in listOf(base.getColour(R.color.a_accent), Color.YELLOW, Color.MAGENTA)) {
            val lens = NavigationLens(base, theme)
            for (source in listOf(Color.WHITE, Color.BLACK, base.getColour(R.color.a_node_selected))) {
                val dock = ColorUtils.compositeColors(base.getColour(R.color.a_nav_overlay), source)
                assertTrue(ColorUtils.calculateContrast(normal, dock) >= 4.5)
                for (i in 0..10) {
                    val fill = ColorUtils.blendARGB(base.getColour(R.color.a_nav_lens),
                        base.getColour(R.color.a_nav_lift), i / 10f)
                    val background = ColorUtils.compositeColors(fill, dock)
                    val glint = base.getColour(R.color.a_nav_glint)
                    val lit = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(glint, Color.alpha(glint) * i / 10), background)
                    assertTrue(ColorUtils.calculateContrast(lens.accentColor, background) >= 4.5)
                    assertTrue(ColorUtils.calculateContrast(lens.accentColor, lit) >= 4.5)
                }
            }
        }
    }

    @Test fun neitherSizeOfServiceButtonCanCommitConnectionOnPress() {
        for (width in listOf(60, 64)) {
            val button = ServiceButton(context)
            button.layout(0, 0, width, 48)
            var requests = 0
            button.setOnClickListener { requests++ }
            button.changeState(State.Stopped)
            button.isPressed = true
            button.performClick()
            button.isPressed = false
            assertEquals(1, requests)
            assertFalse(button.isActivated)
            button.changeState(State.Connecting)
            assertFalse(button.isEnabled || button.isActivated)
            button.changeState(State.Connected)
            button.isPressed = true
            assertTrue(button.isActivated && button.isEnabled)
            button.dispatchWindowVisibilityChanged(View.GONE)
            button.dispatchWindowVisibilityChanged(View.VISIBLE)
            assertTrue(button.isActivated)
            button.changeState(State.Stopping)
            assertFalse(button.isEnabled)
            button.changeState(State.Stopped)
            assertFalse(button.isActivated)
            assertEquals(1, requests)
        }
    }
}
