// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import kotlin.math.abs
import kotlin.random.Random

private fun opening(kind: PlatformKind) =
    (0..511).asSequence().map { JumpGame(Random(it)) }.first { it.target.kind == kind }

private fun JumpGame.stepFor(seconds: Int) {
    repeat(seconds * 100) { advance(.01f) }
}

private fun JumpGame.releaseAt(distance: Float) {
    val duration = if (current.kind == PlatformKind.SPRING) SPRING_CHARGE_SECONDS else FULL_CHARGE_SECONDS
    release(duration * (distance - MIN_JUMP_DISTANCE) / (MAX_JUMP_DISTANCE - MIN_JUMP_DISTANCE))
}

fun main() {
    val tap = opening(PlatformKind.PLAIN)
    tap.press(true)
    tap.release(.04f)
    check(tap.phase == JumpPhase.AIRBORNE)
    tap.stepFor(1)
    check(tap.phase == JumpPhase.READY && tap.score == 0 && tap.reward == null)

    val openings = (0..127).map { JumpGame(Random(it)).target }
    check(openings.any { it.center.x > 0f } && openings.any { it.center.z > 0f })
    check(openings.map { it.center.length() }.distinct().size > 64)
    check(openings.map { it.half }.distinct().size > 64)
    check(openings.map { it.kind }.toSet() == PlatformKind.entries.toSet())
    check(JumpGame(Random(2)).target == JumpGame(Random(2)).target)

    val distances = (0..12).map { tenth ->
        val game = opening(PlatformKind.PLAIN)
        game.press(true)
        game.release(tenth / 10f)
        game.aimPoint.length()
    }
    val expectedStep = (MAX_JUMP_DISTANCE - MIN_JUMP_DISTANCE) / 12f
    check(distances.zipWithNext().all { (before, after) -> abs(after - before - expectedStep) < .001f })
    check(abs(distances[6] - (MIN_JUMP_DISTANCE + MAX_JUMP_DISTANCE) / 2f) < .001f)
    check(abs(distances.last() - MAX_JUMP_DISTANCE) < .001f)

    for (seed in 0..63) {
        val held = JumpGame(Random(seed))
        held.press(true)
        held.stepFor(3)
        check(held.phase == JumpPhase.CHARGING && held.charge == 1f)
        held.release(3f)
        check(held.phase == JumpPhase.AIRBORNE)
        check(abs(held.aimPoint.length() - MAX_JUMP_DISTANCE) < .001f)
        held.stepFor(2)
        check(held.phase == JumpPhase.FINISHED && held.score == 0 && held.reward == null)
    }

    val centered = opening(PlatformKind.PLAIN)
    centered.press(true)
    centered.releaseAt(centered.target.center.length())
    centered.stepFor(1)
    check(centered.streak == 1)
    val takeoff = checkNotNull(centered.takeoff)
    val touchdown = checkNotNull(centered.touchdown)
    check(takeoff.position == GroundPoint(0f, 0f))
    check(touchdown.centered && touchdown.platform === centered.current && touchdown.time > takeoff.time)
    check(touchdown.position == centered.position)
    check(centered.reward == JumpReward(2, touchdown))
    check(centered.reward?.amount == centered.score)

    val branch = (0..4095).asSequence().map { JumpGame(Random(it)) }.first { run ->
        repeat(4) {
            check(run.next.size == 1)
            if (run.target.kind == PlatformKind.PLAIN) {
                run.press(true)
                run.releaseAt((run.target.center - run.position).length())
                run.stepFor(1)
            }
        }
        run.next.size == 2 && run.next.single { it.bonus > 0 }.kind == PlatformKind.PLAIN
    }
    val bonus = branch.next.single { it.bonus > 0 }
    val scoreBefore = branch.score
    branch.press(bonus === branch.next.first())
    branch.releaseAt((bonus.center - branch.position).length())
    branch.stepFor(1)
    check(branch.reward?.amount == branch.score - scoreBefore)
    check(branch.reward?.amount == 2 * branch.streak + bonus.bonus)
    check(branch.current === bonus)

    val edge = opening(PlatformKind.PLAIN)
    edge.press(true)
    edge.releaseAt(edge.target.center.length() - edge.target.half - .043f)
    repeat(50) { edge.advance(.01f) }
    check(edge.phase == JumpPhase.FALLING)
    check(edge.edgeContact?.platform === edge.target)
    check(edge.touchdown == null && edge.reward == null)

    // Flight heading remains fixed even after crossing the target center.
    for (right in listOf(true, false)) {
        val heading = (0..100).asSequence().map { JumpGame(Random(it)) }
            .first { (it.target.center.x > it.target.center.z) == right }
        heading.press(right)
        heading.advanceFrame(.72)
        heading.release(.72f)
        val locked = heading.avatarFacingRight
        check(locked == right)
        while (heading.phase == JumpPhase.AIRBORNE) {
            check(heading.avatarFacingRight == locked)
            heading.advanceFrame(.008)
        }
    }

    val pressure = JumpGame(platformPreview = true)
    val pressedPad = pressure.current
    pressure.press(true)
    repeat(60) { pressure.advance(.01f) }
    val halfDepth = pressure.platformDepth(pressedPad)
    repeat(60) { pressure.advance(.01f) }
    val fullDepth = pressure.platformDepth(pressedPad)
    check(halfDepth in .05f..0.07f && fullDepth in .11f..0.12f)
    pressure.release(1.2f)
    check(abs(pressure.height + fullDepth) < .001f)
    check(abs(pressure.platformDepth(pressedPad) - fullDepth) < .001f)
    repeat(30) { pressure.advance(.01f) }
    check(abs(pressure.platformDepth(pressedPad)) < .001f)

    val cheat = SkinUnlockGesture()
    repeat(4) { check(!cheat.tap(it * 200L)) }
    check(cheat.tap(800))
    repeat(4) { check(!cheat.tap(4000 + it * 200L)) }
    check(!cheat.tap(6500))
    val slowCheat = SkinUnlockGesture()
    repeat(5) { check(!slowCheat.tap(it * 650L)) }
    check(!shouldGiftRobot(199, 999, false))
    check(shouldGiftRobot(199, 1000, false))
    check(!shouldGiftRobot(200, 1000, false))
    check(!shouldGiftRobot(199, 1000, true))
    check(JumpSkin.catalog == listOf(JumpSkin.PAWN, JumpSkin.ROBOT))
    check(JumpSkin.PAWN.unlocked(0) && !JumpSkin.ROBOT.unlocked(199) && JumpSkin.ROBOT.unlocked(200))
    check(JumpSkin.ROBOT.unlocked(0, robotGifted = true))
    check(!JumpSkin.CAT.unlocked(200) && !JumpSkin.CAT.unlocked(200, robotGifted = true))
    check(JumpSkin.equipped("CAT", 200, robotGifted = true) == JumpSkin.PAWN)
    check(JumpSkin.equipped("ROBOT", 200) == JumpSkin.ROBOT)
    check(JumpSkin.equipped(null, 202) == JumpSkin.PAWN)

    val phantom = JumpPlatform(GroundPoint(0f, 0f), .47f, PlatformKind.PHANTOM, visibleSince = 10f)
    check(phantom.phaseStrength(11.8f) == 1f)
    check(phantom.phaseStrength(12.9f) in 0.01f..0.99f && phantom.solid(12.9f))
    check(phantom.phaseStrength(13f) == 0f && !phantom.solid(13f))
    check(!phantom.solid(14.29f) && phantom.solid(14.31f))

    val ghostLanding = opening(PlatformKind.PHANTOM)
    ghostLanding.stepFor(1)
    repeat(20) { ghostLanding.advance(.01f) }
    ghostLanding.press(true)
    ghostLanding.releaseAt(ghostLanding.target.center.length())
    ghostLanding.stepFor(1)
    check(ghostLanding.current.kind == PlatformKind.PHANTOM && ghostLanding.phase == JumpPhase.READY)
    check(ghostLanding.current.phaseStrength(ghostLanding.time) == 1f)
    val ghostPlaced = checkNotNull(ghostLanding.touchdown).time
    while (ghostLanding.time - ghostPlaced < 2.88f) ghostLanding.advance(.01f)
    check(ghostLanding.phase == JumpPhase.READY && ghostLanding.current.phaseStrength(ghostLanding.time) < 1f)
    while (ghostLanding.time - ghostPlaced < 3.05f) ghostLanding.advance(.01f)
    check(ghostLanding.phase == JumpPhase.FALLING || ghostLanding.phase == JumpPhase.FINISHED)

    val support = JumpPlatform(GroundPoint(0f, 0f), .5f)
    check(support.footClearance(GroundPoint(.45f, 0f), 0f) > 0f)
    check(support.footClearance(GroundPoint(.49f, 0f), 0f) < 0f)
    check(support.clearance(GroundPoint(.55f, 0f) + JUMP_BOOT_OFFSETS.first(), 0f) > 0f)
    check(support.footClearance(GroundPoint(.55f, 0f), 0f) < 0f)
    check(support.clearance(GroundPoint(.48f, .48f), 0f) < 0f)
    val round = support.copy(kind = PlatformKind.PORTAL)
    check(round.footClearance(GroundPoint(.34f, .34f), 0f) < 0f)
    check(round.footClearance(GroundPoint(.29f, .29f), 0f) > 0f)
    val weight = support.copy(roundDeck = true)
    check(weight.clearance(GroundPoint(.40f, .40f), 0f) < 0f)
    check(support.clearance(GroundPoint(.40f, .40f), 0f) > 0f)
    val padTurn = JumpPlatform(GroundPoint(0f, 0f), .5f, PlatformKind.TURNING)
    check(padTurn.footClearance(GroundPoint(.60f, 0f), 0f) < 0f)
    check(padTurn.footClearance(GroundPoint(.60f, 0f), .98f) > 0f)

    val finishedJumps = listOf(30, 60, 90, 120).map { refreshRate ->
        val run = opening(PlatformKind.PLAIN)
        run.press(true)
        run.releaseAt(run.target.center.length())
        repeat(refreshRate) { run.advanceFrame(1.0 / refreshRate) }
        Triple(run.position, run.score, run.time)
    }
    check(finishedJumps.distinct().size == 1 && finishedJumps.first().second == 2)

    for (releaseWithinWindow in listOf(true, false)) {
        val ghost = opening(PlatformKind.PHANTOM)
        ghost.press(true)
        ghost.releaseAt(ghost.target.center.length())
        ghost.stepFor(3)
        repeat(45) { ghost.advance(.01f) }
        ghost.press(true)
        repeat(80) {
            if (ghost.phase != JumpPhase.FALLING) ghost.advance(.01f)
        }
        check(ghost.phase == JumpPhase.FALLING && ghost.canRelease)
        repeat(if (releaseWithinWindow) 7 else 15) { ghost.advance(.01f) }
        ghost.release(.65f)
        check(ghost.phase == if (releaseWithinWindow) JumpPhase.AIRBORNE else JumpPhase.FALLING)
    }

    println("Verified linear and target-independent jump range, randomized openings, rewards, ghost timing, fixed steps, foot hitboxes, and coyote time.")
}
