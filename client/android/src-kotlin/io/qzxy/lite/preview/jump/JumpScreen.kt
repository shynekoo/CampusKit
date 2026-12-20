// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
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
    val round = remember(session) { JumpRound(records, platformPreview) }
    var panel by remember { mutableStateOf("") }
    var sky by remember { mutableStateOf(records.getString("sky", "AUTO")) }
    var hour by remember { mutableIntStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }
    var haptics by remember { mutableStateOf(records.getBoolean("buzz", true)) }
    var particles by remember { mutableStateOf(records.getBoolean("fx", true)) }
    var rich by remember { mutableStateOf(records.getBoolean("rich", true)) }
    var saver by remember { mutableStateOf(records.getBoolean("limit", false)) }
    val scene = CampusSky.entries.find { it.name == sky } ?: CampusSky.current(hour)
    val scope = rememberCoroutineScope()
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
    val highFrames = frame.let { if (rich) highResolutionPlatforms(session, boardSize) else emptySet<Int>() }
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
            panel.isNotEmpty() -> panel = ""
            paused -> paused = false
            phase == JumpPhase.FINISHED -> page.finish()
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

    LaunchedEffect(active, sky) {
        while (active && sky == "AUTO") {
            hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            kotlinx.coroutines.delay(30000)
        }
    }
    val blocked = paused || showSkins || showRobotGift || phase == JumpPhase.FINISHED
    DisposableEffect(round) { onDispose { round.running(false) } }
    LaunchedEffect(round, active, blocked) { round.running(active && !blocked) }

    LaunchedEffect(session, active, paused, showSkins, showRobotGift, models != null) {
        if (!active || paused || showSkins || showRobotGift || models == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (session.phase != JumpPhase.FINISHED) {
            withFrameNanos { now ->
                if (saver && now - last < 32_000_000L) return@withFrameNanos
                val oldScore = session.score
                val oldContact = session.touchdown
                val oldPhase = session.phase
                val hadRescue = session.canRelease
                session.advanceFrame((now - last) / 1_000_000_000.0)
                round.tick(session.score, session.streak)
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
                if (!platformPreview && session.score > oldScore) {
                    if (haptics) hostView.performHapticFeedback(if (session.streak > 0)
                        HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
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

    fun restart() {
        round.running(false)
        audio.stopAll()
        panel = ""
        paused = false
        game = JumpGame(platformPreview = platformPreview)
    }
    fun sound(enabled: Boolean) {
        soundEnabled = enabled
        records.edit().putBoolean("sound", enabled).apply()
        if (!enabled) audio.stopAll()
    }
    Box(Modifier.fillMaxSize().background(colors.background)) {
        Canvas(
            Modifier.fillMaxSize().blur(if (blocked) 12.dp else 0.dp).onSizeChanged { boardSize = it }.pointerInput(session, active, paused, showSkins, showRobotGift, models != null) {
                if (!active || paused || showSkins || showRobotGift || models == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!session.canPress) return@awaitEachGesture
                    touchInterrupted = false
                    round.begin()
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
            frame.let { if (models != null) drawJumpScene(session, scoreText, sparks, models, skin, avatar, scene, particles, rich) }
        }
        if (models == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
        if (!blocked) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                Glass(Modifier.align(Alignment.TopStart)) {
                    IconButton(onClick = ::openPause, modifier = Modifier.semantics { contentDescription = "暂停游戏" }) {
                        Canvas(Modifier.size(20.dp)) {
                            for (x in listOf(.33f, .67f)) drawLine(Color.White, Offset(size.width*x, size.height*.15f),
                                Offset(size.width*x, size.height*.85f), size.width*.16f, StrokeCap.Round)
                        }
                    }
                }
                Glass(Modifier.align(Alignment.TopEnd)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconToggleButton(
                            checked = soundEnabled,
                            onCheckedChange = ::sound,
                            modifier = Modifier.semantics {
                                contentDescription = if (soundEnabled) "关闭音效" else "开启音效"
                            },
                        ) {
                            val ink = Color.White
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
                                IconButton(onClick = {
                            session.cancelCharge()
                            phase = session.phase
                            frame++
                            audio.stopAll()
                            showSkins = true
                        }, modifier = Modifier.semantics { contentDescription = "皮肤" }) {
                            Portrait(skin, 0, 36)
                        }
                    }
                }
                ScoreHud(session.score, best, Modifier.align(Alignment.TopCenter).padding(top = 54.dp))
                Glass(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)) {
                    if (session.canRelease) {
                        LinearProgressIndicator(progress = { frame.let { session.charge } },
                            modifier = Modifier.padding(22.dp).width(160.dp), color = Color(0xff96f4d7))
                    } else Text(when {
                        unlockNotice != null -> unlockNotice.orEmpty()
                        touchInterrupted -> "触摸中断，已按当前蓄力起跳"
                        session.next.size > 1 -> "蓄力时左右滑动选台"
                        session.target.kind != PlatformKind.PLAIN -> "下一块 · ${session.target.kind.label}"
                        else -> "按住蓄力，松手起跳"
                    }, Modifier.padding(horizontal = 20.dp, vertical = 11.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    when {
        showRobotGift -> GameSheet("小机器人已解锁", ::dismissRobotGift) {
            Portrait(JumpSkin.ROBOT, 0, 148)
            Text("感谢同学的支持，送你一位新伙伴。")
            Button(onClick = ::dismissRobotGift) { Text("收下") }
        }
        showSkins -> SkinPicker(skin, best, totalScore, robotGifted, { showSkins = false }) { selected ->
            skin = selected
            records.edit().putString("skin", selected.name).apply()
        }
        panel == "data" -> GameSheet("游戏数据", { panel = "" }) {
            Records(records, best, totalScore)
            TextButton(onClick = { panel = "" }) { Text("返回") }
        }
        panel == "settings" -> GameSheet("游戏设置", { panel = "" }) {
            Toggle("音效", soundEnabled, ::sound)
            Toggle("落地震动", haptics) { haptics = it; records.edit().putBoolean("buzz", it).apply() }
            Toggle("粒子效果", particles) { particles = it; records.edit().putBoolean("fx", it).apply() }
            Toggle("高清平台与地面细节", rich) { rich = it; records.edit().putBoolean("rich", it).apply() }
            Toggle("省电模式 · 约 30 帧", saver) { saver = it; records.edit().putBoolean("limit", it).apply() }
            Text("校园场景", style = MaterialTheme.typography.titleMedium)
            fun select(name: String) {
                sky = name
                records.edit().putString("sky", name).apply()
            }
            FilterChip(selected = sky == "AUTO", onClick = { select("AUTO") }, label = { Text("跟随时间 · ${CampusSky.current(hour).title}") })
            CampusSky.entries.chunked(3).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { item ->
                        Surface(onClick = { select(item.name) }, modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp), color = item.sky,
                            border = if (sky == item.name) BorderStroke(3.dp, colors.primary) else null) {
                            Box(Modifier.height(68.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(item.sky, item.sun))), contentAlignment = Alignment.Center) {
                                Glass(Modifier) { Text(item.title, Modifier.padding(6.dp), fontSize = 13.sp) }
                            }
                        }
                    }
                }
            }
            Button(onClick = { panel = "" }) { Text("完成") }
        }
        paused -> GameSheet("游戏暂停", { paused = false }) {
            Text("本局 ${session.score}     历史最高 $best")
            Button(onClick = { paused = false }, modifier = Modifier.fillMaxWidth()) { Text("继续游戏") }
            FilledTonalButton(onClick = ::restart, modifier = Modifier.fillMaxWidth()) { Text("重新开始") }
            Row {
                TextButton(onClick = { showSkins = true }) { Text("皮肤") }
                TextButton(onClick = { panel = "settings" }) { Text("设置") }
                TextButton(onClick = { panel = "data" }) { Text("数据") }
            }
            TextButton(onClick = page::finish) { Text("退出游戏") }
        }
        phase == JumpPhase.FINISHED -> GameSheet("本局结束", page::finish) {
            Result(round, session.score, best, particles)
            Button(onClick = ::restart, modifier = Modifier.fillMaxWidth()) { Text("再来一局") }
            Row {
                TextButton(onClick = { scope.launch { shareRound(context, scene, session.score, best, round) } }) { Text("分享成绩") }
                TextButton(onClick = { panel = "data" }) { Text("游戏数据") }
            }
            TextButton(onClick = page::finish) { Text("返回主页") }
        }
    }
}

internal fun JumpSkin.atlas(right: Boolean = true) = when (this) {
    JumpSkin.PAWN -> R.drawable.jump_pawn
    JumpSkin.ROBOT -> R.drawable.jump_robot
    JumpSkin.CAT -> if (right) R.drawable.jump_cat_right else R.drawable.jump_cat_left
}

