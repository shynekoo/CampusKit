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
    palette: Palette, angle: Float = 0f, alpha: Float = 1f,
): List<Offset> {
    val flat = listOf(GroundPoint(-half, -half), GroundPoint(half, -half),
        GroundPoint(half, half), GroundPoint(-half, half)).map { p ->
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
        PlatformKind.FRAGILE -> {
            line(-.8f, -.8f, -.2f, .07f)
            line(-.2f, .07f, .20f, -.18f)
            line(.20f, -.18f, .75f, .68f)
            line(.20f, -.18f, .65f, -.66f)
        }
        PlatformKind.MOVING -> {
            line(-.85f, 0f, .85f, 0f)
            line(-.85f, 0f, -.52f, -.3f)
            line(-.85f, 0f, -.52f, .3f)
            line(.85f, 0f, .52f, -.3f)
            line(.85f, 0f, .52f, .3f)
        }
        PlatformKind.SPRING -> {
            line(-.7f, -.55f, .08f, -.55f)
            line(.08f, -.55f, -.48f, 0f)
            line(-.48f, 0f, .48f, .04f)
            line(.48f, .04f, -.04f, .55f)
            line(-.04f, .55f, .7f, .55f)
        }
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
    val currentTop = if (standing) -.12f * game.charge else 0f
    val avatarFeet = view.point(game.position, currentTop + game.height)
    val drawCharacter: () -> Unit = {
        val light = lerp(Color(0xFFE9CE8F), Color(0xFFFFB566), game.charge)
        val shadow = view.point(game.position, currentTop)
        if (game.height >= 0f) {
            val shadowWidth = scale * (.29f + game.height * .09f)
            drawOval(Color(0xFF18373F).copy(alpha = .28f / (1f + game.height)),
                shadow - Offset(shadowWidth / 2f, scale * .06f), Size(shadowWidth, scale * .12f))
        }
        rotate(game.tilt, pivot = avatarFeet) {
            val impact = (game.time - game.landedAt).coerceAtLeast(0f)
            val rebound = if (standing && impact < .22f) sin(impact * 28f) * (1f - impact / .22f) else 0f
            val squash = 1f - (if (standing) .24f * game.charge else 0f) + .18f * rebound
            val y = currentTop + game.height
            val axle = Palette(Color(0xFF96BFCC), Color(0xFF486E7B), Color(0xFF294D5C))
            block(view, game.position + GroundPoint(.095f, -.095f), .085f, y + .115f, y, axle)
            block(view, game.position + GroundPoint(-.095f, .095f), .085f, y + .115f, y, axle)
            block(view, game.position, .16f, y + .29f * squash, y + .10f,
                Palette(Color(0xFFF5E6AF), Color(0xFFBF834F), Color(0xFF965737)))
            val head = view.point(game.position, y + .42f * squash)
            val helmet = Size(scale * .37f, scale * .29f * squash)
            drawOval(
                Brush.linearGradient(listOf(Color(0xFFFFF4C8), light, Color(0xFFE49A55)),
                    start = head - Offset(helmet.width * .42f, helmet.height * .5f),
                    end = head + Offset(helmet.width * .4f, helmet.height * .5f)),
                head - Offset(helmet.width / 2f, helmet.height / 2f), helmet,
            )
            val window = Size(scale * .18f, scale * .082f * squash)
            val panel = head + Offset(-window.width * .61f, -window.height * .10f)
            drawRoundRect(Color(0xFF284954), panel, window, CornerRadius(window.height * .46f))
            for (eye in 1..2) {
                drawCircle(Color(0xFFBCF3E3), scale * .014f,
                    panel + Offset(window.width * eye / 3f, window.height * .5f))
            }
        }
    }

    var characterDrawn = false
    for (pad in pads.sortedByDescending { it.center.x + it.center.z }) {
        val center = pad.position(game.time)
        if (!characterDrawn && pad !== game.current && center.x + center.z < game.position.x + game.position.z) {
            drawCharacter()
            characterDrawn = true
        }
        val alpha = if (pad.solid(game.time) || pad === game.current) 1f else .28f
        val top = if (pad === game.current) currentTop else 0f
        val shadow = view.point(center, -.72f)
        drawOval(Color(0xFF182D3D).copy(alpha = alpha * .24f),
            shadow - Offset(scale * pad.half, scale * pad.half / 2), Size(scale * pad.half * 2, scale * pad.half))
        val color = palette(pad.kind)
        val angle = pad.angle(game.time)
        val base = Palette(color.front, color.front, color.side)
        if (pad.round) {
            roundPlatform(view, center, pad.half * .9f, top - .07f, -.46f, base, alpha)
            roundPlatform(view, center, pad.half, top, top - .09f, color, alpha)
        } else {
            block(view, center, pad.half * .88f, top - .075f, -.46f, base, angle, alpha)
            block(view, center, pad.half, top, top - .09f, color, angle, alpha)
        }
        platformDetails(pad, view, center, top, color, alpha)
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
}
