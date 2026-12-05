// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private class IsoView(private val anchor: Offset, val scale: Float) {
    fun point(p: GroundPoint, y: Float = 0f) =
        anchor + Offset((p.x - p.z) * .8660254f, -(p.x + p.z) * .5f - y) * scale
}

private data class Palette(val top: Color, val front: Color, val side: Color)

private fun palette(kind: PlatformKind) = when (kind) {
    PlatformKind.PLAIN -> Palette(Color(0xFFBCE9D6), Color(0xFF5CAB99), Color(0xFF42897F))
    PlatformKind.SPRING -> Palette(Color(0xFFFED499), Color(0xFFD99B53), Color(0xFFAE723C))
    PlatformKind.ICE -> Palette(Color(0xFFD3F3FF), Color(0xFF88BFDA), Color(0xFF618EAF))
    PlatformKind.FRAGILE -> Palette(Color(0xFFF1B6A1), Color(0xFFCE836D), Color(0xFF9B635A))
    PlatformKind.MOVING -> Palette(Color(0xFFE7D6FA), Color(0xFFAA96CA), Color(0xFF8775A8))
    PlatformKind.PORTAL -> Palette(Color(0xFFBDE4FB), Color(0xFF6389B1), Color(0xFF53678E))
    PlatformKind.TURNING -> Palette(Color(0xFFD7EAB2), Color(0xFF9EBA68), Color(0xFF769051))
    PlatformKind.PHANTOM -> Palette(Color(0xFFD1CFFA), Color(0xFF9A96CC), Color(0xFF7C78AD))
    PlatformKind.BOUNCE -> Palette(Color(0xFFFFD1DC), Color(0xFFDE9EAD), Color(0xFFAB798C))
}

private fun polygon(points: List<Offset>) = Path().apply {
    moveTo(points.first().x, points.first().y)
    for (point in points.drop(1)) lineTo(point.x, point.y)
    close()
}

private fun DrawScope.block(
    view: IsoView, center: GroundPoint, half: Float, top: Float, bottom: Float,
    palette: Palette, angle: Float = 0f, alpha: Float = 1f, bevel: Float = 0f,
): List<Offset> {
    val inset = half - bevel
    val corners = if (bevel > 0f) listOf(
        GroundPoint(-half, -inset), GroundPoint(-inset, -half), GroundPoint(inset, -half),
        GroundPoint(half, -inset), GroundPoint(half, inset), GroundPoint(inset, half),
        GroundPoint(-inset, half), GroundPoint(-half, inset),
    ) else listOf(GroundPoint(-half, -half), GroundPoint(half, -half),
        GroundPoint(half, half), GroundPoint(-half, half))
    val sine = sin(angle)
    val cosine = cos(angle)
    val flat = corners.map { p ->
        center + GroundPoint(p.x * cosine - p.z * sine, p.x * sine + p.z * cosine)
    }
    val roof = flat.map { view.point(it, top) }
    val base = flat.map { view.point(it, bottom) }
    for (index in flat.indices) {
        val next = (index + 1) % flat.size
        // Vertices with a left-to-right top edge face the camera in this projection.
        if (roof[index].x < roof[next].x) {
            val tone = if (roof[index].y > roof[next].y) palette.front else palette.side
            val face = polygon(listOf(roof[index], roof[next], base[next], base[index]))
            val litEdge = (roof[index] + roof[next]) / 2f
            drawPath(face, Brush.verticalGradient(
                listOf(lerp(tone, palette.top, .16f), tone, lerp(tone, Color(0xFF182840), .26f)),
                startY = litEdge.y, endY = litEdge.y + (top - bottom).coerceAtLeast(.01f) * view.scale,
            ), alpha = alpha)
        }
    }
    val outline = polygon(roof)
    drawPath(outline, Brush.linearGradient(
        listOf(lerp(palette.top, Color.White, .11f), palette.top, lerp(palette.top, palette.front, .20f)),
        start = roof.minBy { it.y }, end = roof.maxBy { it.y } + Offset(view.scale * .01f, view.scale * .01f),
    ), alpha = alpha)
    drawPath(outline, Color.White, alpha = alpha * .35f, style = Stroke(view.scale * .012f))
    return roof
}

private fun DrawScope.roundPlatform(
    view: IsoView, center: GroundPoint, radius: Float, top: Float, bottom: Float, colors: Palette, alpha: Float,
) {
    val arc = (0..24).map { index ->
        val angle = (index * 2.0 * PI / 24).toFloat()
        center + GroundPoint(cos(angle) * radius, sin(angle) * radius)
    }
    val rim = arc.map { view.point(it, top) }
    val base = arc.map { view.point(it, bottom) }
    for (index in 0 until rim.lastIndex) {
        if (rim[index].x >= rim[index + 1].x) continue
        val light = (.5f + .5f * cos((index + .5f) * PI.toFloat() / 12f + .32f))
        val tint = lerp(colors.side, colors.front, light)
        val edgeY = (rim[index].y + rim[index + 1].y) * .5f
        drawPath(polygon(listOf(rim[index], rim[index + 1], base[index + 1], base[index])),
            Brush.verticalGradient(listOf(tint, lerp(tint, Color(0xFF182840), .28f)),
                edgeY, edgeY + (top - bottom).coerceAtLeast(.01f) * view.scale), alpha = alpha)
    }
    val cap = polygon(rim)
    val highlight = view.point(center, top) - Offset(radius * view.scale * .5f, radius * view.scale * .2f)
    drawPath(cap, Brush.radialGradient(
        listOf(lerp(colors.top, Color.White, .14f), colors.top, lerp(colors.top, colors.front, .29f)),
        highlight, radius * view.scale * 1.6f,
    ), alpha = alpha)
    drawPath(cap, Color.White, alpha = alpha * .30f, style = Stroke(view.scale * .014f))
}

internal fun DrawScope.drawJumpScene(game: JumpGame, scoreText: TextMeasurer) {
    val scale = minOf(size.width / 6.25f, size.height / 6.8f)
    if (scale <= 0f) return
    val focus = game.camera
    val view = IsoView(
        Offset(size.width * .5f - (focus.x - focus.z) * .8660254f * scale,
            size.height * .69f + (focus.x + focus.z) * .5f * scale),
        scale,
    )
    drawCampusBackdrop(game, scale)

    val pads = listOfNotNull(game.previous, game.current) + game.next
    val standing = game.phase != JumpPhase.AIRBORNE && game.phase != JumpPhase.FALLING && game.phase != JumpPhase.FINISHED
    val currentTop = platformTop(game, game.current)
    val footLevel = if (standing && game.current.kind == PlatformKind.BOUNCE) {
        membraneHeight(game, game.current, game.position)
    } else currentTop
    val drawCharacter = { drawRobot(game, view, footLevel) }

    for (pad in pads) {
        val shadow = view.point(pad.position(game.time), -.72f)
        val alpha = .24f * platformOpacity(pad, game.time)
        drawOval(Color(0xFF182D3D).copy(alpha = alpha),
            shadow - Offset(scale * pad.half, scale * pad.half / 2), Size(scale * pad.half * 2, scale * pad.half))
    }

    var characterDrawn = false
    for (pad in pads.sortedByDescending { it.position(game.time).let { center -> center.x + center.z } }) {
        val center = pad.position(game.time)
        if (!characterDrawn && pad !== game.current && center.x + center.z < game.position.x + game.position.z) {
            drawCharacter()
            characterDrawn = true
        }
        val alpha = platformOpacity(pad, game.time)
        val top = platformTop(game, pad)
        if (game.fracture?.platform === pad) continue
        val color = palette(pad.kind)
        val base = Palette(color.front, color.front, color.side)
        if (pad.kind == PlatformKind.SPRING) {
            drawSpring(view, center, pad.half, top, color)
        } else if (pad.kind == PlatformKind.PLAIN || pad.kind == PlatformKind.FRAGILE) {
            block(view, center, pad.half * .75f, -.22f, -.43f, base, bevel = pad.half * .15f)
            block(view, center, pad.half * .93f, top - .09f, -.28f, base, bevel = pad.half * .12f)
            block(view, center, pad.half, top, top - .11f, color, bevel = pad.half * .10f)
            if (pad.kind == PlatformKind.PLAIN) drawDeckDetails(view, center, pad.half, top, color)
        } else {
            drawSpecialPlatform(game, pad, view, center, top, color, alpha)
        }
        if (pad.kind == PlatformKind.FRAGILE) {
            drawCracks(game, pad, view, center, top, color.side)
        }
        drawIceTrail(game, pad, view, top)
        drawPortalPulse(game, pad, view, top)
        drawContactEffects(game, pad, view, top)
        drawRobotShadow(game, pad, view, top)
        val marker = view.point(center, top)
        val radius = scale * pad.half * .32f
        val marked = pad === game.target
        if ((marked && pad.solid(game.time)) || pad.kind == PlatformKind.PLAIN) drawOval(
            if (marked) Color(0xFFF6FFDD).copy(alpha = alpha * .95f) else color.side.copy(alpha = alpha * .38f),
            marker - Offset(radius, radius * .52f),
            Size(radius * 2, radius * 1.04f),
            style = Stroke(scale * if (marked) .024f else .014f),
        )
        if (pad === game.current && standing && !characterDrawn) {
            drawCharacter()
            characterDrawn = true
        }
    }
    if (!characterDrawn) drawCharacter()
    drawFracture(game, view)
    drawScoreGain(game, view, scoreText)
}

private fun DrawScope.drawScoreGain(game: JumpGame, view: IsoView, text: TextMeasurer) {
    val reward = game.reward ?: return
    val elapsed = game.time - reward.contact.time
    if (elapsed >= .9f) return
    val progress = (elapsed / .9f).coerceIn(0f, 1f)
    val alpha = ((1f - progress) * 2.5f).coerceAtMost(1f)
    val layout = text.measure("+${reward.amount}", style = TextStyle(
        fontSize = (view.scale / density * .33f).coerceIn(18f, 27f).sp,
        fontWeight = FontWeight.Black,
    ))
    val point = view.point(reward.contact.position, .78f + .56f * progress)
    val label = Offset(
        (point.x - layout.size.width / 2f).coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)),
        (point.y - layout.size.height / 2f).coerceIn(0f, (size.height - layout.size.height).coerceAtLeast(0f)),
    )
    val tint = if (reward.contact.centered) Color(0xFFFFDF8E) else Color(0xFFEAFFFA)
    drawText(layout, color = Color(0xFF183046), topLeft = label + Offset(1.5f, 2.5f), alpha = alpha * .9f)
    drawText(layout, color = tint, topLeft = label, alpha = alpha)
}

private fun DrawScope.drawDeckDetails(view: IsoView, center: GroundPoint, half: Float, top: Float, color: Palette) {
    val inset = half * .78f
    val corners = listOf(
        GroundPoint(-inset, -inset), GroundPoint(inset, -inset),
        GroundPoint(inset, inset), GroundPoint(-inset, inset),
    )
    val surface = polygon(corners.map { view.point(center + it, top) })
    drawPath(surface, lerp(color.top, Color.White, .26f), alpha = .55f)
    drawPath(surface, color.side, alpha = .28f, style = Stroke(view.scale * .016f))
    for (corner in corners) {
        val rivet = view.point(center + corner, top)
        drawCircle(color.side, view.scale * .027f, rivet)
        drawCircle(color.top, view.scale * .015f, rivet - Offset(view.scale * .003f, view.scale * .004f))
    }
    for (side in listOf(-1f, 1f)) {
        val front = view.point(center + GroundPoint(-half, -half * .39f * side), top - .065f)
        drawCircle(Color(0xFFA8F1DE), view.scale * .018f, front)
    }
}

private fun platformTop(game: JumpGame, pad: JumpPlatform): Float {
    val charge = if (pad === game.current) game.charge else 0f
    val launch = game.takeoff
    val release = if (launch != null && launch.platform === pad) (1f - (game.time - launch.time) / .18f).coerceIn(0f, 1f) else 0f
    val landing = game.touchdown
    val impact = if (landing != null && landing.platform === pad) (1f - (game.time - landing.time) / .18f).coerceIn(0f, 1f) else 0f
    if (pad.kind == PlatformKind.BOUNCE) return 0f
    val travel = if (pad.kind == PlatformKind.SPRING) .19f else .075f
    return -travel * maxOf(charge, release * .72f, impact * .42f)
}

private fun DrawScope.drawSpring(view: IsoView, center: GroundPoint, half: Float, top: Float, color: Palette) {
    val steel = Palette(Color(0xFF52697A), Color(0xFF384C60), Color(0xFF28394D))
    block(view, center, half * .88f, -.38f, -.51f, steel, bevel = half * .18f)
    val path = Path()
    for (step in 0..72) {
        val fraction = step / 72f
        val angle = fraction * 8f * PI.toFloat()
        val point = view.point(center + GroundPoint(cos(angle), sin(angle)) * (half * .44f),
            -.38f + (top + .29f) * fraction)
        if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    drawPath(path, steel.side, style = Stroke(view.scale * .064f))
    drawPath(path, Color(0xFFFFC46C), style = Stroke(view.scale * .033f))
    block(view, center, half, top, top - .095f, color, bevel = half * .16f)
    block(view, center, half * .65f, top + .002f, top, steel, bevel = half * .17f)
}

private fun DrawScope.drawCracks(game: JumpGame, pad: JumpPlatform, view: IsoView, center: GroundPoint, top: Float, ink: Color) {
    val landing = game.touchdown?.takeIf { it.platform === pad }
    val contact = landing?.position ?: center
    val age = landing?.let { game.time - it.time } ?: 0f
    val progress = (.24f + age * .38f).coerceAtMost(1f)
    for (ray in 0..4) {
        val a = .22f + ray * 1.2566f
        val direction = GroundPoint(cos(a), sin(a))
        var from = view.point(contact, top)
        for (step in 1..4) {
            val offset = direction * (pad.half * progress * step / 4f) +
                GroundPoint(direction.z, -direction.x) * (if (step % 2 == 0) -.027f else .027f)
            val p = contact + offset - center
            val limit = pad.half * .86f
            val to = view.point(center + GroundPoint(p.x.coerceIn(-limit, limit), p.z.coerceIn(-limit, limit)), top)
            drawLine(ink, from, to, view.scale * (.022f - step * .002f))
            from = to
        }
    }
}

private fun DrawScope.drawFracture(game: JumpGame, view: IsoView) {
    val hit = game.fracture ?: return
    val age = game.time - hit.time
    if (age > .7f) return
    val half = hit.platform.half
    val colors = palette(PlatformKind.FRAGILE)
    for (row in -1..1) {
        for (column in -1..1) {
            val start = hit.platform.center + GroundPoint(row * half * .62f, column * half * .62f)
            val point = start + (start - hit.position) * (age * 1.3f)
            val top = -3.8f * age * age + .22f * age * (column - row)
            block(view, point, half * .28f, top, top - .13f, colors,
                angle = age * (row + column), alpha = (1f - age / .7f).coerceIn(0f, 1f), bevel = half * .07f)
        }
    }
}

private fun DrawScope.drawRobotShadow(game: JumpGame, pad: JumpPlatform, view: IsoView, top: Float) {
    if (game.height < -.02f || !pad.solid(game.time) || pad.clearance(game.position, game.time) < 0f ||
        game.phase == JumpPhase.FALLING || game.phase == JumpPhase.FINISHED) return
    val height = game.height.coerceAtLeast(0f)
    val span = view.scale * (.42f + height * .12f)
    val shadowTop = if (pad.kind == PlatformKind.BOUNCE) membraneHeight(game, pad, game.position) else top
    val center = view.point(game.position, shadowTop)
    drawOval(Color(0xFF193146).copy(alpha = .33f / (1f + height)),
        center - Offset(span / 2f, span / 4f), Size(span, span / 2f))
}

private fun DrawScope.drawContactEffects(game: JumpGame, pad: JumpPlatform, view: IsoView, top: Float) {
    val launch = game.takeoff
    val age = launch?.let { game.time - it.time } ?: 1f
    if (launch != null && launch.platform === pad && age < .37f) {
        for (index in 0..7) {
            val angle = index * PI.toFloat() / 4f
            val travel = GroundPoint(cos(angle), sin(angle)) * (.14f + age * (.9f + index % 3 * .16f))
            drawCircle(Color(0xFFFFE1AC).copy(alpha = (1f - age / .37f) * .75f),
                view.scale * (.014f + .004f * (index % 3)), view.point(launch.position + travel, top + age * .42f))
        }
    }
    val hit = game.touchdown ?: return
    val impactAge = game.time - hit.time
    if (hit.platform !== pad || impactAge >= .33f) return
    val radius = view.scale * (.07f + impactAge * (if (hit.centered) 1.04f else .58f))
    val center = view.point(hit.position, top)
    val tint = if (hit.centered) Color(0xFFFFDB84) else Color(0xFFE3FFF3)
    drawOval(tint.copy(alpha = (1f - impactAge / .33f) * .85f),
        center - Offset(radius, radius * .5f), Size(radius * 2f, radius), style = Stroke(view.scale * .023f))
}

private fun DrawScope.drawRobot(game: JumpGame, view: IsoView, top: Float) {
    val scale = view.scale
    val aim = game.aimPoint - game.position
    val facing = if (aim.x >= aim.z) 1f else -1f
    val impactAge = game.touchdown?.let { game.time - it.time } ?: 1f
    val airborne = game.phase == JumpPhase.AIRBORNE
    val impact = if (!airborne && impactAge < .45f) {
        exp(-impactAge * 10f) * cos(impactAge * 24f)
    } else 0f
    val charge = game.charge
    val flightProgress = game.flightProgress
    val flight = sin(flightProgress * PI.toFloat())
    val push = if (airborne) (1f - flightProgress / .23f).coerceAtLeast(0f) else 0f
    val edge = game.edgeContact?.takeIf { game.time - it.time < .23f && game.phase == JumpPhase.FALLING }
    val pivot = edge?.let {
        val offset = game.position - it.platform.position(game.time)
        val clearance = it.platform.clearance(game.position, game.time)
        game.position + offset * (clearance / offset.length().coerceAtLeast(.01f))
    } ?: game.position
    val feet = view.point(game.position, (if (game.phase == JumpPhase.AIRBORNE) 0f else top) + game.height)
    val boot = Palette(Color(0xFF9BD7D0), Color(0xFF43898F), Color(0xFF245769))
    val shell = Palette(Color(0xFFFFDF9A), Color(0xFFCC8C51), Color(0xFF985742))
    if (charge > .38f) {
        for (index in 0..6) {
            val angle = index * .8976f
            val cycle = (game.time * 2.5f + index * .37f) % 1f
            val radius = (.48f - cycle * .34f) * scale
            drawCircle(Color(0xFFBDFBF5).copy(alpha = sin(cycle * PI.toFloat()) * charge * .68f),
                scale * .017f, feet + Offset(cos(angle) * radius, sin(angle) * radius * .48f))
        }
    }
    rotate(game.tilt, pivot = if (edge == null) feet else view.point(pivot)) {
        val footHeight = (feet.y - view.point(game.position).y) / -scale
        val lean = charge * .068f + flight * .055f + push * .043f
        val hip = feet + Offset(facing * lean, -.27f + charge * .115f + impact * .084f - push * .062f) * scale
        for (side in listOf(-1f, 1f)) {
            val foot = game.position + GroundPoint(side * .095f, -side * .095f)
            val lift = if (side == facing) flight * .10f else flight * .045f
            val ankle = view.point(foot, footHeight + .07f + lift)
            val knee = (hip + ankle) * .5f + Offset(facing * (.035f + charge * .095f), .018f) * scale
            drawLine(boot.side, ankle, knee, scale * .056f)
            drawLine(boot.front, knee, hip, scale * .062f)
            drawCircle(boot.top, scale * .029f, knee)
            val sole = Palette(boot.front, boot.side, Color(0xFF16394E))
            val contact = footHeight + lift
            block(view, foot, .083f, contact + .025f, contact, sole, bevel = .027f)
            block(view, foot, .073f, contact + .086f, contact + .025f, boot, bevel = .025f)
        }
        drawRobotArm(hip, -facing, scale, charge, flight, boot)
        drawRobotTorso(hip, facing, scale, charge, impact, shell, boot)
        drawRobotArm(hip, facing, scale, charge, flight, boot)
        val head = hip + Offset(facing * (.035f + charge * .064f + flight * .05f),
            -.237f + charge * .064f + impact * .025f - push * .045f) * scale
        val helmet = Size(scale * .46f, scale * .35f)
        val helmetOrigin = head - Offset(helmet.width / 2f, helmet.height / 2f)
        val light = lerp(shell.top, Color(0xFFF9B86F), charge)
        drawOval(Brush.radialGradient(listOf(Color(0xFFFFF4CA), light, shell.side),
            head - Offset(scale * .09f, scale * .12f), scale * .36f), helmetOrigin, helmet)
        val hinge = head + Offset(-facing * scale * .174f, scale * .031f)
        drawCircle(shell.side, scale * .054f, hinge)
        drawCircle(shell.top, scale * .038f, hinge - Offset(scale * .008f, scale * .011f))
        drawCircle(boot.side, scale * .019f, hinge)
        val visor = Size(scale * .273f, scale * .133f)
        val panel = head + Offset(facing * scale * .064f - visor.width / 2f, -visor.height * .25f)
        drawOval(Brush.verticalGradient(listOf(Color(0xFF407283), Color(0xFF162D43)),
            startY = panel.y, endY = panel.y + visor.height), panel, visor)
        drawOval(Color(0xFF73CDC9), panel, visor, style = Stroke(scale * .011f))
        drawLine(Color(0xFFB2FFEE).copy(alpha = .52f), panel + Offset(visor.width * .22f, visor.height * .25f),
            panel + Offset(visor.width * .52f, visor.height * .14f), scale * .009f, cap = StrokeCap.Round)
        for (eye in 1..2) {
            val eyeCenter = panel + Offset(visor.width * eye / 3f, visor.height * .47f)
            drawRoundRect(Color(0xFFBAFCEA), eyeCenter - Offset(scale * .012f, scale * .023f),
                Size(scale * .024f, scale * .046f), CornerRadius(scale * .009f))
        }
    }
}

private fun DrawScope.drawRobotTorso(
    hip: Offset, facing: Float, scale: Float, charge: Float, impact: Float, shell: Palette, joint: Palette,
) {
    val width = 1f + charge * .16f + impact * .10f
    val height = 1f - charge * .18f - impact * .11f
    fun point(x: Float, y: Float) = hip + Offset(facing * x * width, y * height) * scale
    val neck = point(.045f, -.155f)
    drawLine(joint.side, neck, point(.062f, -.225f), scale * .093f, cap = StrokeCap.Round)
    val edge = point(.121f, -.142f)
    val corner = point(.164f, -.04f)
    val lowerEdge = point(.075f, .083f)
    val back = point(-.142f, -.09f)
    val rearFoot = point(-.082f, .073f)
    val seam = point(-.016f, .105f)

    drawPath(polygon(listOf(back, edge, corner, point(-.054f, -.009f))), shell.top)
    drawPath(polygon(listOf(back, point(-.054f, -.009f), seam, rearFoot)), shell.side)
    val armor = polygon(listOf(point(-.054f, -.009f), corner, lowerEdge, seam))
    drawPath(armor, Brush.linearGradient(listOf(shell.top, shell.front, shell.side),
        start = corner, end = seam))
    drawLine(shell.top, edge, corner, scale * .014f, cap = StrokeCap.Round)
    val light = point(.071f, .024f)
    drawCircle(joint.side, scale * .034f, light)
    drawCircle(lerp(joint.top, Color(0xFFFFE696), charge), scale * .018f, light)
}

private fun DrawScope.drawRobotArm(hip: Offset, side: Float, scale: Float, charge: Float, flight: Float, shell: Palette) {
    val shoulder = hip + Offset(side * .144f, -.075f) * scale
    val elbow = hip + Offset(side * (.20f + flight * .05f), .024f - flight * .045f) * scale
    val hand = elbow + Offset(side * (.016f + charge * .039f), .070f - charge * .101f - flight * .16f) * scale
    drawLine(shell.side, shoulder, elbow, scale * .063f, cap = StrokeCap.Round)
    drawLine(shell.front, elbow, hand, scale * .067f, cap = StrokeCap.Round)
    drawCircle(shell.top, scale * .028f, hand - Offset(scale * .007f, scale * .009f))
}

private fun platformOpacity(pad: JumpPlatform, time: Float): Float =
    .16f + pad.phaseStrength(time) * .84f

private fun DrawScope.drawSpecialPlatform(
    game: JumpGame, pad: JumpPlatform, view: IsoView, center: GroundPoint, top: Float,
    color: Palette, alpha: Float,
) {
    val half = pad.half
    val steel = Palette(Color(0xFF52728A), Color(0xFF354D68), Color(0xFF263951))
    val rim = Palette(color.front, color.side, steel.side)
    when (pad.kind) {
        PlatformKind.ICE -> {
            block(view, center, half * .92f, -.16f, -.38f, steel, bevel = half * .14f)
            block(view, center, half * .96f, top - .095f, -.23f, rim, bevel = half * .16f)
            block(view, center, half, top, top - .13f, color, alpha = .91f, bevel = half * .17f)
            val glass = polygon(listOf(
                view.point(center + GroundPoint(-half * .83f, -half * .35f), top),
                view.point(center + GroundPoint(half * .56f, half * .83f), top),
                view.point(center + GroundPoint(half * .8f, half * .83f), top),
                view.point(center + GroundPoint(-half * .83f, -half * .69f), top),
            ))
            drawPath(glass, Color.White.copy(alpha = .43f))
        }
        PlatformKind.MOVING -> {
            for (side in listOf(-1f, 1f)) {
                val rail = pad.center + GroundPoint(0f, side * half * .52f)
                val span = GroundPoint(half + .26f, 0f)
                val start = view.point(rail - span, -.34f)
                val end = view.point(rail + span, -.34f)
                drawLine(steel.side, start, end, view.scale * .084f)
                drawLine(color.top, start, end, view.scale * .023f)
                for (cap in listOf(-1f, 1f)) {
                    block(view, rail + span * cap, .051f, -.31f, -.43f, steel)
                }
            }
            block(view, center, half * .67f, top - .09f, -.33f, steel, bevel = half * .20f)
            block(view, center, half, top, top - .13f, color, bevel = half * .18f)
        }
        PlatformKind.TURNING -> {
            roundPlatform(view, center, half * .70f, -.32f, -.46f, steel, 1f)
            roundPlatform(view, center, half * .34f, top - .11f, -.32f, rim, 1f)
            val angle = pad.angle(game.time)
            block(view, center, half, top, top - .14f, color, angle)
            val tip = GroundPoint(cos(angle), sin(angle))
            val side = GroundPoint(-tip.z, tip.x)
            drawPath(polygon(listOf(
                view.point(center + tip * (half * .94f), top),
                view.point(center + tip * (half * .43f) + side * (half * .24f), top),
                view.point(center + tip * (half * .43f) - side * (half * .24f), top),
            )), steel.front)
        }
        PlatformKind.PHANTOM -> {
            if (pad.solid(game.time)) {
                block(view, center, half * .84f, top - .12f, -.31f, rim, alpha = alpha * .72f, bevel = half * .18f)
                block(view, center, half, top, top - .12f, color, alpha = alpha, bevel = half * .17f)
            }
            val corners = listOf(GroundPoint(-half, -half), GroundPoint(half, -half),
                GroundPoint(half, half), GroundPoint(-half, half))
            val outline = polygon(corners.map { view.point(center + it, top) })
            val strength = pad.phaseStrength(game.time)
            if (strength < .98f) {
                val rimAlpha = (1f - strength) * (.48f + .18f * sin(game.time * 11f))
                drawPath(outline, Color(0xFFCBC8FF), alpha = rimAlpha, style = Stroke(view.scale * .047f))
                val underside = polygon(corners.map { view.point(center + it, top - .12f) })
                drawPath(underside, color.top, alpha = rimAlpha * .52f, style = Stroke(view.scale * .014f))
                for (corner in corners) {
                    drawLine(color.top, view.point(center + corner, top), view.point(center + corner, top - .12f),
                        view.scale * .012f, alpha = rimAlpha * .52f)
                }
            }
            drawPath(outline, color.top, alpha = if (pad.solid(game.time)) .84f else .42f,
                style = Stroke(view.scale * .021f))
        }
        PlatformKind.PORTAL -> {
            roundPlatform(view, center, half * .88f, top - .10f, -.39f, steel, 1f)
            roundPlatform(view, center, half, top, top - .12f, color, 1f)
            roundPlatform(view, center, half * .67f, top + .003f, top, steel, 1f)
            val radius = half * (.54f + sin(game.time * 3.3f) * .07f)
            groundRing(view, center, top + .01f, radius, Color(0xFF9AF5F7).copy(alpha = .73f), .023f)
            groundRing(view, center, top + .012f, radius * .63f, Color(0xFF799FF9).copy(alpha = .58f), .016f)
        }
        PlatformKind.BOUNCE -> {
            for (index in 0..3) {
                val angle = index * PI.toFloat() * .5f
                val foot = center + GroundPoint(cos(angle), sin(angle)) * (half * .72f)
                block(view, foot, half * .15f, -.04f, -.36f, steel, bevel = half * .07f)
            }
            roundPlatform(view, center, half, top, -.086f, color, 1f)
            roundPlatform(view, center, half * .79f, top + .002f, top, steel, 1f)
            val width = half * .75f
            for (axis in 0..1) {
                for (line in -3..3) {
                    val side = line * width / 4f
                    val reach = kotlin.math.sqrt(width * width - side * side)
                    val path = Path()
                    for (step in 0..12) {
                        val along = reach * (step / 6f - 1f)
                        val point = center + if (axis == 0) GroundPoint(side, along) else GroundPoint(along, side)
                        val next = view.point(point, .008f + membraneHeight(game, pad, point))
                        if (step == 0) path.moveTo(next.x, next.y) else path.lineTo(next.x, next.y)
                    }
                    drawPath(path, color.top, alpha = .77f, style = Stroke(view.scale * .012f))
                }
            }
            groundRing(view, center, top + .01f, half * .84f, color.top, .026f)
        }
        PlatformKind.PLAIN, PlatformKind.SPRING, PlatformKind.FRAGILE -> Unit
    }
}

private fun membraneHeight(game: JumpGame, pad: JumpPlatform, point: GroundPoint): Float {
    val hit = game.touchdown ?: return 0f
    if (hit.platform !== pad) return 0f
    val progress = ((game.time - hit.time) / .28f).coerceIn(0f, 1f)
    val reach = (1f - (point - hit.position).length() / (pad.half * .9f)).coerceIn(0f, 1f)
    val rim = ((pad.half * .84f - (point - pad.center).length()) / (pad.half * .24f)).coerceIn(0f, 1f)
    return -.14f * sin(progress * PI.toFloat()) * reach * rim
}

private fun DrawScope.groundRing(
    view: IsoView, position: GroundPoint, top: Float, radius: Float, tint: Color, lineWidth: Float,
) {
    val center = view.point(position, top)
    val span = radius * view.scale
    drawOval(tint, center - Offset(span, span * .5f), Size(span * 2f, span),
        style = Stroke(view.scale * lineWidth))
}

private fun DrawScope.drawPortalPulse(game: JumpGame, pad: JumpPlatform, view: IsoView, top: Float) {
    val entry = game.touchdown
    val exit = game.portalExit ?: return
    val elapsed = game.time - exit.time
    if (elapsed >= .45f) return
    val effect = when {
        pad === exit.platform -> exit
        entry != null && entry.platform === pad && entry.time == exit.time -> entry
        else -> return
    }
    val progress = (elapsed / .45f).coerceIn(0f, 1f)
    val radius = if (effect === exit) .13f + progress * .58f else .61f - progress * .50f
    val glow = Color(0xFF9BF9FF).copy(alpha = .90f * (1f - progress))
    for (ring in 0..2) {
        groundRing(view, effect.position, top + ring * .095f, radius, glow, .022f)
    }
}

private fun DrawScope.drawIceTrail(game: JumpGame, pad: JumpPlatform, view: IsoView, top: Float) {
    val start = game.touchdown ?: return
    val end = game.iceExit ?: return
    if (pad.kind != PlatformKind.ICE || start.platform !== pad || end.platform !== pad || end.time < start.time) return
    val opacity = (1f - (game.time - end.time) / .65f).coerceIn(0f, 1f)
    if (opacity <= 0f) return
    val delta = end.position - start.position
    val length = delta.length()
    if (length <= .01f) return
    val offset = GroundPoint(delta.z, -delta.x) * (.073f / length)
    for (side in listOf(-1f, 1f)) {
        val foot = offset * side
        drawLine(Color.White.copy(alpha = opacity * .84f),
            view.point(start.position + foot, top + .006f), view.point(end.position + foot, top + .006f),
            view.scale * .022f)
    }
}

private fun DrawScope.drawCampusBackdrop(game: JumpGame, scale: Float) {
    val cycle = (game.time % 90f) / 90f
    val night = ((1f - cos(cycle * 2f * PI.toFloat())) * .72f).coerceIn(0f, 1f)
    val warmth = sin(cycle * 2f * PI.toFloat()).coerceAtLeast(0f) * (1f - night)
    val nightSky = Color(0xFF122343)
    val skyline = lerp(lerp(Color(0xFFC6E5D1), Color(0xFFFFB88D), warmth), Color(0xFF314266), night)
    val sky = lerp(Color(0xFF529AAE), nightSky, night)
    val ground = lerp(Color(0xFF527E82), Color(0xFF243550), night)
    drawRect(Brush.verticalGradient(0f to sky, .43f to skyline, 1f to ground))

    val horizon = size.height * .37f
    if (night > .15f) {
        for (index in 0..28) {
            val x = size.width * ((index * 47 + 13) % 197) / 197f
            val y = horizon * ((index * 67 + 19) % 109) / 130f
            val pulse = .76f + sin(game.time * .8f + index) * .24f
            drawCircle(Color(0xFFE3F3FF).copy(alpha = night * pulse * .68f),
                scale * (.009f + index % 3 * .004f), Offset(x, y))
        }
    }
    val sun = Offset(size.width * (.18f + .25f * cycle), horizon * (.35f + warmth * .34f))
    val sunGlow = Color(0xFFFFE8B5).copy(alpha = (1f - night) * .46f)
    if (night < 1f) {
        drawCircle(Brush.radialGradient(listOf(sunGlow, Color.Transparent), sun, scale * .64f),
            radius = scale * .64f, center = sun)
        drawCircle(Color(0xFFFFF2C9).copy(alpha = (1f - night) * .92f), scale * .17f, sun)
    }
    if (night > .15f) {
        val moon = Offset(size.width * .78f, horizon * .45f)
        drawCircle(Color(0xFFDCE8FF).copy(alpha = night * .88f), scale * .14f, moon)
    }

    val drift = (game.camera.x - game.camera.z) * scale
    val hillInk = lerp(Color(0xFF7FA9A7), Color(0xFF293A5B), night)
    val hillWidth = scale * 2.12f
    val hillShift = ((drift * .047f) % hillWidth + hillWidth) % hillWidth
    for (index in -1..(size.width / hillWidth).toInt() + 1) {
        val x = index * hillWidth - hillShift
        val ridge = polygon(listOf(Offset(x, horizon),
            Offset(x + hillWidth * .25f, horizon - scale * .30f),
            Offset(x + hillWidth * .55f, horizon - scale * .13f),
            Offset(x + hillWidth, horizon), Offset(x + hillWidth, horizon + scale * .54f),
            Offset(x, horizon + scale * .54f)))
        drawPath(ridge, hillInk)
    }

    val buildingInk = lerp(Color(0xFF658D92), Color(0xFF283954), night)
    val trim = lerp(Color(0xFF96AD9F), Color(0xFF53617D), night)
    val window = lerp(Color(0xFF8AA8A4), Color(0xFFC2A875), night)
    val span = scale * 3.45f
    val shift = ((drift * .095f) % span + span) % span
    val lane = horizon + scale * .48f
    for (index in -1..(size.width / span).toInt() + 1) {
        val x = index * span - shift
        val wall = lane - scale * .47f
        drawRect(buildingInk, Offset(x + scale * .24f, wall), Size(scale * 1.84f, scale * .47f))
        drawRect(trim, Offset(x + scale * .18f, wall), Size(scale * 1.97f, scale * .047f))
        for (column in 0..6) {
            val columnX = x + scale * (.32f + column * .24f)
            drawRect(window, Offset(columnX, wall + scale * .13f), Size(scale * .09f, scale * .17f))
        }
        val tower = Offset(x + scale * 1.09f, wall - scale * .31f)
        drawRect(buildingInk, tower, Size(scale * .36f, scale * .78f))
        drawPath(polygon(listOf(tower - Offset(scale * .055f, 0f),
            tower + Offset(scale * .18f, -scale * .15f),
            tower + Offset(scale * .415f, 0f))), trim)
        drawCircle(window, scale * .055f, tower + Offset(scale * .18f, scale * .13f))
        for (tree in 0..2) {
            val treeX = x + scale * (2.23f + tree * .32f)
            val treeY = lane - scale * (.22f + (tree % 2) * .11f)
            drawLine(buildingInk, Offset(treeX, treeY), Offset(treeX, lane), scale * .035f)
            drawCircle(lerp(Color(0xFF5C8F88), Color(0xFF31526A), night),
                scale * .17f, Offset(treeX, treeY))
        }
    }
    drawRect(Brush.verticalGradient(
        listOf(ground, ground.copy(alpha = .16f), Color.Transparent), startY = lane, endY = lane + scale * 1.07f),
        Offset(0f, lane), Size(size.width, scale * 1.07f))
}
