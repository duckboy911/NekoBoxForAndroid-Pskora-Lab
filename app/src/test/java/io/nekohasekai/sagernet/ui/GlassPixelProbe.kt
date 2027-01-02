package io.nekohasekai.sagernet.ui

import android.graphics.Canvas
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.media.ImageReader
import java.nio.ByteOrder

// A Bitmap-backed Canvas rejects RuntimeShader. Record to a hardware display list and
// read pixels from Robolectric's Android 15 native rendering surface instead.
internal fun renderGlassPixels(width: Int, height: Int, draw: (Canvas) -> Unit): IntArray {
    val node = RenderNode("Glass pixel probe")
    node.setPosition(0, 0, width, height)
    val canvas = node.beginRecording()
    try {
        draw(canvas)
    } finally {
        node.endRecording()
    }
    ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1).use { reader ->
        val renderer = HardwareRenderer()
        try {
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            checkNotNull(reader.acquireNextImage()).use { image ->
                // Host HWUI on API 35 writes BGRA bytes (little-endian ARGB ints).
                val plane = image.planes[0]
                val pixels = plane.buffer.order(ByteOrder.LITTLE_ENDIAN)
                return IntArray(width * height) { i ->
                    pixels.getInt((i / width) * plane.rowStride + (i % width) * plane.pixelStride)
                }
            }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
        }
    }
}
