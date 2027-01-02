/*
 * Capsule optics adapted from Backdrop 2.0.2, internal/Shaders.kt, Copyright 2025 Kyant.
 * Licensed under the Apache License, Version 2.0 (see assets/Backdrop-LICENSE.txt).
 * Modified for Views: two-source crop, bounded capsule refraction, seven-tap edge dispersion,
 * directional rim and inset shade. No View hierarchy or text is replayed into the moving lens.
 */
package io.nekohasekai.sagernet.widget

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

/** In dock coordinates, draw the legibility veil and only the intersecting icon drawables. */
internal fun interface TabInk {
    fun draw(canvas: Canvas)
}

/** Only instantiated for hardware-accelerated, non-low-RAM Android 13+ windows. */
@RequiresApi(33)
internal class DockOptics(private val dp: Float) {
    private val shader = CapsuleShader(dp)
    private val lens = RenderNode("Pressed tab lens")
    private val clip = Path()
    // Effects snapshot uniforms. Reuse the program and cache only visited pressures, not positions.
    private val effects = arrayOfNulls<RenderEffect>(17)
    private var level = -1
    private var disabled = false

    fun configure(width: Int, height: Int, tabs: Int, blur: RenderEffect): RenderEffect {
        val w = (width / tabs.coerceAtLeast(1)).coerceAtLeast(1)
        val h = (height - (if (height <= 55 * dp) 6 else 10) * dp).roundToInt().coerceAtLeast(1)
        if (lens.width != w || lens.height != h) {
            release()
            lens.setPosition(0, 0, w, h)
        }
        val base = RenderEffect.createRuntimeShaderEffect(shader.forSize(width, height, false), "source")
        return RenderEffect.createChainEffect(base, blur)
    }

    fun drawPressed(canvas: Canvas, sample: RenderNode, box: RectF, lift: Float, ink: TabInk): Boolean {
        if (disabled || !canvas.isHardwareAccelerated || lens.width <= 0 || lens.height <= 0) return false
        if (lift <= 0f || box.isEmpty || !sample.hasDisplayList()) {
            if (lens.hasDisplayList()) lens.discardDisplayList()
            return false
        }
        val step = (lift.coerceIn(0f, 1f) * effects.lastIndex).roundToInt()
        if (step != level) {
            try {
                val effect = effects[step] ?: RenderEffect.createRuntimeShaderEffect(
                    shader.forSize(lens.width, lens.height, true, step.toFloat() / effects.lastIndex), "source"
                ).also { effects[step] = it }
                lens.setRenderEffect(effect)
                level = step
            } catch (_: RuntimeException) {
                // Retain the host's base blur and do not retry this lens every frame.
                disabled = true
                release()
                return false
            }
        }
        // Inverse crop keeps both sources registered while the capsule moves and stretches.
        val sx = box.width() / lens.width
        val sy = box.height() / lens.height
        val crop = lens.beginRecording()
        try {
            crop.scale(1f / sx, 1f / sy)
            crop.translate(-box.left, -box.top)
            crop.drawRenderNode(sample)
            ink.draw(crop)
        } finally {
            lens.endRecording()
        }
        // The foreground must remain opaque even as pressure falls. Fade the bend, not the icon.
        val saved = canvas.save()
        val r = box.height() * .5f
        clip.rewind()
        clip.addRoundRect(box, r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        canvas.translate(box.left, box.top)
        canvas.scale(sx, sy)
        canvas.drawRenderNode(lens)
        canvas.restoreToCount(saved)
        return true
    }

    fun release() {
        lens.discardDisplayList()
        lens.setRenderEffect(null)
        effects.fill(null)
        level = -1
    }
}

@RequiresApi(33)
internal class CapsuleShader(private val dp: Float) {
    private val shader = RuntimeShader(CAPSULE_SHADER)

    fun forSize(width: Int, height: Int, pressed: Boolean, pressure: Float = 1f): RuntimeShader {
        shader.setFloatUniform("size", width.toFloat(), height.toFloat())
        shader.setFloatUniform("band", (if (pressed) 10f else 20f) * dp)
        shader.setFloatUniform("depth", (if (pressed) 10f else 16f) * dp)
        shader.setFloatUniform("pressure", if (pressed) pressure else -1f)
        return shader
    }

    private companion object {
        const val CAPSULE_SHADER = """
            uniform shader source;
            uniform float2 size;
            uniform float band;
            uniform float depth;
            uniform float pressure;

            half4 main(float2 p) {
                float2 halfSize = size * 0.5;
                float radius = min(halfSize.x, halfSize.y);
                float2 axis = halfSize - float2(radius);
                float2 q = p - halfSize;
                float2 delta = q - clamp(q, -axis, axis);
                float distanceToAxis = length(delta);
                float2 normal = delta / max(distanceToAxis, 0.001);
                float t = clamp(1.0 + (distanceToAxis - radius) / min(radius, band), 0.0, 1.0);
                if (pressure < 0.0) {
                    float curve = 1.0 - sqrt(max(0.0, 1.0 - t * t));
                    half4 base = source.eval(p - normal * (min(radius, depth) * curve));
                    float luma = dot(float3(base.rgb), float3(0.213, 0.715, 0.072));
                    base.rgb = half3(clamp(mix(float3(luma), float3(base.rgb), 1.30), 0.0, float(base.a)));
                    return base;
                }
                if (t <= 0.0 || pressure <= 0.0) return source.eval(p);

                // Vanish at both ends of the band. Even the outermost red sample stays
                // monotone: no fold that would duplicate a stroke where it meets the rim.
                float2 bend = normal * (min(radius, depth) * pressure * 1.8 * t * t * (1.0 - t));
                float2 uv = p - bend;
                float2 spread = bend * 0.06;
                half4 c = source.eval(uv);
                half4 r1 = source.eval(uv - spread);
                half4 r2 = source.eval(uv - 2.0 * spread);
                half4 r3 = source.eval(uv - 3.0 * spread);
                half4 b1 = source.eval(uv + spread);
                half4 b2 = source.eval(uv + 2.0 * spread);
                half4 b3 = source.eval(uv + 3.0 * spread);
                float3 rgb = float3(r3.r + 2.0 * (r2.r + r1.r) + c.r,
                                    r1.g + 4.0 * c.g + b1.g,
                                    b3.b + 2.0 * (b2.b + b1.b) + c.b) / 6.0;
                float light = dot(normal, float2(-0.27, -0.96));
                float rim = smoothstep(0.90, 1.0, t);
                float inner = smoothstep(0.80, 0.91, t) * (1.0 - rim);
                float shade = (0.065 - 0.035 * light) * inner + 0.06 * max(-light, 0.0) * rim;
                rgb *= 1.0 - pressure * shade;
                rgb = mix(rgb, float3(c.a), pressure * 0.10 * max(light, 0.0) * rim);
                return half4(half3(min(rgb, float3(c.a))), c.a);
            }
        """
    }
}
