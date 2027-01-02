package io.nekohasekai.sagernet.ui

import android.app.Application
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.Shader
import android.media.ImageReader
import io.nekohasekai.sagernet.widget.CapsuleShader
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.ByteOrder
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
// Robolectric 4.14 uses Android 12 native SkSL through SDK 34. SDK 35 supports AGSL child.eval().
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockOpticsTest {
    // A Bitmap-backed Canvas rejects RuntimeShader. Record to a hardware display list and
    // read the two pixels from Robolectric's Android 15 native rendering surface instead.
    private fun render(shader: Shader): Pair<Int, Int> {
        val node = RenderNode("Glass pixel probe")
        node.setPosition(0, 0, 80, 32)
        val canvas = node.beginRecording()
        try {
            canvas.drawPaint(Paint().also { it.shader = shader })
        } finally {
            node.endRecording()
        }
        ImageReader.newInstance(80, 32, PixelFormat.RGBA_8888, 1).use { reader ->
            val renderer = HardwareRenderer()
            try {
                renderer.setSurface(reader.surface)
                renderer.setContentRoot(node)
                renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
                checkNotNull(reader.acquireNextImage()).use { image ->
                    // Host HWUI on API 35 writes BGRA bytes (little-endian ARGB ints).
                    val plane = image.planes[0]
                    val pixels = plane.buffer.order(ByteOrder.LITTLE_ENDIAN)
                    val x = 40 * plane.pixelStride
                    return pixels.getInt(x) to pixels.getInt(16 * plane.rowStride + x)
                }
            } finally {
                renderer.destroy()
                node.discardDisplayList()
            }
        }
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
}
