// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.qzxy.lite.preview.MoreActivity
import io.qzxy.lite.preview.R
import io.qzxy.lite.preview.JournalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val EXTRA_JUMP_GAME = MoreActivity.EXTRA_JUMP_GAME

internal fun openJumpGame(activity: Activity) {
    activity.startActivity(Intent(activity, MoreActivity::class.java).putExtra(EXTRA_JUMP_GAME, true))
}

private val platformDrawables = intArrayOf(
    R.drawable.jump_pad_00, R.drawable.jump_pad_01, R.drawable.jump_pad_02, R.drawable.jump_pad_03,
    R.drawable.jump_pad_04, R.drawable.jump_pad_05, R.drawable.jump_pad_06, R.drawable.jump_pad_07,
    R.drawable.jump_pad_08, R.drawable.jump_pad_09, R.drawable.jump_pad_10, R.drawable.jump_pad_11,
    R.drawable.jump_pad_12, R.drawable.jump_pad_13, R.drawable.jump_pad_14, R.drawable.jump_pad_15,
    R.drawable.jump_pad_16, R.drawable.jump_pad_17, R.drawable.jump_pad_18, R.drawable.jump_pad_19,
    R.drawable.jump_pad_20, R.drawable.jump_pad_21,
)

@Composable
private fun loadPlatformModels(highFrames: Set<Int>): PlatformModels? {
    val resources = LocalContext.current.resources
    val standard by produceState<List<ImageBitmap>?>(null, resources) {
        value = withContext(Dispatchers.Default) {
            platformDrawables.mapIndexed { index, id ->
                val options = BitmapFactory.Options().apply {
                    inScaled = false
                    inSampleSize = if (index in 3..10) 1 else 2
                }
                BitmapFactory.decodeResource(resources, id, options).asImageBitmap()
            }
        }
    }
    val high by produceState<Map<Int, ImageBitmap>>(emptyMap(), resources, highFrames) {
        val previous = value
        value = withContext(Dispatchers.Default) {
            highFrames.associateWith { index ->
                previous[index] ?: BitmapFactory.decodeResource(resources, platformDrawables[index]).asImageBitmap()
            }
        }
    }
    return standard?.let { PlatformModels(it, high) }
}

@Composable
internal fun JumpScreen(page: MoreActivity, platformPreview: Boolean = false) {
    val context = LocalContext.current
    val records = remember(context) { context.getSharedPreferences("jump-game", Context.MODE_PRIVATE) }
    var best by remember(records) { mutableIntStateOf(records.getInt("best", 0)) }
    var game by remember(platformPreview) { mutableStateOf(JumpGame(platformPreview = platformPreview)) }
    val session = game
    val scoreText = rememberTextMeasurer()
    val sparks = remember { createJumpSprites() }
    var robotGifted by remember(records) { mutableStateOf(records.getBoolean("robot_gift", false)) }
    var totalScore by remember(records) { mutableIntStateOf(records.getInt("total_score", best)) }
    var showRobotGift by remember(records) { mutableStateOf(records.getBoolean("robot_gift_pending", false)) }
    var skin by remember(records) { mutableStateOf(JumpSkin.equipped(records.getString("skin", null), best, robotGifted)) }
    var showSkins by remember { mutableStateOf(false) }
    var unlockNotice by remember { mutableStateOf<String?>(null) }
    var frame by remember(session) { mutableIntStateOf(0) }
    val avatar = ImageBitmap.imageResource(skin.atlas(frame.let { session.avatarFacingRight }))
    var boardSize by remember { mutableStateOf(IntSize.Zero) }
    val highFrames = frame.let { highResolutionPlatforms(session, boardSize) }
    val models = loadPlatformModels(highFrames)
    var phase by remember(session) { mutableStateOf(session.phase) }
    var paused by remember { mutableStateOf(false) }
    var touchInterrupted by remember(session) { mutableStateOf(false) }
    val hostView = LocalView.current
    val lifecycle = checkNotNull(hostView.findViewTreeLifecycleOwner()).lifecycle
    var active by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val colors = MaterialTheme.colorScheme

    val audio = remember(context) { JumpAudio(context) }
    var soundEnabled by remember(records) { mutableStateOf(records.getBoolean("sound", true)) }

    fun presentRobotGift() {
        session.cancelCharge()
        audio.stopAll()
        phase = session.phase
        frame++
        showRobotGift = true
    }

    fun dismissRobotGift() {
        records.edit().remove("robot_gift_pending").apply()
        showRobotGift = false
    }

    fun openPause() {
        session.cancelCharge()
        audio.stopAll()
        phase = session.phase
        frame++
        paused = true
    }

    val onSystemBack by rememberUpdatedState(newValue = {
        when {
            showRobotGift -> dismissRobotGift()
            showSkins -> showSkins = false
            paused -> paused = false
            else -> openPause()
        }
    })
    DisposableEffect(page) {
        page.setJumpBackAction { onSystemBack() }
        onDispose { page.setJumpBackAction(null) }
    }
    DisposableEffect(audio) { onDispose { audio.close() } }

    DisposableEffect(hostView, phase == JumpPhase.FINISHED) {
        val wasOn = hostView.keepScreenOn
        if (phase != JumpPhase.FINISHED) hostView.keepScreenOn = true
        onDispose { hostView.keepScreenOn = wasOn }
    }

    DisposableEffect(lifecycle, session) {
        val observer = LifecycleEventObserver { _, _ ->
            active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!active) {
                audio.stopAll()
                session.cancelCharge()
                phase = session.phase
                frame++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val round = remember(session) { System.nanoTime() }
    var begun by remember(session) { mutableStateOf(false) }
    DisposableEffect(round) { onDispose { if (begun) JournalLog.game(round, false, session.score) } }
    SideEffect { if (begun) JournalLog.game(round, active && !paused && !showSkins && !showRobotGift && phase != JumpPhase.FINISHED, session.score) }
    LaunchedEffect(session, active, paused, showSkins, showRobotGift, models != null) {
        if (!active || paused || showSkins || showRobotGift || models == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (session.phase != JumpPhase.FINISHED) {
            withFrameNanos { now ->
                val oldScore = session.score
                val oldContact = session.touchdown
                val oldPhase = session.phase
                val hadRescue = session.canRelease
                session.advanceFrame((now - last) / 1_000_000_000.0)
                last = now
                phase = session.phase
                frame++
                if (soundEnabled) {
                    val holding = session.canRelease && session.phase != JumpPhase.FALLING
                    audio.updateCharge(holding, skin)
                    session.touchdown?.takeIf { it !== oldContact }?.let { audio.landed(it, session.streak) }
                    if (session.phase == JumpPhase.FALLING && !session.canRelease &&
                        (oldPhase != JumpPhase.FALLING || hadRescue)) audio.falling()
                    if (session.phase == JumpPhase.FINISHED && oldPhase != JumpPhase.FINISHED) audio.finished()
                }
                if (session.score > oldScore) {
                    JournalLog.game(round, true, session.score)
                    hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    totalScore = (totalScore.toLong() + session.score - oldScore).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    val newBest = maxOf(best, session.score)
                    if (!JumpSkin.ROBOT.unlocked(best, robotGifted) && JumpSkin.ROBOT.unlocked(newBest)) {
                        unlockNotice = "已解锁小机器人"
                    }
                    best = newBest
                    val gift = shouldGiftRobot(best, totalScore, robotGifted)
                    val update = records.edit().putInt("best", best).putInt("total_score", totalScore)
                    if (gift) {
                        robotGifted = true
                        update.putBoolean("robot_gift", true).putBoolean("robot_gift_pending", true)
                    }
                    update.apply()
                    if (gift) presentRobotGift()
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
                TextButton(onClick = ::openPause) { Text("返回") }
                Text("跳一跳", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                IconToggleButton(
                    checked = soundEnabled,
                    onCheckedChange = {
                        soundEnabled = it
                        records.edit().putBoolean("sound", it).apply()
                        if (!it) audio.stopAll()
                    },
                    modifier = Modifier.semantics {
                        contentDescription = if (soundEnabled) "关闭音效" else "开启音效"
                    },
                ) {
                    val ink = colors.onSurface
                    Canvas(Modifier.size(24.dp)) {
                        val unit = size.width / 24f
                        fun point(x: Int, y: Int) = Offset(x * unit, y * unit)
                        drawPath(Path().apply {
                            moveTo(3 * unit, 9 * unit)
                            lineTo(7 * unit, 9 * unit)
                            lineTo(12 * unit, 5 * unit)
                            lineTo(12 * unit, 19 * unit)
                            lineTo(7 * unit, 15 * unit)
                            lineTo(3 * unit, 15 * unit)
                            close()
                        }, ink)
                        if (soundEnabled) {
                            for (radius in listOf(5, 9)) {
                                drawArc(ink, -51f, 102f, false, point(12-radius, 12-radius),
                                    Size(2*radius*unit, 2*radius*unit),
                                    style = Stroke(1.5f*unit, cap = StrokeCap.Round))
                            }
                        } else {
                            drawLine(colors.background, point(4, 4), point(20, 20), 3.8f*unit, StrokeCap.Round)
                            drawLine(ink, point(4, 4), point(20, 20), 1.8f*unit, StrokeCap.Round)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("得分 ${session.score}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "最高 $best",
                    Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    color = colors.onSurfaceVariant,
                )
                TextButton(onClick = {
                    session.cancelCharge()
                    phase = session.phase
                    frame++
                    audio.stopAll()
                    showSkins = true
                }) { Text("皮肤") }
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp))) {
                Canvas(
                    Modifier.fillMaxSize().onSizeChanged { boardSize = it }.pointerInput(session, active, paused, showSkins, showRobotGift, models != null) {
                        if (!active || paused || showSkins || showRobotGift || models == null) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (!session.canPress) return@awaitEachGesture
                            touchInterrupted = false
                            begun = true
                            session.press(down.position.x >= size.width / 2f)
                            phase = session.phase
                            if (soundEnabled) audio.updateCharge(true, skin)
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        if (active && !paused && !showSkins && !showRobotGift && session.canRelease) {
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
                                audio.stopCharge()
                                session.cancelCharge()
                                phase = session.phase
                                frame++
                            }
                        }
                    },
                ) {
                    frame.let { if (models != null) drawJumpScene(session, scoreText, sparks, models, skin, avatar) }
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
                            Button(onClick = { audio.stopAll(); game = JumpGame(platformPreview = platformPreview) }) { Text("再跳一次") }
                        }
                    }
                }
            }
            Text(
                when {
                    unlockNotice != null -> unlockNotice.orEmpty()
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

    if (showRobotGift) {
        AlertDialog(
            onDismissRequest = ::dismissRobotGift,
            title = { Text("感谢同学的支持") },
            text = { Text("手残党也不要紧的，小机器人皮肤已赠送。") },
            confirmButton = { TextButton(onClick = ::dismissRobotGift) { Text("收下") } },
        )
    }

    if (showSkins) {
        SkinPicker(skin, best, totalScore, robotGifted, onDismiss = { showSkins = false }) { selected ->
            skin = selected
            records.edit().putString("skin", selected.name).apply()
            showSkins = false
        }
    }

    if (paused) {
        JumpPauseMenu(
            score = session.score,
            best = best,
            onResume = { paused = false },
            onRestart = {
                game = JumpGame(platformPreview = platformPreview)
                paused = false
            },
            onExit = page::finish,
        )
    }
}

@Composable
private fun JumpPauseMenu(score: Int, best: Int, onResume: () -> Unit, onRestart: () -> Unit, onExit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)
    val buttonShape = RoundedCornerShape(50)
    Dialog(
        onDismissRequest = onResume,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 20.dp).widthIn(max = 346.dp).fillMaxWidth(),
            shape = shape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            tonalElevation = 5.dp,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text("游戏暂停", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Surface(shape = RoundedCornerShape(20.dp), color = colors.primary.copy(alpha = .08f)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("本局得分", style = MaterialTheme.typography.labelMedium)
                            Text("$score", color = colors.primary, style = MaterialTheme.typography.headlineLarge)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("最高分", style = MaterialTheme.typography.labelMedium)
                            Text("$best", style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                }
                Button(onClick = onResume, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = buttonShape) {
                    Text("返回游戏")
                }
                FilledTonalButton(onClick = onRestart, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = buttonShape) {
                    Text("重新开始")
                }
                OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = buttonShape) {
                    Text("退出游戏")
                }
            }
        }
    }
}


private fun JumpSkin.atlas(right: Boolean = true) = when (this) {
    JumpSkin.PAWN -> R.drawable.jump_pawn
    JumpSkin.ROBOT -> R.drawable.jump_robot
    JumpSkin.CAT -> if (right) R.drawable.jump_cat_right else R.drawable.jump_cat_left
}

@Composable
private fun SkinPicker(equipped: JumpSkin, best: Int, totalScore: Int, robotGifted: Boolean, onDismiss: () -> Unit, onEquip: (JumpSkin) -> Unit) {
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (skin in JumpSkin.catalog) {
                    val atlas = ImageBitmap.imageResource(if (skin == JumpSkin.CAT) R.drawable.jump_cat_portrait else skin.atlas())
                    val tint = if (skin == equipped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    Row(Modifier.fillMaxWidth().background(
                        tint.copy(alpha = if (skin == equipped) .12f else .04f), RoundedCornerShape(20.dp))
                        .padding(end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(64.dp)) {
                            val frame = if (skin == JumpSkin.ROBOT) previewFrame * 25 / 29 else previewFrame
                            val cell = if (skin == JumpSkin.CAT) 512 else 224
                            val offset = androidx.compose.ui.unit.IntOffset(frame % 6 * cell, frame / 6 * cell)
                            val pixels = size.width.toInt().coerceAtLeast(1)
                            drawImage(atlas, srcOffset = offset, srcSize = androidx.compose.ui.unit.IntSize(cell, cell),
                                dstSize = androidx.compose.ui.unit.IntSize(pixels, pixels))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(skin.title, style = MaterialTheme.typography.titleMedium)
                            if (!skin.unlocked(best, robotGifted)) {
                                Text("最高分达到 ${skin.requiredBest} 解锁")
                                Text("累计得分 $totalScore / 1000 可领取")
                            }
                            else if (skin == equipped) Text("已装备", color = tint, style = MaterialTheme.typography.labelLarge)
                        }
                        if (skin.unlocked(best, robotGifted) && skin != equipped) TextButton(onClick = { onEquip(skin) }) { Text("装备") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
