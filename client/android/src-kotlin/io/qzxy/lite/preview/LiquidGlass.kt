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

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity

// 背景和玻璃用同一个函数计算光斑，玻璃边缘偏移取样坐标即得到折射，无需截屏。
private const val AGSL = """
uniform float2 screen, origin, size;
uniform float bevel, strength, pane, veil;
layout(color) uniform half4 base, c1, c2, c3, tint;

float orb(float2 p, float2 c, float r, float soft) {
    return 1.0 - smoothstep(r - soft, r + soft, distance(p, c * screen));
}
half3 bg(float2 p) {
    float w = screen.x;
    half3 col = base.rgb;
    col = mix(col, c1.rgb, strength * orb(p, float2(0.05, 0.10), w * 0.52, w * 0.07));
    col = mix(col, c2.rgb, strength * orb(p, float2(0.98, 0.38), w * 0.46, w * 0.07));
    col = mix(col, c3.rgb, strength * orb(p, float2(0.12, 0.72), w * 0.44, w * 0.07));
    col = mix(col, c1.rgb, strength * orb(p, float2(0.90, 0.92), w * 0.36, w * 0.07));
    return col;
}
half4 main(float2 p) {
    float2 world = p + origin;
    if (pane < 0.5) return half4(bg(world), 1.0);
    float2 half_ = size * 0.5;
    float2 q = p - half_;
    float r = min(bevel * 1.4, min(half_.x, half_.y));
    float2 d = abs(q) - (half_ - r);
    float sd = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
    float2 n = sign(q) * (max(d.x, d.y) > 0.0 ? normalize(max(d, 0.0)) :
        (d.x > d.y ? float2(1.0, 0.0) : float2(0.0, 1.0)));
    float edge = clamp(1.0 + sd / bevel, 0.0, 1.0);
    float2 bend = -n * edge * edge * bevel * 2.2;
    half3 col = half3(bg(world + bend * 1.18).r, bg(world + bend).g, bg(world + bend * 0.82).b);
    col = mix(col, tint.rgb, veil * (1.0 - 0.7 * edge));
    float light = abs(dot(n, float2(-0.707, -0.707)));
    col += pow(edge, 7.0) * (0.15 + 0.85 * light * light);
    col += 0.07 * (1.0 - smoothstep(0.0, 0.5, p.y / size.y));
    return half4(col, 1.0);
}
"""

@RequiresApi(33)
@Composable
private fun Modifier.glassShader(pane: Boolean, tint: Color): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = Theme.dark()
    val view = LocalView.current
    val bevel = with(LocalDensity.current) { 18.dp.toPx() }
    val shader = remember { RuntimeShader(AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        shader.setFloatUniform("screen", view.rootView.width.toFloat(), view.rootView.height.toFloat())
        shader.setFloatUniform("origin", origin.x, origin.y)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("bevel", bevel)
        shader.setFloatUniform("strength", if (dark) .45f else .50f)
        shader.setFloatUniform("pane", if (pane) 1f else 0f)
        shader.setFloatUniform("veil", if (dark) .55f else .52f)
        shader.setColorUniform("base", colors.background.toArgb())
        shader.setColorUniform("c1", colors.primary.toArgb())
        shader.setColorUniform("c2", lerp(colors.primary, Color(0xFFB06CFF), .7f).toArgb())
        shader.setColorUniform("c3", lerp(colors.primary, Color(0xFF35D6C8), .7f).toArgb())
        shader.setColorUniform("tint", tint.toArgb())
        drawRect(brush)
    }
}

/** 页面底色：彩色光斑，供上层玻璃折射。Android 12 及以下为纯色。 */
@Composable
internal fun Modifier.liquidBackdrop(): Modifier =
    if (Build.VERSION.SDK_INT >= 33) glassShader(false, Color.Transparent)
    else background(MaterialTheme.colorScheme.background)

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
    if (glass && Build.VERSION.SDK_INT >= 33) return clip(shape).glassShader(true, tint).border(1.dp, rim, shape)
    return clip(shape)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = top), tint.copy(alpha = bottom))))
        .border(1.dp, rim, shape)
}
