// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner

@Composable
internal fun JumpScreen(back: () -> Unit) {
    val context = LocalContext.current
    val records = remember(context) { context.getSharedPreferences("jump-game", Context.MODE_PRIVATE) }
    var best by remember(records) { mutableIntStateOf(records.getInt("best", 0)) }
    var session by remember { mutableStateOf(JumpGame()) }
    val game = session
    var phase by remember(game) { mutableStateOf(game.phase) }
    var frame by remember(game) { mutableStateOf(game.frame()) }
    val lifecycle = checkNotNull(LocalView.current.findViewTreeLifecycleOwner()).lifecycle
    var active by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val colors = MaterialTheme.colorScheme

    fun refresh() {
        phase = game.phase
        frame = game.frame()
        if (game.score > best) {
            best = game.score
            records.edit().putInt("best", best).apply()
        }
    }

    DisposableEffect(lifecycle, game) {
        val observer = LifecycleEventObserver { _, _ ->
            active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!active && game.phase == JumpPhase.CHARGING) {
                game.cancelCharge()
                refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(game, phase, active) {
        if (!active || phase == JumpPhase.READY || phase == JumpPhase.FINISHED) return@LaunchedEffect
        val animatedPhase = phase
        var last = withFrameNanos { it }
        while (game.phase == animatedPhase) {
            withFrameNanos { now ->
                game.advance(((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f))
                last = now
                refresh()
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = back) { Text("‹ 返回") }
                    Text("跳一跳", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("得分 ${game.score}", style = MaterialTheme.typography.titleMedium)
                    Text("最高 ${best}", color = colors.onSurfaceVariant)
                    Text("连击 ${game.streak}", color = colors.onSurfaceVariant)
                }

                Canvas(
                    Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(22.dp)),
                ) {
                    drawJumpScene(
                        frame, colors.surface, colors.surfaceContainerHighest, colors.tertiaryContainer,
                        colors.onTertiaryContainer, colors.primary,
                    )
                }

                if (phase == JumpPhase.FINISHED) {
                    Button(onClick = { session = JumpGame() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("再跳一次")
                    }
                } else {
                    val canCharge = active && (phase == JumpPhase.READY || phase == JumpPhase.CHARGING)
                    val controlColor = if (canCharge) colors.primaryContainer else colors.surfaceVariant
                    val controlText = if (canCharge) colors.onPrimaryContainer else colors.onSurfaceVariant
                    val label = when (phase) {
                        JumpPhase.CHARGING -> "松开起跳"
                        JumpPhase.READY -> "按住蓄力"
                        else -> "跳跃中"
                    }
                    val input = if (active) {
                        Modifier.pointerInput(game) {
                            detectTapGestures(onPress = {
                                if (game.phase == JumpPhase.READY) {
                                    game.press()
                                    refresh()
                                    try {
                                        if (tryAwaitRelease()) game.release()
                                    } finally {
                                        game.cancelCharge()
                                        refresh()
                                    }
                                }
                            })
                        }
                    } else Modifier
                    val accessibility = if (canCharge) {
                        Modifier.semantics {
                            role = Role.Button
                            onClick(label = label) {
                                if (game.phase == JumpPhase.READY) game.press() else game.release()
                                refresh()
                                true
                            }
                        }
                    } else Modifier
                    Box(
                        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp))
                            .background(controlColor).then(input).then(accessibility),
                        contentAlignment = Alignment.Center,
                    ) {
                        val meterColor = colors.primary.copy(alpha = 0.32f)
                        Canvas(Modifier.matchParentSize()) {
                            drawRect(meterColor, size = Size(size.width * frame.power, size.height))
                        }
                        Text(label, color = controlText, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    if (phase == JumpPhase.FINISHED) "本局结束" else "按得越久跳得越远，落在中心可连击。",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun DrawScope.drawJumpScene(
    frame: JumpFrame,
    sky: Color,
    horizon: Color,
    platform: Color,
    platformEdge: Color,
    marker: Color,
) {
    val unit = minOf(size.width / 5.9f, size.height * 0.34f)
    if (unit <= 0f) return
    val ground = size.height * 0.62f
    fun screenX(world: Float) = size.width * 0.24f + (world - frame.camera) * unit

    drawRect(Brush.verticalGradient(listOf(sky, horizon)))
    clipRect {
        // An abstract campus skyline behind the rooftops.
        val span = unit * 0.9f
        val drift = frame.camera * unit * 0.18f
        val offset = drift % span
        val firstBuilding = (drift / span).toInt()
        val blocks = (size.width / span).toInt() + 2
        for (column in 0 until blocks) {
            val height = unit * (0.80f + ((firstBuilding + column) % 4) * 0.18f)
            val left = column * span - offset
            val top = ground + unit * 0.38f - height
            val width = span * 0.82f
            drawRect(platformEdge.copy(alpha = 0.10f), Offset(left, top), Size(width, size.height - top))
            for (row in 0..2) {
                drawRect(
                    sky.copy(alpha = 0.52f),
                    Offset(left + width * 0.20f, top + unit * (0.15f + row * 0.17f)),
                    Size(width * 0.54f, unit * 0.04f),
                )
            }
        }

        for (roof in listOfNotNull(frame.previous, frame.current, frame.next)) {
            val center = screenX(roof.center)
            val left = center - roof.halfWidth * unit
            val width = 2f * roof.halfWidth * unit
            val depth = unit * 0.5f
            drawRoundRect(
                Brush.verticalGradient(listOf(platformEdge.copy(alpha = 0.90f), platformEdge.copy(alpha = 0.42f)),
                    startY = ground, endY = ground + depth),
                topLeft = Offset(left, ground),
                size = Size(width, depth),
                cornerRadius = CornerRadius(unit * 0.08f),
            )
            drawRoundRect(
                platform, Offset(left, ground), Size(width, unit * 0.13f), CornerRadius(unit * 0.055f),
            )
            val target = width * 0.25f
            drawRoundRect(
                marker, Offset(center - target / 2, ground), Size(target, unit * 0.046f),
                CornerRadius(unit * 0.023f),
            )
        }

        val bodyWidth = unit * 0.58f
        val bodyHeight = unit * (0.35f - frame.power * 0.10f)
        val x = screenX(frame.x)
        val foot = ground - frame.height * unit
        val paper = Path().apply {
            moveTo(x - bodyWidth * 0.55f, foot - bodyHeight * 0.6f)
            lineTo(x + bodyWidth * 0.56f, foot - bodyHeight)
            lineTo(x + bodyWidth * 0.12f, foot)
            lineTo(x - bodyWidth * 0.03f, foot - bodyHeight * 0.36f)
            close()
        }
        drawPath(paper, Color(0xFFFFA879))
        drawLine(
            Color(0xFF9F291D), Offset(x - bodyWidth * 0.03f, foot - bodyHeight * 0.36f),
            Offset(x + bodyWidth * 0.47f, foot - bodyHeight * 0.87f), strokeWidth = unit * 0.023f,
        )
    }
}
