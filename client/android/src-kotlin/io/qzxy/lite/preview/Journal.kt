// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*
import java.time.LocalDate
import kotlin.math.*

private val chapters="初次见面 时间足迹 时光图鉴 校园日常 课程回忆 娱乐时光 学期人格 学期明信片".split(" ")
private val paper=RoundedCornerShape(26.dp)
private val names=mapOf("import" to "导入课表","device" to "用水设备","privacy" to "数据与隐私",
    "changes" to "更新日志","diag" to "诊断","stats" to "匿名统计","notice" to "公告","eduAccount" to "教务账号",
    "waterAccount" to "慧生活账号","scanAccount" to "趣智账号","week" to "课表","scan" to "趣智校园","pay" to "易校园","parcel" to "取件身份码",
    "water" to "慧生活","torch" to "跳一跳","score" to "成绩","room" to "空教室","eval" to "学生评价",
    "check" to "学业情况","cap" to "教务系统","school" to "河工程官网","globe" to "科信官网","mail" to "意见反馈",
    "more" to "更多","theme" to "外观与主题","refresh" to "检查更新")
private fun Report.favorite()=ranks.firstOrNull { it.count>0 }?.let { names[it.key] }?:"—"

@Composable internal fun JournalIcon() {
    Canvas(Modifier.size(26.dp)) {
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFC771),Color(0xFFD45E47))),cornerRadius=androidx.compose.ui.geometry.CornerRadius(12f))
        fun line(a:Float,b:Float,x:Float,y:Float)=drawLine(Color.White,Offset(size.width*a,size.height*b),Offset(size.width*x,size.height*y),size.width*.056f,StrokeCap.Round)
        line(.22f,.1f,.22f,.9f)
        line(.43f,.66f,.78f,.3f)
        line(.48f,.36f,.7f,.36f)
        line(.72f,.4f,.72f,.57f)
    }
}

@Composable private fun Heading(s:String) {
    Text(s,fontSize=30.sp,lineHeight=40.sp,fontWeight=FontWeight.Bold)
}
@Composable private fun Detail(s:String) { Text(s,fontSize=17.sp,lineHeight=30.sp) }

@Composable internal fun JournalDialog(page:TimetableActivity,exit:()->Unit) {
    val prefs=remember { page.getSharedPreferences("journal",0) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var reduced by remember { mutableStateOf(prefs.getBoolean("still",false)) }
    var theme by remember { mutableIntStateOf(prefs.getInt("theme",0)) }
    var touch by remember { mutableStateOf(prefs.getBoolean("touch",true)) }
    var music by remember { mutableStateOf(prefs.getBoolean("music",false)) }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound",false)) }
    val dark=when(theme) { 1->false;2->true;else->Theme.dark() }
    val still=reduced || LocalCampusMotion.current.intensity<=0
    var now by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) { while(true) { delay(30000); now=LocalDate.now() } }
    var loadFailed by remember { mutableStateOf(false) }
    val data by produceState<Pair<List<Visit>,List<Report>>?>(null,version,now) {
        loadFailed=false
        try {
        JournalLog.flush()
        val rows=JournalLog.read()
        value=withContext(Dispatchers.Default) { rows to books(page,rows,now).map { Report(it,rows,now) } }
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { loadFailed=true }
    }
    val images by produceState<List<Bitmap>?>(null) {
        value=withContext(Dispatchers.IO) {
            val a=BitmapFactory.decodeResource(page.resources,R.drawable.journal)
            val b=BitmapFactory.decodeResource(page.resources,R.drawable.scenes)
            val sample=BitmapFactory.Options().apply { inSampleSize=4 }
            List(20) { a.tile(it) }+List(8) { b.tile(it,2,4) }+listOf(
                BitmapFactory.decodeResource(page.resources,R.drawable.jump_cat_portrait,sample),
                BitmapFactory.decodeResource(page.resources,R.drawable.jump_pad_00,sample)
            )
        }
    }
    fun close() { when { settings->settings=false; selected!=-1->selected=-1; else->exit() } }
    Dialog(::close,DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        val host=androidx.compose.ui.platform.LocalView.current
        SideEffect {
            (host.parent as? DialogWindowProvider)?.window?.let { window ->
                androidx.core.view.WindowCompat.getInsetsController(window,host).apply {
                    isAppearanceLightStatusBars=!dark
                    isAppearanceLightNavigationBars=!dark
                }
            }
        }
        val reports=data?.second.orEmpty()
        val art=images
        val report=reports.find { it.book.id==selected }
        val fall=report?.book?.fall?:reports.firstOrNull()?.book?.fall?:true
        val accent=if(fall) Color(0xFFC26438) else Color(0xFF398376)
        val bg=if(dark) Color(0xFF191C26) else if(fall) Color(0xFFFFF6E7) else Color(0xFFFFF4F6)
        val haptic=LocalHapticFeedback.current
        val audio=remember { JournalAudio(page) }
        DisposableEffect(music,sound) { audio.attach(music,sound); onDispose { audio.close() } }
        fun click() {
            if(touch) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            audio.chime()
        }
        MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFFFC998)) else lightColorScheme(primary=if(fall) Color(0xFF934427) else Color(0xFF266655))) {
            Surface(Modifier.fillMaxSize(),color=bg,contentColor=MaterialTheme.colorScheme.onSurface) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(accent.copy(.16f),Color.Transparent))).safeDrawingPadding()) {
                    if(loadFailed) Column(Modifier.align(Alignment.Center).padding(24.dp)) {
                        Detail("手账暂时无法读取，请检查设备存储空间。")
                        Button({version++}) { Text("重新加载") }
                        TextButton(exit) { Text("返回首页") }
                    } else if(art==null || reports.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else AnimatedContent(if(settings) -2 else report?.book?.id?:-1,transitionSpec={
                        (fadeIn(tween(if(still)0 else 380))+scaleIn(initialScale=.91f,animationSpec=tween(if(still)0 else 430))) togetherWith fadeOut(tween(if(still)0 else 240))
                    },label="book") { id ->
                        val r=reports.find { it.book.id==id }
                        if(id==-2) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                TextButton(::close) { Text("返回书架") }
                                Heading("手账设置")
                                @Composable fun option(label:String,key:String,on:Boolean,set:(Boolean)->Unit) {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Text(label,Modifier.weight(1f))
                                        Switch(on,{ set(it);prefs.edit().putBoolean(key,it).apply() })
                                    }
                                }
                                option("背景音乐","music",music){music=it}
                                option("翻页音效","sound",sound){sound=it}
                                option("触觉反馈","touch",touch){touch=it}
                                option("减少动态效果","still",reduced){reduced=it}
                                OutlinedButton({theme=(theme+1)%3;prefs.edit().putInt("theme",theme).apply()}) { Text("主题 · "+listOf("跟随系统","浅色","深色")[theme]) }
                                Detail("从 ${data?.first?.minOfOrNull { it.date }?:"今天"} 开始记录。旧版使用明细无法回溯。\n按本地自然日去重，日均只计算使用日。离开超过半分钟再回来算新一次打开，后台时长不计。按进入前台的时刻比较早晚，凌晨四点前排在前一生活日末尾。小时图按实际钟点拆分。\n学期优先采用课表开学周，默认二十周。假期记录保留，可调整日期纳入。课程仅代表已导入的安排，未同步的停调课无法推断。")
                                Heading("学期范围")
                                reports.forEach { item ->
                                    val b=item.book
                                    Text(b.label)
                                    var a by remember(b) { mutableStateOf(b.from.toString()) }
                                    var z by remember(b) { mutableStateOf(b.to.toString()) }
                                    OutlinedTextField(a,{a=it},label={Text("开始日期")},singleLine=true)
                                    OutlinedTextField(z,{z=it},label={Text("结束日期")},singleLine=true)
                                    TextButton({
                                        runCatching {
                                            val x=LocalDate.parse(a)
                                            val y=LocalDate.parse(z)
                                            require(y>=x && y<x.plusYears(1) && term(x)==b.id && reports.none { it!=item && x<=it.book.to && y>=it.book.from })
                                            prefs.edit().putString("from${b.id}",a).putString("to${b.id}",z).apply()
                                            version++
                                        }.onFailure { Toast.makeText(page,"请检查日期格式、学期及范围重叠",Toast.LENGTH_LONG).show() }
                                    }) { Text("保存并重新生成") }
                                }
                                Heading("本机使用记录")
                                Text("备份保存在应用内，卸载会移除。恢复将替换当前记录，清除会保留备份。")
                                val scope=rememberCoroutineScope()
                                var confirm by remember { mutableStateOf("") }
                                Row { listOf("备份","恢复","清除").forEach { TextButton({confirm=it}) { Text(it) } } }
                                if(confirm!="") AlertDialog({confirm=""},title={Text("确认${confirm}使用记录？")},confirmButton={
                                    TextButton({
                                        val action=confirm
                                        confirm=""
                                        scope.launch {
                                            JournalLog.flush()
                                            val ok=runCatching { JournalLog.manage(page,action) }.isSuccess
                                            if(ok && action!="备份") { JournalLog.resetSession(); version++ }
                                            Toast.makeText(page,action+if(ok)"成功" else "失败，请检查本机备份和剩余空间",Toast.LENGTH_LONG).show()
                                        }
                                    }) { Text("确认") }
                                },dismissButton={TextButton({confirm=""}) { Text("取消") }})
                            }
                        } else if(r==null) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    TextButton(::close){Text("返回")}
                                    Spacer(Modifier.weight(1f))
                                    TextButton({version++}){Text("重新生成")}
                                    TextButton({settings=true}){Text("设置")}
                                }
                                Heading("学期手账")
                                Detail(if(reports.none { now in it.book.from..it.book.to }) "假期留白，等下一次开学。" else "把校园里的日子，慢慢装订成册。")
                                reports.forEachIndexed { index,item ->
                                    val b=item.book
                                    val open=remember { Animatable(0f) }
                                    val scope=rememberCoroutineScope()
                                    val cover=art[if(b.fall)27 else 20]
                                    val progress=(item.elapsed.toFloat()/(b.to.toEpochDay()-b.from.toEpochDay()+1)).coerceIn(0f,1f)
                                    Box(Modifier.fillMaxWidth().height(if(index==0) 364.dp else 252.dp).graphicsLayer {
                                        rotationY=-open.value*82; transformOrigin=TransformOrigin(0f,.5f); cameraDistance=14*density
                                    }.shadow(12.dp,paper).clip(paper).clickable {
                                        click()
                                        scope.launch { if(!still) open.animateTo(1f,tween(360));selected=b.id }
                                    }) {
                                        Image(cover.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.82f)))))
                                        Box(Modifier.padding(start=12.dp).width(3.dp).fillMaxHeight().background(Color.White.copy(.55f)))
                                        Column(Modifier.align(Alignment.BottomStart).padding(26.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                            Text(when { now<b.from->"即将开启";now>b.to->"已归档";else->"正在记录" }+"    /    ${item.days} 天",color=Color.White)
                                            Text(b.label,color=Color.White,fontSize=21.sp,fontWeight=FontWeight.Bold)
                                            Text("${b.from}  —  ${b.to}",color=Color.White)
                                            LinearProgressIndicator(progress={if(now<b.from)0f else progress},color=Color.White,trackColor=Color.White.copy(.32f))
                                        }
                                    }
                                }
                                if(reports.size==1) Text("往后的每个学期，都会在这里多一本书。")
                                Spacer(Modifier.height(24.dp))
                            }
                        } else Reader(page,r,art,still,::click,::close)
                    }
                }
            }
        }
    }
}

@Composable private fun Reader(page:TimetableActivity,r:Report,art:List<Bitmap>,still:Boolean,click:()->Unit,close:()->Unit) {
    val prefs=remember { page.getSharedPreferences("journal",0) }
    val id=r.book.id
    val pager=rememberPagerState(initialPage=prefs.getInt("page$id",0).coerceIn(0,7)) { 8 }
    val scope=rememberCoroutineScope()
    val kind=r.personality
    val letter=remember(kind,id) {
        val key="letter$id-$kind"
        val used=(1..4).map { prefs.getInt("letter${id-it}-$kind",-1) }
        val i=prefs.getInt(key,(0..4).first { it !in used })
        prefs.edit().putInt(key,i).putInt("kind$id",kind).apply()
        letters[kind][i]
    }
    var menu by remember { mutableStateOf(false) }
    var replay by remember { mutableIntStateOf(0) }
    var skip by remember { mutableStateOf(false) }
    LaunchedEffect(pager.settledPage) {
        prefs.edit().putInt("page$id",pager.settledPage).apply()
        skip=false
        click()
    }
    fun go(i:Int) { scope.launch { if(still || abs(i-pager.currentPage)>1) pager.scrollToPage(i) else pager.animateScrollToPage(i) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            TextButton(close) { Text("书架") }
            Box {
                TextButton({menu=true}) { Text("目录  ${pager.currentPage+1} / 8") }
                DropdownMenu(menu,{menu=false}) {
                    chapters.forEachIndexed { i,s -> DropdownMenuItem({Text("0${i+1}   $s")},{menu=false;go(i)}) }
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton({skip=!skip;if(!skip) replay++}) { Text(if(skip)"重播" else "跳过") }
        }
        LinearProgressIndicator(progress={(pager.currentPage+1+pager.currentPageOffsetFraction)/8},modifier=Modifier.fillMaxWidth())
        VerticalPager(pager,Modifier.weight(1f)) { i ->
            key(replay,i) {
                val calm=still || skip
                val entry=remember { Animatable(if(calm)1f else 0f) }
                LaunchedEffect(calm,pager.settledPage) {
                    if(calm) entry.snapTo(1f) else if(i==pager.settledPage) entry.animateTo(1f,tween(740))
                }
                val drift=if(calm) null else rememberInfiniteTransition(label="drift").animateFloat(0f,1f,
                    infiniteRepeatable(tween(3400,easing=LinearEasing),RepeatMode.Reverse),label="light")
                var hour by remember { mutableIntStateOf(r.peak) }
                var selectedHour by remember { mutableStateOf(false) }
                val scene=when {
                    i==2 && !selectedHour -> 22
                    i==2 && hour in 5..9 -> 20
                    i==2 && hour in 10..15 -> 17
                    i==2 && hour in 16..18 -> 27
                    else -> 20+i
                }
                Column(Modifier.fillMaxSize().graphicsLayer {
                    val distance=if(calm)0f else pager.getOffsetDistanceInPages(i).coerceIn(-1f,1f)
                    rotationX=distance*10
                    cameraDistance=16*density
                    alpha=1-abs(distance)*.3f
                }.verticalScroll(rememberScrollState()).padding(horizontal=22.dp,vertical=14.dp),
                    verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    if(i!=6 && i!=7) {
                        Box(Modifier.fillMaxWidth().heightIn(max=240.dp).aspectRatio(2f).clip(paper)) {
                            Crossfade(scene,animationSpec=tween(if(calm)0 else 480),label="daylight") { frame ->
                            Image(art[frame].asImageBitmap(),null,Modifier.fillMaxSize().graphicsLayer {
                                scaleX=1.06f;scaleY=1.06f
                                translationX=((drift?.value?:.5f)-.5f)*size.width*.045f
                            },contentScale=ContentScale.Crop)
                            }
                            if(i==5) {
                                val cat=remember(art) { art[28].asImageBitmap() }
                                Image(art[29].asImageBitmap(),null,Modifier.align(Alignment.BottomCenter).size(104.dp)
                                    .graphicsLayer { scaleX=entry.value;scaleY=entry.value })
                                Canvas(Modifier.align(Alignment.BottomCenter).padding(bottom=39.dp).size(88.dp)) {
                                    val progress=abs(sin((drift?.value?:0f)*9.425f))
                                    val frame=(progress*29).roundToInt()
                                    val cell=cat.width/6
                                    drawImage(cat,srcOffset=IntOffset(frame%6*cell,frame/6*cell),
                                        srcSize=IntSize(cell,cell),
                                        dstOffset=IntOffset(0,-(progress*size.height*.52f).roundToInt()),
                                        dstSize=IntSize(size.width.toInt(),size.height.toInt()))
                                }
                            }
                            if(!calm) Canvas(Modifier.matchParentSize()) {
                                repeat(13) { n ->
                                    val t=drift?.value?:0f
                                    drawCircle(Color.White.copy(.52f),2.dp.toPx(),Offset(size.width*((n*37%100)/100f+.02f*t),size.height*((n*61%100)/100f-.08f*t)))
                                }
                            }
                        }
                    }
                    Text("0${i+1}    /    ${chapters[i]}",color=MaterialTheme.colorScheme.primary,letterSpacing=2.sp,fontWeight=FontWeight.Bold)
                    Column(Modifier.fillMaxWidth().graphicsLayer { alpha=.35f+.65f*entry.value;translationY=(1-entry.value)*32.dp.toPx() },verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        when(i) {
                            0 -> {
                                Heading(r.first?.toString()?:"从今天起，慢慢写")
                                Detail(if(r.first==null)"这一学期还没有使用记录。" else "这是我们在手账里的首次记录。")
                                Heading("相伴 ${(r.span*entry.value).roundToInt()} 天")
                                val activeDays=r.dates
                                val highlight=MaterialTheme.colorScheme.primary
                                Canvas(Modifier.fillMaxWidth().height(82.dp)) {
                                    val weeks=((r.book.to.toEpochDay()-r.book.from.toEpochDay())/7+1).toInt()
                                    val dx=size.width/weeks
                                    val dy=size.height/7
                                    val radius=min(dx,dy)*.33f
                                    for(n in 0 until weeks*7) {
                                        val date=r.book.from.plusDays(n.toLong())
                                        if(date>r.book.to) break
                                        drawCircle(highlight.copy(if(date in activeDays) .9f else .12f),radius,
                                            Offset((n/7+.5f)*dx,(n%7+.5f)*dy))
                                    }
                                }
                                Detail("这个学期，有 ${r.days} 天我们在这里见面。\n很高兴，平常的日子也有了可以翻回去的一页。")
                            }
                            1 -> {
                                Heading(lengthText((r.total*entry.value).toLong()))
                                Detail("这个学期，你打开了科信小助手 ${r.opens} 次。\n谢谢你在忙碌的日子里，一次次想起我。")
                                HorizontalDivider()
                                Detail("使用日平均    ${lengthText(r.total/r.days.coerceAtLeast(1))}\n最长一次        ${lengthText(r.longest)}")
                            }
                            2 -> {
                                Heading(if(r.total==0L)"静候第一束光" else "${r.peak} 点，最常相遇")
                                Text("%02d:00 — %02d:00     ".format(hour,hour+1)+lengthText(r.hours[hour]))
                                val accent=MaterialTheme.colorScheme.primary
                                Canvas(Modifier.fillMaxWidth().height(138.dp).pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while(true) {
                                            val e=awaitPointerEvent().changes.first()
                                            selectedHour=true
                                            hour=(e.position.x*24/size.width).toInt().coerceIn(0,23)
                                        }
                                    }
                                }) {
                                    val step=size.width/24
                                    val max=r.hours.maxOrNull()?.coerceAtLeast(1)?:1L
                                    r.hours.forEachIndexed { h,v ->
                                        val x=step*(h+.5f)
                                        drawLine(accent.copy(if(hour==h)1f else .36f),Offset(x,size.height-6),
                                            Offset(x,size.height-6-(size.height-14).coerceAtLeast(0f)*entry.value*v/max),step*.65f,StrokeCap.Round)
                                    }
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { listOf("00","06","12","18","24").forEach { Text(it) } }
                                Detail("最早相遇    ${r.earliest}       最晚    ${r.latest}")
                            }
                            3 -> {
                                var byTime by remember { mutableStateOf(false) }
                                var all by remember { mutableStateOf(false) }
                                Heading(if(r.ranks.isEmpty()) "等你探索校园" else if(byTime) names[r.ranks.maxByOrNull { it.ms }?.key]?:"校园日常" else r.favorite())
                                TextButton({byTime=!byTime}) { Text(if(byTime)"按时长排序 · 切换为次数" else "按次数排序 · 切换为时长") }
                                AnimatedContent(byTime,label="ranking") { time ->
                                    val list=if(time) r.ranks.sortedByDescending { it.ms } else r.ranks
                                    fun amount(v:Rank)=if(time)v.ms else v.count.toLong()
                                    val sum=list.sumOf { amount(it) }.coerceAtLeast(1)
                                    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                        list.take(if(all) list.size else 3).forEachIndexed { n,v ->
                                            val fraction=amount(v).toFloat()/sum
                                            Row(verticalAlignment=Alignment.CenterVertically) {
                                                MainIcon(when(v.key) {
                                                    "week","import" -> "calendar"
                                                    "device","waterAccount" -> "water"
                                                    "scanAccount","eduAccount" -> "user"
                                                    "diag","changes","stats","notice","privacy" -> "more"
                                                    else -> v.key
                                                })
                                                Text("  ${n+1}  ${names[v.key]?:v.key}",Modifier.weight(1f))
                                                Text(if(time && v.key in external)"—" else "%.1f%%".format(fraction*100))
                                            }
                                            LinearProgressIndicator(progress={fraction*entry.value},modifier=Modifier.fillMaxWidth())
                                            Text("${v.count} 次   ·   "+if(v.key in external)"停留时长不可统计" else lengthText(v.ms))
                                        }
                                    }
                                }
                                if(r.ranks.size>3) TextButton({all=!all}) { Text(if(all)"收起" else "展开全部") }
                            }
                            4 -> if(r.lessons.isEmpty()) {
                                Heading("课桌还空着")
                                Detail("导入课表，让每个上课的清晨都有迹可循。")
                                Button({exitImport(page)}) { Text("导入课表") }
                            } else {
                                Heading("${r.periods} 个计划课时")
                                val load=remember(r) { r.lessons.groupBy { it.week }.mapValues { (_,list)-> list.sumOf { it.last-it.first+1 } } }
                                val ink=MaterialTheme.colorScheme.primary
                                Canvas(Modifier.fillMaxWidth().height(74.dp)) {
                                    val step=size.width/(load.keys.maxOrNull()?:1)
                                    val peak=load.values.maxOrNull()?.coerceAtLeast(1)?:1
                                    load.forEach { (week,v) ->
                                        val h=size.height*entry.value*v/peak
                                        drawRoundRect(ink.copy(if(week==r.busy)1f else .33f),Offset(step*(week-.86f),size.height-h),
                                            androidx.compose.ui.geometry.Size(step*.72f,h),androidx.compose.ui.geometry.CornerRadius(6f))
                                    }
                                }
                                Detail("早八    ${r.lessons.count { it.start.startsWith("08:") }} 次        晚课    ${r.lessons.count { it.start>="18:00" }} 次")
                                HorizontalDivider()
                                Detail("第 ${r.busy} 周，课表排得最满。\n最常出现的教室    ${r.room?:"未注明"}")
                                Text("依据课表安排，不代表实际出勤。")
                            }
                            5 -> if(r.games.isEmpty()) {
                                Heading("第一跳，等你来")
                                Detail("从首页打开跳一跳，留下一段课间的小快乐。")
                            } else {
                                Heading("最高 ${(r.best*entry.value).roundToInt()} 分")
                                Detail("起跳 ${r.games.size} 局    ·    累计 ${r.scores.sumOf { it.toLong() }} 分\n快乐时光    ${lengthText(r.gameTime)}\n\n忙碌之余，谢谢你给自己留了一点快乐。")
                            }
                            6 -> {
                                var shown by remember { mutableStateOf(false) }
                                val angle by animateFloatAsState(if(shown || skip)180f else 0f,if(calm)snap() else tween(820),label="turn")
                                val shade by animateColorAsState(if(angle<90) Color(0xFF142443) else Color(inks[kind]).copy(.13f),
                                    tween(if(calm)0 else 360),label="reveal")
                                Column(Modifier.fillMaxWidth().background(shade,paper).clip(paper).drawBehind {
                                    if(angle<90) {
                                        val t=drift?.value?:0f
                                        repeat(18) { n ->
                                            val u=n*2.4f+t*.35f
                                            drawCircle(Color(0xFFFFDB87).copy(.7f),2.dp.toPx(),
                                                Offset(size.width*(.5f+.47f*cos(u)),size.height*(.48f+.44f*sin(u))))
                                        }
                                    }
                                }.padding(18.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                    Image(art[if(angle<90)19 else kind].asImageBitmap(),null,Modifier.widthIn(max=260.dp).fillMaxWidth().aspectRatio(1f).graphicsLayer {
                                        rotationY=if(angle<90)angle else angle-180;cameraDistance=density*12
                                        translationY=(drift?.value?:0f)*-12
                                    }.clip(paper).clickable { click();shown=!shown },contentScale=ContentScale.Crop)
                                    if(angle<90) Text("点击揭晓你的学期人格",Modifier.clickable {click();shown=true},color=Color.White)
                                    else {
                                        val reveal=remember { Animatable(if(calm)1f else 0f) }
                                        LaunchedEffect(calm) { if(calm) reveal.snapTo(1f) else reveal.animateTo(1f,tween(1100)) }
                                        Box(Modifier.graphicsLayer {
                                            alpha=(reveal.value*3).coerceAtMost(1f)
                                            translationY=(1-alpha)*28f
                                        }) { Heading(titles[kind]) }
                                        letter.split("。").filter { it.isNotEmpty() }.forEachIndexed { index,line ->
                                            Text(line+"。",Modifier.graphicsLayer {
                                                alpha=(reveal.value*2.5f-.5f-index*.5f).coerceIn(0f,1f)
                                                translationY=(1-alpha)*20f
                                            },fontSize=17.sp,lineHeight=28.sp)
                                        }
                                        TextButton({shown=false;skip=false}) { Text("重新揭晓") }
                                    }
                                }
                            }
                            7 -> Postcard(page,r,art[kind],letter)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton({if(pager.currentPage==0)close() else go(pager.currentPage-1)}) {Text(if(pager.currentPage==0)"合上" else "上一章")}
            TextButton({skip=false;replay++}) { Text("重播") }
            Button({if(pager.currentPage==7)close() else go(pager.currentPage+1)}) { Text(if(pager.currentPage==7)"返回书架" else "下一章") }
        }
    }
}
private fun exitImport(page:TimetableActivity) {
    page.startActivityForResult(Intent(page,EduTimetableImportActivity::class.java),42)
}

@Composable private fun Postcard(page:TimetableActivity,r:Report,art:Bitmap,letter:String) {
    var style by remember { mutableIntStateOf(0) }
    var fields by remember { mutableStateOf((0..5).toSet()) }
    var large by remember { mutableStateOf(false) }
    var expand by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val preview by produceState<Bitmap?>(null,r,style,fields,large,retry) {
        value=null
        failed=false
        val request=runCatching { withContext(Dispatchers.Default) { poster(r,art,letter,style,fields,r.favorite(),if(large)1.5f else 1f) } }
        value=request.getOrNull()
        failed=request.isFailure
    }
    val pic=preview
    if(pic!=null) {
        Image(pic.asImageBitmap(),"明信片预览",Modifier.fillMaxWidth().height(328.dp).clickable { expand=true })
        if(expand) Dialog({expand=false},DialogProperties(usePlatformDefaultWidth=false)) {
            Image(pic.asImageBitmap(),"高清预览",Modifier.fillMaxSize().background(Color.Black).clickable {expand=false})
        }
    } else if(failed) Text("生成失败，请切换分辨率重试。") else CircularProgressIndicator()
    Row {
        TextButton({style=(style+1)%3}) { Text(listOf("青春校园","液态玻璃","复古手账")[style]+"  ›") }
        TextButton({large=!large}) {Text(if(large)"1620p" else "1080p")}
        TextButton({retry++}) {Text("重新生成")}
    }
    fun save(share:Boolean) {
        if(pic==null || saving) return
        saving=true
        scope.launch {
            runCatching {
                val uri=withContext(Dispatchers.IO) { page.savePoster(pic) }
                if(share) page.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type="image/png";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },"分享学期明信片"))
                else Toast.makeText(page,"已保存到相册",Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(page,"保存失败，请检查相册权限与空间",Toast.LENGTH_LONG).show() }
            saving=false
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Button({save(false)},enabled=pic!=null && !saving){Text("保存相册")}
        OutlinedButton({save(true)},enabled=pic!=null && !saving){Text("保存并分享")}
    }
    TextButton({fields=if(fields.isEmpty()) (0..5).toSet() else emptySet()}) { Text("隐藏或恢复全部数据") }
    listOf("相伴天数","使用天数","累计时长","常用功能","课时","游戏").forEachIndexed { i,s ->
        Row(verticalAlignment=Alignment.CenterVertically) {
            Checkbox(i in fields,{fields=if(it)fields+i else fields-i})
            Text(s)
        }
    }
}
