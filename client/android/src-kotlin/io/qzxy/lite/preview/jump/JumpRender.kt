// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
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

internal fun DrawScope.drawJumpScene(game: JumpGame, scoreText: TextMeasurer, sparks: ImageBitmap) {
    val scale = minOf(size.width / 6.25f, size.height / 6.8f)
    if (scale <= 0f) return
    val focus = game.camera
    val view = IsoView(
        Offset(size.width * .5f - (focus.x - focus.z) * .8660254f * scale,
            size.height * .69f + (focus.x + focus.z) * .5f * scale),
        scale,
    )
    drawCampusBackdrop(game, scale)
    drawCourtyardFloor(view, game)

    val pads = listOfNotNull(game.previous, game.current) + game.next
    val standing = game.phase != JumpPhase.AIRBORNE && game.phase != JumpPhase.FALLING && game.phase != JumpPhase.FINISHED
    val currentTop = platformTop(game, game.current)
    val footLevel = if (standing && game.current.kind == PlatformKind.BOUNCE) {
        membraneHeight(game, game.current, game.position)
    } else currentTop
    val drawCharacter = { drawRobot(game, view, footLevel) }

    for (pad in pads) {
        val shadow = view.point(pad.position(game.time) + GroundPoint(.065f, -.085f), -.68f)
        val radius = scale * pad.half * if (pad.round) 1.32f else 1.80f
        val opacity = platformOpacity(pad, game.time)
        val shade = Color(0xFF1B3041)
        this.scale(scaleX = 1f, scaleY = .4f, pivot = shadow) {
            drawCircle(Brush.radialGradient(
                0f to shade.copy(alpha = .27f * opacity),
                .48f to shade.copy(alpha = .18f * opacity),
                .79f to shade.copy(alpha = .065f * opacity),
                1f to shade.copy(alpha = 0f),
                center = shadow, radius = radius,
            ), radius, shadow)
        }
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
        val style = if (pad.kind == PlatformKind.PLAIN) deckStyle(pad) else null
        val color = style?.colors ?: palette(pad.kind)
        if (pad.kind == PlatformKind.SPRING) {
            drawSpring(view, center, pad.half, top, color, pad.bevel)
        } else if (style != null) {
            drawCampusDeck(pad, style, view, center, top)
        } else if (pad.kind == PlatformKind.FRAGILE) {
            drawStonePlatform(pad, view, center, top, color)
        } else {
            drawSpecialPlatform(game, pad, view, center, top, color, alpha)
        }
        if (pad.kind == PlatformKind.FRAGILE) {
            drawCracks(game, pad, view, center, top, color.side)
        }
        drawIceTrail(game, pad, view, top)
        drawPortalPulse(game, pad, view, top)
        drawContactEffects(game, pad, view, top, sparks)
        drawRobotShadow(game, pad, view, top)
        if (pad === game.current && standing && game.canRelease && game.charge > .02f) {
            drawChargeOnDeck(view, game, pad, footLevel)
        }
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

private fun DrawScope.drawCourtyardFloor(view: IsoView, game: JumpGame) {
    val horizon = size.height * .48f
    val cycle = (game.time % 90f) / 90f
    val night = ((1f - cos(cycle * 2f * PI.toFloat())) * .72f).coerceIn(0f, 1f)
    val paving = lerp(Color(0xFFBAC8AF), Color(0xFF576A83), night)
    val joint = lerp(Color(0xFF536F69), Color(0xFF8094B6), night)
    val x = floor(game.camera.x / 1.55f) * 1.55f
    val z = floor(game.camera.z / 1.55f) * 1.55f
    val anchor = GroundPoint(x, z)
    val edgeBrush = Brush.verticalGradient(
        listOf(Color.Transparent, joint.copy(alpha = .13f), joint.copy(alpha = .25f)),
        horizon, size.height,
    )
    clipRect(top = horizon) {
        drawRect(Brush.verticalGradient(
            listOf(Color.Transparent, paving.copy(alpha = .35f), paving.copy(alpha = .09f)),
            horizon, size.height,
        ), Offset(0f, horizon), Size(size.width, size.height - horizon))
        for (index in -10..10) {
            val offset = index * 1.55f
            val thickness = view.scale * (if (index % 3 == 0) .019f else .009f)
            drawLine(edgeBrush, view.point(anchor + GroundPoint(offset, -16f), -.72f),
                view.point(anchor + GroundPoint(offset, 16f), -.72f), thickness)
            drawLine(edgeBrush, view.point(anchor + GroundPoint(-16f, offset), -.72f),
                view.point(anchor + GroundPoint(16f, offset), -.72f), thickness)
        }
    }
}

private enum class CampusDeck(val colors: Palette) {
    CERAMIC(Palette(Color(0xFFD1EBE5), Color(0xFF79B9AE), Color(0xFF426F77))),
    TERRAZZO(Palette(Color(0xFFDDCCAA), Color(0xFFAF906E), Color(0xFF796957))),
    POWER(Palette(Color(0xFF9DAEC6), Color(0xFF5C7094), Color(0xFF374C6B))),
}

private fun deckStyle(pad: JumpPlatform): CampusDeck {
    val position = pad.center
    val code = (position.x.toBits() xor Integer.rotateLeft(position.z.toBits(), 13))
    return CampusDeck.entries[Math.floorMod(code, CampusDeck.entries.size)]
}

private fun DrawScope.drawCampusDeck(pad: JumpPlatform, style: CampusDeck, view: IsoView, center: GroundPoint, top: Float) {
    val half = pad.half
    val material = style.colors
    val frame = Palette(Color(0xFF7C8996), Color(0xFF516578), Color(0xFF354856))
    when (style) {
        CampusDeck.CERAMIC -> {
            for (x in listOf(-.64f, .64f)) {
                for (z in listOf(-.64f, .64f)) {
                    val foot = center + GroundPoint(x, z) * half
                    block(view, foot, half * .22f, -.22f, -.51f, frame, bevel = half * .06f)
                }
            }
            block(view, center, half * .9f, top - .12f, -.25f, frame, bevel = half * .14f)
            block(view, center, half, top, top - .12f, material, bevel = pad.bevel)
            drawDeckDetails(view, center, half, top, material)
        }
        CampusDeck.TERRAZZO -> {
            block(view, center, half * .91f, -.44f, -.54f, frame, bevel = half * .16f)
            block(view, center, half * .76f, top - .12f, -.44f, material, bevel = half * .14f)
            block(view, center, half, top, top - .12f, material, bevel = pad.bevel)
            for (chip in 0..39) {
                val x = ((chip * 41 + 13) % 89) / 89f * 1.6f - .8f
                val z = ((chip * 73 + 19) % 83) / 83f * 1.6f - .8f
                val tint = if (chip % 3 == 0) material.side else Color(0xFFFFF3D8)
                drawCircle(tint.copy(alpha = .63f), view.scale * (.009f + chip % 4 * .002f),
                    view.point(center + GroundPoint(x, z) * half, top))
            }
        }
        CampusDeck.POWER -> {
            block(view, center, half * .72f, -.36f, -.52f, frame, bevel = half * .20f)
            block(view, center, half * .93f, top - .11f, -.36f, material, bevel = half * .18f)
            block(view, center, half, top, top - .11f, material, bevel = pad.bevel)
            for (rib in -3..3) {
                val foot = center + GroundPoint(-half * .938f, rib * half * .20f)
                val from = view.point(foot, -.29f)
                val to = view.point(foot, top - .15f)
                drawLine(frame.side, from, to, view.scale * .043f, cap = StrokeCap.Round)
                drawLine(material.top.copy(alpha = .68f), from - Offset(view.scale * .015f, 0f),
                    to - Offset(view.scale * .015f, 0f), view.scale * .012f)
            }
            val highlight = GroundPoint(.67f, -.67f) * half
            for (side in listOf(-1f, 1f)) {
                val rail = center + highlight * side
                drawLine(Color(0xFFE9CC8F), view.point(rail - GroundPoint(.13f, .13f) * half, top),
                    view.point(rail + GroundPoint(.13f, .13f) * half, top),
                    view.scale * .025f, cap = StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawStonePlatform(
    pad: JumpPlatform, view: IsoView, center: GroundPoint, top: Float, color: Palette,
) {
    val half = pad.half
    val frame = Palette(lerp(color.top, Color.White, .15f), color.front, color.side)
    val plinth = Palette(Color(0xFF68848A), Color(0xFF4F6974), Color(0xFF374E5C))
    val band = Palette(color.side, lerp(color.front, color.side, .40f), color.side)
    block(view, center, half * .74f, -.39f, -.53f, plinth, bevel = half * .16f)
    block(view, center, half * .86f, -.29f, -.40f, band, bevel = half * .14f)
    block(view, center, half * .91f, top - .12f, -.30f, color, bevel = half * .14f)
    block(view, center, half, top, top - .125f, frame, bevel = pad.bevel)

    val height = top - .182f
    val faceX = center + GroundPoint(-half * .913f, 0f)
    val rail = GroundPoint(0f, half * .53f)
    drawLine(plinth.side.copy(alpha = .69f), view.point(faceX - rail, height),
        view.point(faceX + rail, height), view.scale * .036f, cap = StrokeCap.Round)
    drawLine(color.top.copy(alpha = .82f), view.point(faceX - rail * .88f, height + .004f),
        view.point(faceX + rail * .44f, height + .004f), view.scale * .011f, cap = StrokeCap.Round)
}

private fun DrawScope.drawChargeOnDeck(view: IsoView, game: JumpGame, pad: JumpPlatform, top: Float) {
    val power = game.charge
    val scale = view.scale
    val center = view.point(game.position, top + .012f)
    val radius = scale * pad.half * (1.09f - power * .42f)
    val glow = lerp(Color(0xFF88DEEE), Color(0xFFFFD785), power)
    drawOval(Brush.radialGradient(listOf(glow.copy(alpha = .23f * power), Color.Transparent),
        center, radius),
        center - Offset(radius, radius * .5f), Size(radius * 2f, radius))
    val pivot = center - Offset(radius, radius * .5f)
    val ellipse = Size(radius * 2f, radius)
    drawOval(Color(0xFF254A61).copy(alpha = .42f), pivot, ellipse, style = Stroke(scale * .038f))
    drawOval(glow.copy(alpha = .51f + power * .30f), pivot, ellipse, style = Stroke(scale * .018f))
    val sweep = power * 360f
    drawArc(glow.copy(alpha = .47f), startAngle = -90f, sweepAngle = sweep, useCenter = false,
        topLeft = pivot, size = ellipse, style = Stroke(scale * .075f, cap = StrokeCap.Round))
    drawArc(lerp(glow, Color.White, .40f), startAngle = -90f, sweepAngle = sweep, useCenter = false,
        topLeft = pivot, size = ellipse, style = Stroke(scale * (.027f + power * .021f), cap = StrokeCap.Round))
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

private fun DrawScope.drawSpring(
    view: IsoView, center: GroundPoint, half: Float, top: Float, color: Palette, bevel: Float,
) {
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
    block(view, center, half, top, top - .095f, color, bevel = bevel)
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
    if (game.height < -.02f || !pad.solid(game.time) || pad.footClearance(game.position, game.time) < 0f ||
        game.phase == JumpPhase.FALLING || game.phase == JumpPhase.FINISHED) return
    val height = game.height.coerceAtLeast(0f)
    val span = view.scale * (.42f + height * .12f)
    val shadowTop = if (pad.kind == PlatformKind.BOUNCE) membraneHeight(game, pad, game.position) else top
    val center = view.point(game.position, shadowTop)
    drawOval(Color(0xFF193146).copy(alpha = .33f / (1f + height)),
        center - Offset(span / 2f, span / 4f), Size(span, span / 2f))
}

private fun DrawScope.drawContactEffects(
    game: JumpGame, pad: JumpPlatform, view: IsoView, top: Float, sparks: ImageBitmap,
) {
    val launch = game.takeoff
    val age = launch?.let { game.time - it.time } ?: 1f
    if (launch != null && launch.platform === pad && age < .37f) {
        drawJumpSprite(sparks, JumpSprite.DUST, age / .37f, view.point(launch.position, top + .07f), view.scale * 1.32f)
    }
    val hit = game.touchdown ?: return
    val impactAge = game.time - hit.time
    if (hit.platform !== pad || impactAge >= .33f) return
    val radius = view.scale * (.07f + impactAge * (if (hit.centered) 1.04f else .58f))
    val center = view.point(hit.position, top)
    val tint = if (hit.centered) Color(0xFFFFDB84) else Color(0xFFE3FFF3)
    if (hit.centered) {
        drawJumpSprite(sparks, JumpSprite.SPARK, impactAge / .33f, center, view.scale * 1.24f)
    }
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
    if (charge > .02f) drawChargeParticles(view, game, top, foreground = false)
    rotate(game.tilt, pivot = if (edge == null) feet else view.point(pivot)) {
        val footHeight = (feet.y - view.point(game.position).y) / -scale
        val lean = charge * .068f + flight * .055f + push * .043f
        val hip = feet + Offset(facing * lean, -.27f + charge * .115f + impact * .084f - push * .062f) * scale
        for (offset in JUMP_BOOT_OFFSETS) {
            val foot = game.position + offset
            val lift = if (offset.x * facing > 0f) flight * .10f else flight * .045f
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
        drawRobotHelmet(head, scale, facing, charge, game.time, shell, boot)
    }
    if (charge > .02f) drawChargeParticles(view, game, top, foreground = true)
}

private fun DrawScope.drawChargeParticles(view: IsoView, game: JumpGame, surface: Float, foreground: Boolean) {
    val power = game.charge
    val scale = view.scale
    val color = lerp(Color(0xFF85EAF6), Color(0xFFFFCD6F), power)
    val light = lerp(color, Color.White, .63f)
    for (index in 0..17) {
        val age = (game.time * (1.38f + power * .64f) + index * .379f) % 1f
        val angle = index * 2.39996f + age * 2.25f
        val direction = GroundPoint(cos(angle), sin(angle))
        if ((direction.x + direction.z < 0f) != foreground) continue
        val reach = .77f - age * .59f
        val height = .065f + age * (.36f + power * .25f)
        val point = view.point(game.position + direction * reach, surface + game.height + height)
        val priorAngle = angle - .24f
        val trail = GroundPoint(cos(priorAngle), sin(priorAngle)) * (reach + .105f)
        val tail = view.point(game.position + trail, surface + game.height + height - .065f)
        val alpha = sin(age * PI.toFloat()) * (.47f + power * .51f)
        val radius = scale * (.020f + power * .015f + index % 2 * .008f)
        drawLine(Color(0xFF355875).copy(alpha = alpha * .50f), tail, point, radius * 1.75f,
            cap = StrokeCap.Round)
        drawLine(color.copy(alpha = alpha * .89f), tail, point, radius, cap = StrokeCap.Round)
        drawCircle(color.copy(alpha = alpha * .48f), radius * 1.60f, point)
        drawCircle(light.copy(alpha = alpha), radius * .58f, point)
    }
}

private fun DrawScope.drawRobotHelmet(
    head: Offset, scale: Float, facing: Float, charge: Float, time: Float, shell: Palette, joint: Palette,
) {
    fun point(x: Float, y: Float) = head + Offset(x * facing, y) * scale
    val helmet = Path().apply {
        fun begin(x: Float, y: Float) = point(x, y).let { moveTo(it.x, it.y) }
        fun curve(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            val a = point(x1, y1)
            val b = point(x2, y2)
            val end = point(x3, y3)
            cubicTo(a.x, a.y, b.x, b.y, end.x, end.y)
        }
        begin(-.238f, .026f)
        curve(-.245f, -.113f, -.141f, -.189f, .014f, -.188f)
        curve(.179f, -.186f, .245f, -.105f, .247f, .014f)
        curve(.256f, .115f, .156f, .158f, .025f, .161f)
        curve(-.144f, .161f, -.228f, .126f, -.238f, .026f)
        close()
    }
    val warm = lerp(shell.top, Color(0xFFFFB974), charge)
    drawPath(helmet, Brush.radialGradient(
        0f to Color(0xFFFFF7DE), .34f to warm, .73f to shell.front, 1f to shell.side,
        center = head - Offset(scale * .10f, scale * .132f), radius = scale * .46f))
    drawPath(helmet, shell.side.copy(alpha = .62f), style = Stroke(scale * .012f))

    val hinge = point(-.176f, .037f)
    drawCircle(shell.side, scale * .056f, hinge)
    drawCircle(shell.top, scale * .039f, hinge - Offset(scale * .008f, scale * .011f))
    drawCircle(joint.side, scale * .023f, hinge)
    drawCircle(joint.top, scale * .010f, hinge)

    val visor = Size(scale * .306f, scale * .148f)
    val lens = point(.081f, .022f) - Offset(visor.width / 2f, visor.height / 2f)
    val rimPadding = Offset(scale * .016f, scale * .011f)
    drawOval(Color(0xFF75463D), lens - rimPadding,
        Size(visor.width + 2f * rimPadding.x, visor.height + 2f * rimPadding.y))
    drawOval(Brush.verticalGradient(listOf(Color(0xFF477B8D), Color(0xFF244559), Color(0xFF15293D)),
        lens.y, lens.y + visor.height), lens, visor)
    drawOval(Color(0xFF9DE0D8).copy(alpha = .78f), lens, visor, style = Stroke(scale * .009f))

    val glare = Path().apply {
        moveTo(lens.x + visor.width * .16f, lens.y + visor.height * .33f)
        quadraticTo(lens.x + visor.width * .36f, lens.y + visor.height * .065f,
            lens.x + visor.width * .66f, lens.y + visor.height * .19f)
    }
    drawPath(glare, Color(0xFFCCFFF0).copy(alpha = .67f),
        style = Stroke(scale * .013f, cap = StrokeCap.Round))
    val blink = (time + 1.3f) % 4.6f
    val eyeHeight = scale * (if (blink < .11f && charge < .1f) .012f else .048f)
    for (eye in 1..2) {
        val eyeCenter = lens + Offset(visor.width * (eye / 3f + facing * .038f), visor.height * .53f)
        drawRoundRect(Color(0xFFC6FFF0), eyeCenter - Offset(scale * .013f, eyeHeight / 2f),
            Size(scale * .026f, eyeHeight), CornerRadius(scale * .011f))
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

    val shoulderPlate = polygon(listOf(back, edge, corner, point(-.054f, -.009f)))
    drawPath(shoulderPlate, Brush.linearGradient(listOf(Color(0xFFFFE7AD), shell.top, shell.front),
        start = back, end = corner))
    drawPath(polygon(listOf(back, point(-.054f, -.009f), seam, rearFoot)), shell.side)
    val armor = polygon(listOf(point(-.054f, -.009f), corner, lowerEdge, seam))
    drawPath(armor, Brush.linearGradient(listOf(shell.top, shell.front, shell.side),
        start = corner, end = seam))
    drawLine(shell.top, edge, corner, scale * .014f, cap = StrokeCap.Round)
    drawLine(shell.side.copy(alpha = .65f), point(-.033f, .052f), point(.086f, .043f),
        scale * .009f, cap = StrokeCap.Round)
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
            block(view, center, half * .73f, -.34f, -.48f, steel, bevel = half * .18f)
            block(view, center, half * .92f, -.16f, -.37f, steel, bevel = half * .14f)
            block(view, center, half * .96f, top - .095f, -.23f, rim, bevel = half * .16f)
            block(view, center, half, top, top - .13f, color, alpha = .91f, bevel = pad.bevel)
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
            block(view, center, half, top, top - .13f, color, bevel = pad.bevel)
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
                block(view, center, half, top, top - .12f, color, alpha = alpha, bevel = pad.bevel)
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
            roundPlatform(view, center, half * .72f, -.36f, -.50f, steel, 1f)
            roundPlatform(view, center, half * .94f, -.24f, -.36f, rim, 1f)
            roundPlatform(view, center, half * .88f, top - .10f, -.24f, steel, 1f)
            roundPlatform(view, center, half, top, top - .12f, color, 1f)
            roundPlatform(view, center, half * .67f, top + .003f, top, steel, 1f)
            val radius = half * (.54f + sin(game.time * 3.3f) * .07f)
            groundRing(view, center, top + .01f, radius, Color(0xFF9AF5F7).copy(alpha = .73f), .023f)
            groundRing(view, center, top + .012f, radius * .63f, Color(0xFF799FF9).copy(alpha = .58f), .016f)
            for (slot in 0..7) {
                val angle = slot * PI.toFloat() / 4f
                val direction = GroundPoint(cos(angle), sin(angle))
                drawLine(steel.side, view.point(center + direction * (half * .73f), top + .007f),
                    view.point(center + direction * (half * .9f), top + .007f),
                    view.scale * .023f, cap = StrokeCap.Round)
            }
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
