// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

internal const val MIN_JUMP_DISTANCE = .09f
internal const val MAX_JUMP_DISTANCE = 3.55f
internal const val FULL_CHARGE_SECONDS = 1.2f
internal const val SPRING_CHARGE_SECONDS = .9f
internal const val COYOTE_SECONDS = .12f
private const val MIN_FOOT_SUPPORT = .03f
private const val LANDING_EDGE_INSET = .025f
private const val FIXED_STEP = 1.0 / 120.0
internal val JUMP_BOOT_OFFSETS = listOf(GroundPoint(-.095f, .095f), GroundPoint(.095f, -.095f))
private const val PHANTOM_SOLID_SECONDS = 3f
private const val PHANTOM_CYCLE_SECONDS = PHANTOM_SOLID_SECONDS + 1.3f
private const val PHANTOM_WARNING_SECONDS = 1.1f

internal data class GroundPoint(val x: Float, val z: Float) {
    operator fun plus(other: GroundPoint) = GroundPoint(x + other.x, z + other.z)
    operator fun minus(other: GroundPoint) = GroundPoint(x - other.x, z - other.z)
    operator fun times(scale: Float) = GroundPoint(x * scale, z * scale)
    fun length() = hypot(x, z)
}

internal enum class JumpSkin(val title: String, val requiredBest: Int, val visible: Boolean = true) {
    PAWN("棋子", 0), ROBOT("小机器人", 200), CAT("橘猫", 200, visible = false);

    fun unlocked(best: Int, robotGifted: Boolean = false) = visible && (best >= requiredBest || (this == ROBOT && robotGifted))

    companion object {
        val catalog = entries.filter { it.visible }

        fun equipped(saved: String?, best: Int, robotGifted: Boolean = false) =
            catalog.firstOrNull { it.name == saved && it.unlocked(best, robotGifted) } ?: PAWN
    }
}

internal fun shouldGiftRobot(best: Int, totalScore: Int, robotGifted: Boolean): Boolean =
    totalScore >= 1000 && !JumpSkin.ROBOT.unlocked(best, robotGifted)

internal class SkinUnlockGesture {
    private var first = 0L
    private var last = 0L
    private var taps = 0

    fun tap(now: Long): Boolean {
        if (taps == 0 || now - first > 2200 || now - last > 600) {
            first = now
            taps = 0
        }
        last = now
        taps++
        if (taps < 5) return false
        taps = 0
        return true
    }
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
    val visibleSince: Float = 0f,
    val roundDeck: Boolean = false,
    val instrumentCase: Boolean = kind == PlatformKind.PLAIN && !roundDeck &&
        ((center.x.toBits() xor center.z.toBits()) and 2) != 0,
) {
    fun position(time: Float): GroundPoint =
        if (kind == PlatformKind.MOVING) center + GroundPoint(sin(time * 2.2f) * .22f, 0f) else center

    fun angle(time: Float) = if (kind == PlatformKind.TURNING) time * .8f else 0f

    fun phaseStrength(time: Float): Float {
        if (kind != PlatformKind.PHANTOM) return 1f
        val age = (time - visibleSince).coerceAtLeast(0f) % PHANTOM_CYCLE_SECONDS
        return ((PHANTOM_SOLID_SECONDS - age) / PHANTOM_WARNING_SECONDS).coerceIn(0f, 1f)
    }

    fun solid(time: Float) = phaseStrength(time) > 0f

    val round: Boolean get() = kind == PlatformKind.PORTAL || kind == PlatformKind.BOUNCE || (kind == PlatformKind.PLAIN && roundDeck)

    val bevel: Float get() = half * when (kind) {
        PlatformKind.PLAIN, PlatformKind.FRAGILE -> .12f
        PlatformKind.SPRING -> .16f
        PlatformKind.ICE, PlatformKind.PHANTOM -> .17f
        PlatformKind.MOVING -> .18f
        PlatformKind.PORTAL, PlatformKind.TURNING, PlatformKind.BOUNCE -> 0f
    }

    fun footClearance(feet: GroundPoint, time: Float): Float {
        val body = clearance(feet, time) - LANDING_EDGE_INSET
        val boot = JUMP_BOOT_OFFSETS.maxOf { clearance(feet + it, time) } - MIN_FOOT_SUPPORT
        return minOf(body, boot)
    }

    fun clearance(point: GroundPoint, time: Float): Float {
        val local = rotate(point - position(time), -angle(time))
        if (round) return half - local.length()
        val x = abs(local.x)
        val z = abs(local.z)
        val face = half - maxOf(x, z)
        return if (bevel == 0f) face else minOf(face, (2f * half - bevel - x - z) * .7071068f)
    }
}

private fun rotate(point: GroundPoint, radians: Float) = GroundPoint(
    point.x * cos(radians) - point.z * sin(radians),
    point.x * sin(radians) + point.z * cos(radians),
)

internal enum class JumpPhase { READY, CHARGING, AIRBORNE, SLIDING, FALLING, FINISHED }

internal data class JumpContact(val position: GroundPoint, val time: Float, val platform: JumpPlatform, val centered: Boolean = false)

internal data class JumpReward(val amount: Int, val contact: JumpContact)

internal class JumpGame(
    private val random: Random = Random.Default,
    val platformPreview: Boolean = false,
) {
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
    var next = listOf(if (platformPreview) JumpPlatform(GroundPoint(2f, 0f), .54f, PlatformKind.MOVING)
        else makePlatform(random.nextBoolean(), 1.66f + random.nextFloat() * .49f, 0f))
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
    var reward: JumpReward? = null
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
    val avatarFacingRight: Boolean get() {
        val direction = if (phase == JumpPhase.AIRBORNE || phase == JumpPhase.FALLING ||
            phase == JumpPhase.FINISHED || (touchdown?.let { time - it.time < .22f } == true)) {
            jumpDirection
        } else target.position(time) - position
        return direction.x >= direction.z
    }

    val flightProgress: Float get() = if (phase == JumpPhase.AIRBORNE) (elapsed / duration).coerceIn(0f, 1f) else 0f

    val canPress: Boolean get() = phase == JumpPhase.READY || (phase == JumpPhase.SLIDING && !slideCharging)
    val canRelease: Boolean get() = phase == JumpPhase.CHARGING ||
        (phase == JumpPhase.SLIDING && slideCharging) ||
        (phase == JumpPhase.FALLING && coyoteCharging && elapsed <= COYOTE_SECONDS)

    private var frameRemainder = 0.0
    private var elapsed = 0f
    private var slideCharging = false
    private var coyoteCharging = false
    private var launchHeight = 0f
    private var releasedDepth = 0f

    fun platformDepth(pad: JumpPlatform): Float {
        val limit = if (pad.kind == PlatformKind.SPRING) minOf(.19f, pad.half * .42f) else .12f
        val pressed = if (pad === current && canRelease && phase != JumpPhase.FALLING) charge * limit else 0f
        val rebound = takeoff?.takeIf { it.platform === pad }?.let {
            val progress = ((time - it.time) / .29f).coerceIn(0f, 1f)
            releasedDepth * (1f - progress) * (1f - progress) * cos(progress * 5.4f)
        } ?: 0f
        val impact = touchdown?.takeIf { it.platform === pad }?.let {
            val progress = ((time - it.time) / .16f).coerceIn(0f, 1f)
            limit * .30f * sin(progress * kotlin.math.PI.toFloat())
        } ?: 0f
        return maxOf(pressed, impact).let { if (it > 0f) it else rebound }
    }

    private var rest = 0f
    var chargeSeconds = 0f
        private set
    private var turns = 0
    private var forkTurn = random.nextInt(4, 8)
    fun membraneHeight(pad: JumpPlatform, point: GroundPoint): Float {
        val rim = ((pad.half * .80f - (point - pad.position(time)).length()) / (pad.half * .24f))
            .coerceIn(0f, 1f)
        return -platformDepth(pad) * rim
    }

    private var origin = position
    private var destination = position
    private var riderOffset = GroundPoint(0f, 0f)
    private var jumpDirection = GroundPoint(1f, 0f)
    private var duration = .5f
    private var arc = 1f
    private var edgeFall = false

    fun press(right: Boolean) {
        if (!canPress) return
        chargeSeconds = 0f
        if (phase == JumpPhase.SLIDING) slideCharging = true else phase = JumpPhase.CHARGING
        aim(right)
    }

    fun aim(right: Boolean) {
        if (!canRelease || next.size == 1) return
        target = if (right) next.first() else next.last()
    }

    fun cancelCharge() {
        charge = 0f
        slideCharging = false
        coyoteCharging = false
        if (phase == JumpPhase.CHARGING) phase = JumpPhase.READY
    }

    fun release(heldSeconds: Float) {
        if (!canRelease) return
        val toTarget = target.position(time) - position
        val direction = toTarget * (1f / toTarget.length())
        val power = chargeLevel(heldSeconds)
        val distance = MIN_JUMP_DISTANCE + (MAX_JUMP_DISTANCE - MIN_JUMP_DISTANCE) * power
        launch(position + direction * distance)
    }

    private fun chargeLevel(seconds: Float): Float {
        val fullChargeSeconds = if (current.kind == PlatformKind.SPRING) SPRING_CHARGE_SECONDS else FULL_CHARGE_SECONDS
        return (seconds / fullChargeSeconds).coerceIn(0f, 1f)
    }

    fun advanceFrame(seconds: Double) {
        frameRemainder += seconds.coerceIn(0.0, .1)
        while (frameRemainder + 1e-10 >= FIXED_STEP && phase != JumpPhase.FINISHED) {
            advance(FIXED_STEP.toFloat())
            frameRemainder -= FIXED_STEP
        }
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
                    fall(supportLost = true)
                }
                if (current.kind == PlatformKind.FRAGILE && rest > 2.3f) {
                    fracture = JumpContact(position, time, current)
                    fall(supportLost = true)
                }
                if (current.kind == PlatformKind.BOUNCE && rest > .28f) {
                    launch(target.position(time))
                }
            }
            JumpPhase.AIRBORNE -> {
                val t = (elapsed / duration).coerceAtMost(1f)
                position = origin + (destination - origin) * t
                height = launchHeight * (1f - t) + arc * 4f * t * (1f - t)
                if (t >= 1f) land()
            }
            JumpPhase.SLIDING -> {
                position = origin + (destination - origin) * (elapsed / .34f).coerceAtMost(1f)
                iceExit = JumpContact(position, time, current)
                if (slideCharging) {
                    chargeSeconds += dt
                    charge = chargeLevel(chargeSeconds)
                }
                if (current.footClearance(position, time) < 0f) {
                    fall(supportLost = true)
                } else if (elapsed >= .34f) {
                    val wasCharging = slideCharging
                    slideCharging = false
                    settle()
                    if (wasCharging) phase = JumpPhase.CHARGING
                }
            }
            JumpPhase.FALLING -> {
                if (coyoteCharging) {
                    if (elapsed > COYOTE_SECONDS) {
                        coyoteCharging = false
                        charge = 0f
                    } else {
                        chargeSeconds += dt
                        charge = chargeLevel(chargeSeconds)
                    }
                }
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
        val surface = when {
            phase == JumpPhase.FALLING -> 0f
            current.kind == PlatformKind.BOUNCE ->
                JUMP_BOOT_OFFSETS.maxOf { membraneHeight(current, position + it) }
            else -> -platformDepth(current)
        }
        releasedDepth = if (phase == JumpPhase.FALLING) 0f else platformDepth(current).coerceAtLeast(0f)
        launchHeight = height + surface
        height = launchHeight
        takeoff = JumpContact(position, time, current)
        slideCharging = false
        coyoteCharging = false
        tilt = 0f
        origin = position
        destination = point
        val travel = point - origin
        val distance = travel.length()
        if (distance > 0f) jumpDirection = travel * (1f / distance)
        arc = .68f + (distance * .22f).coerceAtMost(.62f)
        duration = .36f + (distance * .075f).coerceAtMost(.18f)
        charge = 0f
        elapsed = 0f
        phase = JumpPhase.AIRBORNE
    }

    private fun land() {
        val landing = next.firstOrNull { it.solid(time) && it.footClearance(position, time) >= 0f }
            ?.let { if (it.kind == PlatformKind.PHANTOM) it.copy(visibleSince = time) else it }
        if (landing == null) {
            if (current.solid(time) && current.footClearance(position, time) >= 0f) {
                touchdown = JumpContact(position, time, current)
                settle()
            } else {
                val clippedEdge = (next + current).firstOrNull {
                    it.solid(time) && it.footClearance(position, time) in -.10f..0f
                }
                edgeContact = clippedEdge?.let { JumpContact(position, time, it) }
                fall(clippedEdge != null)
            }
            return
        }
        val centerHit = (position - landing.position(time)).length() <= landing.half * .36f
        val contact = JumpContact(position, time, landing, centerHit)
        touchdown = contact
        streak = if (centerHit) streak + 1 else 0
        val portalBonus = if (landing.kind == PlatformKind.PORTAL) 3 else 0
        val gained = (if (centerHit) 2 * streak else 1) + landing.bonus + portalBonus
        score += gained
        reward = JumpReward(gained, contact)
        previous = current
        current = landing
        turns++
        if (landing.kind == PlatformKind.PORTAL) {
            val exit = landing.center + jumpDirection * 1.8f
            previous = landing
            current = JumpPlatform(exit, .52f)
            position = exit
            portalExit = JumpContact(exit, time, current)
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

    private fun fall(clippedEdge: Boolean = false, supportLost: Boolean = false) {
        coyoteCharging = supportLost && canRelease
        slideCharging = false
        origin = position
        edgeFall = clippedEdge
        elapsed = 0f
        if (!coyoteCharging) charge = 0f
        phase = JumpPhase.FALLING
    }

    private fun makePlatform(right: Boolean, gap: Float, time: Float, bonus: Int = 0): JumpPlatform {
        val axis = if (right) GroundPoint(gap, 0f) else GroundPoint(0f, gap)
        val half = if (bonus == 0) .46f + random.nextFloat() * .095f else .37f
        val kind = if (random.nextInt(3) == 0) PlatformKind.PLAIN else PlatformKind.entries.random(random)
        val center = current.center + axis
        val roundDeck = kind == PlatformKind.PLAIN && ((center.x.toBits() xor center.z.toBits()) and 1) == 1
        return JumpPlatform(center, half, kind, bonus, visibleSince = time, roundDeck = roundDeck)
    }

    private fun generatePlatforms(): List<JumpPlatform> {
        if (platformPreview && turns <= 3) {
            return listOf(when (turns) {
                1 -> JumpPlatform(GroundPoint(2f, 2f), .54f, PlatformKind.TURNING)
                2 -> JumpPlatform(GroundPoint(4f, 2f), .54f, instrumentCase = true)
                else -> JumpPlatform(GroundPoint(6f, 2f), .54f, PlatformKind.SPRING)
            })
        }
        val gap = 1.65f + random.nextFloat() * .59f
        if (turns >= forkTurn) {
            forkTurn += random.nextInt(5, 9)
            val bonusRight = random.nextBoolean()
            return listOf(
                makePlatform(true, gap + if (bonusRight) .28f else 0f, time, if (bonusRight) 3 else 0),
                makePlatform(false, gap + if (bonusRight) 0f else .28f, time, if (bonusRight) 0 else 3),
            )
        }
        return listOf(makePlatform(random.nextBoolean(), gap, time))
    }
}
