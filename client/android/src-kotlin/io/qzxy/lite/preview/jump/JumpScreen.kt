// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.qzxy.lite.preview.MoreActivity
import io.qzxy.lite.preview.R

internal const val EXTRA_JUMP_GAME = MoreActivity.EXTRA_JUMP_GAME

internal fun openJumpGame(activity: Activity) {
    activity.startActivity(Intent(activity, MoreActivity::class.java).putExtra(EXTRA_JUMP_GAME, true))
}

@Composable
internal fun JumpScreen(back: () -> Unit, platformPreview: Boolean = false) {
    val context = LocalContext.current
    val records = remember(context) { context.getSharedPreferences("jump-game", Context.MODE_PRIVATE) }
    var best by remember(records) { mutableIntStateOf(records.getInt("best", 0)) }
    var game by remember(platformPreview) { mutableStateOf(JumpGame(platformPreview = platformPreview)) }
    val session = game
    val scoreText = rememberTextMeasurer()
    val sparks = remember { createJumpSprites() }
    val models = ImageBitmap.imageResource(R.drawable.jump_models)
    var skin by remember(records) { mutableStateOf(JumpSkin.equipped(records.getString("skin", null), best)) }
    var showSkins by remember { mutableStateOf(false) }
    val avatar = ImageBitmap.imageResource(skin.atlas())
    var unlockNotice by remember { mutableStateOf<JumpSkin?>(null) }
    var frame by remember(session) { mutableIntStateOf(0) }
    var phase by remember(session) { mutableStateOf(session.phase) }
    var paused by remember { mutableStateOf(false) }
    var touchInterrupted by remember(session) { mutableStateOf(false) }
    val hostView = LocalView.current
    val lifecycle = checkNotNull(hostView.findViewTreeLifecycleOwner()).lifecycle
    var active by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val colors = MaterialTheme.colorScheme

    DisposableEffect(hostView, phase == JumpPhase.FINISHED) {
        val wasOn = hostView.keepScreenOn
        if (phase != JumpPhase.FINISHED) hostView.keepScreenOn = true
        onDispose { hostView.keepScreenOn = wasOn }
    }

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

    LaunchedEffect(session, active, paused, showSkins) {
        if (!active || paused || showSkins) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (session.phase != JumpPhase.FINISHED) {
            withFrameNanos { now ->
                val oldScore = session.score
                session.advanceFrame((now - last) / 1_000_000_000.0)
                last = now
                phase = session.phase
                frame++
                if (session.score > oldScore) hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (session.score > best) {
                    unlockNotice = JumpSkin.entries.lastOrNull { !it.unlocked(best) && it.unlocked(session.score) } ?: unlockNotice
                    best = session.score
                    records.edit().putInt("best", best).apply()
                }
            }
        }
    }

    LaunchedEffect(unlockNotice) {
        if (unlockNotice != null) {
            kotlinx.coroutines.delay(2200)
            unlockNotice = null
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
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("得分 ${session.score}", style = MaterialTheme.typography.titleMedium)
                Text("最高 $best", color = colors.onSurfaceVariant)
                TextButton(onClick = {
                    session.cancelCharge()
                    phase = session.phase
                    frame++
                    showSkins = true
                }) { Text("皮肤") }
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp))) {
                Canvas(
                    Modifier.fillMaxSize().pointerInput(session, active, paused, showSkins) {
                        if (!active || paused || showSkins) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (!session.canPress) return@awaitEachGesture
                            touchInterrupted = false
                            session.press(down.position.x >= size.width / 2f)
                            phase = session.phase
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        if (active && !paused && !showSkins && session.canRelease) {
                                            touchInterrupted = change == null || change.isConsumed
                                            val end = if (touchInterrupted) SystemClock.uptimeMillis()
                                                else checkNotNull(change).uptimeMillis
                                            session.release((end - down.uptimeMillis).coerceAtLeast(0L) / 1000f)
                                        }
                                        break
                                    }
                                    session.aim(change.position.x >= size.width / 2f)
                                }
                            } finally {
                                session.cancelCharge()
                                phase = session.phase
                                frame++
                            }
                        }
                    },
                ) {
                    frame.let { drawJumpScene(session, scoreText, sparks, models, skin, avatar) }
                }
                if (frame.let { session.canRelease }) {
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
                            Button(onClick = { game = JumpGame(platformPreview = platformPreview) }) { Text("再跳一次") }
                        }
                    }
                }
            }
            Text(
                when {
                    unlockNotice != null -> "已解锁${unlockNotice?.title}"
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

    if (showSkins) {
        SkinPicker(skin, best, onDismiss = { showSkins = false }) { selected ->
            skin = selected
            records.edit().putString("skin", selected.name).apply()
            showSkins = false
        }
    }

    if (paused) {
        AlertDialog(
            onDismissRequest = { paused = false },
            title = { Text("游戏暂停") },
            confirmButton = { TextButton(onClick = { paused = false }) { Text("继续") } },
            dismissButton = { TextButton(onClick = { game = JumpGame(platformPreview = platformPreview); paused = false }) { Text("重新开始") } },
        )
    }
}


private fun JumpSkin.atlas() = when (this) {
    JumpSkin.PAWN -> R.drawable.jump_pawn
    JumpSkin.ROBOT -> R.drawable.jump_robot
    JumpSkin.CAT -> R.drawable.jump_cat
}

@Composable
private fun SkinPicker(equipped: JumpSkin, best: Int, onDismiss: () -> Unit, onEquip: (JumpSkin) -> Unit) {
    var previewFrame by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            for (frame in 0..29) {
                previewFrame = frame
                kotlinx.coroutines.delay(if (frame == 0) 420L else 42L)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("皮肤") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (skin in JumpSkin.entries) {
                    val atlas = ImageBitmap.imageResource(skin.atlas())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(64.dp)) {
                            val frame = if (skin == JumpSkin.ROBOT) previewFrame * 25 / 29 else previewFrame
                            val offset = androidx.compose.ui.unit.IntOffset(frame % 6 * 224, frame / 6 * 224)
                            val pixels = size.width.toInt().coerceAtLeast(1)
                            drawImage(atlas, srcOffset = offset, srcSize = androidx.compose.ui.unit.IntSize(224, 224),
                                dstSize = androidx.compose.ui.unit.IntSize(pixels, pixels))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(skin.title, style = MaterialTheme.typography.titleMedium)
                            if (!skin.unlocked(best)) Text("最高分达到 ${skin.requiredBest} 解锁 · $best / ${skin.requiredBest}")
                            else if (skin == equipped) Text("已装备")
                        }
                        if (skin.unlocked(best) && skin != equipped) TextButton(onClick = { onEquip(skin) }) { Text("装备") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
