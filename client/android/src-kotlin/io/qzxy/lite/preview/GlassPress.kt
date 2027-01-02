// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView

/** 按下时玻璃回弹缩放、指尖发光；松手确认点击时震动。只观察手势，不拦截点击和滚动。 */
@Composable
internal fun Modifier.glassPress(enabled: Boolean = true): Modifier {
    val motion = LocalCampusMotion.current
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val amount by animateFloatAsState(if (pressed && enabled) 1f else 0f,
        motion.spec(if (pressed) Response.Press else Response.Control), label = "glassPress")
    return pointerInput(enabled, motion.haptics) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            finger = down.position
            pressed = true
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    finger = change.position
                    // 滑动或长按不算点击
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    if (!change.pressed) {
                        if (motion.haptics && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis)
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        break
                    }
                }
            } finally { pressed = false }
        }
    }.graphicsLayer {
        val s = 1f - .03f * amount.coerceIn(0f, 1f) * motion.intensity
        scaleX = s
        scaleY = s
    }.drawWithContent {
        drawContent()
        if (amount > 0f) drawRect(Brush.radialGradient(
            listOf(Color.White.copy(alpha = (.18f * amount).coerceIn(0f, 1f)), Color.Transparent),
            finger, size.maxDimension * .75f))
    }
}
