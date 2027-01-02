/*
 * Capsule optics adapted from Backdrop 2.0.2, internal/Shaders.kt, Copyright 2025 Kyant.
 * Licensed under the Apache License, Version 2.0 (see assets/Backdrop-LICENSE.txt).
 * Modified for Views: axial capsule SDF, bounded inward sampling, saturation and local RGB split.
 */
package io.nekohasekai.sagernet.widget

import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi

/** Only instantiated for hardware-accelerated, non-low-RAM Android 13+ windows. */
@RequiresApi(33)
internal class DockOptics(dp: Float) {
    private val shader = CapsuleShader(dp)
    private val lens = RenderNode("Pressed tab lens")

    // createRuntimeShaderEffect snapshots uniforms. Neither effect changes as the finger moves.
    private fun effect(width: Int, height: Int, pressed: Boolean): RenderEffect =
        RenderEffect.createRuntimeShaderEffect(shader.forSize(width, height, pressed), "source")

    fun configure(width: Int, height: Int, tabs: Int, blur: RenderEffect): RenderEffect {
        val w = (width / tabs.coerceAtLeast(1)).coerceAtLeast(1)
        lens.setPosition(0, 0, w, height)
        lens.setRenderEffect(effect(w, height, true))
        return RenderEffect.createChainEffect(effect(width, height, false), blur)
    }

    /** Inverse crop keeps the center registered with the page even when the capsule stretches. */
    fun drawLens(canvas: Canvas, sample: RenderNode, box: RectF, lift: Float) {
        val sx = box.width() / lens.width
        val sy = box.height() / lens.height
        val crop = lens.beginRecording()
        try {
            crop.scale(1f / sx, 1f / sy)
            crop.translate(-box.left, -box.top)
            crop.drawRenderNode(sample)
        } finally {
            lens.endRecording()
        }
        lens.setAlpha(lift)
        canvas.save()
        canvas.translate(box.left, box.top)
        canvas.scale(sx, sy)
        canvas.drawRenderNode(lens)
        canvas.restore()
    }

    fun release() = lens.discardDisplayList()
}

@RequiresApi(33)
internal class CapsuleShader(private val dp: Float) {
    private val shader = RuntimeShader(CAPSULE_SHADER)

    fun forSize(width: Int, height: Int, pressed: Boolean): RuntimeShader {
        shader.setFloatUniform("size", floatArrayOf(width.toFloat(), height.toFloat()))
        shader.setFloatUniform("band", floatArrayOf((if (pressed) 7f else 15f) * dp))
        shader.setFloatUniform("depth", floatArrayOf((if (pressed) 6f else 10f) * dp))
        shader.setFloatUniform("dispersion", floatArrayOf(if (pressed) .10f else 0f))
        return shader
    }

    private companion object {
        const val CAPSULE_SHADER = """
            uniform shader source;
            uniform float2 size;
            uniform float band;
            uniform float depth;
            uniform float dispersion;

            half4 main(float2 p) {
                float2 halfSize = size * 0.5;
                float radius = min(halfSize.x, halfSize.y);
                float2 axis = halfSize - float2(radius);
                float2 q = p - halfSize;
                float2 delta = q - clamp(q, -axis, axis);
                float distanceToAxis = length(delta);
                float sd = distanceToAxis - radius;
                float t = clamp(1.0 + sd / min(radius, band), 0.0, 1.0);
                float curve = 1.0 - sqrt(max(0.0, 1.0 - t * t));
                float2 bend = delta / max(distanceToAxis, 0.001) * (min(radius, depth) * curve);
                float2 uv = p - bend;
                half4 color = source.eval(uv);
                if (dispersion > 0.0) {
                    if (t > 0.0) {
                        color.r = source.eval(uv - bend * dispersion).r;
                        color.b = source.eval(uv + bend * dispersion).b;
                    }
                } else {
                    float luma = dot(float3(color.rgb), float3(0.213, 0.715, 0.072));
                    color.rgb = half3(clamp(mix(float3(luma), float3(color.rgb), 1.14), 0.0, 1.0));
                }
                return color;
            }
        """
    }
}
