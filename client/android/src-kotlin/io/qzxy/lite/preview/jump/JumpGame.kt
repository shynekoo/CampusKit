// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import kotlin.math.abs
import kotlin.random.Random

internal enum class JumpPhase { READY, CHARGING, AIRBORNE, TRACKING, FALLING, FINISHED }

internal data class JumpPlatform(val center: Float, val halfWidth: Float) {
    fun supports(x: Float): Boolean = abs(x - center) <= halfWidth
    fun isCenter(x: Float): Boolean = abs(x - center) <= halfWidth * 0.25f
}

internal data class JumpFrame(
    val current: JumpPlatform,
    val next: JumpPlatform,
    val previous: JumpPlatform?,
    val x: Float,
    val height: Float,
    val camera: Float,
    val power: Float,
)

/** Distances are in world units, independent of the Canvas size or frame rate. */
internal class JumpGame(private val random: Random = Random.Default) {
    var phase = JumpPhase.READY
        private set
    var current = JumpPlatform(0f, 0.7f)
        private set
    var next = JumpPlatform(2.1f, 0.6f)
        private set
    var previous: JumpPlatform? = null
        private set
    var x = 0f
        private set
    var height = 0f
        private set
    var camera = 0f
        private set
    var score = 0
        private set
    var streak = 0
        private set
    private var elapsed = 0f
    private var takeoff = 0f
    private var distance = 0f
    private var cameraStart = 0f

    val power: Float
        get() = if (phase == JumpPhase.CHARGING) (elapsed / FULL_CHARGE).coerceIn(0f, 1f) else 0f

    fun frame(): JumpFrame = JumpFrame(current, next, previous, x, height, camera, power)

    fun press() {
        if (phase == JumpPhase.READY) enter(JumpPhase.CHARGING)
    }

    fun cancelCharge() {
        if (phase == JumpPhase.CHARGING) enter(JumpPhase.READY)
    }

    fun release() {
        if (phase != JumpPhase.CHARGING) return
        takeoff = x
        distance = 0.17f + power * MAX_CHARGE_DISTANCE
        enter(JumpPhase.AIRBORNE)
    }

    fun advance(seconds: Float) {
        elapsed += seconds
        when (phase) {
            JumpPhase.CHARGING -> elapsed = elapsed.coerceAtMost(FULL_CHARGE)
            JumpPhase.AIRBORNE -> advanceJump()
            JumpPhase.TRACKING -> {
                val progress = (elapsed / 0.28f).coerceAtMost(1f)
                val remaining = 1f - progress
                camera = current.center + (cameraStart - current.center) * remaining * remaining
                if (progress == 1f) enter(JumpPhase.READY)
            }
            JumpPhase.FALLING -> {
                height = -9f * elapsed * elapsed
                if (elapsed >= 0.45f) enter(JumpPhase.FINISHED)
            }
            JumpPhase.READY, JumpPhase.FINISHED -> Unit
        }
    }

    private fun advanceJump() {
        val progress = (elapsed / (0.34f + 0.055f * distance)).coerceAtMost(1f)
        x = takeoff + distance * progress
        height = (0.70f + 0.12f * distance) * 4f * progress * (1f - progress)
        if (progress < 1f) return

        when {
            next.supports(x) -> landOnNext()
            current.supports(x) -> enter(JumpPhase.READY)
            else -> enter(JumpPhase.FALLING)
        }
    }

    private fun landOnNext() {
        streak = if (next.isCenter(x)) streak + 1 else 0
        score += if (streak == 0) 1 else 2 + (streak - 1).coerceAtMost(3)
        cameraStart = camera
        previous = current
        current = next
        val difficulty = (score / 50f).coerceAtMost(1f)
        val spacing = 1.75f + random.nextFloat() * 1.05f + difficulty * 0.55f
        val halfWidth = 0.57f + random.nextFloat() * 0.16f - difficulty * 0.22f
        next = JumpPlatform(current.center + spacing, halfWidth)
        enter(JumpPhase.TRACKING)
    }

    private fun enter(newPhase: JumpPhase) {
        phase = newPhase
        elapsed = 0f
    }

    private companion object {
        const val FULL_CHARGE = 1.05f
        const val MAX_CHARGE_DISTANCE = 4.2f
    }
}
