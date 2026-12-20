// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.roundToInt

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
    palette: Palette, angle: Float = 0f, alpha: Float = 1f, bevel: Float = 0f, baseScale: Float = 1f,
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
    val base = flat.map { view.point(center + (it - center) * baseScale, bottom) }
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

internal class PlatformModels(val standard: List<ImageBitmap>, val high: Map<Int, ImageBitmap>)

private const val PLATFORM_SPAN = 3.80f

internal fun highResolutionPlatforms(game: JumpGame, boardSize: IntSize): Set<Int> {
    val scale = minOf(boardSize.width / 6.25f, boardSize.height / 6.8f)
    if (scale * .555f * PLATFORM_SPAN / MODEL_PROJECTION <= 512f) return emptySet()
    val pads = listOfNotNull(game.previous, game.current) + game.next
    return buildSet {
        for (pad in pads) {
            if (scale * pad.half * PLATFORM_SPAN / MODEL_PROJECTION <= 512f) continue
            when (pad.kind) {
                PlatformKind.PLAIN -> add(plainFrame(pad))
                PlatformKind.SPRING -> addAll(listOf(2, 21))
                PlatformKind.FRAGILE -> add(16)
                PlatformKind.ICE -> add(15)
                PlatformKind.MOVING -> addAll(listOf(12, 13))
                PlatformKind.TURNING -> add(14)
                PlatformKind.PHANTOM -> addAll(listOf(17, 18))
                PlatformKind.PORTAL -> add(19)
                PlatformKind.BOUNCE -> add(20)
            }
        }
    }
}

private fun plainFrame(pad: JumpPlatform) = when {
    pad.round -> 1
    pad.instrumentCase -> 11
    else -> 0
}

internal fun DrawScope.drawJumpScene(
    game: JumpGame, scoreText: TextMeasurer, sparks: ImageBitmap, models: PlatformModels, skin: JumpSkin, avatar: ImageBitmap,
    scene: CampusSky = CampusSky.DAY, particles: Boolean = true, rich: Boolean = true,
) {
    val scale = minOf(size.width / 6.25f, size.height / 6.8f)
    if (scale <= 0f) return
    val focus = game.camera
    val drop = if (game.phase == JumpPhase.FALLING || game.phase == JumpPhase.FINISHED)
        (-game.height * .22f).coerceIn(0f, .46f) else 0f
    val view = IsoView(
        Offset(size.width * .5f - (focus.x - focus.z) * .8660254f * scale,
            size.height * .65f - drop * scale + (focus.x + focus.z) * .5f * scale),
        scale,
    )
    drawCampusBackdrop(game, scale, scene)
    if (rich) drawCourtyardFloor(view, game, scene)
    if (particles) weather(scene, game.time, scale, rich)

    val pads = listOfNotNull(game.previous, game.current) + game.next
    val standing = game.phase != JumpPhase.AIRBORNE && game.phase != JumpPhase.FALLING && game.phase != JumpPhase.FINISHED
    val currentTop = platformTop(game, game.current)
    val footLevel = if (standing && game.current.kind == PlatformKind.BOUNCE) {
        // Both soles share a level model. Rest on the higher of their two contact points.
        JUMP_BOOT_OFFSETS.maxOf { game.membraneHeight(game.current, game.position + it) }
    } else currentTop
    val drawCharacter = { drawAvatar(game, view, footLevel, skin, avatar, particles) }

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

    // A descending robot is above the entire deck until contact, even behind its center.
    // Only a falling robot needs to be occluded by nearby platform geometry.
    val falling = game.phase == JumpPhase.FALLING || game.phase == JumpPhase.FINISHED
    var characterDrawn = false
    for (pad in pads.sortedByDescending { it.position(game.time).let { center -> center.x + center.z } }) {
        val center = pad.position(game.time)
        if (falling && !characterDrawn && pad !== game.current &&
            center.x + center.z < game.position.x + game.position.z
        ) {
            drawCharacter()
            characterDrawn = true
        }
        val alpha = platformOpacity(pad, game.time)
        val top = platformTop(game, pad)
        if (game.fracture?.platform === pad) continue
        val color = palette(pad.kind)
        when (pad.kind) {
            PlatformKind.PLAIN, PlatformKind.SPRING -> drawPlatformModel(models, view, pad, center, top)
            PlatformKind.FRAGILE -> drawPlatformSprite(models, 16, view, center, top, pad.half, baseDepth = .52f)
            else -> drawSpecialPlatform(game, pad, view, center, top, color, alpha, models)
        }
        if (pad.kind == PlatformKind.FRAGILE) {
            drawCracks(game, pad, view, center, top, color.side)
        }
        drawIceTrail(game, pad, view, top)
        drawPortalPulse(game, pad, view, top)
        if (particles) drawContactEffects(game, pad, view, top, sparks)
        drawAvatarShadow(game, pad, view, top, skin)
        val marker = view.point(center, top)
        val radius = scale * pad.half * .32f
        val marked = pad === game.target
        if ((marked && pad.solid(game.time)) || pad.kind == PlatformKind.PLAIN) drawOval(
            if (marked) Color(0xFFF6FFDD).copy(alpha = alpha * .95f) else color.side.copy(alpha = alpha * .38f),
            marker - Offset(radius, radius * .52f),
            Size(radius * 2, radius * 1.04f),
            style = Stroke(scale * if (marked) .024f else .014f),
        )
        if (game.platformPreview) drawPlatformOutline(view, pad, center, top, game.time)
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

private fun DrawScope.drawCourtyardFloor(view: IsoView, game: JumpGame, scene: CampusSky) {
    val horizon = size.height * .48f
    val night = scene.night
    val paving = scene.floor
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

private const val ROBOT_CELL = 224
private const val MODEL_COLUMNS = 6
// Pixels per world unit for the Blender camera at (-6, -6, 6).
private const val MODEL_PROJECTION = .8164966f

private fun DrawScope.drawModel(
    atlas: ImageBitmap, frame: Int, anchor: Offset, extent: Float, cell: Int, originY: Float = .5f,
) {
    val pixels = extent.roundToInt().coerceAtLeast(1)
    drawImage(
        atlas,
        srcOffset = IntOffset(frame % MODEL_COLUMNS * cell, frame / MODEL_COLUMNS * cell),
        srcSize = IntSize(cell, cell),
        dstOffset = IntOffset((anchor.x - pixels * .5f).roundToInt(), (anchor.y - pixels * originY).roundToInt()),
        dstSize = IntSize(pixels, pixels),
        filterQuality = FilterQuality.Medium,
    )
}

private fun DrawScope.drawPlatformModel(
    models: PlatformModels, view: IsoView, pad: JumpPlatform, center: GroundPoint, top: Float,
) {
    if (pad.kind == PlatformKind.PLAIN && !pad.round && !pad.instrumentCase) {
        val variant = ((center.x + center.z) * 10f).roundToInt() % 4
        if (variant == 1 || variant == 2) {
            campusParcel(view, center, pad, top, variant == 1)
            return
        }
    }
    val springFrame = (-top / pad.half / .42f * 8f).roundToInt().coerceIn(0, 8)
    val frame = if (pad.kind == PlatformKind.SPRING) {
        drawPlatformSprite(models, 21, view, center, 0f, pad.half)
        2 + springFrame
    } else plainFrame(pad)
    // Align the baked top with the live collision plane, including intermediate compression.
    val origin = top + if (pad.kind == PlatformKind.SPRING) springFrame * (.42f / 8f) * pad.half else 0f
    val fixedDepth = when (frame) {
        0 -> .85f
        1, 11 -> .80f
        else -> null
    }
    drawPlatformSprite(models, frame, view, center, origin, pad.half, baseDepth = fixedDepth)
}

private fun DrawScope.drawPlatformSprite(
    models: PlatformModels, frame: Int, view: IsoView, center: GroundPoint, height: Float,
    half: Float, alpha: Float = 1f, baseDepth: Float? = null,
) {
    val depth = baseDepth?.times(half)
    val anchor = view.point(center, if (depth == null) height else 0f)
    val pixels = (view.scale * half * PLATFORM_SPAN / MODEL_PROJECTION).roundToInt().coerceAtLeast(1)
    val bottom = view.point(center, -(depth ?: 0f))
    val heightScale = if (depth == null) 1f else (1f + height / depth).coerceAtLeast(.2f)
    scale(1f, heightScale, pivot = bottom) {
        drawImage(
            models.high[frame] ?: models.standard[frame],
            dstOffset = IntOffset((anchor.x - pixels * .5f).roundToInt(), (anchor.y - pixels * .5f).roundToInt()),
            dstSize = IntSize(pixels, pixels),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }
}

private fun DrawScope.drawPlatformOutline(view: IsoView, pad: JumpPlatform, center: GroundPoint, top: Float, time: Float) {
    val color = Color(0xB2F4FFF5)
    if (pad.round) {
        groundRing(view, center, top, pad.half, color, .014f)
        return
    }
    val half = pad.half
    val inset = half - pad.bevel
    val angle = pad.angle(time)
    val corners = listOf(
        GroundPoint(-half, -inset), GroundPoint(-inset, -half), GroundPoint(inset, -half),
        GroundPoint(half, -inset), GroundPoint(half, inset), GroundPoint(inset, half),
        GroundPoint(-inset, half), GroundPoint(-half, inset),
    )
    val outline = polygon(corners.map { (x, z) ->
        view.point(center + GroundPoint(x * cos(angle) - z * sin(angle), x * sin(angle) + z * cos(angle)), top)
    })
    drawPath(outline, color, style = Stroke(view.scale * .014f))
}

private fun platformTop(game: JumpGame, pad: JumpPlatform): Float = -game.platformDepth(pad)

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

private fun DrawScope.drawAvatarShadow(game: JumpGame, pad: JumpPlatform, view: IsoView, top: Float, skin: JumpSkin) {
    if (game.height < -.02f || !pad.solid(game.time) || pad.footClearance(game.position, game.time) < 0f ||
        game.phase == JumpPhase.FALLING || game.phase == JumpPhase.FINISHED) return
    if (game.phase != JumpPhase.AIRBORNE && pad === game.current) {
        for (offset in if (skin == JumpSkin.ROBOT) JUMP_BOOT_OFFSETS else listOf(GroundPoint(0f, 0f))) {
            val foot = game.position + offset
            val surface = if (pad.kind == PlatformKind.BOUNCE) game.membraneHeight(pad, foot) else top
            val contact = view.point(foot, surface)
            val radius = view.scale * if (skin == JumpSkin.PAWN) .21f else .135f
            scale(1f, .56f, pivot = contact) {
                drawCircle(Brush.radialGradient(
                    listOf(Color(0x40182939), Color(0x00182939)), center = contact, radius = radius,
                ), radius, contact)
            }
        }
        return
    }
    val height = game.height.coerceAtLeast(0f)
    val span = view.scale * (.42f + height * .12f)
    val shadowTop = if (pad.kind == PlatformKind.BOUNCE) game.membraneHeight(pad, game.position) else top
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

private fun DrawScope.drawAvatar(game: JumpGame, view: IsoView, top: Float, skin: JumpSkin, models: ImageBitmap, particles: Boolean) {
    val facing = if (game.avatarFacingRight) 1f else -1f
    val impactAge = game.touchdown?.let { game.time - it.time } ?: 1f
    val airborne = game.phase == JumpPhase.AIRBORNE
    val charge = game.charge
    val edge = game.edgeContact?.takeIf { game.time - it.time < .23f && game.phase == JumpPhase.FALLING }
    val pivot = edge?.let {
        val offset = game.position - it.platform.position(game.time)
        val clearance = it.platform.clearance(game.position, game.time)
        game.position + offset * (clearance / offset.length().coerceAtLeast(.01f))
    } ?: game.position
    val feet = view.point(game.position, (if (airborne) 0f else top) + game.height)
    if (particles && charge > .02f) drawChargeParticles(view, game, top, foreground = false)
    if (charge > 0f) {
        val r = view.scale * (.28f + .16f * charge)
        drawOval(Color.White.copy(.44f + .5f * charge), feet - Offset(r, r * .46f),
            Size(r * 2, r * .92f), style = Stroke(view.scale * .027f))
    }
    if (particles && airborne) {
        val launch = game.takeoff
        if (launch != null) {
            val start = view.point(launch.position)
            for (i in 1..6) {
                val fraction = i * .042f
                drawCircle(Color.White.copy(.54f - i * .078f), view.scale * (.09f - i * .011f),
                    feet + (start - feet) * fraction + Offset(0f, -view.scale * .16f))
            }
        }
    }
    rotate(game.tilt, pivot = if (edge == null) feet else view.point(pivot, top)) {
        if (skin == JumpSkin.ROBOT) {
            val frame = when {
                airborne -> 8 + (game.flightProgress * 11f).roundToInt().coerceIn(0, 11)
                charge > 0f -> (charge * 7f).roundToInt().coerceIn(0, 7)
                impactAge < .25f -> 20 + (impactAge / .25f * 5f).roundToInt().coerceIn(0, 5)
                else -> 0
            }
            scale(facing, 1f, pivot = feet) {
                drawModel(models, frame, feet, view.scale * 1.62f / MODEL_PROJECTION, ROBOT_CELL,
                    originY = .5f + .33f * MODEL_PROJECTION / 1.62f)
            }
        } else {
            val direction = if (skin == JumpSkin.CAT || facing > 0) 0 else 30
            val frame = when {
                airborne -> 8 + (game.flightProgress * 15f).roundToInt().coerceIn(0, 15)
                charge > 0f -> (charge * 7f).roundToInt().coerceIn(0, 7)
                impactAge < .22f -> 24 + (impactAge / .22f * 5f).roundToInt().coerceIn(0, 5)
                else -> 0
            }
            val atlasFrame = if (skin == JumpSkin.CAT && frame == 0 && charge == 0f && !airborne) {
                30 + (game.time * 4f).toInt() % 6
            } else direction + frame
            drawModel(models, atlasFrame, feet, view.scale * 2.04f / MODEL_PROJECTION, if (skin == JumpSkin.CAT) 512 else ROBOT_CELL,
                originY = .5f + .30f * MODEL_PROJECTION / 2.04f)
        }
    }
    if (particles && charge > .02f) drawChargeParticles(view, game, top, foreground = true)
}

private fun DrawScope.drawChargeParticles(view: IsoView, game: JumpGame, surface: Float, foreground: Boolean) {
    val seconds = game.chargeSeconds
    val newest = (seconds * 47f).toInt()
    val tint = lerp(Color(0xFFF3FAFF), Color(0xFFFFF4CD), game.charge)
    for (id in maxOf(0, newest - 21)..newest) {
        val life = .24f + ((id * 13) % 17) * .009f
        val age = (seconds - id / 47f) / life
        if (age < 0f || age >= 1f) continue
        val angle = ((id * 89) % 233) * (2f * PI.toFloat() / 233f)
        val direction = GroundPoint(cos(angle), sin(angle))
        if ((direction.x + direction.z < 0f) != foreground) continue
        val reach = (.54f + ((id * 37) % 19) * .017f) * (1f - age)
        val startHeight = .06f + ((id * 53) % 29) * .019f
        val height = startHeight + (.25f - startHeight) * age
        val position = view.point(game.position + direction * reach, surface + game.height + height)
        val radius = view.scale * (.018f + (id % 5) * .003f) * (1f - age * .41f)
        val alpha = (age * 8f).coerceAtMost(1f) * (1f - age) * (.76f + game.charge * .24f)
        drawCircle(Color(0xFF416378), radius * 1.32f, position, alpha = alpha * .24f)
        drawCircle(tint, radius, position, alpha = alpha)
    }
}

private fun platformOpacity(pad: JumpPlatform, time: Float): Float =
    .16f + pad.phaseStrength(time) * .84f

private fun DrawScope.drawSpecialPlatform(
    game: JumpGame, pad: JumpPlatform, view: IsoView, center: GroundPoint, top: Float,
    color: Palette, alpha: Float, models: PlatformModels,
) {
    val half = pad.half
    val steel = Palette(Color(0xFF52728A), Color(0xFF354D68), Color(0xFF263951))
    when (pad.kind) {
        PlatformKind.ICE -> drawPlatformSprite(models, 15, view, center, top, half, baseDepth = .56f)
        PlatformKind.MOVING -> {
            drawPlatformSprite(models, 12, view, pad.center, 0f, half)
            drawPlatformSprite(models, 13, view, center, top, half)
        }
        PlatformKind.TURNING -> {
            drawPlatformSprite(models, 14, view, center, 0f, half)
            val angle = pad.angle(game.time)
            val machining = Palette(Color(0xFFA6BFC2), Color(0xFF597780), Color(0xFF35505F))
            block(view, center, half * .78f, top - .17f, top - .24f, steel, angle, bevel = half * .12f)
            val flange = Palette(Color(0xFF9D8463), Color(0xFF856147), Color(0xFF493A34))
            block(view, center, half * .94f, top - .10f, top - .18f, flange, angle, bevel = half * .08f)
            block(view, center, half, top, top - .13f, machining, angle)
            val forward = GroundPoint(cos(angle), sin(angle))
            val across = GroundPoint(-forward.z, forward.x)
            fun point(u: Float, v: Float) = view.point(center + (forward * u + across * v) * half, top)
            for (groove in listOf(-.54f, 0f, .54f)) {
                drawLine(steel.side, point(-.80f, groove), point(.80f, groove), view.scale * .015f)
                drawLine(Color(0xFFD3DFD9), point(-.80f, groove + .034f), point(.80f, groove + .034f), view.scale * .011f)
            }
            drawPath(polygon(listOf(point(.91f, 0f), point(.59f, -.16f), point(.59f, .16f))), Color(0xFFFFC069))
        }
        PlatformKind.PHANTOM -> {
            drawPlatformSprite(models, 17, view, center, 0f, half, alpha)
            if (pad.solid(game.time)) {
                drawPlatformSprite(models, 18, view, center, top, half, pad.phaseStrength(game.time))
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
            drawPlatformSprite(models, 19, view, center, top, half, baseDepth = .57f)
            val radius = half * (.54f + sin(game.time * 3.3f) * .07f)
            groundRing(view, center, top + .01f, radius, Color(0xFF9AF5F7).copy(alpha = .73f), .023f)
            groundRing(view, center, top + .012f, radius * .63f, Color(0xFF799FF9).copy(alpha = .58f), .016f)
        }
        PlatformKind.BOUNCE -> {
            drawPlatformSprite(models, 20, view, center, 0f, half)
            val membrane = (0 until 24).map { index ->
                val angle = index * PI.toFloat() / 12f
                center + GroundPoint(cos(angle), sin(angle)) * (half * .80f)
            }
            drawPath(polygon(membrane.map { view.point(it, game.membraneHeight(pad, it)) }), steel.side)
            val width = half * .78f
            for (axis in 0..1) {
                for (line in -3..3) {
                    val side = line * width / 4f
                    val reach = kotlin.math.sqrt(width * width - side * side)
                    val path = Path()
                    for (step in 0..12) {
                        val along = reach * (step / 6f - 1f)
                        val point = center + if (axis == 0) GroundPoint(side, along) else GroundPoint(along, side)
                        val next = view.point(point, .008f + game.membraneHeight(pad, point))
                        if (step == 0) path.moveTo(next.x, next.y) else path.lineTo(next.x, next.y)
                    }
                    drawPath(path, color.top, alpha = .77f, style = Stroke(view.scale * .012f))
                }
            }
            groundRing(view, center, .01f, half * .84f, color.top, .026f)
        }
        PlatformKind.PLAIN, PlatformKind.SPRING, PlatformKind.FRAGILE -> Unit
    }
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

private fun DrawScope.campusParcel(view: IsoView, center: GroundPoint, pad: JumpPlatform, top: Float, book: Boolean) {
    val h = pad.half
    val paper = Palette(Color(0xfffff4d6), Color(0xffffefce), Color(0xffd6c9aa))
    val kraft = Palette(Color(0xffedb979), Color(0xffd59152), Color(0xffaa6440))
    val cover = Palette(Color(0xff69bdb8), Color(0xff38848d), Color(0xff286475))
    if (book) {
        for (i in 0..2) {
            val y = top - i * .26f
            val binding = if (i == 1) kraft else cover
            block(view, center, h, y, y - .04f, binding, bevel = pad.bevel)
            block(view, center, h * .97f, y - .04f, y - .22f, paper, bevel = pad.bevel)
            block(view, center, h, y - .22f, y - .26f, binding, bevel = pad.bevel)
        }
    } else block(view, center, h, top, top - .76f, kraft, bevel = pad.bevel)
    fun point(x: Float, z: Float) = view.point(center + GroundPoint(x * h, z * h), top)
    val x = if (book) -.73f else 0f
    drawLine(if (book) cover.side else paper.top, point(x, -.99f), point(x, .99f), view.scale * h * .16f)
    drawLine(Color.White, point(.28f, .61f), point(.76f, .61f), view.scale * h * .22f)
    repeat(4) { i ->
        val u = .37f + i * .085f
        drawLine(cover.side, point(u, .55f), point(u, .67f), view.scale * h * .035f)
    }
}
