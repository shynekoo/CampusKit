// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.qzxy.lite.preview.MoreActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val EXTRA_JUMP_GAME = MoreActivity.EXTRA_JUMP_GAME

internal fun openJumpGame(activity: Activity) {
    activity.startActivity(Intent(activity, MoreActivity::class.java).putExtra(EXTRA_JUMP_GAME, true))
}

@Composable
internal fun JumpScreen(page: MoreActivity, platformPreview: Boolean = false) {
    val context = LocalContext.current
    val records = remember(context) { context.getSharedPreferences("jump-game", Context.MODE_PRIVATE) }
    var best by remember(records) { mutableIntStateOf(records.getInt("best", 0)) }
    // Reproducible input tests only in the separate playtest application. No physics overrides.
    val seed = if (page.packageName=="io.qzxy.lite.statstest")
        page.intent.getIntExtra("campuskit.jump.seed",-1) else -1
    var game by remember(platformPreview,seed) {
        mutableStateOf(if (seed>=0) JumpGame(kotlin.random.Random(seed)) else JumpGame(platformPreview=platformPreview))
    }
    // Isolated art review. Hidden skins are never added to the playable catalog or written to a save.
    if (page.packageName=="io.qzxy.lite.statstest" && page.intent.getBooleanExtra("campuskit.jump.cat_gallery",false)) {
        Box(Modifier.fillMaxSize().background(Ocean))
        GameSheet("角色展示厅",page::finish) {
            Stage(JumpSkin.CAT,0,208)
            Text("橘猫",fontSize=22.sp,fontWeight=FontWeight.Bold)
            Text("隐藏角色  ·  仅模型预览",color=Foam)
            Link("返回",page::finish)
        }
        return
    }
    val session = game
    val round = remember(session) { JumpRound(records, platformPreview) }
    var panel by remember { mutableStateOf("") }
    var sky by remember { mutableStateOf(records.getString("sky", "AUTO")) }
    var hour by remember { mutableIntStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) }
    var haptics by remember { mutableStateOf(records.getBoolean("buzz", true)) }
    var particles by remember { mutableStateOf(records.getBoolean("fx", true)) }
    var quality by remember { mutableIntStateOf(records.getInt("quality", if (records.getBoolean("rich",true)) 2 else 1).coerceIn(0,3)) }
    var rate by remember { mutableIntStateOf(records.getInt("rate", if (records.getBoolean("limit",false)) 30 else 60)) }
    var weather by remember { mutableStateOf(records.getBoolean("weather",true)) }
    var motion by remember { mutableStateOf(records.getBoolean("motion",true)) }
    var month by remember { mutableIntStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)+1) }
    val randomSky = remember(session,sky) { CampusSky.entries.random() }
    val scene = CampusSky.select(sky,hour,month,randomSky)
    val resources = context.resources
    val renderer = remember(session) { JumpRenderer() }
    val models by produceState<Models?>(null,quality) {
        value=withContext(Dispatchers.Default) { Models(resources,quality) }
    }
    var previous by remember { mutableStateOf<CampusPlate?>(null) }
    val blend = remember { Animatable(1f) }
    val plate by produceState<CampusPlate?>(null,scene,quality) {
        val loaded=withContext(Dispatchers.Default) { CampusPlate(resources,scene,if (quality<2) 2 else 1) }
        previous=value
        blend.snapTo(if(value==null) 1f else 0f)
        value=loaded
        blend.animateTo(1f,tween(580))
        previous=null
    }
    val ready=plate!=null && models!=null
    var robotGifted by remember(records) { mutableStateOf(records.getBoolean("robot_gift", false)) }
    var totalScore by remember(records) { mutableIntStateOf(records.getInt("total_score", best)) }
    var showRobotGift by remember(records) { mutableStateOf(records.getBoolean("robot_gift_pending", false)) }
    var skin by remember(records) { mutableStateOf(JumpSkin.equipped(records.getString("skin", null), best, robotGifted)) }
    var showSkins by remember { mutableStateOf(false) }
    var unlockNotice by remember { mutableStateOf<String?>(null) }
    var frame by remember(session) { mutableIntStateOf(0) }
    var points by remember(session) { mutableIntStateOf(0) }
    var learned by remember { mutableStateOf(records.getBoolean("learned",false)) }
    var phase by remember(session) { mutableStateOf(session.phase) }
    var paused by remember { mutableStateOf(false) }
    var touchInterrupted by remember(session) { mutableStateOf(false) }
    val hostView = LocalView.current
    val lifecycle = checkNotNull(hostView.findViewTreeLifecycleOwner()).lifecycle
    var active by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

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

    LaunchedEffect(active) {
        while (active) {
            hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            month = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)+1
            kotlinx.coroutines.delay(30000)
        }
    }
    val blocked = paused || showSkins || showRobotGift || phase == JumpPhase.FINISHED
    DisposableEffect(round) { onDispose { round.running(false) } }
    LaunchedEffect(round, active, blocked) { round.running(active && !blocked) }

    LaunchedEffect(session, active, paused, showSkins, showRobotGift, ready, rate) {
        if (!active || paused || showSkins || showRobotGift || !ready) return@LaunchedEffect
        var last = withFrameNanos { it }
        val interval = if (rate>0) 1_000_000_000L / rate else 0L
        var deadline = last+interval
        while (session.phase != JumpPhase.FINISHED) {
            withFrameNanos { now ->
                // Advance the deadline independently of display refresh (e.g. 60 on a 90 Hz screen).
                if (interval>0) {
                    if (now+800_000L < deadline) return@withFrameNanos
                    deadline = if (now-deadline>=interval) now+interval else deadline+interval
                }
                val oldScore = session.score
                val oldContact = session.touchdown
                val oldPhase = session.phase
                val hadRescue = session.canRelease
                session.advanceFrame((now - last) / 1_000_000_000.0)
                round.tick(session.score, session.streak)
                points=session.score
                if (!learned && points>0 && !platformPreview) {
                    learned=true
                    records.edit().putBoolean("learned",true).apply()
                }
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
        unlockNotice = null
        paused = false
        game = JumpGame(platformPreview = platformPreview)
    }
    fun sound(enabled: Boolean) {
        soundEnabled = enabled
        records.edit().putBoolean("sound", enabled).apply()
        if (!enabled) audio.stopAll()
    }
    val blur by animateDpAsState(if(blocked) 13.dp else 0.dp, label="景深")
    Box(Modifier.fillMaxSize().background(Ocean)) {
        Canvas(
            Modifier.fillMaxSize().blur(blur).pointerInput(session, active, paused, showSkins, showRobotGift, ready, rate) {
                if (!active || paused || showSkins || showRobotGift || !ready) return@pointerInput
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
            frame.let {
                val art=models ?: return@Canvas
                val light=plate ?: return@Canvas
                renderer.draw(drawContext.canvas.nativeCanvas,session,art,light,skin,particles,
                    weather,quality,motion,previous,blend.value)
            }
        }
        if (!ready) Text("正在布置校园…",Modifier.align(Alignment.Center),color=Foam)
        if (!blocked && ready) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp)) {
                Glass(Modifier.align(Alignment.TopStart),CircleShape) {
                    Control("暂停游戏",::openPause,0)
                }
                Glass(Modifier.align(Alignment.TopEnd)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Control(if(soundEnabled) "关闭音效" else "开启音效",{sound(!soundEnabled)},if(soundEnabled) 1 else 2)
                        IconButton(onClick={
                            session.cancelCharge()
                            phase=session.phase
                            audio.stopAll()
                            showSkins=true
                        },modifier=Modifier.semantics { contentDescription="皮肤" }) { Portrait(skin,0,42) }
                    }
                }
                ScoreHud(points,best,round.previousBest,scene,Modifier.align(Alignment.TopCenter))
                if (unlockNotice!=null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom=68.dp)) { RobotReveal(92) }
                val hint=when {
                    unlockNotice!=null -> unlockNotice
                    touchInterrupted -> "触摸中断，已按当前蓄力起跳"
                    session.next.size>1 -> "按住左右滑动，选择落点"
                    session.canRelease -> null
                    session.target.kind!=PlatformKind.PLAIN -> "下一跳  ·  ${session.target.kind.label}"
                    !learned -> "按住蓄力，松手起跳"
                    else -> null
                }
                if(hint!=null) Glass(Modifier.align(Alignment.BottomCenter).padding(bottom=16.dp)) {
                    Text(hint,Modifier.padding(horizontal=21.dp,vertical=11.dp),fontSize=14.sp)
                }
            }
        }
    }
    when {
        showRobotGift -> GameSheet("小机器人已解锁",::dismissRobotGift) {
            RobotReveal(166)
            Text("感谢同学的支持，送你一位新伙伴。")
            Action("收下",::dismissRobotGift)
        }
        showSkins -> SkinPicker(skin,best,totalScore,robotGifted,{showSkins=false}) { selected ->
            skin=selected
            records.edit().putString("skin",selected.name).apply()
        }
        panel=="poster" -> PosterPanel(scene,skin,points,best,round) { panel="" }
        panel=="data" -> GameSheet("游戏数据",{panel=""}) {
            Records(records,best,totalScore)
            Action("返回",{panel=""})
        }
        panel=="scene" -> ScenePicker(scene,sky,weather,{panel="settings"}) {
            sky=it
            records.edit().putString("sky",it).apply()
            panel="settings"
        }
        panel=="settings" -> GameSheet("游戏设置",{panel=""}) {
            Action("选择场景  ·  ${scene.title}",{panel="scene"},false)
            Toggle("音效",soundEnabled,::sound)
            Toggle("落地振动",haptics) { haptics=it; records.edit().putBoolean("buzz",it).apply() }
            Toggle("动态天气",weather) { weather=it; records.edit().putBoolean("weather",it).apply() }
            Toggle("动作粒子",particles) { particles=it; records.edit().putBoolean("fx",it).apply() }
            Toggle("镜头动效",motion) { motion=it; records.edit().putBoolean("motion",it).apply() }
            Choices("画质",listOf("低","中","高","极高"),quality) {
                quality=it
                records.edit().putInt("quality",it).apply()
            }
            Choices("帧率偏好",listOf("30","60","跟随屏幕"),listOf(30,60,0).indexOf(rate)) {
                rate=listOf(30,60,0)[it]
                records.edit().putInt("rate",rate).apply()
            }
            Action("完成",{panel=""})
        }
        paused -> GameSheet("游戏暂停",{paused=false}) {
            Stage(skin,0,136)
            Text("本局  $points     /     最高  $best",color=Foam,fontSize=18.sp,fontWeight=FontWeight.Bold)
            Action("继续游戏",{paused=false})
            Action("重新开始",::restart,false)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Link("皮肤") { showSkins=true }
                Link("设置") { panel="settings" }
                Link("数据") { panel="data" }
            }
            Link("退出游戏",page::finish)
        }
        phase==JumpPhase.FINISHED -> GameSheet("本局结束",page::finish) {
            Stage(skin,if(points>round.previousBest) 17 else 18,104)
            Result(round,points,best,particles)
            Action("再来一局",::restart)
            Row {
                Link("分享成绩") { panel="poster" }
                Link("游戏数据") { panel="data" }
            }
            Link("返回主页",page::finish)
        }
    }
}
