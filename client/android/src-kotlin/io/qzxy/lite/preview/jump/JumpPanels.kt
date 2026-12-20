// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import androidx.compose.animation.core.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qzxy.lite.preview.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun Glass(modifier: Modifier, content: @Composable () -> Unit) {
    // Decorative score and hint layers must pass touches through to the board.
    val shape = RoundedCornerShape(28.dp)
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(modifier.clip(shape).background(Brush.verticalGradient(
            listOf(Color(0xb6375066), Color(0xcb1c3248)))).border(1.dp, Color.White.copy(.4f), shape)) { content() }
    }
}

@Composable
internal fun ScoreHud(score: Int, best: Int, modifier: Modifier) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(score) {
        if (score > 0) {
            pulse.snapTo(1.22f)
            pulse.animateTo(1f, spring(.48f, 450f))
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$score", Modifier.graphicsLayer { scaleX = pulse.value; scaleY = pulse.value },
            color = Color.White, style = MaterialTheme.typography.displayMedium.copy(
                fontWeight = FontWeight.Black, shadow = Shadow(Color(0x99213959), Offset(0f, 4f), 12f)))
        Glass(Modifier) { Text("最高  $best", Modifier.padding(horizontal = 14.dp, vertical = 4.dp), fontSize = 13.sp) }
    }
}

@Composable
internal fun GameSheet(title: String, dismiss: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, spring(.73f, 390f)) }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 392.dp).fillMaxWidth()
            .graphicsLayer {
                alpha = entrance.value.coerceIn(0f, 1f)
                scaleX = .86f + .14f * entrance.value
                scaleY = scaleX
                translationY = 60f * (1f - entrance.value)
            }, shape = RoundedCornerShape(34.dp), color = MaterialTheme.colorScheme.surface.copy(.95f),
            border = BorderStroke(1.dp, Color.White.copy(.38f))) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                body()
            }
        }
    }
}

@Composable
internal fun Toggle(label: String, enabled: Boolean, select: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = enabled, onCheckedChange = select)
    }
}

@Composable
internal fun Portrait(skin: JumpSkin, frame: Int, side: Int) {
    val atlas = ImageBitmap.imageResource(if (skin == JumpSkin.CAT) R.drawable.jump_cat_portrait else skin.atlas())
    Canvas(Modifier.size(side.dp)) {
        val f = if (skin == JumpSkin.ROBOT) frame * 25 / 29 else frame
        val cell = if (skin == JumpSkin.CAT) 512 else 224
        val pixels = size.width.roundToInt().coerceAtLeast(1)
        drawImage(atlas, srcOffset = IntOffset(f % 6 * cell, f / 6 * cell), srcSize = IntSize(cell, cell),
            dstSize = IntSize(pixels, pixels))
    }
}

@Composable
internal fun SkinPicker(equipped: JumpSkin, best: Int, total: Int, gifted: Boolean, dismiss: () -> Unit, equip: (JumpSkin) -> Unit) {
    val skins = JumpSkin.catalog
    val pager = rememberPagerState(initialPage = skins.indexOf(equipped).coerceAtLeast(0)) { skins.size }
    val scope = rememberCoroutineScope()
    val selected = skins[pager.currentPage]
    val equipPulse = remember { Animatable(1f) }
    LaunchedEffect(equipped) {
        equipPulse.snapTo(.72f)
        equipPulse.animateTo(1f, spring(.42f, 360f))
    }
    val accent = MaterialTheme.colorScheme.primary
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected, equipped) {
        while (true) {
            for (f in 0..29) {
                frame = f
                delay(if (f == 0) 420L else 42L)
            }
        }
    }
    GameSheet("角色展示厅", dismiss) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height(196.dp)) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(190.dp)) {
                    val r = size.width / 2
                    drawCircle(Brush.radialGradient(listOf(accent.copy(.24f), Color.Transparent)))
                    drawOval(accent.copy(.35f), Offset(.24f*r, 1.57f*r), androidx.compose.ui.geometry.Size(1.52f*r, .35f*r))
                    drawOval(accent.copy(.55f), Offset(.24f*r, 1.5f*r), androidx.compose.ui.geometry.Size(1.52f*r, .35f*r))
                }
                Box(Modifier.graphicsLayer {
                    if (skins[page] == equipped) {
                        scaleX = equipPulse.value
                        scaleY = equipPulse.value
                    }
                }) { Portrait(skins[page], frame, 174) }
            }
        }
        Text(selected.title, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            skins.forEachIndexed { index, item ->
                Surface(onClick = { scope.launch { pager.animateScrollToPage(index) } },
                    modifier = Modifier.semantics { contentDescription = item.title },
                    shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                    border = if (item == selected) BorderStroke(2.dp, accent) else null) { Portrait(item, 0, 58) }
            }
        }
        if (!selected.unlocked(best, gifted)) {
            Text("最高分 $best / ${selected.requiredBest}")
            LinearProgressIndicator(progress = { (best.toFloat() / selected.requiredBest).coerceIn(0f, 1f) })
            if (selected == JumpSkin.ROBOT) Text("或累计得分 $total / 1000")
        } else Button(onClick = { equip(selected) }, enabled = selected != equipped) {
            Text(if (selected == equipped) "已装备" else "装备")
        }
        TextButton(onClick = dismiss) { Text("完成") }
    }
}

@Composable
private fun Stat(label: String, value: Any) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.toString(), fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun Result(round: JumpRound, score: Int, best: Int, particles: Boolean) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(980)) }
    val record = score > round.previousBest
    Box(Modifier.fillMaxWidth().heightIn(min = 106.dp), contentAlignment = Alignment.Center) {
        if (record && particles) Canvas(Modifier.matchParentSize()) {
            val t = progress.value
            repeat(40) { i ->
                val tint = if (i % 2 == 0) Color(0xffedaf43) else Color(0xff36c9a4)
                val at = Offset(size.width * ((i * .618f) % 1f), size.height * ((i * .23f + t) % 1f))
                drawLine(tint, at, at + Offset(7f, 12f), 5f, alpha = 1f - t)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (record) "刷新纪录" else "本局得分", color = MaterialTheme.colorScheme.primary)
            Text("${(score * (progress.value * 1.8f).coerceAtMost(1f)).roundToInt()}",
                style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
        }
    }
    listOf("历史最高" to best, "成功跳跃" to round.jumps, "精准落地" to round.precise,
        "最高连击" to round.combo, "本局时长" to durationLabel(round.duration)).forEachIndexed { i, item ->
        Box(Modifier.graphicsLayer {
            alpha = ((progress.value - .25f - i * .12f) * 5f).coerceIn(0f, 1f)
            translationY = (1f - alpha) * 18f
        }) { Stat(item.first, item.second) }
    }
}

@Composable
internal fun Records(prefs: SharedPreferences, best: Int, total: Int) {
    val count = prefs.getInt("runs", 0)
    val jumps = prefs.getInt("landings", 0)
    val combo = prefs.getInt("combo", 0)
    val scores = prefs.getString("recent", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
    val primary = MaterialTheme.colorScheme.primary
    Stat("历史最高", best)
    Stat("累计得分", total)
    HorizontalDivider()
    Stat("记录局数", count)
    Stat("平均分", if (count == 0) "—" else "%.1f".format(prefs.getLong("run_sum", 0L).toDouble() / count))
    Stat("游戏时长", durationLabel(prefs.getLong("run_ms", 0L)))
    if (scores.isNotEmpty()) {
        Text("最近 ${scores.size} 局", style = MaterialTheme.typography.titleSmall)
        Canvas(Modifier.fillMaxWidth().height(88.dp).semantics { contentDescription = scores.joinToString() }) {
            val peak = scores.maxOrNull()!!.coerceAtLeast(1)
            val points = scores.mapIndexed { i, score ->
                Offset(10f + (size.width - 20f) * i / (scores.size - 1).coerceAtLeast(1),
                    size.height - 10f - (size.height - 20f) * score / peak)
            }
            points.zipWithNext { a, b -> drawLine(primary, a, b, 4f) }
            points.forEach { drawCircle(primary, 6f, it) }
        }
    }
    Text("局数、均分和时长从新版首次按下开始记录，包含中途重开的对局。", style = MaterialTheme.typography.bodySmall)
    HorizontalDivider()
    Text("校园成就", style = MaterialTheme.typography.titleMedium)
    Stat("首次破百", if (best >= 100) "已达成" else "$best / 100")
    Stat("连续精准落地", if (combo >= 5) "已达成" else "$combo / 5")
    Stat("千次跳跃", if (jumps >= 1000) "已达成" else "$jumps / 1000")
}

@Composable
internal fun RobotReveal(side: Int) {
    val light = remember { Animatable(0f) }
    LaunchedEffect(Unit) { light.animateTo(1f, tween(1250)) }
    Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val p = light.value
            drawCircle(Brush.radialGradient(listOf(Color(0xafffd979), Color.Transparent)))
            repeat(12) { i ->
                val a = i * .523599f + p
                val ray = Offset(kotlin.math.cos(a), kotlin.math.sin(a))
                drawLine(Color(0xffffc04c), center + ray * (size.width * .28f * p),
                    center + ray * (size.width * .5f * p), 4f, alpha = 1f - p)
            }
        }
        Portrait(JumpSkin.ROBOT, (light.value * 29).roundToInt(), side)
    }
}
