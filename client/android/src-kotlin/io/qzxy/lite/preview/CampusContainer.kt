// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** One-shot geometry only. Never retain an Activity, a View, or a screenshot. */
internal class CampusAnchor {
    private var bounds = Rect.Zero
    val modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }

    fun open(key: String, action: () -> Unit) {
        val target = when (key) {
            "room", "score" -> AcademicActivity::class.java
            "check" -> AcademicStatusActivity::class.java
            "eval" -> EvaluationActivity::class.java
            "more", "torch" -> MoreActivity::class.java
            "theme" -> AppearanceActivity::class.java
            "account" -> AccountInfoActivity::class.java
            "changelog" -> ChangelogActivity::class.java
            "privacy" -> PrivacyActivity::class.java
            "diag" -> DiagActivity::class.java
            else -> null
        }
        pending = target?.let { Origin(it, bounds, SystemClock.uptimeMillis()) }
        action()
    }

    private data class Origin(val target: Class<*>, val bounds: Rect, val at: Long)
    companion object {
        private var pending: Origin? = null
        fun take(page: Page): Rect? {
            val source = pending
            pending = null
            return source?.takeIf { it.target == page.javaClass && !it.bounds.isEmpty &&
                SystemClock.uptimeMillis() - it.at < 1500 }?.bounds
        }
    }
}

@Composable
internal fun CampusContainer(source: Rect?, content: @Composable () -> Unit) {
    if (source == null) { content(); return }
    val motion = rememberMotion()
    val fraction = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(motion.reduced) { fraction.animateTo(1f, motion.spec(Response.Container)) }
    Box(Modifier.fillMaxSize().graphicsLayer {
        val rest = (1f - fraction.value).coerceIn(0f, 1f)
        val travel = rest * motion.intensity.coerceAtMost(1f)
        val start = maxOf(source.width / size.width, source.height / size.height).coerceIn(.28f, .85f)
        scaleX = 1f - (1f - start) * travel
        scaleY = scaleX
        translationX = (source.center.x - size.width * .5f) * travel
        translationY = (source.center.y - size.height * .5f) * travel
        alpha = 1f - rest * .85f
        clip = travel > .005f
        shape = CampusContour((32 * travel).toInt())
    }) { content() }
}
