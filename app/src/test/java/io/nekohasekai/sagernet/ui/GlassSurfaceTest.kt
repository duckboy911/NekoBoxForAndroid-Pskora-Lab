package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.view.LayoutInflater
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.getColour
import io.nekohasekai.sagernet.widget.GlassHeader
import io.nekohasekai.sagernet.widget.GlassSurface
import io.nekohasekai.sagernet.widget.SurfaceBackdrop
import io.nekohasekai.sagernet.widget.SurfaceRefraction
import io.nekohasekai.sagernet.widget.placeCrop
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w412dp-h896dp-mdpi")
class GlassSurfaceTest {
    private val context get() = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_SagerNet_Blue)

    @Test fun aCollapsingHeaderKeepsThePartialCropsOriginAndDropsNonOverlappingCrops() {
        val box = Rect()
        assertTrue(box.placeCrop(18, -31, 92, 46, 393, 250))
        assertEquals(Rect(18, -31, 110, 15), box)
        assertFalse(box.placeCrop(18, -46, 92, 46, 393, 250))
        assertTrue(box.isEmpty)
        // Collapsed title alpha == 0 and the translated first row starts at y = 74.
        assertFalse(box.placeCrop(18, 23, 92, 46, 393, 250, contentTop = 74))
        assertTrue(box.placeCrop(18, 29, 92, 46, 393, 250, contentTop = 74))
        assertEquals(29, box.top)
        assertTrue(box.placeCrop(20, 714, 353, 58, 393, 850))
        assertFalse(box.placeCrop(20, 714, 353, 58, 393, 700))
        assertTrue(box.isEmpty)
        assertFalse(box.placeCrop(0, 12, 0, 46, 393, 250))
    }

    @Test fun pageHeadingRemainsAnAppBarWithTheSameScrollingChild() {
        val header = LayoutInflater.from(context).inflate(R.layout.layout_page_heading, null) as GlassHeader
        assertEquals(R.id.page_title_scroll, header.id)
        assertEquals(1, header.childCount)
        assertEquals(R.id.page_heading, header.getChildAt(0).id)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun softwareCanvasUsesTheStaticSurfaceEvenWithAnAttachedSource() {
        val base = context
        val surface = GlassSurface(base, 23f)
        surface.setBounds(0, 0, 92, 46)
        surface.backdrop = SurfaceBackdrop { fail("Software drawing must not read a RenderNode") }
        val bitmap = Bitmap.createBitmap(92, 46, Bitmap.Config.ARGB_8888)
        surface.draw(Canvas(bitmap))
        assertEquals(Color.alpha(base.getColour(R.color.a_glass)), Color.alpha(bitmap.getPixel(46, 23)))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
    }

    @Test fun dayStripAndToolsRetainContrast() = verifyContrast()

    @Config(qualifiers = "night")
    @Test fun nightStripAndToolsRetainContrast() = verifyContrast()

    private fun verifyContrast() {
        val base = context
        for (behind in listOf(Color.BLACK, Color.WHITE, base.getColour(R.color.a_node_selected))) {
            val panel = ColorUtils.compositeColors(base.getColour(R.color.a_strip_veil), behind)
            val tools = ColorUtils.compositeColors(base.getColour(R.color.a_tool_veil), behind)
            assertTrue(ColorUtils.calculateContrast(base.getColour(R.color.a_strip_metrics), panel) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(base.getColour(R.color.a_ink), panel) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(base.getColour(R.color.a_ink), tools) >= 3.0)
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SurfaceRefractionTest {
    @Test fun refractionUsesTheCurrentCropSizeAndPreservesItsCenter() {
        val lens = SurfaceRefraction(1f)
        for ((w, h) in listOf(92 to 46, 320 to 58)) {
            val gradient = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP)
            val program = lens.forSize(w, h, 23f)
            program.setInputShader("source", gradient)
            val pixels = renderGlassPixels(w, h) { it.drawPaint(Paint().apply { shader = program }) }
            val top = Color.green(pixels[w / 2])
            val center = Color.green(pixels[w * (h / 2) + w / 2])
            val bottom = Color.green(pixels[w * (h - 1) + w / 2])
            assertTrue(top > 10 && bottom < 245)
            assertTrue(abs(center - 130) <= 3)

            // The same normal light is added to both gradients. Subtracting them isolates
            // the sample displacement; the unbent top edge would differ by > 140 levels.
            fun greenAtEdge(start: Int, end: Int): Int {
                program.setInputShader("source", LinearGradient(0f, 0f, 0f, h.toFloat(),
                    Color.rgb(start, start, start), Color.rgb(end, end, end), Shader.TileMode.CLAMP))
                return Color.green(renderGlassPixels(w, h) { it.drawPaint(Paint().apply { shader = program }) }[w / 2])
            }
            assertTrue(greenAtEdge(200, 56) - greenAtEdge(56, 200) in 65..115)
        }
    }
}
