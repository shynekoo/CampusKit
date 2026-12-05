// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.BorderStroke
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
    headlineMedium = TextStyle(fontSize = UiTokens.PAGE_TITLE.sp, lineHeight = 34.sp,
        fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = UiTokens.CARD_TITLE.sp, lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = UiTokens.BODY.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = UiTokens.BODY_SMALL.sp, lineHeight = 17.sp),
)

private val campusShapes = Shapes(medium = RoundedCornerShape(UiTokens.CARD_RADIUS.dp))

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
    val colors = remember(palette) {
        val base = if (palette.dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = Color(palette.accent),
            onPrimary = Color(palette.onAccent),
            primaryContainer = Color(palette.soft),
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
    MaterialTheme(colorScheme = colors, typography = campusTypography, shapes = campusShapes,
        content = content)
}

@Composable
internal fun CampusCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)
    }
}
