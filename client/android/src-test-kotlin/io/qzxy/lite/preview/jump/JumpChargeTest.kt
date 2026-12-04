// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import kotlin.random.Random

fun main() {
    val tap = JumpGame(Random(1))
    tap.press(true)
    tap.release(.04f)
    check(tap.phase == JumpPhase.AIRBORNE)
    repeat(100) { tap.advance(.01f) }
    check(tap.phase == JumpPhase.READY && tap.score == 0 && tap.reward == null)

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
    check(centered.reward == JumpReward(2, touchdown))
    check(centered.reward?.amount == centered.score)

    val openings = (0..23).map { JumpGame(Random(it)).target }
    check(openings.any { it.center.x > 0f } && openings.any { it.center.z > 0f })
    check(openings.map { it.center.length() }.distinct().size > 12)
    check(openings.map { it.half }.distinct().size > 12)
    check(JumpGame(Random(2)).target == JumpGame(Random(2)).target)

    val forkRun = (0..23).asSequence().map { JumpGame(Random(it)) }.first { run ->
        repeat(2) {
            val distance = (run.target.center - run.position).length()
            run.press(true)
            run.release(.86f * (distance - .09f) / (distance + run.target.half * .48f - .09f))
            repeat(70) { run.advance(.01f) }
        }
        run.next.size == 2
    }
    val branch = forkRun
    val bonus = branch.next.single { it.bonus > 0 }
    val distance = (bonus.center - branch.position).length()
    val scoreBefore = branch.score
    val heldSeconds = if (branch.current.kind == PlatformKind.SPRING) .64f else .86f
    branch.press(bonus === branch.next.first())
    branch.release(heldSeconds * (distance - .09f) / (distance + bonus.half * .48f - .09f))
    repeat(70) { branch.advance(.01f) }
    check(branch.reward?.amount == branch.score - scoreBefore)
    check(branch.reward?.amount == 2 * branch.streak + bonus.bonus)
    check(branch.current === bonus)

    val edge = JumpGame(Random(1))
    edge.press(true)
    val range = edge.target.center.length()
    val edgeDistance = range - edge.target.half - .06f
    edge.release(.86f * (edgeDistance - .09f) / (range + edge.target.half * .48f - .09f))
    repeat(50) { edge.advance(.01f) }
    check(edge.phase == JumpPhase.FALLING)
    check(edge.edgeContact?.platform === edge.target)
    check(edge.touchdown == null && edge.reward == null)

    val phantom = JumpPlatform(GroundPoint(0f, 0f), .47f, PlatformKind.PHANTOM)
    check(phantom.phaseStrength(0f) > 0f && phantom.solid(0f))
    check(phantom.phaseStrength(1.65f) in 0f..0.37f && phantom.solid(1.65f))
    check(phantom.phaseStrength(2f) < 0f && !phantom.solid(2f))
    check(phantom.solid(2.8f))

    println("Jump input, randomized openings, edge falls, and per-jump rewards verified.")
}
