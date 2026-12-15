// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle

internal data class CampusMotion(
    val speed: Float = 1f, val strength: Float = 1f,
    val glass: Boolean = true, val haptics: Boolean = true, val reduced: Boolean = false
) {
    val intensity get() = if (reduced) 0f else strength
    fun <T> spec(mass: Response = Response.Control): FiniteAnimationSpec<T> =
        if (intensity == 0f) snap() else spring(
            dampingRatio = (1f - (1f - mass.damping) * intensity).coerceAtLeast(.58f),
            stiffness = mass.stiffness * speed * speed)
}

internal enum class Response(val stiffness: Float, val damping: Float) {
    Press(1550f,.93f), Control(680f,.81f), Container(345f,.9f), Layout(420f,.88f), Digit(540f,.94f)
}

internal val LocalCampusMotion = staticCompositionLocalOf { CampusMotion() }

internal fun Context.motionStore() = getSharedPreferences("campus_motion", Context.MODE_PRIVATE)

@Composable
internal fun rememberMotion(): CampusMotion {
    val context = LocalContext.current
    val store = remember(context) { context.motionStore() }
    fun read() = CampusMotion(store.getFloat("speed",1f),store.getFloat("strength",1f),
        store.getBoolean("glass",true),store.getBoolean("haptics",true),
        store.getBoolean("reduce",false) || !android.animation.ValueAnimator.areAnimatorsEnabled())
    var current by remember(store) { mutableStateOf(read()) }
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> current = read() }
        store.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return current
}

@Composable
internal fun CampusAnimatedNumber(value: String, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = MaterialTheme.colorScheme.onSurface) {
    val motion = LocalCampusMotion.current
    val numeric = style.copy(fontFeatureSettings = "tnum")
    Row(modifier.clearAndSetSemantics { contentDescription = value }) {
        value.forEachIndexed { i, c ->
            key(value.length - i) {
                if (!c.isDigit() || motion.intensity == 0f) Text(c.toString(), style = numeric, color = color)
                else AnimatedContent(c, transitionSpec = {
                    val sign = if (targetState > initialState) 1 else -1
                    (slideInVertically(motion.spec(Response.Digit)) { sign * it } +
                        fadeIn(motion.spec())) togetherWith
                        (slideOutVertically(motion.spec(Response.Digit)) { -sign * it } + fadeOut(motion.spec()))
                }, label = "digit") { digit -> Text(digit.toString(), style = numeric, color = color) }
            }
        }
    }
}
