// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.qzxy.lite.preview.MoreActivity

internal const val EXTRA_JUMP_GAME = "io.qzxy.lite.preview.JUMP_GAME"

internal fun openJumpGame(activity: Activity) {
    activity.startActivity(Intent(activity, MoreActivity::class.java).putExtra(EXTRA_JUMP_GAME, true))
}

@Composable
internal fun JumpScreen(back: () -> Unit) {
    val context = LocalContext.current
    val records = remember(context) { context.getSharedPreferences("jump-game", Context.MODE_PRIVATE) }
    var best by remember(records) { mutableIntStateOf(records.getInt("best", 0)) }
    var game by remember { mutableStateOf(JumpGame()) }
    val session = game
    var frame by remember(session) { mutableIntStateOf(0) }
    var phase by remember(session) { mutableStateOf(session.phase) }
    var paused by remember { mutableStateOf(false) }
    var touchInterrupted by remember(session) { mutableStateOf(false) }
    val hostView = LocalView.current
    val lifecycle = checkNotNull(hostView.findViewTreeLifecycleOwner()).lifecycle
    var active by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val colors = MaterialTheme.colorScheme

    DisposableEffect(lifecycle, session) {
        val observer = LifecycleEventObserver { _, _ ->
            active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!active) {
                session.cancelCharge()
                phase = session.phase
                frame++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(session, active, paused) {
        if (!active || paused) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (session.phase != JumpPhase.FINISHED) {
            withFrameNanos { now ->
                val oldScore = session.score
                session.advance(((now - last) / 1_000_000_000f).coerceIn(0f, .05f))
                last = now
                phase = session.phase
                frame++
                if (session.score > oldScore) hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (session.score > best) {
                    best = session.score
                    records.edit().putInt("best", best).apply()
                }
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = back) { Text("返回") }
                Text("跳一跳", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = {
                        session.cancelCharge()
                        phase = session.phase
                        paused = true
                    },
                    enabled = phase != JumpPhase.FINISHED,
                ) { Text("暂停") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("得分 ${session.score}", style = MaterialTheme.typography.titleMedium)
                Text("最高 $best", color = colors.onSurfaceVariant)
                Text("连击 ${session.streak}", color = colors.onSurfaceVariant)
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp))) {
                Canvas(Modifier.fillMaxSize()) {
                    frame.let { drawJumpScene(session) }
                }
                key(session) {
                    AndroidView(
                        factory = { JumpTouchView(it, session) },
                        modifier = Modifier.matchParentSize(),
                        update = { view ->
                            view.acceptsTouch = active && !paused
                            view.onGestureChanged = { interrupted ->
                                touchInterrupted = interrupted
                                phase = session.phase
                                frame++
                            }
                        },
                    )
                }
                if (phase == JumpPhase.CHARGING) {
                    LinearProgressIndicator(
                        progress = { frame.let { session.charge } },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).widthIn(max = 160.dp),
                    )
                }
                if (phase == JumpPhase.FINISHED) {
                    Surface(
                        Modifier.align(Alignment.Center).padding(16.dp),
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 6.dp,
                    ) {
                        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("本局得分 ${session.score}", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { game = JumpGame() }) { Text("再跳一次") }
                        }
                    }
                }
            }
            Text(
                when {
                    touchInterrupted -> "触摸中断，已按当前蓄力起跳"
                    session.next.size > 1 -> "分叉路上，蓄力时左右移动手指选台"
                    session.target.kind != PlatformKind.PLAIN -> "下一块 · ${session.target.kind.label}"
                    else -> "按住画面蓄力，松手起跳"
                },
                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                color = colors.onSurfaceVariant,
            )
        }
    }

    if (paused) {
        AlertDialog(
            onDismissRequest = { paused = false },
            title = { Text("游戏暂停") },
            confirmButton = { TextButton(onClick = { paused = false }) { Text("继续") } },
            dismissButton = { TextButton(onClick = { game = JumpGame(); paused = false }) { Text("重新开始") } },
        )
    }
}


/** Owns the pointer from ACTION_DOWN through the matching Android release. */
private class JumpTouchView(context: Context, private val game: JumpGame) : View(context) {
    var acceptsTouch = false
    var onGestureChanged: (Boolean) -> Unit = {}
    private var pointerId = -1
    private var pressedAt = 0L

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!acceptsTouch || game.phase != JumpPhase.READY) return false
            pointerId = event.getPointerId(0)
            pressedAt = event.eventTime
            parent?.requestDisallowInterceptTouchEvent(true)
            game.press(event.x >= width / 2f)
            onGestureChanged(false)
            return true
        }
        if (pointerId == -1) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(pointerId)
                if (index >= 0) game.aim(event.getX(index) >= width / 2f)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                if (event.getPointerId(index) == pointerId) {
                    game.aim(event.getX(index) >= width / 2f)
                    finishGesture(event.eventTime, interrupted = false)
                }
            }
            MotionEvent.ACTION_CANCEL -> finishGesture(event.eventTime, interrupted = true)
        }
        return true
    }

    private fun finishGesture(endedAt: Long, interrupted: Boolean) {
        val canRelease = acceptsTouch && game.phase == JumpPhase.CHARGING
        if (canRelease) game.release((endedAt - pressedAt).coerceAtLeast(0L) / 1000f)
        else game.cancelCharge()
        pointerId = -1
        parent?.requestDisallowInterceptTouchEvent(false)
        onGestureChanged(interrupted && canRelease)
    }
}
