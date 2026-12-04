// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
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
            val squash = if (standing) 1f - .26f * game.charge else 1f
            val bounce = if (standing) (.10f - (game.time - game.landedAt)).coerceAtLeast(0f) else 0f
            block(view, game.position, .135f, (.20f - bounce) * squash + currentTop + game.height,
                currentTop + game.height, Palette(Color(0xFFE5F0F2), Color(0xFF708C9F), Color(0xFF557184)))
            block(view, game.position, .157f, (.47f - bounce) * squash + currentTop + game.height,
                .18f * squash + currentTop + game.height, Palette(light, Color(0xFFC7844D), Color(0xFFAD623F)))
            val visor = view.point(game.position + GroundPoint(-.157f, -.025f),
                (.32f - bounce) * squash + currentTop + game.height)
            drawCircle(Color(0xFF30485A), scale * .035f, visor)
            drawCircle(Color(0xFFF7FAED), scale * .013f, visor - Offset(scale * .008f, scale * .01f))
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
        block(view, center, pad.half, top, -.28f, color, pad.angle(game.time), alpha)
        val marker = view.point(center, top)
        val radius = scale * pad.half * .32f
        val marked = pad === game.target
        drawOval(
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
