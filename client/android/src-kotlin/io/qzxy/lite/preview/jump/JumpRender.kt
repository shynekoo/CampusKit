// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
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
    val flat = corners.map { p ->
        center + GroundPoint(p.x * cos(angle) - p.z * sin(angle), p.x * sin(angle) + p.z * cos(angle))
    }
    val roof = flat.map { view.point(it, top) }
    val base = flat.map { view.point(it, bottom) }
    for (index in flat.indices) {
        val next = (index + 1) % flat.size
        // Vertices with a left-to-right top edge face the camera in this projection.
        if (roof[index].x < roof[next].x) {
            val tone = if (roof[index].y > roof[next].y) palette.front else palette.side
            drawPath(polygon(listOf(roof[index], roof[next], base[next], base[index])), tone, alpha = alpha)
        }
    }
    val outline = polygon(roof)
    drawPath(outline, palette.top, alpha = alpha)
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
        drawPath(polygon(listOf(rim[index], rim[index + 1], base[index + 1], base[index])),
            if (rim[index].y > rim[index + 1].y) colors.front else colors.side, alpha = alpha)
    }
    drawPath(polygon(rim), colors.top, alpha = alpha)
    drawPath(polygon(rim), Color.White, alpha = alpha * .30f, style = Stroke(view.scale * .014f))
}

private fun DrawScope.platformDetails(
    pad: JumpPlatform, view: IsoView, center: GroundPoint, top: Float, colors: Palette, alpha: Float,
) {
    val mark = colors.side.copy(alpha = alpha * .76f)
    val width = view.scale * .023f
    val reach = pad.half * .64f
    fun point(x: Float, z: Float) = view.point(center + GroundPoint(x * reach, z * reach), top)
    fun line(x1: Float, z1: Float, x2: Float, z2: Float) =
        drawLine(mark, point(x1, z1), point(x2, z2), strokeWidth = width)
    val middle = point(0f, 0f)
    fun ring(radius: Float) {
        val r = view.scale * reach * radius
        drawOval(mark, middle - Offset(r, r * .57f), Size(r * 2f, r * 1.14f), style = Stroke(width))
    }

    when (pad.kind) {
        PlatformKind.PLAIN -> Unit
        PlatformKind.ICE -> {
            line(-.8f, 0f, .8f, 0f)
            line(0f, -.8f, 0f, .8f)
            line(-.48f, -.48f, .48f, .48f)
            line(-.48f, .48f, .48f, -.48f)
        }
        PlatformKind.FRAGILE -> Unit
        PlatformKind.MOVING -> {
            line(-.85f, 0f, .85f, 0f)
            line(-.85f, 0f, -.52f, -.3f)
            line(-.85f, 0f, -.52f, .3f)
            line(.85f, 0f, .52f, -.3f)
            line(.85f, 0f, .52f, .3f)
        }
        PlatformKind.SPRING -> Unit
        PlatformKind.TURNING -> {
            ring(.8f)
            line(.24f, -.62f, .68f, -.43f)
            line(.68f, -.43f, .68f, -.86f)
        }
        PlatformKind.PHANTOM -> {
            drawCircle(mark, width * 1.35f, point(-.25f, -.1f))
            drawCircle(mark, width * 1.35f, point(.1f, -.25f))
        }
        PlatformKind.PORTAL -> {
            ring(.86f)
            ring(.56f)
        }
        PlatformKind.BOUNCE -> {
            ring(.83f)
            ring(.35f)
            line(-.68f, 0f, -.36f, 0f)
            line(.36f, 0f, .68f, 0f)
        }
    }
}

internal fun DrawScope.drawJumpScene(game: JumpGame) {
    val scale = minOf(size.width / 6.25f, size.height / 6.8f)
    if (scale <= 0f) return
    val focus = game.camera
    val view = IsoView(
        Offset(size.width * .5f - (focus.x - focus.z) * .8660254f * scale,
            size.height * .69f + (focus.x + focus.z) * .5f * scale),
        scale,
    )
    drawRect(Brush.verticalGradient(listOf(Color(0xFF19314C), Color(0xFF365F6E), Color(0xFF839F92))))
    val floor = view.point(GroundPoint(0f, 0f), -1.1f)
    val floorOrigin = floor.y % (scale * .75f)
    for (index in 0..14) {
        val lineY = floorOrigin + index * scale * .75f
        if (lineY > size.height * .36f) {
            drawLine(Color.White.copy(alpha = .075f), Offset(0f, lineY), Offset(size.width, lineY), 1f)
        }
    }

    val pads = listOfNotNull(game.previous, game.current) + game.next
    val standing = game.phase != JumpPhase.AIRBORNE && game.phase != JumpPhase.FALLING && game.phase != JumpPhase.FINISHED
    val currentTop = platformTop(game, game.current)
    val drawCharacter = { drawRobot(game, view, currentTop) }

    for (pad in pads) {
        val shadow = view.point(pad.position(game.time), -.72f)
        val alpha = if (pad.solid(game.time) || pad === game.current) .24f else .08f
        drawOval(Color(0xFF182D3D).copy(alpha = alpha),
            shadow - Offset(scale * pad.half, scale * pad.half / 2), Size(scale * pad.half * 2, scale * pad.half))
    }

    var characterDrawn = false
    for (pad in pads.sortedByDescending { it.center.x + it.center.z }) {
        val center = pad.position(game.time)
        if (!characterDrawn && pad !== game.current && center.x + center.z < game.position.x + game.position.z) {
            drawCharacter()
            characterDrawn = true
        }
        val alpha = if (pad.solid(game.time) || pad === game.current) 1f else .28f
        val top = platformTop(game, pad)
        if (game.fracture?.platform === pad) continue
        val color = palette(pad.kind)
        val angle = pad.angle(game.time)
        val base = Palette(color.front, color.front, color.side)
        if (pad.kind == PlatformKind.SPRING) {
            drawSpring(view, center, pad.half, top, color)
        } else if (pad.kind == PlatformKind.PLAIN || pad.kind == PlatformKind.FRAGILE) {
            block(view, center, pad.half * .75f, -.22f, -.43f, base, bevel = pad.half * .15f)
            block(view, center, pad.half * .93f, top - .09f, -.28f, base, bevel = pad.half * .12f)
            block(view, center, pad.half, top, top - .11f, color, bevel = pad.half * .10f)
        } else if (pad.round) {
            roundPlatform(view, center, pad.half * .9f, top - .07f, -.46f, base, alpha)
            roundPlatform(view, center, pad.half, top, top - .09f, color, alpha)
        } else {
            block(view, center, pad.half * .88f, top - .075f, -.46f, base, angle, alpha)
            block(view, center, pad.half, top, top - .09f, color, angle, alpha)
        }
        if (pad.kind == PlatformKind.FRAGILE) {
            drawCracks(game, pad, view, center, top, color.side)
        } else if (pad.kind != PlatformKind.SPRING) {
            platformDetails(pad, view, center, top, color, alpha)
        }
        drawContactEffects(game, pad, view, top)
        drawRobotShadow(game, pad, view, top)
        val marker = view.point(center, top)
        val radius = scale * pad.half * .32f
        val marked = pad === game.target
        if (marked || pad.kind == PlatformKind.PLAIN) drawOval(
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
}

private fun platformTop(game: JumpGame, pad: JumpPlatform): Float {
    val charge = if (pad === game.current) game.charge else 0f
    val launch = game.takeoff
    val release = if (launch != null && launch.platform === pad) (1f - (game.time - launch.time) / .18f).coerceIn(0f, 1f) else 0f
    val landing = game.touchdown
    val impact = if (landing != null && landing.platform === pad) (1f - (game.time - landing.time) / .18f).coerceIn(0f, 1f) else 0f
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
    val center = view.point(game.position, top)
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
    val impact = (1f - impactAge / .23f).coerceIn(0f, 1f)
    val charge = game.charge
    val flight = sin(game.flightProgress * PI.toFloat())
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
        val hip = feet + Offset(facing * (charge * .065f + flight * .035f), -.27f + charge * .115f + impact * .057f) * scale
        for (side in listOf(-1f, 1f)) {
            val foot = game.position + GroundPoint(side * .095f, -side * .095f)
            val lift = if (side == facing) flight * .10f else flight * .045f
            val ankle = view.point(foot, footHeight + .07f + lift)
            val knee = (hip + ankle) * .5f + Offset(facing * (.035f + charge * .095f), .018f) * scale
            drawLine(boot.side, ankle, knee, scale * .056f)
            drawLine(boot.front, knee, hip, scale * .062f)
            drawCircle(boot.top, scale * .029f, knee)
            block(view, foot, .07f, footHeight + .08f + lift, footHeight + lift, boot, bevel = .022f)
        }
        val body = Size(scale * .279f, scale * .187f)
        drawRoundRect(Brush.linearGradient(listOf(shell.top, shell.front, shell.side),
            hip - Offset(body.width / 2f, body.height), hip + Offset(body.width / 2f, .045f * scale)),
            hip - Offset(body.width / 2f, body.height * .64f), body, CornerRadius(scale * .052f))
        val head = hip + Offset(facing * (.025f + charge * .041f), -.215f + charge * .064f) * scale
        val helmet = Size(scale * .44f, scale * .34f)
        val helmetOrigin = head - Offset(helmet.width / 2f, helmet.height / 2f)
        val light = lerp(shell.top, Color(0xFFF9B86F), charge)
        drawOval(Brush.radialGradient(listOf(Color(0xFFFFF4CA), light, shell.side),
            head - Offset(scale * .09f, scale * .12f), scale * .36f), helmetOrigin, helmet)
        val visor = Size(scale * .259f, scale * .124f)
        val panel = head + Offset(facing * scale * .064f - visor.width / 2f, -visor.height * .25f)
        drawOval(Color(0xFF22465C), panel, visor)
        drawOval(Color(0xFF73CDC9), panel, visor, style = Stroke(scale * .011f))
        for (eye in 1..2) {
            val eyeCenter = panel + Offset(visor.width * eye / 3f, visor.height * .47f)
            drawRoundRect(Color(0xFFBAFCEA), eyeCenter - Offset(scale * .012f, scale * .023f),
                Size(scale * .024f, scale * .046f), CornerRadius(scale * .009f))
        }
    }
}
