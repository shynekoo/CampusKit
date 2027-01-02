// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp


/** 页面底色：几团柔和的彩色光晕。 */
@Composable
internal fun Modifier.liquidBackdrop(): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = Theme.dark()
    val strength = if (dark) .26f else .22f
    val blue = colors.primary
    val violet = lerp(colors.primary, Color(0xFFB06CFF), .7f)
    val teal = lerp(colors.primary, Color(0xFF35D6C8), .7f)
    val base = colors.background
    return drawBehind {
        drawRect(base)
        fun glow(color: Color, x: Float, y: Float, r: Float) {
            val center = Offset(size.width * x, size.height * y)
            val radius = size.width * r
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = strength), Color.Transparent),
                center, radius), radius, center)
        }
        glow(blue, 0f, .05f, .95f)
        glow(violet, 1f, .38f, .85f)
        glow(teal, .1f, .85f, .9f)
    }
}

/** 液态玻璃表面：半透明填充加高光描边。用户关闭毛玻璃时退回不透明。 */
@Composable
internal fun Modifier.liquidGlass(shape: Shape, tint: Color = MaterialTheme.colorScheme.surface): Modifier {
    val dark = Theme.dark()
    val glass = LocalCampusMotion.current.glass
    val top = if (!glass) 1f else if (dark) .68f else .74f
    val bottom = if (!glass) 1f else if (dark) .48f else .50f
    val shine = if (dark) .34f else .95f
    val rim = Brush.linearGradient(listOf(
        Color.White.copy(alpha = shine),
        Color.White.copy(alpha = shine * .15f),
        Color.White.copy(alpha = shine * .6f),
    ))
    return clip(shape)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = top), tint.copy(alpha = bottom))))
        .border(1.dp, rim, shape)
}
