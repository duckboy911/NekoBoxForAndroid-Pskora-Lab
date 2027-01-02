package io.nekohasekai.sagernet.widget

import android.animation.ValueAnimator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Closed-form damped oscillator. Retargeting changes the equilibrium, not x or its derivative. */
internal class LensSpring(initial: Float = 0f, private val damping: Float = 1f) {
    var value = initial
        private set
    var velocity = 0f
        private set

    fun set(position: Float, speed: Float = 0f) {
        value = position
        velocity = speed
    }

    fun advance(seconds: Float, target: Float, omega: Float) {
        if (seconds <= 0f) return
        val offset = value - target
        val decay = damping * omega
        val frequency = omega * sqrt(1f - damping * damping)
        val envelope = exp(-decay * seconds)
        val c = cos(frequency * seconds)
        // Critical damping (navigation) is the continuous limit at frequency zero.
        val s = if (frequency == 0f) seconds else sin(frequency * seconds) / frequency
        value = target + envelope * (offset * c + (velocity + decay * offset) * s)
        velocity = envelope * (velocity * c - (decay * velocity + omega * omega * offset) * s)
    }

    fun settled(target: Float) = abs(value - target) < .001f && abs(velocity) < .025f
}

/** A separate finite frame clock: neither waiting for settling nor cancelling it can navigate. */
internal class LensFeedback(private val redraw: () -> Unit) {
    private val pressure = LensSpring(damping = .81f)
    private val horizontal = LensSpring(damping = .72f)
    private val vertical = LensSpring(damping = .58f)
    private var target = 0f
    private var impulse = 0f
    private var elapsed = 0L
    // Do not reactivate the GPU crop for the final sub-pixel rebound after release.
    val lift get() = if (target == 0f && pressure.value < .001f) 0f else pressure.value.coerceIn(0f, 1f)
    val stretch get() = horizontal.value
    val squash get() = vertical.value
    private val clock = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 600L
        addUpdateListener { frame ->
            val time = frame.currentPlayTime
            val dt = (time - elapsed).coerceAtLeast(0L) * .001f
            elapsed = time
            pressure.advance(dt, target, if (target > 0f) 38f else 32f)
            horizontal.advance(dt, impulse, 52f)
            vertical.advance(dt, impulse, 42f)
            impulse *= exp(-24f * dt)
            if (frame.animatedFraction >= 1f || (impulse < .001f && pressure.settled(target) &&
                    horizontal.settled(0f) && vertical.settled(0f))) {
                finish()
                frame.cancel()
            }
            redraw()
        }
    }

    fun press(held: Boolean) {
        val next = if (held) 1f else 0f
        if (target == next) return
        target = next
        runClock()
    }

    fun drive(pixelsPerSecond: Float, cell: Int) {
        val strength = (abs(pixelsPerSecond) * .085f / cell.coerceAtLeast(1)).coerceAtMost(1f)
        if (strength <= .001f) return
        impulse = strength
        runClock()
    }

    private fun runClock() {
        if (!clock.isStarted) {
            elapsed = 0L
            clock.start()
        } else if (elapsed >= 200L) {
            // Extend a long drag without restarting on every event or resetting spring velocities.
            elapsed = 0L
            clock.currentPlayTime = 0L
        }
    }

    private fun finish() {
        impulse = 0f
        pressure.set(target)
        horizontal.set(0f)
        vertical.set(0f)
    }

    fun reset() {
        clock.cancel()
        target = 0f
        finish()
    }
}
