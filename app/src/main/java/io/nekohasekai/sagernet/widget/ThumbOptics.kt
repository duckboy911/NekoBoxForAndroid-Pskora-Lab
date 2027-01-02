package io.nekohasekai.sagernet.widget

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi

/**
 * The track is a capsule of known ink, not a page crop. Evaluate its recessed edge directly
 * both outside the thumb and along the refracted ray. No readback, offscreen layer or feedback
 * from the thumb's own shadow. One program per button, only used during contact and release.
 */
@RequiresApi(33)
internal class ThumbOptics(dp: Float) {
    private val program = RuntimeShader(OPTICS).apply { setFloatUniform("dp", dp) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = program }

    private val lastTrack = RectF()
    private val lastThumb = RectF()
    private var lastInk = 0
    private var lastLift = Float.NaN

    // A uniform write invalidates the native shader even if only the parent redrew.
    private fun setCapsule(name: String, last: RectF, box: RectF) {
        if (last == box) return
        val r = box.height() * .5f
        program.setFloatUniform(name, box.centerX(), box.centerY(), box.width() * .5f - r, r)
        last.set(box)
    }

    fun draw(canvas: Canvas, track: RectF, thumb: RectF, ink: Int, lift: Float) {
        setCapsule("rail", lastTrack, track)
        setCapsule("lens", lastThumb, thumb)
        if (ink != lastInk) {
            program.setColorUniform("ink", ink)
            lastInk = ink
        }
        if (lift != lastLift) {
            program.setFloatUniform("lift", lift)
            lastLift = lift
        }
        val r = track.height() * .5f
        canvas.drawRoundRect(track, r, r, paint)
    }

    private companion object {
        const val OPTICS = """
            uniform float dp;
            uniform float lift;
            layout(color) uniform float4 ink;
            // xy: center, z: half of straight section, w: end radius (all in local pixels).
            uniform float4 rail;
            uniform float4 lens;

            float2 fromAxis(float2 p, float4 capsule) {
                float2 q = p - capsule.xy;
                return float2(q.x - clamp(q.x, -capsule.z, capsule.z), q.y);
            }

            float3 trackAt(float2 p) {
                float inset = rail.w - length(fromAxis(p, rail));
                // Clamp to the last track color beyond its rim, never sample the page.
                float lip = 1.0 - smoothstep(0.0, 2.5 * dp, inset);
                return ink.rgb * (1.0 - 0.20 * lift * lip);
            }

            half4 main(float2 p) {
                float2 delta = fromAxis(p, lens);
                float radial = length(delta);
                float inside = lens.w - radial;
                float3 under = trackAt(p);
                float blur = 0.5 + dp * lift;
                float shadow = lens.w - length(delta - float2(0.0, dp));
                float3 outside = under * (1.0 - (0.098 + 0.09 * lift) * smoothstep(-blur, blur, shadow));
                if (inside <= -0.5) return half4(outside, 1.0);

                float2 normal = delta / max(radial, 0.001);
                float roll = 1.0 - smoothstep(0.0, 6.0 * dp, inside);
                if (roll > 0.0) {
                    // Trace through the curved inner bevel. Snell's law with n_air/n_glass
                    // ~0.68; project the deflection angle back to the plane of the track.
                    float si = 0.94 * roll * lift;
                    float st = 0.68 * si;
                    float bend = si * sqrt(1.0 - st * st) - st * sqrt(1.0 - si * si);
                    float2 ray = normal * (8.0 * dp * bend / sqrt(1.0 - bend * bend));
                    under.r = trackAt(p + 1.09 * ray).r;
                    under.g = trackAt(p + ray).g;
                    under.b = trackAt(p + 0.91 * ray).b;
                }

                float facing = dot(normal, float2(-0.27, -0.963));
                float rim = 1.0 - smoothstep(0.0, 1.25 * dp, inside);
                float inner = 1.0 - smoothstep(0.0, 3.5 * dp, inside);
                float3 glass = mix(float3(1.0), under, 0.53 * lift);
                glass *= 1.0 - lift * inner * (0.09 + 0.14 * max(-facing, 0.0));
                float light = 0.22 * rim + (0.55 * rim + 0.23 * roll) * max(facing, 0.0);
                glass = mix(glass, float3(1.0), lift * light);
                return half4(mix(outside, glass, smoothstep(-0.5, 0.5, inside)), 1.0);
            }
        """
    }
}
