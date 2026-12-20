// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

internal enum class CampusSky(val title: String, val sky: Color, val sun: Color, val floor: Color, val night: Float, val dusk: Float) {
    DAWN("晨曦", Color(0xffedafbd), Color(0xffffe5c5), Color(0xffa1b8ad), .06f, .36f),
    DAY("晴空", Color(0xff639fd9), Color(0xfff4faff), Color(0xff86b6aa), 0f, 0f),
    SUNSET("黄昏", Color(0xff8979b7), Color(0xffffb080), Color(0xff796e90), .32f, 1f),
    NIGHT("星空", Color(0xff091634), Color(0xff7875a3), Color(0xff172d46), 1f, 0f),
    BLOOM("樱花", Color(0xffd89ac0), Color(0xffffedf1), Color(0xffbf979f), .07f, .12f),
    SNOW("冬日", Color(0xff82abce), Color(0xfffbffff), Color(0xff92afcb), .12f, .08f);

    companion object {
        fun current(hour: Int) = when (hour) {
            in 5..7 -> DAWN
            in 8..16 -> DAY
            in 17..18 -> SUNSET
            else -> NIGHT
        }
    }
}

internal fun DrawScope.drawCampusBackdrop(game: JumpGame, scale: Float, scene: CampusSky) {
    val sky = scene.sky
    val light = scene.sun
    val night = scene.night
    val dusk = scene.dusk
    val haze = lerp(light, scene.floor, .38f)
    val ground = scene.floor
    drawRect(Brush.verticalGradient(0f to sky, .42f to light, .61f to haze, 1f to ground))

    val horizon = size.height * .43f
    drawSkyDetails(game.time, scale, horizon, night, dusk, light)
    val drift = tanh((game.camera.x - game.camera.z) * .12f) * scale
    drawHills(horizon, scale, drift * .35f, lerp(Color(0xFFAAC2BA), Color(0xFF3B486A), night))
    drawHills(horizon + scale * .16f, scale * .72f, -drift * .68f + scale * .6f,
        lerp(Color(0xFF93AFAC), Color(0xFF313F60), night))

    val campusBase = horizon + scale * .22f
    val courtWidth = minOf(size.width * .82f, scale * 5.2f)
    val campusScale = courtWidth / 5.5f
    val center = Offset(size.width * .51f - drift * .48f, campusBase)
    drawCampus(center, campusScale, night)

    // The haze fades the distant pavement into the play area.
    val mist = lerp(Color(0xFFDCE2C8), Color(0xFF4E6278), night)
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, mist.copy(alpha = .41f), Color.Transparent),
            startY = campusBase - scale * .13f, endY = campusBase + scale * 1.13f,
        ),
        Offset(0f, campusBase - scale * .13f), Size(size.width, scale * 1.26f),
    )
}

private fun DrawScope.drawSkyDetails(time: Float, scale: Float, horizon: Float, night: Float, dusk: Float, haze: Color) {
    val sun = Offset(size.width * .22f, horizon * (.37f + dusk * .26f))
    val glow = Color(0xFFFFD9A3).copy(alpha = (1f - night) * .48f)
    drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), sun, scale * .85f), scale * .85f, sun)
    drawCircle(Color(0xFFFFF0C8), scale * .205f, sun, alpha = (1f - night) * .92f)

    for (strip in 0..3) {
        val x = size.width * (.18f + strip * .23f) + sin(time * .028f + strip) * scale * .36f
        val y = horizon * (.18f + (strip * 7 % 5) * .12f)
        val reach = scale * (1.07f + strip % 2 * .64f)
        val height = scale * (.087f + strip % 3 * .024f)
        val cloud = Path().apply {
            moveTo(x - reach, y)
            cubicTo(x - reach * .65f, y - height * .16f, x - reach * .31f, y - height * 1.29f, x + reach * .10f, y - height)
            cubicTo(x + reach * .42f, y - height * .71f, x + reach * .64f, y - height * .39f, x + reach, y)
            cubicTo(x + reach * .39f, y + height * .22f, x - reach * .4f, y + height * .15f, x - reach, y)
            close()
        }
        val tint = lerp(lerp(Color(0xFFF7F6DE), haze, .3f), Color(0xFF53648B), night)
        drawPath(cloud, Brush.horizontalGradient(listOf(Color.Transparent, tint, Color.Transparent),
            x - reach, x + reach), alpha = .60f - night * .25f)
    }

    if (night > .02f) {
        for (star in 0..31) {
            val x = size.width * ((star * 89 + 17) % 347) / 347f
            val y = horizon * ((star * 73 + 31) % 193) / 224f
            val shimmer = .74f + sin(time * .76f + star * 1.7f) * .24f
            drawCircle(Color(0xFFE9F2FF), scale * (.009f + star % 5 * .003f), Offset(x, y),
                alpha = night * .79f * shimmer)
        }
        val moon = Offset(size.width * .77f, horizon * .36f)
        val glowColor = Color(0xFFCBD6FF).copy(alpha = night * .31f)
        drawCircle(Brush.radialGradient(listOf(glowColor, Color.Transparent), moon, scale * .61f), scale * .61f, moon)
        drawCircle(Color(0xFFFFEDCF), scale * .154f, moon, alpha = night * .93f)
        drawCircle(Color(0xFFE0CBAC), scale * .038f, moon + Offset(-.053f, .04f) * scale, alpha = night * .57f)
        drawCircle(Color(0xFFE0CBAC), scale * .023f, moon + Offset(.051f, -.026f) * scale, alpha = night * .42f)
    }
}

private fun DrawScope.drawHills(horizon: Float, rise: Float, shift: Float, color: Color) {
    val width = size.width
    val left = -.23f * width + shift
    val path = Path().apply {
        moveTo(left, horizon + rise * .15f)
        cubicTo(left + width * .25f, horizon - rise * .73f, left + width * .39f, horizon - rise * .44f,
            left + width * .57f, horizon - rise * .17f)
        cubicTo(left + width * .89f, horizon + rise * .33f, left + width * 1.04f, horizon - rise * .83f,
            left + width * 1.44f, horizon - rise * .14f)
        lineTo(width * 1.35f, horizon + rise * 1.05f)
        lineTo(-width * .40f, horizon + rise * 1.05f)
        close()
    }
    drawPath(path, Brush.verticalGradient(listOf(color, color.copy(alpha = .18f)),
        horizon - rise * .65f, horizon + rise * 1.05f))
}

private fun DrawScope.drawCampus(origin: Offset, unit: Float, night: Float) {
    fun ink(day: Long, dark: Long) = lerp(Color(day), Color(dark), night)
    val facade = ink(0xFFB5C4B3, 0xFF475372)
    val shadow = ink(0xFF899F9D, 0xFF323D5D)
    val glass = ink(0xFF829D9C, 0xFF374D70)
    val trim = ink(0xFFDBD8B9, 0xFF65718B)
    val windows = ink(0xFFCAD8C0, 0xFFDDB886)
    fun point(x: Float, y: Float) = origin + Offset(x, y) * unit
    fun wall(x: Float, y: Float, w: Float, h: Float, color: Color) =
        drawRect(color, point(x, y), Size(w * unit, h * unit))

    fun wing(left: Float, height: Float, width: Float, bays: Int) {
        val top = -height
        wall(left, top, width, height, facade)
        wall(left, top, width, .064f, trim)
        wall(left, -.18f, width, .18f, shadow)
        val pitch = width / bays
        for (bay in 0 until bays) {
            val x = left + bay * pitch
            wall(x + pitch * .15f, top + .155f, pitch * .63f, .34f, glass)
            wall(x + pitch * .21f, top + .195f, pitch * .14f, .19f, windows.copy(alpha = .82f))
            if (bay % 3 != 1) {
                wall(x + pitch * .47f, top + .195f, pitch * .18f, .19f, windows.copy(alpha = .58f))
            }
            wall(x + pitch * .15f, top + .37f, pitch * .63f, .032f, trim)
        }
    }

    wing(-2.64f, .72f, 1.51f, 5)
    wing(1.04f, .62f, 1.57f, 5)
    // Raised central reading hall with ribs and a pitched canopy.
    wall(-1.10f, -1.015f, 2.20f, 1.015f, shadow)
    wall(-.96f, -.94f, 1.86f, .94f, glass)
    for (column in 0..6) {
        val x = -.91f + column * .29f
        wall(x, -.89f, .07f, .76f, facade)
        if (column % 3 != 1) {
            wall(x + .091f, -.79f, .13f, .44f, windows.copy(alpha = .58f))
        }
    }
    val canopy = Path().apply {
        val a = point(-1.24f, -.94f)
        val b = point(-.69f, -1.17f)
        val c = point(1.19f, -1.02f)
        val d = point(1.03f, -.90f)
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
        lineTo(c.x, c.y)
        lineTo(d.x, d.y)
        close()
    }
    drawPath(canopy, trim)
    drawPath(canopy, facade.copy(alpha = .81f), style = Stroke(unit * .022f))
    wall(-.67f, -.28f, 1.27f, .075f, trim)
    wall(-.68f, -.205f, 1.29f, .19f, shadow)
    for (step in 0..3) {
        wall(-.52f - step * .068f, -.12f + step * .037f, 1.04f + step * .136f, .021f, trim)
    }

    val bark = ink(0xFF839E93, 0xFF3E516B)
    val leaves = ink(0xFF8FAF9F, 0xFF476682)
    val brightLeaves = ink(0xFFA9BFAA, 0xFF527088)
    for (tree in 0..5) {
        val x = when (tree) {
            0 -> -2.8f
            1 -> -2.33f
            2 -> -1.32f
            3 -> 1.42f
            4 -> 2.16f
            else -> 2.79f
        }
        val height = .31f + tree % 3 * .075f
        drawLine(bark, point(x, .065f), point(x, -height / 2f), unit * .035f, cap = StrokeCap.Round)
        drawOval(leaves, point(x - .15f, -height), Size(unit * .30f, unit * height * .85f))
        drawOval(brightLeaves.copy(alpha = .63f), point(x - .103f, -height * 1.02f),
            Size(unit * .214f, unit * height * .61f))
    }
}

internal fun DrawScope.weather(scene: CampusSky, t: Float, scale: Float, rich: Boolean) {
    if (scene == CampusSky.NIGHT) {
        val p = (t % 8f) / 1.1f
        if (p < 1f) {
            val end = Offset(size.width * (.92f - p * .65f), size.height * (.08f + p * .2f))
            drawLine(Color.White, end, end + Offset(scale, -scale * .5f), scale * .023f,
                alpha = sin(p * PI.toFloat()).coerceIn(0f, 1f))
        }
    }
    if (scene != CampusSky.BLOOM && scene != CampusSky.SNOW) return
    val bloom = scene == CampusSky.BLOOM
    repeat(if (rich) 46 else 14) { i ->
        val drift = sin(t * .9f + i) * scale * .34f
        val at = Offset(size.width * ((i * .618f) % 1f) + drift,
            size.height * ((i * .237f + t * (.044f + i % 5 * .008f)) % 1f))
        val r = scale * (.022f + (i % 4) * .009f)
        if (bloom) {
            rotate(i * 53f + t * 95f, at) {
                drawOval(if (i % 2 == 0) Color(0xaffff2f6) else Color(0xbfff99bc),
                    at - Offset(r * 1.8f, r), Size(r * 3.6f, r * 2f))
            }
        } else drawCircle(Color.White.copy(.78f), r, at)
    }
}
