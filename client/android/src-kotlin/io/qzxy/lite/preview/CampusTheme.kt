// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

@Composable
internal fun CampusTheme(revision: Int = 0, content: @Composable () -> Unit) {
    val colors = remember(revision) {
        val base = if (Theme.dark()) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = Color(AppUi.ACCENT),
            onPrimary = Color(AppUi.ON_ACCENT),
            primaryContainer = Color(AppUi.SOFT),
            onPrimaryContainer = Color(AppUi.INK),
            background = Color(AppUi.BG),
            onBackground = Color(AppUi.INK),
            surface = Color(AppUi.SURFACE),
            onSurface = Color(AppUi.INK),
            surfaceVariant = Color(AppUi.SOFT),
            onSurfaceVariant = Color(AppUi.MUTED),
            outline = Color(AppUi.LINE),
            outlineVariant = Color(AppUi.LINE),
            error = Color(AppUi.DANGER),
        )
    }
    MaterialTheme(colorScheme = colors, typography = campusTypography, shapes = campusShapes,
        content = content)
}
