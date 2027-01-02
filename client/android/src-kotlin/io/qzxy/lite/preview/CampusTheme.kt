// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val campusTypography = Typography(
    displaySmall = TextStyle(fontSize = 38.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    headlineMedium = TextStyle(fontSize = 30.sp, lineHeight = 38.sp,
        fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = UiTokens.CARD_TITLE.sp, lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
)

// A flatter shoulder than a circular arc, tangent to each straight edge.
internal data class CampusContour(val radius: Int) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val r = minOf(with(density) { radius.dp.toPx() } * 1.28f, w / 2, h / 2)
        val t = r * .31f
        return Outline.Generic(Path().apply {
            moveTo(r, 0f)
            lineTo(w-r, 0f)
            cubicTo(w-t, 0f, w, t, w, r)
            lineTo(w, h-r)
            cubicTo(w, h-t, w-t, h, w-r, h)
            lineTo(r, h)
            cubicTo(t, h, 0f, h-t, 0f, h-r)
            lineTo(0f, r)
            cubicTo(0f, t, t, 0f, r, 0f)
            close()
        })
    }
}

private val campusShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(22.dp), large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private data class CampusPalette(
    val dark: Boolean,
    val accent: Int,
    val onAccent: Int,
    val soft: Int,
    val ink: Int,
    val background: Int,
    val surface: Int,
    val muted: Int,
    val line: Int,
    val danger: Int,
)

@Composable
internal fun CampusTheme(revision: Int = 0, content: @Composable () -> Unit) {
    val palette = remember(revision) {
        CampusPalette(Theme.dark(), AppUi.ACCENT, AppUi.ON_ACCENT, AppUi.SOFT, AppUi.INK,
            AppUi.BG, AppUi.SURFACE, AppUi.MUTED, AppUi.LINE, AppUi.DANGER)
    }
    val motion = rememberMotion()
    val target = remember(palette) {
        val base = if (palette.dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = Color(palette.accent),
            onPrimary = Color(palette.onAccent),
            primaryContainer = lerp(Color(palette.surface), Color(palette.accent), if (palette.dark) .2f else .11f),
            secondary = Color(palette.accent),
            secondaryContainer = Color(palette.soft),
            onSecondaryContainer = Color(palette.ink),
            surfaceTint = Color(palette.accent),
            surfaceContainer = Color(palette.surface),
            surfaceContainerLow = Color(palette.surface),
            surfaceContainerHigh = Color(palette.soft),
            surfaceContainerHighest = Color(palette.soft),
            onPrimaryContainer = Color(palette.ink),
            background = Color(palette.background),
            onBackground = Color(palette.ink),
            surface = Color(palette.surface),
            onSurface = Color(palette.ink),
            surfaceVariant = Color(palette.soft),
            onSurfaceVariant = Color(palette.muted),
            outline = Color(palette.line),
            outlineVariant = Color(palette.line),
            error = Color(palette.danger),
        )
    }
    @Composable fun tone(c: Color) = animateColorAsState(c, motion.spec(Response.Container), label = "theme").value
    val colors = target.copy(
        primary = tone(target.primary), onPrimary = tone(target.onPrimary),
        primaryContainer = tone(target.primaryContainer), onPrimaryContainer = tone(target.onPrimaryContainer),
        background = tone(target.background), onBackground = tone(target.onBackground),
        surface = tone(target.surface), onSurface = tone(target.onSurface),
        surfaceVariant = tone(target.surfaceVariant), onSurfaceVariant = tone(target.onSurfaceVariant),
        outline = tone(target.outline), outlineVariant = tone(target.outlineVariant))
    CompositionLocalProvider(LocalCampusMotion provides motion) {
        MaterialTheme(colorScheme = colors, typography = campusTypography, shapes = campusShapes, content = content)
    }
}

@Composable
internal fun CampusCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().liquidGlass(CampusContour(22)), shape = CampusContour(22),
        color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
