// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FRAME_SIZE = 80
private const val FRAME_COUNT = 8

internal enum class JumpSprite { DUST, SPARK }

internal fun createJumpSprites(): ImageBitmap {
    val bitmap = Bitmap.createBitmap(FRAME_SIZE * FRAME_COUNT, FRAME_SIZE * JumpSprite.entries.size,
        Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = FRAME_SIZE / 2f
    for (sprite in JumpSprite.entries) {
        for (frame in 0 until FRAME_COUNT) {
            val progress = frame.toFloat() / FRAME_COUNT
            val opacity = 1f - progress
            canvas.save()
            canvas.translate((frame * FRAME_SIZE).toFloat(), (sprite.ordinal * FRAME_SIZE).toFloat())
            for (particle in 0..8) {
                val angle = particle * 2f * PI.toFloat() / 9f
                val radius = 7f + progress * (17f + particle % 3 * 4f)
                val x = center + cos(angle) * radius
                val y = center + sin(angle) * radius * .58f - progress * 3f
                if (sprite == JumpSprite.DUST) {
                    paint.color = 0xFFFFD9AE.toInt()
                    paint.alpha = (opacity * 100f).roundToInt()
                    canvas.drawCircle(x, y, 2.2f + progress * 3.5f, paint)
                } else {
                    paint.color = 0xFFFFE198.toInt()
                    paint.alpha = (opacity * 245f).roundToInt()
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeWidth = 1.6f + opacity
                    canvas.drawLine(x, y, x + cos(angle) * 5f, y + sin(angle) * 3f, paint)
                }
            }
            canvas.restore()
        }
    }
    return bitmap.asImageBitmap()
}

internal fun DrawScope.drawJumpSprite(
    atlas: ImageBitmap, sprite: JumpSprite, progress: Float, center: Offset, diameter: Float,
) {
    if (progress < 0f || progress >= 1f) return
    val frame = (progress * FRAME_COUNT).toInt()
    val size = diameter.roundToInt().coerceAtLeast(1)
    drawImage(atlas,
        srcOffset = IntOffset(frame * FRAME_SIZE, sprite.ordinal * FRAME_SIZE),
        srcSize = IntSize(FRAME_SIZE, FRAME_SIZE),
        dstOffset = IntOffset((center.x - size / 2f).roundToInt(), (center.y - size / 2f).roundToInt()),
        dstSize = IntSize(size, size))
}
