package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import io.nekohasekai.sagernet.widget.CapsuleShader
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
// Robolectric 4.14 uses Android 12 native SkSL through SDK 34. SDK 35 supports AGSL child.eval().
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockOpticsTest {
    // Exercise the actual AGSL with a known background. No device GPU or RenderThread timing claims.
    @Test fun onlyThePressedEdgeSeparatesChannelsAndTheCenterStaysRegistered() {
        val gradient = LinearGradient(0f, 0f, 0f, 32f, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP)
        val image = Bitmap.createBitmap(80, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint().apply { shader = gradient }
        canvas.drawPaint(paint)
        val originalEdge = image.getPixel(40, 0)
        val originalMiddle = image.getPixel(40, 16)
        val shader = CapsuleShader(1f)
        for (pressed in listOf(false, true, false)) {
            val glass = shader.forSize(80, 32, pressed)
            glass.setInputShader("source", gradient)
            paint.shader = glass
            canvas.drawPaint(paint)
            val edge = image.getPixel(40, 0)
            val middle = image.getPixel(40, 16)
            assertTrue(Color.green(edge) > Color.green(originalEdge) + 5)
            assertTrue(abs(Color.green(middle) - Color.green(originalMiddle)) <= 2)
            assertTrue(abs(Color.red(middle) - Color.blue(middle)) <= 1)
            if (pressed) assertTrue(Color.red(edge) > Color.blue(edge))
            else assertTrue(abs(Color.red(edge) - Color.blue(edge)) <= 1)
        }
    }
}
