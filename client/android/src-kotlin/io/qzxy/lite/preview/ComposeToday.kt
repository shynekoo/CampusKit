// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import android.content.Intent
import io.qzxy.lite.preview.jump.openJumpGame

@Composable
internal fun TodayScreen(page: TimetableActivity, revision: Int, bottomClearance: Dp) {
    val week = remember(revision) { page.currentWeek() }
    val date = remember(revision) { TimetableActivity.todayIso() }
    val day = remember(revision) { TimetableActivity.todayIndex() }
    val courses = remember(revision) { page.todayCourses() }
    val now = remember(revision) { ScheduleInfo.minutes() }
    val registry = remember(page) {
        (page.lifeEntries() + page.academicEntries() +
            TimetableActivity.MainEntry("torch", "跳一跳", "按住画面蓄力") { openJumpGame(page) } +
            TimetableActivity.MainEntry("cat", "橘猫快跑", "像素风跑酷") {
                page.startActivity(Intent(page, OrangeCatActivity::class.java))
            })
            .associateBy { it.icon }
    }
    val defaults = remember(registry) {
        listOf(
            HomeSlot("today", 4, 2, 0, 0),
            HomeSlot("pay", 2, 2, 0, 2), HomeSlot("water", 1, 1, 2, 2), HomeSlot("scan", 1, 2, 3, 2),
            HomeSlot("cap", 1, 1, 2, 3),
            HomeSlot("room", 2, 1, 0, 4), HomeSlot("parcel", 1, 1, 2, 4), HomeSlot("eval", 1, 1, 3, 4),
            HomeSlot("globe", 1, 1, 0, 5), HomeSlot("school", 1, 1, 1, 5), HomeSlot("check", 2, 1, 2, 5),
            HomeSlot("score", 2, 1, 0, 6), HomeSlot("cat", 1, 1, 2, 6), HomeSlot("torch", 1, 1, 3, 6),
        ).filter { it.id == "today" || it.id in registry }
    }
    val storage = remember(page) { page.getSharedPreferences("campus_dashboard", 0) }
    var items by remember(page) {
        mutableStateOf(run {
            val saved = storage.getString("layout_v1", null)
            val decoded = decodeHome(saved, defaults)
            // 旧版本保存过布局的首页没有「橘猫快跑」，升级后自动补进首页一次。
            if (saved != null && decoded.isNotEmpty() && decoded.none { it.id == "cat" } &&
                !storage.getBoolean("cat_added_v1", false)) {
                val next = decoded.appendHomeTile(HomeSlot("cat"))
                storage.edit().putString("layout_v1", encodeHome(next))
                    .putBoolean("cat_added_v1", true).apply()
                next
            } else decoded
        })
    }
    fun save(next: List<HomeSlot>) {
        items = next
        storage.edit().putString("layout_v1", encodeHome(next)).apply()
    }
    var editing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    val flag = LocalMainEditing.current
    SideEffect { flag.value = editing }
    DisposableEffect(flag) { onDispose { flag.value = false } }
    val scroll = registerMainScroll(rememberScrollState())
    val haptic = LocalHapticFeedback.current
    val prefs = LocalCampusMotion.current
    val courseBounds = remember { mutableStateOf(Rect.Zero) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    detail?.let { selected ->
        WeekDetail(page, selected, courseBounds.value, MaterialTheme.colorScheme.primary) { detail = null }
    }
    val showCurrent = page::showCurrentSchedule
    val greeting = when (now / 60) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }
    fun title(id: String) = registry[id]?.title ?: "今日课程"
    val message = when {
        page.scheduleUnreadable() -> "课表读取异常，已保留原数据"
        !page.hasTermStart() -> "设置开学日期"
        !page.hasCourses() -> "前往课表，导入课程"
        week !in 1..CoursePickers.LAST_WEEK -> "当前日期不在教学周内"
        courses.isEmpty() -> if (day >= 5) "周末愉快，今天没有课" else "今天没有课"
        else -> null
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MainHeading(
            if (editing) "编辑首页" else greeting,
            "${date.drop(5).replace("-", " / ")}  ${campusDays[day]}" +
                if (week in 1..CoursePickers.LAST_WEEK) " · 第 ${week} 周" else "",
            titleStyle = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
        ) {
            TextButton(onClick = { editing = !editing }) { Text(if (editing) "完成" else "编辑") }
            if (!editing) IconButton(onClick = { page.openTab(2) }, modifier = Modifier.semantics {
                contentDescription = "账号"
            }) { MainIcon("user") }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (editing || items.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MainCaption("长按拖动 · 轻点调整大小", Modifier.weight(1f))
                    TextButton(onClick = { editing = true; menu = "add" }) { Text("添加") }
                    TextButton(onClick = { menu = "reset" }) { Text("还原") }
                }
            }
            DashboardGrid(items, editing, scroll, ::save,
                edit = { if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress); editing = true },
                select = { id ->
                    when {
                        editing -> menu = id
                        id != "today" -> registry.getValue(id).action.run()
                        !page.hasTermStart() && !page.scheduleUnreadable() -> page.semester()
                        message == null && courses.any { ScheduleInfo.status(it, now) != "已结束" } ->
                            detail = courses.first { ScheduleInfo.status(it, now) != "已结束" }
                        else -> showCurrent()
                    }
                }) { slot ->
                if (slot.id == "today") {
                    val colors = MaterialTheme.colorScheme
                    Box(Modifier.fillMaxSize().onGloballyPositioned { courseBounds.value = it.boundsInWindow() }
                        .background(Brush.linearGradient(listOf(colors.primaryContainer.copy(alpha = .55f),
                            Color.Transparent)))) {
                        CourseSnapshot(slot, courses, now, message)
                    }
                } else ShortcutSnapshot(slot, registry.getValue(slot.id), revision)
            }
            if (editing) FilledTonalButton(onClick = { editing = false }, modifier = Modifier.fillMaxWidth()) { Text("完成编辑") }
            Spacer(Modifier.height(16.dp + bottomClearance))
        }
    }
    menu?.let { id ->
        val slot = items.find { it.id == id }
        var w by remember(id) { mutableIntStateOf(slot?.w ?: 1) }
        var h by remember(id) { mutableIntStateOf(slot?.h ?: 1) }
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(when (id) { "add" -> "添加组件"; "reset" -> "还原首页布局？"; else -> title(id) }) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (id == "add") {
                        val hidden = defaults.filter { tile -> items.none { it.id == tile.id } }
                        if (hidden.isEmpty()) Text("所有组件都已显示")
                        hidden.forEach { tile ->
                            TextButton(onClick = { save(items.appendHomeTile(tile)); menu = null },
                                modifier = Modifier.fillMaxWidth()) { Text("＋  " + title(tile.id)) }
                        }
                    } else if (slot == null) {
                        Text("将恢复默认尺寸、顺序和可见组件。")
                    } else {
                        Text("尺寸预览   $w × $h")
                        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (row in 1..4) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (col in 1..4) Box(Modifier.weight(1f).height(48.dp)
                                    .background(if (row <= h && col <= w) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                                    .clickable {
                                        w = col; h = row
                                        if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }, contentAlignment = Alignment.Center) {
                                    Text("$col×$row", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        TextButton(onClick = { save(items.filterNot { it.id == id }); menu = null }) { Text("从首页移除") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (slot != null) save(items.place(slot.copy(w = w, h = h, x = minOf(slot.x, 4 - w))))
                    if (id == "reset") save(defaults)
                    menu = null
                }) { Text(if (id == "reset") "还原" else "完成") }
            },
            dismissButton = { TextButton(onClick = { menu = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun ShortcutSnapshot(slot: HomeSlot, entry: TimetableActivity.MainEntry, revision: Int) {
    val c = MaterialTheme.colorScheme
    val narrow = slot.w == 1
    val info = if (slot.w > 1) recentSummary(entry.icon, revision) else null
    val tone = when (entry.icon) {
        "water", "room" -> Color(0xff007e94)
        "scan", "check" -> Color(0xff087958)
        "parcel", "torch", "cat" -> Color(0xffb45113)
        "cap", "eval" -> Color(0xff784bc1)
        else -> c.primary
    }
    val accent = if (Theme.dark()) lerp(tone, Color.White, .42f) else tone
    val type = MaterialTheme.typography
    @Composable fun Badge(size: Dp, glyphDp: Int = 24) {
        Box(Modifier.size(size).background(accent.copy(alpha = .12f), CircleShape),
            contentAlignment = Alignment.Center) { MainIcon(entry.icon, accent.toArgb(), glyphDp) }
    }
    when {
        narrow && slot.h == 1 -> Column(Modifier.fillMaxSize().padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Badge(32.dp)
            Text(entry.title, style = type.labelMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        slot.h == 1 -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Badge(40.dp)
            Column {
                Text(entry.title, style = type.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(info?.headline ?: entry.subtitle, style = type.bodySmall, color = c.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        info == null -> {
            // A tall shortcut is one centered group, not a header and a distant footer.
            val website = entry.icon == "school" || entry.icon == "globe"
            val compactSite = narrow && website
            val accessible = if (compactSite) Modifier.clearAndSetSemantics {
                contentDescription = "${entry.title}，${entry.subtitle}"
            } else Modifier
            Column(Modifier.fillMaxSize().padding(if (narrow) 4.dp else 12.dp).then(accessible),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                when {
                    !narrow -> Badge(56.dp, 32)
                    slot.h >= 3 -> Badge(48.dp, 30)
                    else -> Badge(42.dp, 26)
                }
                Spacer(Modifier.height(if (narrow && slot.h == 2) 8.dp else 12.dp))
                Text(if (compactSite) entry.title.removeSuffix("官网") else entry.title,
                    style = if (narrow) type.titleSmall else type.titleMedium,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(if (compactSite) "官网" else entry.subtitle,
                    style = if (narrow) type.labelMedium else type.bodySmall, color = c.onSurfaceVariant,
                    textAlign = TextAlign.Center, softWrap = !website,
                    maxLines = if (website) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
        }
        else -> Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Badge(36.dp)
                Text(entry.title, style = type.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
            CampusAnimatedNumber(info.headline, style = type.titleLarge, color = accent)
            Text(info.caption, style = type.bodySmall, color = c.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (slot.h >= 3 && info.bars.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val peak = info.bars.max().coerceAtLeast(1)
                Row(Modifier.weight(1f, fill = false).height(72.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    info.bars.forEach { count ->
                        Box(Modifier.weight(1f).fillMaxHeight(count.toFloat() / peak)
                            .background(accent, MaterialTheme.shapes.extraSmall))
                    }
                }
                MainCaption("成绩分布 · 不及格至 90 分以上")
            }
        }
    }
}

@Composable
private fun CourseSnapshot(slot: HomeSlot, courses: List<JSONObject>, now: Int, message: String?) {
    val first = courses.firstOrNull { ScheduleInfo.status(it, now) != "已结束" }
    val completed = courses.count { ScheduleInfo.status(it, now) == "已结束" }
    val summary = message ?: ScheduleInfo.summary(courses, now)
    val active = first != null && ScheduleInfo.status(first, now) == "正在上课"
    val clock = first?.let { if (active) ClassTimes.end(it.optInt("last")) else ClassTimes.start(it.optInt("first")) }
    val minutes = if (clock.isNullOrEmpty()) 0 else ScheduleInfo.minute(clock) - now
    val narrow = slot.w == 1
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    val start = first?.let { ClassTimes.start(it.optInt("first")) }.orEmpty()
    val elapsed = if (active && minutes > 0 && start.isNotBlank()) {
        val passed = (now - ScheduleInfo.minute(start)).coerceAtLeast(0)
        passed.toFloat() / (passed + minutes)
    } else 0f
    val progress by animateFloatAsState((completed + elapsed) / courses.size.coerceAtLeast(1),
        LocalCampusMotion.current.spec(Response.Layout), label = "todayProgress")
    Column(Modifier.fillMaxSize().padding(if (narrow) 6.dp else if (slot.h == 1) 10.dp else 16.dp)
        .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = summary },
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = if (narrow) Alignment.CenterHorizontally else Alignment.Start) {
        if (narrow) MainIcon("calendar", ink.toArgb())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (narrow) "${courses.size} 节" else "今日课程  ·  ${courses.size} 节",
                modifier = if (slot.w >= 3) Modifier.weight(1f) else Modifier,
                color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (slot.w >= 3 && minutes > 0 && message == null) {
                val status = if (active) {
                    if (Theme.dark()) Color(0xff70e7c3) else Color(0xff00684b)
                } else ink
                Text("${minutes} 分钟后${if (active) "下课" else "上课"}",
                    modifier = Modifier.background(status.copy(alpha = .1f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold, maxLines = 1, color = status)
            }
        }
        if (!narrow || slot.h > 1) {
            Text(if (first == null || message != null) summary else first.optString("name"),
                fontWeight = FontWeight.Bold, fontSize = if (slot.h > 1 && slot.w >= 3) 22.sp else 15.sp,
                maxLines = if (slot.h > 1) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (first != null && slot.h > 1 && message == null) {
                Text(listOf(ClassTimes.range(first.optInt("first"), first.optInt("last")), first.optString("room"),
                    first.optString("teacher")).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = ink.copy(alpha = .82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (slot.h >= 2 && courses.isNotEmpty() && message == null) {
                val fill = MaterialTheme.colorScheme.primary
                Spacer(Modifier.fillMaxWidth().height(4.dp).drawBehind {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(ink.copy(alpha = .12f), cornerRadius = radius)
                    val width = size.width * progress.coerceIn(0f, 1f)
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                    if (width > 0f) drawRoundRect(fill, Offset(left, 0f), size.copy(width = width), radius)
                })
                if (slot.h >= 3) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        courses.forEach { course ->
                            val current = course === first
                            val tint = if (ScheduleInfo.status(course, now) == "已结束") ink.copy(alpha = .65f) else ink
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(ClassTimes.start(course.optInt("first")), color = if (current) fill else tint,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                                Text(listOf(course.optString("name"), course.optString("room"))
                                    .filter(String::isNotBlank).joinToString(" · "),
                                    color = tint, style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                } else if (slot.w >= 3) {
                    val next = courses.firstOrNull { it !== first && ScheduleInfo.status(it, now) == "待上课" }
                    Text(if (next == null) "已完成 $completed / ${courses.size}" else "接下来  ·  " + next.optString("name"),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
