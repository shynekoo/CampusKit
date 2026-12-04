// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

internal data class GroundPoint(val x: Float, val z: Float) {
    operator fun plus(other: GroundPoint) = GroundPoint(x + other.x, z + other.z)
    operator fun minus(other: GroundPoint) = GroundPoint(x - other.x, z - other.z)
    operator fun times(scale: Float) = GroundPoint(x * scale, z * scale)
    fun length() = hypot(x, z)
}

internal enum class PlatformKind(val label: String) {
    PLAIN(""), SPRING("弹簧"), ICE("冰面"), FRAGILE("易碎"), MOVING("移动"),
    PORTAL("传送"), TURNING("旋转"), PHANTOM("幽灵"), BOUNCE("蹦床"),
}

internal data class JumpPlatform(
    val center: GroundPoint,
    val half: Float,
    val kind: PlatformKind = PlatformKind.PLAIN,
    val bonus: Int = 0,
) {
    fun position(time: Float): GroundPoint =
        if (kind == PlatformKind.MOVING) center + GroundPoint(sin(time * 2.2f) * .22f, 0f) else center

    fun angle(time: Float) = if (kind == PlatformKind.TURNING) time * .8f else 0f

    fun phaseStrength(time: Float) = if (kind == PlatformKind.PHANTOM) sin(time * 2.2f) + .65f else 1f

    fun solid(time: Float) = phaseStrength(time) > 0f

    val round: Boolean get() = kind == PlatformKind.PORTAL || kind == PlatformKind.BOUNCE

    fun clearance(point: GroundPoint, time: Float): Float {
        val local = rotate(point - position(time), -angle(time))
        return half - (if (round) local.length() else maxOf(abs(local.x), abs(local.z)))
    }
}

private fun rotate(point: GroundPoint, radians: Float) = GroundPoint(
    point.x * cos(radians) - point.z * sin(radians),
    point.x * sin(radians) + point.z * cos(radians),
)

internal enum class JumpPhase { READY, CHARGING, AIRBORNE, SLIDING, FALLING, FINISHED }

internal data class JumpContact(val position: GroundPoint, val time: Float, val platform: JumpPlatform, val centered: Boolean = false)

internal class JumpGame(private val random: Random = Random.Default) {
    var phase = JumpPhase.READY
        private set
    var position = GroundPoint(0f, 0f)
        private set
    var height = 0f
        private set
    var tilt = 0f
        private set
    var score = 0
        private set
    var streak = 0
        private set
    var current = JumpPlatform(position, .61f)
        private set
    var next = listOf(JumpPlatform(GroundPoint(1.95f, 0f), .50f))
        private set
    var previous: JumpPlatform? = null
        private set
    var target = next.first()
        private set
    var time = 0f
        private set
    var landedAt = -1f
        private set
    var camera = position
        private set
    var charge = 0f
        private set

    var takeoff: JumpContact? = null
        private set
    var touchdown: JumpContact? = null
        private set
    var portalExit: JumpContact? = null
        private set
    var iceExit: JumpContact? = null
        private set
    var fracture: JumpContact? = null
        private set
    var edgeContact: JumpContact? = null
        private set

    val aimPoint: GroundPoint get() = if (phase == JumpPhase.AIRBORNE) destination else target.position(time)
    val flightProgress: Float get() = if (phase == JumpPhase.AIRBORNE) (elapsed / duration).coerceIn(0f, 1f) else 0f

    private var elapsed = 0f
    private var rest = 0f
    private var chargeSeconds = 0f
    private var turns = 0
    private val specialPlatforms = ArrayDeque<PlatformKind>()
    private var origin = position
    private var destination = position
    private var riderOffset = GroundPoint(0f, 0f)
    private var jumpDirection = GroundPoint(1f, 0f)
    private var duration = .5f
    private var arc = 1f
    private var edgeFall = false

    fun press(right: Boolean) {
        if (phase != JumpPhase.READY) return
        chargeSeconds = 0f
        phase = JumpPhase.CHARGING
        aim(right)
    }

    fun aim(right: Boolean) {
        if (phase != JumpPhase.CHARGING || next.size == 1) return
        target = if (right) next.first() else next.last()
    }

    fun cancelCharge() {
        if (phase != JumpPhase.CHARGING) return
        charge = 0f
        phase = JumpPhase.READY
    }

    fun release(heldSeconds: Float) {
        if (phase != JumpPhase.CHARGING) return
        val toTarget = target.position(time) - position
        val distance = toTarget.length()
        jumpDirection = toTarget * (1f / distance)
        val power = chargeLevel(heldSeconds)
        val reach = distance + target.half * .48f
        launch(position + jumpDirection * (.09f + (reach - .09f) * power))
    }

    private fun chargeLevel(seconds: Float): Float {
        val fullChargeSeconds = if (current.kind == PlatformKind.SPRING) .64f else .86f
        return (seconds / fullChargeSeconds).coerceIn(0f, 1f)
    }

    fun advance(dt: Float) {
        time += dt
        elapsed += dt
        when (phase) {
            JumpPhase.READY, JumpPhase.CHARGING -> {
                position = current.position(time) + rotate(riderOffset, current.angle(time))
                rest += dt
                if (phase == JumpPhase.CHARGING) {
                    chargeSeconds += dt
                    charge = chargeLevel(chargeSeconds)
                }
                if (!current.solid(time)) {
                    fall()
                }
                if (current.kind == PlatformKind.FRAGILE && rest > 2.3f) {
                    fracture = JumpContact(position, time, current)
                    fall()
                }
                if (current.kind == PlatformKind.BOUNCE && rest > .28f) {
                    launch(target.position(time))
                }
            }
            JumpPhase.AIRBORNE -> {
                val t = (elapsed / duration).coerceAtMost(1f)
                position = origin + (destination - origin) * t
                height = arc * 4f * t * (1f - t)
                if (t >= 1f) land()
            }
            JumpPhase.SLIDING -> {
                position = origin + (destination - origin) * (elapsed / .34f).coerceAtMost(1f)
                iceExit = JumpContact(position, time, current)
                if (current.clearance(position, time) < 0f) fall()
                else if (elapsed >= .34f) settle()
            }
            JumpPhase.FALLING -> {
                val tipTime = if (edgeFall) .23f else 0f
                val dropTime = (elapsed - tipTime).coerceAtLeast(0f)
                position = origin + jumpDirection * (elapsed * .18f + dropTime * .45f)
                height = -5.5f * dropTime * dropTime
                val turn = if (jumpDirection.x >= jumpDirection.z) 1f else -1f
                val rotationSpeed = if (edgeFall) 260f else 130f
                tilt = (elapsed * rotationSpeed).coerceAtMost(80f) * turn
                if (dropTime >= .55f) phase = JumpPhase.FINISHED
            }
            JumpPhase.FINISHED -> Unit
        }
        camera += (current.center - camera) * (dt * 6f).coerceAtMost(1f)
    }

    private fun launch(point: GroundPoint) {
        takeoff = JumpContact(position, time, current)
        origin = position
        destination = point
        val distance = (point - origin).length()
        arc = .68f + (distance * .22f).coerceAtMost(.62f)
        duration = .36f + (distance * .075f).coerceAtMost(.18f)
        charge = 0f
        elapsed = 0f
        phase = JumpPhase.AIRBORNE
    }

    private fun land() {
        val landing = next.firstOrNull { it.solid(time) && it.clearance(position, time) >= 0f }
        if (landing == null) {
            if (current.solid(time) && current.clearance(position, time) >= 0f) {
                touchdown = JumpContact(position, time, current)
                settle()
            } else {
                val clippedEdge = (next + current).firstOrNull {
                    it.solid(time) && it.clearance(position, time) in -.13f..0f
                }
                edgeContact = clippedEdge?.let { JumpContact(position, time, it) }
                fall(clippedEdge != null)
            }
            return
        }
        val centerHit = (position - landing.position(time)).length() <= landing.half * .36f
        touchdown = JumpContact(position, time, landing, centerHit)
        streak = if (centerHit) streak + 1 else 0
        score += (if (centerHit) 2 * streak else 1) + landing.bonus
        previous = current
        current = landing
        turns++
        if (landing.kind == PlatformKind.PORTAL) {
            val exit = landing.center + jumpDirection * 1.8f
            previous = landing
            current = JumpPlatform(exit, .52f)
            position = exit
            portalExit = JumpContact(exit, time, current)
            score += 3
        }
        next = generatePlatforms()
        target = next.first()
        landedAt = time
        if (landing.kind == PlatformKind.ICE) {
            origin = position
            destination = position + jumpDirection * (if (centerHit) .12f else .35f)
            elapsed = 0f
            phase = JumpPhase.SLIDING
        } else settle()
    }

    private fun settle() {
        riderOffset = rotate(position - current.position(time), -current.angle(time))
        rest = 0f
        phase = JumpPhase.READY
    }

    private fun fall(clippedEdge: Boolean = false) {
        origin = position
        edgeFall = clippedEdge
        elapsed = 0f
        charge = 0f
        phase = JumpPhase.FALLING
    }

    private fun generatePlatforms(): List<JumpPlatform> {
        fun platform(right: Boolean, distance: Float, kind: PlatformKind, bonus: Int = 0): JumpPlatform {
            val axis = if (right) GroundPoint(distance, 0f) else GroundPoint(0f, distance)
            return JumpPlatform(current.center + axis, if (bonus == 0) .47f else .37f, kind, bonus)
        }
        val gap = 1.65f + random.nextFloat() * .59f
        if (turns % 5 == 3) {
            return listOf(
                platform(true, gap, PlatformKind.PLAIN),
                platform(false, gap + .28f, PlatformKind.PLAIN, 3),
            )
        }
        val special = if (turns >= 4 && turns % 3 != 2) {
            if (specialPlatforms.isEmpty()) specialPlatforms.addAll(PlatformKind.entries.drop(1).shuffled(random))
            specialPlatforms.removeFirst()
        } else PlatformKind.PLAIN
        return listOf(platform(turns % 2 == 0, gap, special))
    }
}
