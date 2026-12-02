// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable
internal fun TodayScreen(page: TimetableActivity, revision: Int) {
    val week = remember(revision) { page.currentWeek() }
    val date = remember(revision) { TimetableActivity.todayIso() }
    val day = remember(revision) { TimetableActivity.todayIndex() }
    val courses = remember(revision) { page.todayCourses() }
    val now = remember(revision) { ScheduleInfo.minutes() }
    val colors = remember(revision) { page.courseColors() }
    val shortcuts = remember(page) { page.lifeEntries() }
    val academic = remember(page) { page.academicEntries() }

    Column(
        Modifier.fillMaxSize()
            .pointerInput(page) {
                var travel = 0f
                detectHorizontalDragGestures(
                    onDragStart = { travel = 0f },
                    onDragCancel = { travel = 0f },
                    onDragEnd = { if (travel >= 48.dp.toPx()) page.showCurrentSchedule() },
                ) { _, distance -> travel += distance }
            }
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MainHeading(
            "今日",
            "${campusDays[day]} · $date" + if (week in 1..CoursePickers.LAST_WEEK) " · 第 ${week} 周" else "",
        )
        Column(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TodayEntries("校园生活", shortcuts)
            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TodaySectionTitle("今天的课", Modifier.weight(1f))
                        TextButton(onClick = page::showCurrentSchedule) { Text("查看课表") }
                    }
                    when {
                        page.scheduleUnreadable() -> MainCaption("本机课表无法完整读取，已保留原数据。")
                        !page.hasTermStart() -> {
                            MainCaption("还没设置开学日期，无法判断今天属于第几周。")
                            TextButton(onClick = page::semester) { Text("设置开学日期") }
                        }
                        week !in 1..CoursePickers.LAST_WEEK ->
                            MainCaption("今天不在课表范围内（第 $week 周，仅支持 1–${CoursePickers.LAST_WEEK} 周）。")
                        courses.isEmpty() -> MainCaption("今天没有课程")
                        else -> {
                            Text(
                                ScheduleInfo.summary(courses, now),
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            courses.forEach { course ->
                                TodayCourse(course, now, WeekBoard.colorIndexOf(course, colors))
                            }
                        }
                    }
                }
            }
            TodayEntries("教务", academic)
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TodaySectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun TodayCourse(course: JSONObject, now: Int, colorIndex: Int) {
    val first = course.optInt("first")
    val last = course.optInt("last")
    val status = ScheduleInfo.status(course, now)
    val time = ClassTimes.range(first, last)
    val ink = Color(WeekBoard.inkAt(colorIndex))
    val reduceMotion = !MotionSpec.shouldAnimate(LocalContext.current)
    val opacity by animateFloatAsState(
        if (status == "已结束") .72f else 1f,
        if (reduceMotion) snap() else tween(180),
        label = "courseStatus",
    )
    Surface(
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = opacity },
        color = Color(WeekBoard.fillAt(colorIndex)),
        contentColor = ink,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                course.optString("name"), style = MaterialTheme.typography.titleMedium,
                textDecoration = if (status == "已结束") TextDecoration.LineThrough else null,
            )
            val details = listOf(time, "第 $first–$last 节", course.optString("room"), course.optString("teacher"))
            Text(details.filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            if (status == "正在上课" || status == "已结束") {
                Text(status, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TodayEntries(title: String, entries: List<TimetableActivity.MainEntry>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TodaySectionTitle(title, Modifier.padding(start = 2.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val columns = (maxWidth.value / (138f * scale)).toInt().coerceIn(1, 4)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { entry ->
                            Surface(
                                Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    Modifier.clickable { entry.action.run() }.heightIn(min = 88.dp).padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    MainIcon(entry.icon)
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                    MainCaption(entry.subtitle)
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
