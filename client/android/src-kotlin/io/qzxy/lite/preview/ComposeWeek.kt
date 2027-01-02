// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun ComposeWeek(page: TimetableActivity, revision: Int, bottomClearance: Dp) {
    val week = remember(revision) { page.selectedWeek() }
    val current = remember(revision) { page.currentWeek() }
    val unreadable = remember(revision) { page.scheduleUnreadable() }
    val importing = remember(revision) { page.isImporting() }
    val title = remember(revision) { TimetableStore.currentName(page) }
    val boardRevision = remember(revision) { page.timetableContentRevision() }
    val colors = remember(boardRevision) { page.courseColors() }
    var readingPosition by rememberSaveable { mutableIntStateOf(0) }
    val animate = MotionSpec.shouldAnimate(page) && LocalCampusMotion.current.intensity > 0
    val pager = rememberPagerState(initialPage = week - 1) { CoursePickers.LAST_WEEK }
    val visibleWeek = if (animate) pager.currentPage + 1 else week
    val headerMotion = if (animate) tween<Float>(140) else snap()
    val settle = remember {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 300f, visibilityThreshold = .5f)
    }
    LaunchedEffect(week, animate) {
        val destination = week - 1
        val interrupted = !pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f
        if (pager.settledPage != destination || interrupted) {
            if (animate) {
                launch {
                    pager.animateScrollToPage(destination, animationSpec = settle)
                }.join()
            } else {
                pager.scrollToPage(destination)
            }
        }
        snapshotFlow { if (pager.isScrollInProgress) null else pager.settledPage }.collect { settled ->
            if (settled != null && settled != destination && page.selectedWeek() == week) {
                page.shiftWeek(settled - destination)
            }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                TextButton(onClick = page::chooseTable) {
                    Text(
                        "$title ▾", Modifier.semantics { heading() }, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = page::manage, enabled = !unreadable && !importing,
                modifier = Modifier.semantics { contentDescription = if (importing) "正在识别课表" else "课表管理" },
            ) {
                if (importing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else {
                    val tint = if (unreadable) MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                    else MaterialTheme.colorScheme.primary
                    MainIcon("menu", tint.toArgb())
                }
            }
        }
        if (page.hasTermStart()) {
            Crossfade(visibleWeek, Modifier.padding(horizontal = 10.dp), animationSpec = headerMotion,
                label = "week dates") { shownWeek ->
                val range = remember(boardRevision, shownWeek) {
                    listOf(0, campusDays.lastIndex).joinToString(" — ") { page.dayDate(it, shownWeek).removePrefix(" · ") }
                }
                MainCaption(range)
            }
        } else {
            TextButton(onClick = page::semester, enabled = !unreadable) { Text("设置开学日期") }
        }
        Row(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .88f), RoundedCornerShape(28.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f), RoundedCornerShape(28.dp)),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekArrow("‹", "上一周", week > 1) { page.shiftWeek(-1) }
            TextButton(
                onClick = page::selectWeek,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Crossfade(visibleWeek, animationSpec = headerMotion, label = "week number") { shownWeek ->
                    Text("第 $shownWeek 周 ▾", textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            WeekArrow("›", "下一周", week < CoursePickers.LAST_WEEK) { page.shiftWeek(1) }
            if (current in 1..CoursePickers.LAST_WEEK) {
                IconButton(
                    onClick = page::goCurrentWeek, enabled = current != week,
                    modifier = Modifier.semantics { contentDescription = "定位到本周" },
                ) {
                    val tint = if (current != week) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                    MainIcon("current-week", tint.toArgb())
                }
            }
        }
        val hint = when {
            unreadable -> "课表读取失败，原数据已保留。"
            !page.hasCourses() -> "还没有课程 · 点击管理，导入教务课表"
            else -> null
        }
        if (hint != null) Box(Modifier.padding(horizontal = 10.dp)) { MainCaption(hint) }

        val photo = remember(revision) { page.scheduleBackground() }
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).clipToBounds(),
        ) {
            val boardWidth = maxWidth
            val scale = LocalDensity.current.fontScale
            val swipe = if (animate) Modifier else Modifier.pointerInput(week) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (abs(drag) >= 42.dp.toPx()) page.shiftWeek(if (drag < 0) 1 else -1)
                    },
                ) { _, amount -> drag += amount }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().then(swipe),
                userScrollEnabled = animate,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pager, snapAnimationSpec = settle, snapPositionalThreshold = .33f,
                ),
                beyondViewportPageCount = if (animate) 1 else 0,
                reverseLayout = false,
            ) { index ->
                val boardWeek = index + 1
                val boardDates = remember(boardRevision, boardWeek) {
                    campusDays.indices.map { page.dayDate(it, boardWeek).removePrefix(" · ") }
                }
                val today = if (boardWeek == current) TimetableActivity.todayIndex() else -1
                val courses = remember(boardRevision, boardWeek) { page.coursesForWeek(boardWeek) }
                val groups = remember(courses) { WeekBoard.groupCourses(courses).groupBy { it.day } }
                val sections = remember(courses) { maxOf(10, courses.maxOfOrNull { it.optInt("last") } ?: 0) }
                val boardScroll = remember(boardWeek) { ScrollState(readingPosition) }
                if (pager.settledPage == index) registerMainScroll(boardScroll)
                // Keep the incoming page's scroll state attached when it becomes the settled page.
                LaunchedEffect(boardScroll, pager) {
                    snapshotFlow { pager.settledPage == index }.collectLatest { isSettled ->
                        if (isSettled) {
                            snapshotFlow { boardScroll.value }.collect { readingPosition = it }
                        } else {
                            snapshotFlow { readingPosition }.collect { boardScroll.scrollTo(it) }
                        }
                    }
                }
                Box(Modifier.fillMaxSize().graphicsLayer {
                    if (animate) {
                        val distance = abs(index - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        scaleX = 1f - .035f * distance
                        scaleY = scaleX
                        alpha = 1f - .24f * distance
                    }
                }) {
                    if (photo != null && !photo.isRecycled) {
                        val image = remember(photo) { photo.asImageBitmap() }
                        Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        Box(
                            Modifier.matchParentSize().background(
                                if (Theme.dark()) Color(0xc0101419) else Color(0xbfffffff),
                            ),
                        )
                    }
                    if (boardWidth < 296.dp || scale >= 1.25f) {
                        Box(Modifier.fillMaxSize().verticalScroll(boardScroll).padding(bottom = bottomClearance)) {
                            WeekAgenda(page, boardDates, today, sections, groups, colors, unreadable)
                        }
                    } else {
                        WeekGrid(page, boardDates, today, sections, groups, colors, unreadable, boardWidth, boardScroll, bottomClearance)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekArrow(symbol: String, label: String, enabled: Boolean, action: () -> Unit) {
    IconButton(onClick = action, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        Text(symbol, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun WeekGrid(
    page: TimetableActivity,
    dates: List<String>,
    today: Int,
    sections: Int,
    groups: Map<Int, List<WeekBoard.Block>>,
    colors: Map<String, Int>,
    unreadable: Boolean,
    width: Dp,
    scroll: ScrollState,
    bottomClearance: Dp,
) {
    val gutter = 36.dp
    val columnWidth = (width - gutter) / 7
    val rule = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f)
    val timeInk = MaterialTheme.colorScheme.error
    val position by produceState(-1f, today, sections) {
        if (today >= 0) while (true) {
            value = bellPosition(ScheduleInfo.minutes(), sections)
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val marker = animateFloatAsState(
        position, if (MotionSpec.shouldAnimate(page) && LocalCampusMotion.current.intensity > 0 && position >= 0) tween(440) else snap(),
        label = "bell position",
    )
    val grid = Theme.grid()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(gutter), contentAlignment = Alignment.Center) { MainCaption("节") }
            campusDays.forEachIndexed { day, label ->
                val selected = day == today
                Column(
                    Modifier.weight(1f).padding(horizontal = 1.dp)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            RoundedCornerShape(18.dp),
                        ).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val ink = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Text(label, color = ink, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1)
                    Text(dates[day].substringAfterLast('-').ifEmpty { " " }, color = ink,
                        fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 1)
                }
            }
        }
        HorizontalDivider()
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val rowHeight = with(LocalDensity.current) { ((maxHeight - bottomClearance).coerceAtLeast(0.dp).roundToPx() / sections).toDp() }
                .coerceAtLeast(48.dp)
            Row(Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = bottomClearance)) {
                Column(Modifier.width(gutter)) {
                    for (section in 1..sections) {
                        Column(
                            Modifier.fillMaxWidth().height(rowHeight),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(section.toString(), style = MaterialTheme.typography.labelMedium)
                            Text(ClassTimes.start(section), fontSize = 9.sp, lineHeight = 12.sp, maxLines = 1)
                            if (rowHeight >= 44.dp) {
                                Text(ClassTimes.end(section), fontSize = 9.sp, lineHeight = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
                campusDays.indices.forEach { day ->
                    val blocks = groups[day].orEmpty()
                    val wash = if (day == today) MaterialTheme.colorScheme.primary.copy(alpha = .075f) else Color.Transparent
                    Box(
                        Modifier.weight(1f).height(rowHeight * sections).background(wash)
                            .drawWithContent {
                                drawContent()
                                if (day == today && position >= 0f && marker.value >= 0f) {
                                    val y = marker.value * rowHeight.toPx()
                                    drawLine(timeInk, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                                    drawCircle(timeInk, 3.dp.toPx(), Offset(3.dp.toPx(), y))
                                }
                            }
                            .drawBehind {
                                if (grid) {
                                    drawLine(rule, Offset.Zero, Offset(0f, size.height))
                                    for (section in 1..sections) {
                                        val y = rowHeight.toPx() * section
                                        drawLine(rule, Offset(0f, y), Offset(size.width, y))
                                    }
                                }
                            },
                    ) {
                        if (!unreadable) {
                            for (section in 1..sections) {
                                if (blocks.none { section in it.first..it.last }) {
                                    val label = "${campusDays[day]}第 ${section} 节，添加课程"
                                    Box(
                                        Modifier.offset(y = rowHeight * (section - 1))
                                            .fillMaxWidth().height(rowHeight)
                                            .clickable(onClickLabel = "添加课程") { page.edit(null, day, section) }
                                            .semantics { contentDescription = label },
                                    )
                                }
                            }
                        }
                        blocks.forEach { block ->
                            WeekCourse(
                                page, block, colors, Modifier.offset(y = rowHeight * (block.first - 1))
                                    .fillMaxWidth().height(rowHeight * (block.last - block.first + 1))
                                    .padding(horizontal = 1.dp, vertical = 2.dp),
                                compact = columnWidth < 64.dp,
                                action = { page.showCourses(block.courses) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekAgenda(
    page: TimetableActivity,
    dates: List<String>,
    today: Int,
    sections: Int,
    groups: Map<Int, List<WeekBoard.Block>>,
    colors: Map<String, Int>,
    unreadable: Boolean,
) {
    Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        campusDays.forEachIndexed { day, label ->
            val blocks = groups[day].orEmpty()
            val free = (1..sections).filter { section -> blocks.none { section in it.first..it.last } }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (Theme.grid()) HorizontalDivider()
                Text(
                    listOf(label, dates[day], if (day == today) "今天" else "")
                        .filter { it.isNotEmpty() }.joinToString(" · "),
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                )
                blocks.forEach { block ->
                    WeekCourse(page, block, colors, Modifier.fillMaxWidth(), compact = false, agenda = true) {
                        page.showCourses(block.courses)
                    }
                }
                if (blocks.isEmpty()) MainCaption("无课程")
                if (!unreadable && free.isNotEmpty()) {
                    TextButton(onClick = {
                        Theme.dialog(page).setTitle("$label · 选择节次")
                            .setItems(free.map { "第 $it 节" }.toTypedArray()) { _, index ->
                                page.edit(null, day, free[index])
                            }.setNegativeButton("取消", null).show()
                    }) { Text("添加课程") }
                }
            }
        }
    }
}

@Composable
private fun WeekCourse(
    page: TimetableActivity,
    block: WeekBoard.Block,
    colors: Map<String, Int>,
    modifier: Modifier,
    compact: Boolean,
    agenda: Boolean = false,
    action: () -> Unit,
) {
    val primary = block.courses.first()
    val index = WeekBoard.colorIndexOf(primary, colors)
    val name = primary.optString("name") + if (block.courses.size > 1) " +${block.courses.size - 1}" else ""
    val room = primary.optString("room")
    val range = "第 ${block.first}–${block.last} 节"
    val label = "${campusDays[block.day]}，$range，" + block.courses.joinToString("；") {
        "${it.optString("name")}，${it.optString("room")}"
    }
    val bounds = remember { mutableStateOf(Rect.Zero) }
    var open by remember(primary) { mutableStateOf(false) }
    if (open) {
        WeekDetail(page, primary, bounds.value, Color(WeekBoard.fillAt(index)), { open = false })
    }
    Surface(
        onClick = { if (block.courses.size > 1) action() else open = true },
        modifier = modifier.onGloballyPositioned { bounds.value = it.boundsInWindow() }
            .semantics { contentDescription = label },
        border = androidx.compose.foundation.BorderStroke(
            1.dp, if (block.courses.size > 1) MaterialTheme.colorScheme.error
            else Color.White.copy(alpha = if (Theme.dark()) .22f else .85f),
        ),
        shape = RoundedCornerShape(Theme.radius().dp),
        color = Color(WeekBoard.fillAt(index)),
        contentColor = Color(WeekBoard.inkAt(index)),
    ) {
        Column(
            Modifier.clearAndSetSemantics {}.padding(horizontal = if (compact) 3.dp else 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                name, fontWeight = FontWeight.SemiBold, style = if (agenda) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                fontSize = if (compact) 10.sp else MaterialTheme.typography.titleSmall.fontSize,
                lineHeight = if (compact) 12.sp else MaterialTheme.typography.titleSmall.lineHeight,
                maxLines = if (agenda) Int.MAX_VALUE else if (block.last > block.first) 4 else if (compact && room.isNotBlank()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (agenda) Text(
                listOf(range, ClassTimes.range(block.first, block.last), room)
                    .filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            ) else if (room.isNotBlank()) Text(
                room, fontSize = if (compact) 9.sp else 11.sp, lineHeight = 12.sp,
                maxLines = if (block.last == block.first) 2 else 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Recesses have no dedicated grid cells. Keep the line at the shared edge until class resumes.
private fun bellPosition(now: Int, sections: Int): Float {
    for (section in 1..sections) {
        val start = ClassTimes.start(section)
        val end = ClassTimes.end(section)
        if (start.isEmpty() || end.isEmpty()) break
        val from = ScheduleInfo.minute(start)
        val until = ScheduleInfo.minute(end)
        if (now < from) return if (section == 1) -1f else section - 1f
        if (now < until) return section - 1f + (now - from).toFloat() / (until - from)
    }
    return -1f
}

@Composable
internal fun WeekDetail(
    page: TimetableActivity,
    course: org.json.JSONObject,
    source: Rect,
    tint: Color,
    close: () -> Unit,
) {
    val animated = MotionSpec.shouldAnimate(page) && LocalCampusMotion.current.intensity > 0
    val progress = remember { Animatable(if (animated) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    val day = course.optInt("day")
    val first = course.optInt("first")
    val last = course.optInt("last")
    LaunchedEffect(closing) {
        if (animated) progress.animateTo(if (closing) 0f else 1f, spring(.88f, 460f))
        if (closing) {
            close()
            if (edit) page.edit(course, day, first)
        }
    }
    Dialog(
        onDismissRequest = { closing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                detectTapGestures { closing = true }
            })
            val destination = remember { mutableStateOf(Rect.Zero) }
            Surface(
                Modifier.safeDrawingPadding().padding(24.dp).widthIn(max = 480.dp).fillMaxWidth().onGloballyPositioned { destination.value = it.boundsInWindow() }
                    .graphicsLayer {
                        val target = destination.value
                        val remaining = 1f - progress.value
                        alpha = (progress.value * 2f).coerceIn(0f, 1f)
                        if (!target.isEmpty && !source.isEmpty) {
                            translationX = (source.center.x - target.center.x) * remaining
                            translationY = (source.center.y - target.center.y) * remaining
                            scaleX = 1f + (source.width / target.width - 1f) * remaining
                            scaleY = 1f + (source.height / target.height - 1f) * remaining
                        }
                    },
                shape = RoundedCornerShape(28.dp),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Column(Modifier.fillMaxWidth().background(tint.copy(alpha = .32f)).padding(20.dp)) {
                        Text("${campusDays[day]}   ·   第 $first–$last 节", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(course.optString("name"), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(
                            "时间" to ClassTimes.range(first, last),
                            "教室" to course.optString("room"),
                            "教师" to course.optString("teacher"),
                            "周次" to CourseWeeks.label(course),
                        ).forEach { (title, value) ->
                            if (value.isNotBlank()) Row {
                                Text(title, Modifier.widthIn(min = 56.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, Modifier.weight(1f))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { closing = true }) { Text("关闭") }
                            Button(enabled = !closing, onClick = { edit = true; closing = true }) { Text("编辑课程") }
                        }
                    }
                }
            }
        }
    }
}
