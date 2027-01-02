package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.widget.CapsuleShader
import io.nekohasekai.sagernet.widget.DockBackdrop
import io.nekohasekai.sagernet.widget.DockOptics
import io.nekohasekai.sagernet.widget.LensSpring
import io.nekohasekai.sagernet.widget.NavigationLens
import io.nekohasekai.sagernet.widget.TabInk
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
// Robolectric 4.14 uses Android 12 native SkSL through SDK 34. SDK 35 supports AGSL child.eval().
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockOpticsTest {
    private fun render(shader: Shader): Pair<Int, Int> {
        val pixels = renderGlassPixels(80, 32) { canvas -> canvas.drawPaint(Paint().also { it.shader = shader }) }
        return pixels[40] to pixels[16 * 80 + 40]
    }

    // Exercise the actual AGSL with a known background. No device GPU or RenderThread timing claims.
    @Test fun onlyThePressedEdgeSeparatesChannelsAndTheCenterStaysRegistered() {
        val gradient = LinearGradient(0f, 0f, 0f, 32f, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP)
        val (originalEdge, originalMiddle) = render(gradient)
        val shader = CapsuleShader(1f)
        for (pressed in listOf(false, true, false)) {
            val glass = shader.forSize(80, 32, pressed)
            glass.setInputShader("source", gradient)
            val (edge, middle) = render(glass)
            assertTrue(Color.green(edge) > Color.green(originalEdge) + 5)
            assertTrue(abs(Color.green(middle) - Color.green(originalMiddle)) <= 2)
            assertTrue(abs(Color.red(middle) - Color.blue(middle)) <= 1)
            if (pressed) assertTrue(Color.red(edge) > Color.blue(edge))
            else assertTrue(abs(Color.red(edge) - Color.blue(edge)) <= 1)
        }
    }

    @Test fun pressureChangesTheNormalLightAndInsetShadowButNotTheCenter() {
        val grey = Color.rgb(140, 140, 140)
        val source = LinearGradient(0f, 0f, 0f, 32f, grey, grey, Shader.TileMode.CLAMP)
        val shader = CapsuleShader(1f)
        for (lift in listOf(0f, 1f, 0f)) {
            val glass = shader.forSize(80, 32, true, lift)
            glass.setInputShader("source", source)
            val pixels = renderGlassPixels(80, 32) { it.drawPaint(Paint().apply { this.shader = glass }) }
            fun green(y: Int) = Color.green(pixels[y * 80 + 40])
            assertTrue(abs(green(16) - 140) <= 1)
            if (lift > 0f) {
                assertTrue(green(0) > green(31) + 5)
                assertTrue(green(30) < green(16) - 2)
            } else {
                assertTrue(abs(green(0) - green(31)) <= 1)
                assertTrue(abs(green(30) - green(16)) <= 1)
            }
        }
    }

    @Config(qualifiers = "mdpi")
    @Test fun localCropBendsTheSecondSourceOnceAndLeavesLabelStrokesAlone() {
        val context = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)
        val optics = DockOptics(1f)
        val sample = RenderNode("Opaque page crop")
        sample.setPosition(0, 0, 112, 54)
        try {
            val blur = RenderEffect.createBlurEffect(8f, 8f, Shader.TileMode.CLAMP)
            sample.setRenderEffect(optics.configure(112, 54, 2, blur))
            sample.beginRecording().drawColor(Color.WHITE)
            sample.endRecording()
            val backdrop = object : DockBackdrop {
                override fun drawBase(canvas: Canvas) = canvas.drawRenderNode(sample)

                override fun drawPressed(canvas: Canvas, lens: RectF, lift: Float, ink: TabInk) =
                    optics.drawPressed(canvas, sample, lens, lift, ink)
            }
            val lens = NavigationLens(context, Color.BLACK)
            lens.box.set(28f, 3f, 84f, 51f)
            val icon = checkNotNull(ContextCompat.getDrawable(context, R.drawable.a_nav_home_filled)).mutate()
            icon.setBounds(45, 16, 67, 38)
            icon.setTint(Color.BLACK)
            val stroke = Paint().apply { color = Color.BLACK }
            val ink = TabInk { crop ->
                lens.underInk(crop, 1f, 56f, 27f)
                icon.draw(crop)
                crop.drawRect(34f, 21f, 36f, 33f, stroke)
            }
            val pixels = renderGlassPixels(112, 54) { canvas ->
                assertTrue(lens.draw(canvas, backdrop, 112, 54, 1f, 56f, 27f, ink))
                val layer = canvas.saveLayer(0f, 0f, 112f, 54f, null)
                icon.draw(canvas)
                canvas.drawRect(34f, 21f, 36f, 33f, stroke)
                canvas.drawRect(20f, 21f, 22f, 33f, stroke)
                canvas.drawRect(20f, 44f, 92f, 46f, stroke)
                lens.excludeIcon(canvas, 40)
                lens.tintContent(canvas, false)
                canvas.restoreToCount(layer)
            }
            fun pixel(x: Int, y: Int) = pixels[y * 112 + x]
            assertTrue(Color.green(pixel(20, 27)) < 5) // Exterior is untouched.
            assertTrue(Color.green(pixel(32, 27)) < 90) // Inward sample of the second source.
            assertTrue(Color.green(pixel(35, 27)) > 120) // Not overdrawn at its old position.
            assertTrue(Color.green(pixel(56, 27)) < 5) // Actual icon sits above all the veils.
            for (x in 22..89) {
                assertEquals(Color.BLACK, pixel(x, 44))
                assertEquals(Color.BLACK, pixel(x, 45))
                assertTrue(Color.green(pixel(x, 43)) > 120)
                assertTrue(Color.green(pixel(x, 46)) > 120)
            }
            renderGlassPixels(112, 54) { canvas ->
                assertFalse(lens.draw(canvas, backdrop, 112, 54, 0f, 56f, 27f,
                    TabInk { fail("Second source was recorded at rest") }))
            }
        } finally {
            optics.release()
            sample.discardDisplayList()
        }
    }

    @Test fun springsUseElapsedTimeAndRetainVelocityWhenTheTargetReverses() {
        for (damping in listOf(1f, .72f, .58f)) {
            val a = LensSpring(damping = damping)
            val b = LensSpring(damping = damping)
            a.advance(.05f, 1f, 40f)
            repeat(6) { b.advance(1f / 120f, 1f, 40f) }
            assertEquals(a.value, b.value, .0001f)
            assertEquals(a.velocity, b.velocity, .001f)
            val before = a.value
            a.advance(.001f, 0f, 40f)
            assertTrue(a.value > before)
            a.advance(.50f, 0f, 40f)
            assertTrue(a.settled(0f))
        }
    }
}
