// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.animation.Crossfade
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
    val animate = MotionSpec.shouldAnimate(page)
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
            if (animate && abs(pager.currentPage - destination) <= 1) {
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
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekArrow("‹", "上一周", week > 1) { page.shiftWeek(-1) }
            TextButton(
                onClick = page::selectWeek,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Crossfade(visibleWeek, animationSpec = headerMotion, label = "week number") { shownWeek ->
                    Text("第 $shownWeek 周 ▾", textAlign = TextAlign.Center)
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
                Box(Modifier.fillMaxSize()) {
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
    val rule = MaterialTheme.colorScheme.outlineVariant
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
                            RoundedCornerShape(8.dp),
                        ).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val ink = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Text(label, color = ink, fontSize = 11.sp, maxLines = 1)
                    Text(dates[day].ifEmpty { " " }, color = ink, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        HorizontalDivider()
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val rowHeight = with(LocalDensity.current) { ((maxHeight - bottomClearance).coerceAtLeast(0.dp).roundToPx() / sections).toDp() }
                .coerceAtLeast(36.dp)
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
                                block, colors, Modifier.offset(y = rowHeight * (block.first - 1))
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
                    WeekCourse(block, colors, Modifier.fillMaxWidth(), compact = false, agenda = true) {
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
    Surface(
        onClick = action,
        modifier = modifier.semantics { contentDescription = label },
        shape = RoundedCornerShape(Theme.radius().dp),
        color = Color(WeekBoard.fillAt(index)),
        contentColor = Color(WeekBoard.inkAt(index)),
    ) {
        Column(
            Modifier.clearAndSetSemantics {}.padding(horizontal = if (compact) 3.dp else 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                name, style = if (agenda) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                fontSize = if (compact) 10.sp else MaterialTheme.typography.titleSmall.fontSize,
                lineHeight = if (compact) 12.sp else MaterialTheme.typography.titleSmall.lineHeight,
                maxLines = if (agenda) Int.MAX_VALUE else if (room.isEmpty() || block.last > block.first) 4 else 2,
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
