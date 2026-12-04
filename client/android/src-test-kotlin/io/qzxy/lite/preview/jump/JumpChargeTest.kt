// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import kotlin.random.Random

fun main() {
    val tap = JumpGame(Random(1))
    tap.press(true)
    tap.release(.04f)
    check(tap.phase == JumpPhase.AIRBORNE)
    repeat(100) { tap.advance(.01f) }
    check(tap.phase == JumpPhase.READY && tap.score == 0)

    val held = JumpGame(Random(1))
    held.press(true)
    repeat(300) { held.advance(.01f) }
    check(held.phase == JumpPhase.CHARGING && held.charge == 1f)
    held.release(3f)
    check(held.phase == JumpPhase.AIRBORNE)
    repeat(100) { held.advance(.01f) }
    check(held.phase == JumpPhase.READY && held.score > 0)

    val centered = JumpGame(Random(1))
    centered.press(true)
    centered.release(.76f)
    repeat(100) { centered.advance(.01f) }
    check(centered.streak == 1)
    val takeoff = checkNotNull(centered.takeoff)
    val touchdown = checkNotNull(centered.touchdown)
    check(takeoff.position == GroundPoint(0f, 0f))
    check(touchdown.centered && touchdown.platform === centered.current && touchdown.time > takeoff.time)
    check(touchdown.position == centered.position)

    val edge = JumpGame(Random(1))
    edge.press(true)
    edge.release(.54f)
    repeat(50) { edge.advance(.01f) }
    check(edge.phase == JumpPhase.FALLING)
    check(edge.edgeContact?.platform === edge.target)
    check(edge.touchdown == null)

    val phantom = JumpPlatform(GroundPoint(0f, 0f), .47f, PlatformKind.PHANTOM)
    check(phantom.phaseStrength(0f) > 0f && phantom.solid(0f))
    check(phantom.phaseStrength(1.65f) in 0f..0.37f && phantom.solid(1.65f))
    check(phantom.phaseStrength(2f) < 0f && !phantom.solid(2f))
    check(phantom.solid(2.8f))

    println("Short tap, sustained hold, and centered landing verified.")
}
