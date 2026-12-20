// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qzxy.lite.preview.R
import kotlinx.coroutines.*
import kotlin.math.*

internal val Ocean = Color(0xff112642)
internal val Foam = Color(0xffa0ffe2)
private val mist = Color(0xffc5d8eb)
private val edge = Color.White.copy(.28f)
private val jewel = Color(0xffffdb7d)

@Composable
internal fun Glass(modifier:Modifier,shape:Shape=RoundedCornerShape(28.dp),content:@Composable ()->Unit) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(modifier.clip(shape).background(Brush.verticalGradient(listOf(
            Color(0xb74c6784),Color(0xcb203756)))).border(1.dp,edge,shape)) { content() }
    }
}

@Composable
internal fun Control(title:String,tap:()->Unit,kind:Int) {
    IconButton(onClick=tap,modifier=Modifier.semantics { contentDescription=title }) {
        Canvas(Modifier.size(23.dp)) {
            val a=size.width/24f
            fun line(x:Float,y:Float,b:Float,c:Float,w:Float=2f) =
                drawLine(Color.White,Offset(x*a,y*a),Offset(b*a,c*a),a*w,StrokeCap.Round)
            if(kind==0) {
                line(8f,5f,8f,19f,4f)
                line(16f,5f,16f,19f,4f)
            } else {
                drawPath(Path().apply {
                    moveTo(2*a,9*a)
                    lineTo(6*a,9*a)
                    lineTo(12*a,4*a)
                    lineTo(12*a,20*a)
                    lineTo(6*a,15*a)
                    lineTo(2*a,15*a)
                    close()
                },Color.White)
                if(kind==1) for(r in 5..9 step 4) {
                    drawArc(Color.White,-49f,98f,false,Offset((12-r)*a,(12-r)*a),Size(2*r*a,2*r*a),style=Stroke(1.8f*a,cap=StrokeCap.Round))
                } else {
                    line(16f,9f,22f,15f)
                    line(22f,9f,16f,15f)
                }
            }
        }
    }
}

@Composable
internal fun ScoreHud(score:Int,best:Int,old:Int,scene:CampusSky,modifier:Modifier) {
    val pulse=remember { Animatable(1f) }
    val number by animateIntAsState(score,tween(320),label="计分")
    LaunchedEffect(score) {
        if(score>0) {
            pulse.snapTo(1.31f)
            pulse.animateTo(1f,spring(.43f,410f))
        }
    }
    val night=scene==CampusSky.NIGHT || scene==CampusSky.SUNSET
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally) {
        Text("$number",Modifier.graphicsLayer { scaleX=pulse.value; scaleY=pulse.value },
            color=when { score>old -> jewel; night -> Color.White; else -> Ocean },
            style=MaterialTheme.typography.displayMedium.copy(fontSize=if(number>999) 32.sp else 46.sp,fontWeight=FontWeight.Black,
                shadow=Shadow(if(night || score>old) Ocean.copy(.65f) else Color.White.copy(.86f),Offset(0f,3f),9f)))
        Glass(Modifier) {
            Text(if(score>old) "新纪录  $best" else "最高  $best",
                Modifier.padding(horizontal=15.dp,vertical=5.dp),fontWeight=FontWeight.SemiBold,fontSize=13.sp)
        }
    }
}

@Composable
internal fun GameSheet(title:String,dismiss:()->Unit,body:@Composable ColumnScope.()->Unit) {
    val a=remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f,spring(.76f,355f)) }
    Dialog(onDismissRequest=dismiss,properties=DialogProperties(dismissOnClickOutside=false,usePlatformDefaultWidth=false)) {
        val shape=RoundedCornerShape(36.dp)
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=18.dp,vertical=12.dp).widthIn(max=396.dp)
                .fillMaxWidth().graphicsLayer {
                    alpha=a.value.coerceIn(0f,1f)
                    scaleX=.89f+.11f*a.value
                    scaleY=scaleX
                    translationY=98f*(1-a.value)
                }.clip(shape).background(Brush.linearGradient(listOf(Color(0xef375774),Color(0xf319324f),Color(0xf9122541))))
                .border(1.dp,Brush.linearGradient(listOf(Color.White.copy(.66f),edge,Color.Transparent,edge)),shape)
                .verticalScroll(rememberScrollState()).padding(horizontal=22.dp,vertical=21.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(34.dp).height(4.dp).background(Foam.copy(.68f),CircleShape))
                Text(title,Modifier.semantics { heading() },fontSize=23.sp,fontWeight=FontWeight.Black,letterSpacing=.8.sp)
                body()
            }
        }
    }
}

@Composable
internal fun Action(title:String,click:()->Unit,primary:Boolean=true) {
    val shape=RoundedCornerShape(19.dp)
    val colors=if(primary) listOf(Foam,Color(0xff65dacb)) else listOf(edge.copy(.16f),edge.copy(.075f))
    Box(Modifier.fillMaxWidth().heightIn(min=52.dp).clip(shape).background(Brush.horizontalGradient(colors))
        .border(1.dp,edge,shape).clickable(onClick=click).padding(11.dp),contentAlignment=Alignment.Center) {
        Text(title,fontSize=17.sp,color=if(primary) Ocean else Color.White,fontWeight=FontWeight.Bold)
    }
}

@Composable
internal fun Link(title:String,click:()->Unit) {
    Box(Modifier.clip(CircleShape).clickable(onClick=click).padding(horizontal=15.dp,vertical=11.dp)) {
        Text(title,color=mist,fontSize=15.sp,fontWeight=FontWeight.Medium)
    }
}

@Composable
internal fun Toggle(label:String,enabled:Boolean,select:(Boolean)->Unit) {
    val pos by animateFloatAsState(if(enabled) 1f else 0f,spring(.68f,500f),label=label)
    Row(Modifier.fillMaxWidth().heightIn(min=41.dp).clickable { select(!enabled) }
        .semantics { stateDescription=if(enabled) "已开启" else "已关闭" },verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Box(Modifier.width(46.dp).height(28.dp).background(if(enabled) Foam else edge,CircleShape)) {
            Box(Modifier.offset((3+18*pos).dp,3.dp).size(22.dp).background(if(enabled) Ocean else Color.White,CircleShape))
        }
    }
}

@Composable
internal fun Choices(title:String,options:List<String>,chosen:Int,pick:(Int)->Unit) {
    Text(title,Modifier.fillMaxWidth(),color=mist,fontSize=13.sp)
    Row(Modifier.fillMaxWidth().background(Ocean.copy(.53f),CircleShape).padding(4.dp)) {
        options.forEachIndexed { i,item ->
            Box(Modifier.weight(1f).heightIn(min=38.dp).clip(CircleShape)
                .background(if(i==chosen) Foam else Color.Transparent).clickable { pick(i) },contentAlignment=Alignment.Center) {
                Text(item,fontSize=14.sp,color=if(i==chosen) Ocean else mist,fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun Portrait(skin:JumpSkin,frame:Int,side:Int) {
    val atlas=ImageBitmap.imageResource(skin.atlas())
    Canvas(Modifier.size(side.dp)) {
        val cell=atlas.width/5
        val pixels=size.width.roundToInt()
        val f=frame.coerceIn(0,19)
        drawImage(atlas,srcOffset=IntOffset(f%5*cell,f/5*cell),srcSize=IntSize(cell,cell),
            dstSize=IntSize(pixels,pixels),filterQuality=FilterQuality.Low)
    }
}

@Composable
internal fun Stage(skin:JumpSkin,frame:Int,side:Int) {
    val hover=rememberInfiniteTransition(label="展台")
    val pulse by hover.animateFloat(0f,1f,infiniteRepeatable(tween(1320),RepeatMode.Reverse),label="浮光")
    val base=ImageBitmap.imageResource(R.drawable.jump_pad_24)
    Box(Modifier.size((side*1.36f).dp, (side*1.21f).dp),contentAlignment=Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Brush.radialGradient(listOf(Foam.copy(.29f+.09f*pulse),Color.Transparent)))
            val width=(size.width*.87f).roundToInt()
            drawImage(base,dstOffset=IntOffset(((size.width-width)/2).toInt(),(size.height*.356f).roundToInt()),dstSize=IntSize(width,width))
        }
        Box(Modifier.graphicsLayer { translationY=-pulse*size.height*.033f }) { Portrait(skin,frame,side) }
    }
}

@Composable
internal fun SkinPicker(equipped:JumpSkin,best:Int,total:Int,gifted:Boolean,dismiss:()->Unit,equip:(JumpSkin)->Unit) {
    val skins=JumpSkin.catalog
    val pager=rememberPagerState(initialPage=skins.indexOf(equipped).coerceAtLeast(0)) { skins.size }
    val scope=rememberCoroutineScope()
    val selected=skins[pager.currentPage]
    var yaw by remember(selected) { mutableFloatStateOf(0f) }
    val a=remember { Animatable(1f) }
    LaunchedEffect(equipped) {
        a.snapTo(.53f)
        a.animateTo(1f,spring(.44f,350f))
    }
    GameSheet("角色展示厅",dismiss) {
        HorizontalPager(state=pager,modifier=Modifier.fillMaxWidth().height(216.dp)) { page ->
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                Box(Modifier.graphicsLayer { scaleX=a.value; scaleY=a.value }
                    .pointerInput(page) {
                        detectHorizontalDragGestures { change,dx ->
                            change.consume()
                            yaw+=dx/size.width*16
                        }
                    }) { Stage(skins[page],Math.floorMod(yaw.roundToInt(),16),174) }
            }
        }
        Text(selected.title,fontSize=21.sp,fontWeight=FontWeight.Bold)
        Text("拖动模型旋转，轻扫两侧切换",color=mist,fontSize=13.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            skins.forEachIndexed { i,item ->
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(edge.copy(.1f))
                    .border(2.dp,if(item==selected) Foam else edge,RoundedCornerShape(20.dp))
                    .clickable { scope.launch { pager.animateScrollToPage(i) } }
                    .semantics { contentDescription=item.title }) { Portrait(item,0,64) }
            }
        }
        when {
            !selected.unlocked(best,gifted) -> {
                Text("单局最高分  $best / ${selected.requiredBest}",color=jewel)
                if (selected==JumpSkin.ROBOT) Text("或累计得分  $total / 1000",color=mist)
            }
            selected==equipped -> Text("已装备",color=Foam)
            else -> Action("装备",{equip(selected)})
        }
        Link("完成",dismiss)
    }
}

@Composable
internal fun ScenePicker(scene:CampusSky,key:String?,weather:Boolean,dismiss:()->Unit,select:(String)->Unit) {
    val all=CampusSky.entries
    val res=LocalContext.current.resources
    val previews by produceState<List<ImageBitmap>>(emptyList()) {
        value=withContext(Dispatchers.Default) {
            val painter=SkyPainter()
            all.map {
                val target=Bitmap.createBitmap(392,784,Bitmap.Config.ARGB_8888)
                painter.landscape(android.graphics.Canvas(target),CampusPlate(res,it,2),0f,0f,0f,true,2)
                target.asImageBitmap()
            }
        }
    }
    val pager=rememberPagerState(initialPage=scene.ordinal) { all.size }
    val scope=rememberCoroutineScope()
    val now=all[pager.currentPage]
    val clock=rememberInfiniteTransition(label="天气")
    val t by clock.animateFloat(0f,100f,infiniteRepeatable(tween(100000,easing=LinearEasing)),label="风")
    GameSheet("校园场景",dismiss) {
        HorizontalPager(state=pager,modifier=Modifier.fillMaxWidth().height(263.dp)) { i ->
            val p=previews.getOrNull(i)
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)),contentAlignment=Alignment.BottomCenter) {
                if(p!=null) {
                    Image(p,null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop,alignment=Alignment.TopCenter)
                    if(weather) Canvas(Modifier.matchParentSize()) {
                        repeat(28) { k ->
                            val f=(k*.239f+t*.11f)%1f
                            drawCircle(if(i==4) Color(0xffffabc3) else Color.White.copy(.68f),2.dp.toPx(),
                                Offset(size.width*(.5f+.48f*sin(k*13+t)),size.height*if(i==3) 1-f else f))
                        }
                    }
                }
                Glass(Modifier.padding(12.dp)) { Text(all[i].title,Modifier.padding(10.dp)) }
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            previews.forEachIndexed { i,img ->
                Image(img,all[i].title,Modifier.weight(1f).height(61.dp).clip(RoundedCornerShape(11.dp))
                    .border(2.dp,if(i==pager.currentPage) Foam else Color.Transparent,RoundedCornerShape(11.dp))
                    .clickable { scope.launch { pager.animateScrollToPage(i) } },contentScale=androidx.compose.ui.layout.ContentScale.Crop)
            }
        }
        val keys=listOf("AUTO","SEASON","RANDOM")
        Choices("跟随模式",listOf("时间","季节","随机"),keys.indexOf(key)) { select(keys[it]) }
        Action(if(key==now.name) "已选 · ${now.title}" else "使用${now.title}",{select(now.name)})
        Link("返回",dismiss)
    }
}

@Composable
private fun Stat(label: String, value: Any) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), color = mist)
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
            Text(if (record) "刷新纪录" else "本局得分", color = Foam)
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
    val primary = Foam
    Stat("历史最高", best)
    Stat("累计得分", total)
    val sample = prefs.getInt("precise_sample",0)
    Stat("精准落地率",if(sample==0) "暂无记录" else "%.1f%%".format(100.0*prefs.getInt("precise_count",0)/sample))
    Stat("最高连击", combo)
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
internal fun SkinReveal(side: Int, skin: JumpSkin) {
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
        Portrait(skin, (light.value * 16).roundToInt()%16, side)
    }
}
